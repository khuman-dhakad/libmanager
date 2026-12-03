package com.librarysaas.worker;

import com.librarysaas.config.AppWhatsAppProperties;
import com.librarysaas.domain.entity.Branch;
import com.librarysaas.domain.entity.Organization;
import com.librarysaas.domain.entity.SeatAllocation;
import com.librarysaas.domain.entity.Student;
import com.librarysaas.domain.enums.PlanTier;
import com.librarysaas.domain.enums.StudentStatus;
import com.librarysaas.domain.enums.SubscriptionBucket;
import com.librarysaas.domain.service.PricingEntitlementService;
import com.librarysaas.domain.service.PricingEntitlementService.EntitlementContext;
import com.librarysaas.domain.service.SeatAllocationClashService;
import com.librarysaas.repository.BranchMembershipRepository;
import com.librarysaas.repository.BranchRepository;
import com.librarysaas.repository.OrganizationRepository;
import com.librarysaas.repository.SeatAllocationRepository;
import com.librarysaas.repository.SeatRepository;
import com.librarysaas.repository.ShiftRepository;
import com.librarysaas.repository.StudentRepository;
import com.librarysaas.security.TenantContextHolder;
import com.librarysaas.service.cache.DashboardCacheInvalidator;
import com.librarysaas.service.whatsapp.WhatsAppCloudApiService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.jobrunr.jobs.annotations.Job;
import org.jobrunr.jobs.annotations.Recurring;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;

import java.time.Instant;
import java.time.LocalDate;
import java.util.List;

/**
 * Daily 08:00 AM IST JobRunr recurring worker that refreshes student subscription statuses
 * (ACTIVE -> EXPIRING_SOON -> BUFFER -> EXPIRED), ensures monthly attendance partitions exist,
 * and dispatches Pro-tier WhatsApp expiry reminders (1-day and 3-day before expiry) throttled at <= 50 msgs/sec.
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class SubscriptionStatusAndReminderJob {

    private final OrganizationRepository organizationRepository;
    private final BranchRepository branchRepository;
    private final BranchMembershipRepository branchMembershipRepository;
    private final StudentRepository studentRepository;
    private final SeatAllocationRepository seatAllocationRepository;
    private final SeatRepository seatRepository;
    private final ShiftRepository shiftRepository;
    private final SeatAllocationClashService clashService;
    private final PricingEntitlementService pricingEntitlementService;
    private final WhatsAppCloudApiService whatsAppCloudApiService;
    private final AppWhatsAppProperties whatsAppProperties;
    private final JdbcTemplate jdbcTemplate;

    @Recurring(id = "daily-subscription-status-and-reminders", cron = "0 8 * * *", zoneId = "Asia/Kolkata")
    @Job(name = "Daily Student Subscription Status Sync & Pro WhatsApp Expiry Reminders")
    public void runDailySyncAndReminders() {
        LocalDate todayIst = LocalDate.now(DashboardCacheInvalidator.IST);
        Instant now = Instant.now();

        TenantContextHolder.runBypassingRls(() -> {
            jdbcTemplate.queryForObject("SELECT ensure_upcoming_attendance_partitions(6)", Integer.class);
            List<Branch> branches = branchRepository.findAll();
            long minIntervalMs = Math.max(1L, 1000L / Math.max(1, whatsAppProperties.getMaxMessagesPerSecond()));

            for (Branch branch : branches) {
                if (!branch.isActive()) {
                    continue;
                }
                Organization org = organizationRepository.findById(branch.getOrganizationId()).orElse(null);
                if (org == null) {
                    continue;
                }

                int activeBranches = branchRepository.countByOrganizationIdAndActiveTrue(org.getId());
                int activeStaff = branchMembershipRepository.countByOrganizationIdAndActiveTrue(org.getId());
                EntitlementContext entCtx = EntitlementContext.fromOrganization(org, activeBranches, activeStaff);
                boolean proExpiryEnabled = pricingEntitlementService.resolveEffectiveTier(entCtx, now).effectiveTier() == PlanTier.PRO
                        && pricingEntitlementService.resolveEffectiveTier(entCtx, now).subscriptionActive();

                List<Student> students = jdbcTemplate.query(
                        "SELECT id, end_date, status, name, phone, whatsapp_phone, member_code FROM students "
                                + "WHERE organization_id = ? AND branch_id = ? AND deleted_at IS NULL "
                                + "AND end_date IS NOT NULL AND status <> 'INACTIVE'",
                        (rs, rowNum) -> {
                            Student s = new Student();
                            s.setId(java.util.UUID.fromString(rs.getString("id")));
                            s.setOrganizationId(org.getId());
                            s.setBranchId(branch.getId());
                            s.setEndDate(rs.getObject("end_date", LocalDate.class));
                            s.setStatus(StudentStatus.valueOf(rs.getString("status")));
                            s.setName(rs.getString("name"));
                            s.setPhone(rs.getString("phone"));
                            s.setWhatsappPhone(rs.getString("whatsapp_phone"));
                            s.setMemberCode(rs.getString("member_code"));
                            return s;
                        },
                        org.getId(), branch.getId()
                );

                for (Student st : students) {
                    SubscriptionBucket bucket = clashService.computeSubscriptionBucket(
                            st.getEndDate(), branch.getBufferDays(), todayIst);
                    StudentStatus nextStatus = bucket.toStudentStatus();
                    if (nextStatus != st.getStatus()) {
                        jdbcTemplate.update(
                                "UPDATE students SET status = ?, updated_at = NOW() WHERE id = ?",
                                nextStatus.name(), st.getId());
                    }

                    if (proExpiryEnabled && (st.getEndDate().equals(todayIst.plusDays(1))
                            || st.getEndDate().equals(todayIst.plusDays(3)))) {
                        List<SeatAllocation> allocs = seatAllocationRepository
                                .findByOrganizationIdAndBranchIdAndStudentIdAndCurrentTrue(
                                        org.getId(), branch.getId(), st.getId());
                        String seatLabel = allocs.stream()
                                .filter(a -> a.getSeatId() != null)
                                .findFirst()
                                .flatMap(a -> seatRepository.findById(a.getSeatId()))
                                .map(seat -> seat.getSeatCode())
                                .orElse("FLOATING");
                        String shiftLabel = allocs.stream()
                                .filter(a -> a.getShiftId() != null)
                                .findFirst()
                                .flatMap(a -> shiftRepository.findById(a.getShiftId()))
                                .map(sh -> sh.getName())
                                .orElse("Flexible");

                        whatsAppCloudApiService.sendSeatExpiryReminderTemplate(
                                st, seatLabel, shiftLabel, st.getEndDate(), "en");
                        try {
                            Thread.sleep(minIntervalMs);
                        } catch (InterruptedException ie) {
                            Thread.currentThread().interrupt();
                            return null;
                        }
                    }
                }
            }
            return null;
        });
    }
}
