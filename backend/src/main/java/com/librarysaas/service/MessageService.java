package com.librarysaas.service;

import com.librarysaas.domain.entity.InAppAnnouncement;
import com.librarysaas.domain.entity.Organization;
import com.librarysaas.domain.entity.Student;
import com.librarysaas.domain.entity.WhatsappMessageLog;
import com.librarysaas.domain.enums.WaMessageStatus;
import com.librarysaas.domain.enums.WaTemplateCategory;
import com.librarysaas.repository.InAppAnnouncementRepository;
import com.librarysaas.repository.OrganizationRepository;
import com.librarysaas.repository.PaymentRepository;
import com.librarysaas.repository.SeatAllocationRepository;
import com.librarysaas.repository.SeatRepository;
import com.librarysaas.repository.ShiftRepository;
import com.librarysaas.repository.StudentRepository;
import com.librarysaas.repository.WhatsappMessageLogRepository;
import com.librarysaas.security.AuditLogService;
import com.librarysaas.security.TenantContextHolder;
import com.librarysaas.security.TenantPrincipal;
import com.librarysaas.security.exception.ResourceNotFoundException;
import com.librarysaas.service.cache.DashboardCacheInvalidator;
import com.librarysaas.service.whatsapp.WhatsAppCloudApiService;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.UUID;

@Service
@RequiredArgsConstructor
public class MessageService {

    public record AnnouncementRequest(
            String audienceSegment,
            UUID targetShiftId,
            String title,
            String body
    ) {
    }

    public record WhatsAppUtilityDispatchRequest(
            UUID studentId,
            WaTemplateCategory templateCategory,
            String languageCode
    ) {
    }

    public record WhatsAppLogItem(
            UUID id,
            UUID studentId,
            String studentName,
            String memberCode,
            WaTemplateCategory templateCategory,
            String languageCode,
            WaMessageStatus status,
            String errorCode,
            BigDecimal billedCostInr,
            Instant createdAt
    ) {
    }

    public record MessagesOverviewResponse(
            int waMonthlyQuota,
            int waMonthlyUsed,
            List<InAppAnnouncement> announcements,
            List<WhatsAppLogItem> whatsappLogs
    ) {
    }

    private final InAppAnnouncementRepository announcementRepository;
    private final WhatsappMessageLogRepository whatsappMessageLogRepository;
    private final OrganizationRepository organizationRepository;
    private final StudentRepository studentRepository;
    private final SeatAllocationRepository seatAllocationRepository;
    private final SeatRepository seatRepository;
    private final ShiftRepository shiftRepository;
    private final PaymentRepository paymentRepository;
    private final WhatsAppCloudApiService whatsAppCloudApiService;
    private final AuditLogService auditLogService;

    @Transactional(readOnly = true)
    public MessagesOverviewResponse getMessagesOverview() {
        TenantPrincipal p = TenantContextHolder.requireAuthenticated();
        Organization org = organizationRepository.findById(p.organizationId())
                .orElseThrow(() -> new ResourceNotFoundException("Organization not found"));

        List<InAppAnnouncement> announcements = announcementRepository
                .findTop50ByOrganizationIdAndBranchIdOrderByCreatedAtDesc(p.organizationId(), p.branchId());

        List<WhatsappMessageLog> rawLogs = whatsappMessageLogRepository
                .findTop50ByOrganizationIdAndBranchIdOrderByCreatedAtDesc(p.organizationId(), p.branchId());

        Map<UUID, Student> studentsById = new java.util.LinkedHashMap<>();
        List<UUID> stIds = rawLogs.stream().map(WhatsappMessageLog::getStudentId).distinct().toList();
        if (!stIds.isEmpty()) {
            studentRepository.findAllById(stIds).forEach(s -> studentsById.put(s.getId(), s));
        }

        List<WhatsAppLogItem> waItems = rawLogs.stream().map(l -> {
            Student s = studentsById.get(l.getStudentId());
            return new WhatsAppLogItem(
                    l.getId(),
                    l.getStudentId(),
                    s != null ? s.getName() : "Student",
                    s != null ? s.getMemberCode() : "-",
                    l.getTemplateCategory(),
                    l.getLanguageCode(),
                    l.getStatus(),
                    l.getErrorCode(),
                    l.getBilledCostInr(),
                    l.getCreatedAt()
            );
        }).toList();

        return new MessagesOverviewResponse(
                org.getWaMonthlyQuota(),
                org.getWaMonthlyUsed(),
                announcements,
                waItems
        );
    }

    @Transactional
    public InAppAnnouncement publishInAppAnnouncement(AnnouncementRequest req) {
        TenantPrincipal p = TenantContextHolder.requireAuthenticated();
        InAppAnnouncement announcement = InAppAnnouncement.builder()
                .audienceSegment(req.audienceSegment().trim())
                .targetShiftId(req.targetShiftId())
                .title(req.title().trim())
                .body(req.body().trim())
                .createdByUserId(p.userId())
                .build();
        announcement.setOrganizationId(p.organizationId());
        announcement.setBranchId(p.branchId());
        InAppAnnouncement saved = announcementRepository.save(announcement);
        auditLogService.recordCurrentContext(
                "IN_APP_ANNOUNCEMENT_PUBLISHED", "IN_APP_ANNOUNCEMENT", saved.getId(),
                null, Map.of("segment", saved.getAudienceSegment(), "title", saved.getTitle()));
        return saved;
    }

    @Transactional
    public WhatsAppCloudApiService.DispatchResult sendUtilityReminder(WhatsAppUtilityDispatchRequest req) {
        TenantPrincipal p = TenantContextHolder.requireAuthenticated();
        Student student = studentRepository.findByIdAndOrganizationIdAndBranchId(
                        req.studentId(), p.organizationId(), p.branchId())
                .orElseThrow(() -> new ResourceNotFoundException("Student not found: " + req.studentId()));

        String lang = req.languageCode() != null ? req.languageCode() : "en";
        if (req.templateCategory() == WaTemplateCategory.UTILITY_DUE) {
            BigDecimal due = paymentRepository
                    .findTopByOrganizationIdAndBranchIdAndStudentIdOrderByPaymentDateDesc(
                            p.organizationId(), p.branchId(), student.getId())
                    .map(pay -> pay.getFeeDue())
                    .orElse(BigDecimal.ZERO);
            LocalDate dueDate = student.getEndDate() != null
                    ? student.getEndDate()
                    : LocalDate.now(DashboardCacheInvalidator.IST);
            return whatsAppCloudApiService.sendPaymentDueNoticeTemplate(
                    student, due.toPlainString(), dueDate, lang);
        }

        var allocs = seatAllocationRepository.findByOrganizationIdAndBranchIdAndStudentIdAndCurrentTrue(
                p.organizationId(), p.branchId(), student.getId());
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
        LocalDate expiry = student.getEndDate() != null
                ? student.getEndDate()
                : LocalDate.now(DashboardCacheInvalidator.IST);

        return whatsAppCloudApiService.sendSeatExpiryReminderTemplate(
                student, seatLabel, shiftLabel, expiry, lang);
    }
}
