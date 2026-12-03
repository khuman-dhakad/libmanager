package com.librarysaas.service;

import com.librarysaas.domain.entity.Branch;
import com.librarysaas.domain.entity.Payment;
import com.librarysaas.domain.entity.Seat;
import com.librarysaas.domain.entity.SeatAllocation;
import com.librarysaas.domain.entity.Shift;
import com.librarysaas.domain.entity.Student;
import com.librarysaas.domain.enums.ApprovalStatus;
import com.librarysaas.domain.enums.EnrollmentType;
import com.librarysaas.domain.enums.Gender;
import com.librarysaas.domain.enums.PaymentMode;
import com.librarysaas.domain.enums.RegistrationSource;
import com.librarysaas.domain.enums.StudentStatus;
import com.librarysaas.domain.enums.TransactionType;
import com.librarysaas.domain.enums.WaReceiptStatus;
import com.librarysaas.domain.service.SeatAllocationClashService;
import com.librarysaas.domain.service.SeatAllocationClashService.ExistingAllocation;
import com.librarysaas.domain.service.SeatAllocationClashService.SeatAvailabilityCheck;
import com.librarysaas.domain.service.SeatAllocationClashService.ShiftWindow;
import com.librarysaas.domain.util.UuidV7Generator;
import com.librarysaas.repository.BranchRepository;
import com.librarysaas.repository.PaymentRepository;
import com.librarysaas.repository.SeatAllocationRepository;
import com.librarysaas.repository.SeatRepository;
import com.librarysaas.repository.ShiftRepository;
import com.librarysaas.repository.StudentRepository;
import com.librarysaas.security.AuditLogService;
import com.librarysaas.security.PhoneNumberNormalizer;
import com.librarysaas.security.PiiEncryptionService;
import com.librarysaas.security.PrivateStorageService;
import com.librarysaas.security.TenantContextHolder;
import com.librarysaas.security.TenantPrincipal;
import com.librarysaas.security.exception.ConflictException;
import com.librarysaas.security.exception.ResourceNotFoundException;
import com.librarysaas.service.cache.DashboardCacheInvalidator;
import com.librarysaas.service.receipt.PdfReceiptService;
import com.librarysaas.service.whatsapp.WhatsAppCloudApiService;
import lombok.RequiredArgsConstructor;
import org.jobrunr.scheduling.JobScheduler;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalTime;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

@Service
@RequiredArgsConstructor
public class StudentService {

    public enum StudentListFilter {
        ALL,
        FLOATING,
        MULTIPLE_SHIFT,
        FULL_DAY
    }

    public record FixedAdmissionRequest(
            String name,
            String phone,
            String whatsappPhone,
            Gender gender,
            LocalDate dob,
            String email,
            String fatherName,
            String emergencyContact,
            String address,
            String qualification,
            String examGoal,
            String remarks,
            String aadhaarNumber,
            String aadhaarDocKey,
            String photoKey,
            UUID seatId,
            List<UUID> shiftIds,
            LocalDate startDate,
            LocalDate endDate,
            BigDecimal totalFee,
            BigDecimal amountPaid,
            PaymentMode paymentMode,
            boolean sendWhatsAppReceipt,
            String languageCode
    ) {
    }

    public record FloatingAdmissionRequest(
            String name,
            String phone,
            String whatsappPhone,
            Gender gender,
            LocalDate dob,
            String email,
            String fatherName,
            String emergencyContact,
            String address,
            String qualification,
            String examGoal,
            String remarks,
            String aadhaarNumber,
            String aadhaarDocKey,
            String photoKey,
            LocalTime customStartTime,
            LocalTime customEndTime,
            LocalDate startDate,
            LocalDate endDate,
            BigDecimal totalFee,
            BigDecimal amountPaid,
            PaymentMode paymentMode,
            boolean sendWhatsAppReceipt,
            String languageCode
    ) {
    }

    public record ShiftSeatRequest(
            UUID targetSeatId,
            List<UUID> targetShiftIds,
            LocalDate startDate,
            LocalDate endDate
    ) {
    }

    public record RenewSubscriptionRequest(
            LocalDate startDate,
            LocalDate endDate,
            BigDecimal totalFee,
            BigDecimal amountPaid,
            PaymentMode paymentMode,
            String remarks,
            boolean sendWhatsAppReceipt,
            String languageCode
    ) {
    }

    public record CollectDueRequest(
            BigDecimal amountPaid,
            PaymentMode paymentMode,
            String remarks,
            boolean sendWhatsAppReceipt,
            String languageCode
    ) {
    }

    public record ApproveStudentRequest(
            EnrollmentType enrollmentType,
            UUID seatId,
            List<UUID> shiftIds,
            LocalTime customStartTime,
            LocalTime customEndTime,
            LocalDate startDate,
            LocalDate endDate,
            BigDecimal totalFee,
            BigDecimal amountPaid,
            PaymentMode paymentMode,
            boolean sendWhatsAppReceipt,
            String languageCode
    ) {
    }

    public record StudentSummaryItem(
            UUID id,
            String memberCode,
            String name,
            String phone,
            Gender gender,
            EnrollmentType enrollmentType,
            ApprovalStatus approvalStatus,
            StudentStatus status,
            LocalDate endDate,
            String seatCode,
            String shiftSummary,
            long activeShiftCount
    ) {
    }

    public record CursorPageResponse<T>(
            List<T> items,
            UUID nextCursor,
            boolean hasMore
    ) {
    }

    public record AdmissionResponse(
            UUID studentId,
            String memberCode,
            UUID paymentId,
            String receiptNumber,
            String receiptPdfKey,
            List<UUID> allocationIds
    ) {
    }

    public record AllocationHistoryItem(
            UUID allocationId,
            UUID seatId,
            String seatCode,
            UUID shiftId,
            String shiftName,
            LocalTime startTime,
            LocalTime endTime,
            LocalDate startDate,
            LocalDate endDate,
            boolean current
    ) {
    }

    public record PaymentHistoryItem(
            UUID paymentId,
            String receiptNumber,
            TransactionType transactionType,
            BigDecimal totalFee,
            BigDecimal amountPaid,
            BigDecimal feeDue,
            PaymentMode paymentMode,
            Instant paymentDate,
            String receiptPdfKey,
            WaReceiptStatus waReceiptStatus
    ) {
    }

    public record StudentDetailResponse(
            UUID id,
            String memberCode,
            String name,
            String phone,
            String whatsappPhone,
            Gender gender,
            LocalDate dob,
            String email,
            String fatherName,
            String emergencyContact,
            String address,
            String qualification,
            String examGoal,
            String remarks,
            String aadhaarLast4,
            String photoDownloadUrl,
            String aadhaarDocDownloadUrl,
            EnrollmentType enrollmentType,
            RegistrationSource registrationSource,
            ApprovalStatus approvalStatus,
            StudentStatus status,
            LocalDate endDate,
            List<AllocationHistoryItem> allocations,
            List<PaymentHistoryItem> payments
    ) {
    }

    private final StudentRepository studentRepository;
    private final SeatRepository seatRepository;
    private final ShiftRepository shiftRepository;
    private final SeatAllocationRepository seatAllocationRepository;
    private final PaymentRepository paymentRepository;
    private final BranchRepository branchRepository;
    private final SeatAllocationClashService clashService;
    private final PiiEncryptionService piiEncryptionService;
    private final PrivateStorageService privateStorageService;
    private final PdfReceiptService pdfReceiptService;
    private final WhatsAppCloudApiService whatsAppCloudApiService;
    private final AuditLogService auditLogService;
    private final DashboardCacheInvalidator cacheInvalidator;
    private final JobScheduler jobScheduler;
    private final JdbcTemplate jdbcTemplate;

    @Transactional
    public AdmissionResponse admitFixedStudent(FixedAdmissionRequest req) {
        TenantPrincipal principal = TenantContextHolder.requireAuthenticated();
        UUID orgId = principal.organizationId();
        UUID branchId = principal.branchId();

        Branch branch = loadBranch(orgId, branchId);
        Seat seat = seatRepository.findByIdAndOrganizationIdAndBranchId(req.seatId(), orgId, branchId)
                .orElseThrow(() -> new ResourceNotFoundException("Seat not found: " + req.seatId()));
        if (!seat.isActive()) {
            throw new ConflictException("Selected seat " + seat.getSeatCode() + " is inactive");
        }

        List<Shift> shifts = resolveShifts(req.shiftIds(), orgId, branchId);
        validateSeatFreeForShifts(orgId, branchId, seat.getId(), shifts, req.startDate(), req.endDate(), null);

        Student student = buildStudentEntity(
                orgId, branchId, req.name(), req.phone(), req.whatsappPhone(), req.gender(),
                req.dob(), req.email(), req.fatherName(), req.emergencyContact(), req.address(),
                req.qualification(), req.examGoal(), req.remarks(), req.aadhaarNumber(),
                req.aadhaarDocKey(), req.photoKey(), EnrollmentType.FIXED,
                RegistrationSource.ADMIN, ApprovalStatus.APPROVED, req.endDate(), branch.getBufferDays()
        );
        student = studentRepository.save(student);

        LocalDate bufferEnd = req.endDate().plusDays(branch.getBufferDays());
        List<SeatAllocation> savedAllocs = new ArrayList<>();
        try {
            for (Shift shift : shifts) {
                SeatAllocation alloc = SeatAllocation.builder()
                        .studentId(student.getId())
                        .seatId(seat.getId())
                        .shiftId(shift.getId())
                        .effectiveIsOvernight(shift.isOvernight())
                        .startDate(req.startDate())
                        .endDate(req.endDate())
                        .bufferEndDate(bufferEnd)
                        .current(true)
                        .build();
                alloc.setOrganizationId(orgId);
                alloc.setBranchId(branchId);
                savedAllocs.add(seatAllocationRepository.save(alloc));
            }
            seatAllocationRepository.flush();
        } catch (DataIntegrityViolationException ex) {
            throw new ConflictException("Seat " + seat.getSeatCode() + " is already booked for an overlapping date/shift");
        }

        Payment payment = recordPaymentAndReceipt(
                branch, student, savedAllocs.getFirst().getId(), TransactionType.NEW_ADMISSION,
                req.totalFee(), req.amountPaid(), req.paymentMode(), principal.userId(),
                req.remarks(), seat.getSeatCode(), formatShiftSummary(shifts),
                req.startDate(), req.endDate(), req.sendWhatsAppReceipt(), req.languageCode()
        );

        auditLogService.recordCurrentContext(
                "STUDENT_FIXED_ADMISSION", "STUDENT", student.getId(),
                null, Map.of("memberCode", student.getMemberCode(), "seatCode", seat.getSeatCode()));
        cacheInvalidator.invalidateBranch(orgId, branchId);

        return new AdmissionResponse(
                student.getId(),
                student.getMemberCode(),
                payment.getId(),
                payment.getReceiptNumber(),
                payment.getReceiptPdfKey(),
                savedAllocs.stream().map(SeatAllocation::getId).toList()
        );
    }

    @Transactional
    public AdmissionResponse admitFloatingStudent(FloatingAdmissionRequest req) {
        TenantPrincipal principal = TenantContextHolder.requireAuthenticated();
        UUID orgId = principal.organizationId();
        UUID branchId = principal.branchId();
        Branch branch = loadBranch(orgId, branchId);

        Student student = buildStudentEntity(
                orgId, branchId, req.name(), req.phone(), req.whatsappPhone(), req.gender(),
                req.dob(), req.email(), req.fatherName(), req.emergencyContact(), req.address(),
                req.qualification(), req.examGoal(), req.remarks(), req.aadhaarNumber(),
                req.aadhaarDocKey(), req.photoKey(), EnrollmentType.FLOATING,
                RegistrationSource.ADMIN, ApprovalStatus.APPROVED, req.endDate(), branch.getBufferDays()
        );
        student = studentRepository.save(student);

        boolean overnight = req.customEndTime() != null && req.customStartTime() != null
                && !req.customEndTime().isAfter(req.customStartTime());
        SeatAllocation alloc = SeatAllocation.builder()
                .studentId(student.getId())
                .seatId(null)
                .shiftId(null)
                .customStartTime(req.customStartTime())
                .customEndTime(req.customEndTime())
                .effectiveIsOvernight(overnight)
                .startDate(req.startDate())
                .endDate(req.endDate())
                .bufferEndDate(req.endDate().plusDays(branch.getBufferDays()))
                .current(true)
                .build();
        alloc.setOrganizationId(orgId);
        alloc.setBranchId(branchId);
        alloc = seatAllocationRepository.save(alloc);

        String shiftLabel = req.customStartTime() != null && req.customEndTime() != null
                ? req.customStartTime() + " - " + req.customEndTime()
                : "Floating";

        Payment payment = recordPaymentAndReceipt(
                branch, student, alloc.getId(), TransactionType.NEW_ADMISSION,
                req.totalFee(), req.amountPaid(), req.paymentMode(), principal.userId(),
                req.remarks(), "FLOATING", shiftLabel,
                req.startDate(), req.endDate(), req.sendWhatsAppReceipt(), req.languageCode()
        );

        auditLogService.recordCurrentContext(
                "STUDENT_FLOATING_ADMISSION", "STUDENT", student.getId(),
                null, Map.of("memberCode", student.getMemberCode(), "enrollmentType", "FLOATING"));
        cacheInvalidator.invalidateBranch(orgId, branchId);

        return new AdmissionResponse(
                student.getId(),
                student.getMemberCode(),
                payment.getId(),
                payment.getReceiptNumber(),
                payment.getReceiptPdfKey(),
                List.of(alloc.getId())
        );
    }

    @Transactional
    public List<UUID> shiftSeat(UUID studentId, ShiftSeatRequest req) {
        TenantPrincipal principal = TenantContextHolder.requireAuthenticated();
        UUID orgId = principal.organizationId();
        UUID branchId = principal.branchId();

        Branch branch = loadBranch(orgId, branchId);
        Student student = studentRepository.findByIdAndOrganizationIdAndBranchId(studentId, orgId, branchId)
                .orElseThrow(() -> new ResourceNotFoundException("Student not found: " + studentId));
        Seat targetSeat = seatRepository.findByIdAndOrganizationIdAndBranchId(req.targetSeatId(), orgId, branchId)
                .orElseThrow(() -> new ResourceNotFoundException("Target seat not found: " + req.targetSeatId()));
        if (!targetSeat.isActive()) {
            throw new ConflictException("Target seat is inactive");
        }

        List<SeatAllocation> currentAllocs = seatAllocationRepository
                .findByOrganizationIdAndBranchIdAndStudentIdAndCurrentTrue(orgId, branchId, studentId);
        UUID previousPrimaryId = currentAllocs.isEmpty() ? null : currentAllocs.getFirst().getId();
        UUID previousSeatId = currentAllocs.isEmpty() ? null : currentAllocs.getFirst().getSeatId();

        List<Shift> targetShifts = resolveShifts(req.targetShiftIds(), orgId, branchId);
        LocalDate startDate = req.startDate() != null
                ? req.startDate()
                : (!currentAllocs.isEmpty() ? currentAllocs.getFirst().getStartDate()
                : LocalDate.now(DashboardCacheInvalidator.IST));
        LocalDate endDate = req.endDate() != null
                ? req.endDate()
                : (!currentAllocs.isEmpty() ? currentAllocs.getFirst().getEndDate()
                : student.getEndDate());

        if (endDate == null || endDate.isBefore(startDate)) {
            throw new IllegalArgumentException("Valid startDate and endDate are required to shift seat");
        }

        // Validate against all other active allocations (excluding the student's old allocations being replaced)
        List<UUID> closedIds = currentAllocs.stream().map(SeatAllocation::getId).toList();
        validateSeatFreeExcludingIds(orgId, branchId, targetSeat.getId(), targetShifts, startDate, endDate, closedIds);

        for (SeatAllocation oldAlloc : currentAllocs) {
            oldAlloc.setCurrent(false);
        }
        seatAllocationRepository.saveAll(currentAllocs);
        seatAllocationRepository.flush();

        LocalDate bufferEnd = endDate.plusDays(branch.getBufferDays());
        List<UUID> createdIds = new ArrayList<>();
        try {
            for (Shift shift : targetShifts) {
                SeatAllocation newAlloc = SeatAllocation.builder()
                        .studentId(student.getId())
                        .seatId(targetSeat.getId())
                        .shiftId(shift.getId())
                        .effectiveIsOvernight(shift.isOvernight())
                        .startDate(startDate)
                        .endDate(endDate)
                        .bufferEndDate(bufferEnd)
                        .current(true)
                        .shiftedFromAllocationId(previousPrimaryId)
                        .build();
                newAlloc.setOrganizationId(orgId);
                newAlloc.setBranchId(branchId);
                createdIds.add(seatAllocationRepository.save(newAlloc).getId());
            }
            seatAllocationRepository.flush();
        } catch (DataIntegrityViolationException ex) {
            throw new ConflictException("Target seat " + targetSeat.getSeatCode() + " conflicts with an existing booking");
        }

        student.setEnrollmentType(EnrollmentType.FIXED);
        student.setEndDate(endDate);
        student.setStatus(clashService.computeSubscriptionBucket(
                endDate, branch.getBufferDays(), LocalDate.now(DashboardCacheInvalidator.IST)).toStudentStatus());
        studentRepository.save(student);

        auditLogService.recordCurrentContext(
                "SEAT_SHIFTED", "SEAT_ALLOCATION", createdIds.getFirst(),
                previousSeatId != null ? Map.of("previousSeatId", previousSeatId.toString()) : Map.of(),
                Map.of("newSeatId", targetSeat.getId().toString(), "seatCode", targetSeat.getSeatCode()));
        cacheInvalidator.invalidateBranch(orgId, branchId);
        return createdIds;
    }

    @Transactional
    public AdmissionResponse renewSubscription(UUID studentId, RenewSubscriptionRequest req) {
        TenantPrincipal principal = TenantContextHolder.requireAuthenticated();
        UUID orgId = principal.organizationId();
        UUID branchId = principal.branchId();

        Branch branch = loadBranch(orgId, branchId);
        Student student = studentRepository.findByIdAndOrganizationIdAndBranchId(studentId, orgId, branchId)
                .orElseThrow(() -> new ResourceNotFoundException("Student not found: " + studentId));

        List<SeatAllocation> currentAllocs = seatAllocationRepository
                .findByOrganizationIdAndBranchIdAndStudentIdAndCurrentTrue(orgId, branchId, studentId);
        if (currentAllocs.isEmpty()) {
            throw new ConflictException("Student has no current allocation to renew; assign a seat or floating plan first");
        }

        LocalDate bufferEnd = req.endDate().plusDays(branch.getBufferDays());
        List<SeatAllocation> newAllocs = new ArrayList<>();
        String seatLabel = "FLOATING";
        List<Shift> shifts = new ArrayList<>();

        for (SeatAllocation oldAlloc : currentAllocs) {
            oldAlloc.setCurrent(false);
        }
        seatAllocationRepository.saveAll(currentAllocs);
        seatAllocationRepository.flush();

        try {
            for (SeatAllocation oldAlloc : currentAllocs) {
                if (oldAlloc.getSeatId() != null) {
                    Seat seat = seatRepository.findByIdAndOrganizationIdAndBranchId(oldAlloc.getSeatId(), orgId, branchId)
                            .orElseThrow(() -> new ResourceNotFoundException("Seat not found"));
                    seatLabel = seat.getSeatCode();
                    if (oldAlloc.getShiftId() != null) {
                        Shift sh = shiftRepository.findByIdAndOrganizationIdAndBranchId(oldAlloc.getShiftId(), orgId, branchId)
                                .orElseThrow(() -> new ResourceNotFoundException("Shift not found"));
                        shifts.add(sh);
                    }
                }
                SeatAllocation renewed = SeatAllocation.builder()
                        .studentId(student.getId())
                        .seatId(oldAlloc.getSeatId())
                        .shiftId(oldAlloc.getShiftId())
                        .customStartTime(oldAlloc.getCustomStartTime())
                        .customEndTime(oldAlloc.getCustomEndTime())
                        .effectiveIsOvernight(oldAlloc.isEffectiveIsOvernight())
                        .startDate(req.startDate())
                        .endDate(req.endDate())
                        .bufferEndDate(bufferEnd)
                        .current(true)
                        .shiftedFromAllocationId(oldAlloc.getId())
                        .build();
                renewed.setOrganizationId(orgId);
                renewed.setBranchId(branchId);
                newAllocs.add(seatAllocationRepository.save(renewed));
            }
            seatAllocationRepository.flush();
        } catch (DataIntegrityViolationException ex) {
            throw new ConflictException("Renewal dates overlap with another seat booking");
        }

        student.setEndDate(req.endDate());
        student.setStatus(clashService.computeSubscriptionBucket(
                req.endDate(), branch.getBufferDays(), LocalDate.now(DashboardCacheInvalidator.IST)).toStudentStatus());
        studentRepository.save(student);

        String shiftSummary = shifts.isEmpty() ? "Floating / Custom" : formatShiftSummary(shifts);
        Payment payment = recordPaymentAndReceipt(
                branch, student, newAllocs.getFirst().getId(), TransactionType.RENEWAL,
                req.totalFee(), req.amountPaid(), req.paymentMode(), principal.userId(),
                req.remarks(), seatLabel, shiftSummary,
                req.startDate(), req.endDate(), req.sendWhatsAppReceipt(), req.languageCode()
        );

        auditLogService.recordCurrentContext(
                "SUBSCRIPTION_RENEWED", "STUDENT", student.getId(),
                null, Map.of("endDate", req.endDate().toString(), "receiptNumber", payment.getReceiptNumber()));
        cacheInvalidator.invalidateBranch(orgId, branchId);

        return new AdmissionResponse(
                student.getId(),
                student.getMemberCode(),
                payment.getId(),
                payment.getReceiptNumber(),
                payment.getReceiptPdfKey(),
                newAllocs.stream().map(SeatAllocation::getId).toList()
        );
    }

    @Transactional
    public AdmissionResponse collectDue(UUID studentId, CollectDueRequest req) {
        TenantPrincipal principal = TenantContextHolder.requireAuthenticated();
        UUID orgId = principal.organizationId();
        UUID branchId = principal.branchId();

        Branch branch = loadBranch(orgId, branchId);
        Student student = studentRepository.findByIdAndOrganizationIdAndBranchId(studentId, orgId, branchId)
                .orElseThrow(() -> new ResourceNotFoundException("Student not found: " + studentId));

        Payment latestPayment = paymentRepository
                .findTopByOrganizationIdAndBranchIdAndStudentIdOrderByPaymentDateDesc(orgId, branchId, studentId)
                .orElseThrow(() -> new ResourceNotFoundException("No payment record found for student: " + studentId));

        BigDecimal previousDue = latestPayment.getFeeDue();
        if (previousDue.compareTo(BigDecimal.ZERO) <= 0) {
            throw new ConflictException("Student has zero pending due balance");
        }
        if (req.amountPaid().compareTo(previousDue) > 0) {
            throw new IllegalArgumentException("Amount paid exceeds pending due balance of " + previousDue);
        }

        BigDecimal remainingDue = previousDue.subtract(req.amountPaid());
        List<SeatAllocation> currentAllocs = seatAllocationRepository
                .findByOrganizationIdAndBranchIdAndStudentIdAndCurrentTrue(orgId, branchId, studentId);
        UUID allocId = currentAllocs.isEmpty() ? latestPayment.getAllocationId() : currentAllocs.getFirst().getId();

        String seatLabel = "FLOATING";
        LocalDate pStart = student.getEndDate();
        LocalDate pEnd = student.getEndDate();
        if (!currentAllocs.isEmpty()) {
            SeatAllocation first = currentAllocs.getFirst();
            pStart = first.getStartDate();
            pEnd = first.getEndDate();
            if (first.getSeatId() != null) {
                seatLabel = seatRepository.findById(first.getSeatId()).map(Seat::getSeatCode).orElse("FIXED");
            }
        }

        Payment clearance = recordPaymentAndReceipt(
                branch, student, allocId, TransactionType.DUE_CLEARANCE,
                previousDue, req.amountPaid(), req.paymentMode(), principal.userId(),
                req.remarks(), seatLabel, "Due Clearance",
                pStart, pEnd, req.sendWhatsAppReceipt(), req.languageCode()
        );
        clearance.setFeeDue(remainingDue);
        paymentRepository.save(clearance);

        auditLogService.recordCurrentContext(
                "DUE_COLLECTED", "PAYMENT", clearance.getId(),
                Map.of("previousDue", previousDue), Map.of("remainingDue", remainingDue));
        cacheInvalidator.invalidateBranch(orgId, branchId);

        return new AdmissionResponse(
                student.getId(),
                student.getMemberCode(),
                clearance.getId(),
                clearance.getReceiptNumber(),
                clearance.getReceiptPdfKey(),
                allocId != null ? List.of(allocId) : List.of()
        );
    }

    @Transactional
    public AdmissionResponse approvePendingStudent(UUID studentId, ApproveStudentRequest req) {
        TenantPrincipal principal = TenantContextHolder.requireAuthenticated();
        UUID orgId = principal.organizationId();
        UUID branchId = principal.branchId();
        Branch branch = loadBranch(orgId, branchId);

        Student student = studentRepository.findByIdAndOrganizationIdAndBranchId(studentId, orgId, branchId)
                .orElseThrow(() -> new ResourceNotFoundException("Student not found: " + studentId));
        if (student.getApprovalStatus() != ApprovalStatus.PENDING) {
            throw new ConflictException("Student is not pending approval");
        }

        student.setApprovalStatus(ApprovalStatus.APPROVED);
        student.setEnrollmentType(req.enrollmentType());
        student.setEndDate(req.endDate());
        student.setStatus(clashService.computeSubscriptionBucket(
                req.endDate(), branch.getBufferDays(), LocalDate.now(DashboardCacheInvalidator.IST)).toStudentStatus());
        studentRepository.save(student);

        LocalDate bufferEnd = req.endDate().plusDays(branch.getBufferDays());
        List<SeatAllocation> savedAllocs = new ArrayList<>();
        String seatLabel = "FLOATING";
        String shiftSummary = "Floating";

        if (req.enrollmentType() == EnrollmentType.FIXED) {
            Seat seat = seatRepository.findByIdAndOrganizationIdAndBranchId(req.seatId(), orgId, branchId)
                    .orElseThrow(() -> new ResourceNotFoundException("Seat not found: " + req.seatId()));
            List<Shift> shifts = resolveShifts(req.shiftIds(), orgId, branchId);
            validateSeatFreeForShifts(orgId, branchId, seat.getId(), shifts, req.startDate(), req.endDate(), null);
            seatLabel = seat.getSeatCode();
            shiftSummary = formatShiftSummary(shifts);
            for (Shift sh : shifts) {
                SeatAllocation alloc = SeatAllocation.builder()
                        .studentId(student.getId())
                        .seatId(seat.getId())
                        .shiftId(sh.getId())
                        .effectiveIsOvernight(sh.isOvernight())
                        .startDate(req.startDate())
                        .endDate(req.endDate())
                        .bufferEndDate(bufferEnd)
                        .current(true)
                        .build();
                alloc.setOrganizationId(orgId);
                alloc.setBranchId(branchId);
                savedAllocs.add(seatAllocationRepository.save(alloc));
            }
        } else {
            boolean overnight = req.customEndTime() != null && req.customStartTime() != null
                    && !req.customEndTime().isAfter(req.customStartTime());
            SeatAllocation alloc = SeatAllocation.builder()
                    .studentId(student.getId())
                    .customStartTime(req.customStartTime())
                    .customEndTime(req.customEndTime())
                    .effectiveIsOvernight(overnight)
                    .startDate(req.startDate())
                    .endDate(req.endDate())
                    .bufferEndDate(bufferEnd)
                    .current(true)
                    .build();
            alloc.setOrganizationId(orgId);
            alloc.setBranchId(branchId);
            savedAllocs.add(seatAllocationRepository.save(alloc));
        }

        Payment payment = recordPaymentAndReceipt(
                branch, student, savedAllocs.getFirst().getId(), TransactionType.NEW_ADMISSION,
                req.totalFee(), req.amountPaid(), req.paymentMode(), principal.userId(),
                "QR Registration Approved", seatLabel, shiftSummary,
                req.startDate(), req.endDate(), req.sendWhatsAppReceipt(), req.languageCode()
        );

        auditLogService.recordCurrentContext(
                "QR_STUDENT_APPROVED", "STUDENT", student.getId(),
                Map.of("approvalStatus", "PENDING"), Map.of("approvalStatus", "APPROVED"));
        cacheInvalidator.invalidateBranch(orgId, branchId);

        return new AdmissionResponse(
                student.getId(),
                student.getMemberCode(),
                payment.getId(),
                payment.getReceiptNumber(),
                payment.getReceiptPdfKey(),
                savedAllocs.stream().map(SeatAllocation::getId).toList()
        );
    }

    @Transactional
    public void rejectPendingStudent(UUID studentId, String reason) {
        TenantPrincipal principal = TenantContextHolder.requireAuthenticated();
        Student student = studentRepository.findByIdAndOrganizationIdAndBranchId(
                        studentId, principal.organizationId(), principal.branchId())
                .orElseThrow(() -> new ResourceNotFoundException("Student not found: " + studentId));
        student.setApprovalStatus(ApprovalStatus.REJECTED);
        student.setStatus(StudentStatus.INACTIVE);
        if (reason != null && !reason.isBlank()) {
            student.setRemarks(reason);
        }
        studentRepository.save(student);
        auditLogService.recordCurrentContext(
                "QR_STUDENT_REJECTED", "STUDENT", student.getId(),
                Map.of("approvalStatus", "PENDING"), Map.of("approvalStatus", "REJECTED"));
        cacheInvalidator.invalidateBranch(principal.organizationId(), principal.branchId());
    }

    @Transactional(readOnly = true)
    public CursorPageResponse<StudentSummaryItem> searchStudents(
            StudentListFilter filter,
            StudentStatus statusFilter,
            String query,
            UUID cursor,
            int limit
    ) {
        TenantPrincipal principal = TenantContextHolder.requireAuthenticated();
        UUID orgId = principal.organizationId();
        UUID branchId = principal.branchId();
        int safeLimit = Math.min(Math.max(limit, 1), 100);

        StringBuilder sql = new StringBuilder("""
                SELECT s.id, s.member_code, s.name, s.phone, s.gender, s.enrollment_type,
                       s.approval_status, s.status, s.end_date,
                       COALESCE(MAX(st.seat_code), CASE WHEN s.enrollment_type = 'FLOATING' THEN 'FLOATING' ELSE '-' END) AS seat_code,
                       COALESCE(STRING_AGG(DISTINCT sh.name, ' + '), '') AS shift_summary,
                       COUNT(DISTINCT sa.id) AS shift_count
                FROM students s
                LEFT JOIN seat_allocations sa ON sa.student_id = s.id AND sa.is_current = true
                LEFT JOIN seats st ON st.id = sa.seat_id
                LEFT JOIN shifts sh ON sh.id = sa.shift_id
                WHERE s.organization_id = ? AND s.branch_id = ? AND s.deleted_at IS NULL
                """);
        List<Object> params = new ArrayList<>();
        params.add(orgId);
        params.add(branchId);

        if (cursor != null) {
            sql.append(" AND s.id < ?");
            params.add(cursor);
        }
        if (statusFilter != null) {
            sql.append(" AND s.status = ?");
            params.add(statusFilter.name());
        }
        if (filter == StudentListFilter.FLOATING) {
            sql.append(" AND s.enrollment_type = 'FLOATING'");
        }
        if (query != null && !query.isBlank()) {
            String like = "%" + query.trim() + "%";
            sql.append("""
                     AND (s.name ILIKE ? OR s.phone ILIKE ? OR s.member_code ILIKE ?
                          OR EXISTS (
                              SELECT 1 FROM seat_allocations sa2
                              JOIN seats st2 ON st2.id = sa2.seat_id
                              WHERE sa2.student_id = s.id AND sa2.is_current = true AND st2.seat_code ILIKE ?
                          ))
                    """);
            params.add(like);
            params.add(like);
            params.add(like);
            params.add(like);
        }

        sql.append(" GROUP BY s.id ");
        if (filter == StudentListFilter.MULTIPLE_SHIFT) {
            sql.append(" HAVING COUNT(DISTINCT sa.id) > 1 ");
        } else if (filter == StudentListFilter.FULL_DAY) {
            sql.append(" HAVING BOOL_OR(sa.time_windows @> int4multirange(int4range(0, 1440, '[)'))) ");
        }

        sql.append(" ORDER BY s.id DESC LIMIT ?");
        params.add(safeLimit + 1);

        List<StudentSummaryItem> rows = jdbcTemplate.query(sql.toString(), (rs, rowNum) -> new StudentSummaryItem(
                UUID.fromString(rs.getString("id")),
                rs.getString("member_code"),
                rs.getString("name"),
                rs.getString("phone"),
                Gender.valueOf(rs.getString("gender")),
                EnrollmentType.valueOf(rs.getString("enrollment_type")),
                ApprovalStatus.valueOf(rs.getString("approval_status")),
                StudentStatus.valueOf(rs.getString("status")),
                rs.getObject("end_date", LocalDate.class),
                rs.getString("seat_code"),
                rs.getString("shift_summary"),
                rs.getLong("shift_count")
        ), params.toArray());

        boolean hasMore = rows.size() > safeLimit;
        List<StudentSummaryItem> pageItems = hasMore ? rows.subList(0, safeLimit) : rows;
        UUID nextCursor = hasMore ? pageItems.getLast().id() : null;
        return new CursorPageResponse<>(pageItems, nextCursor, hasMore);
    }

    @Transactional(readOnly = true)
    public StudentDetailResponse getStudentDetail(UUID studentId) {
        TenantPrincipal p = TenantContextHolder.requireAuthenticated();
        UUID orgId = p.organizationId();
        UUID branchId = p.branchId();
        Student s = studentRepository.findByIdAndOrganizationIdAndBranchId(studentId, orgId, branchId)
                .orElseThrow(() -> new ResourceNotFoundException("Student not found: " + studentId));

        String photoUrl = null;
        if (s.getPhotoKey() != null && !s.getPhotoKey().isBlank()) {
            try {
                photoUrl = privateStorageService.generateDownloadUrl(orgId, branchId, s.getPhotoKey()).url();
            } catch (Exception ignored) {
                photoUrl = null;
            }
        }
        String aadhaarDocUrl = null;
        if (s.getAadhaarDocKey() != null && !s.getAadhaarDocKey().isBlank()) {
            try {
                aadhaarDocUrl = privateStorageService.generateDownloadUrl(orgId, branchId, s.getAadhaarDocKey()).url();
            } catch (Exception ignored) {
                aadhaarDocUrl = null;
            }
        }

        List<AllocationHistoryItem> allocs = seatAllocationRepository
                .findByOrganizationIdAndBranchIdAndStudentIdOrderByCreatedAtDesc(orgId, branchId, studentId)
                .stream()
                .map(a -> {
                    String seatCode = a.getSeatId() != null
                            ? seatRepository.findById(a.getSeatId()).map(Seat::getSeatCode).orElse("FIXED")
                            : "FLOATING";
                    Shift sh = a.getShiftId() != null
                            ? shiftRepository.findById(a.getShiftId()).orElse(null)
                            : null;
                    return new AllocationHistoryItem(
                            a.getId(),
                            a.getSeatId(),
                            seatCode,
                            a.getShiftId(),
                            sh != null ? sh.getName() : "Custom / Floating",
                            sh != null ? sh.getStartTime() : a.getCustomStartTime(),
                            sh != null ? sh.getEndTime() : a.getCustomEndTime(),
                            a.getStartDate(),
                            a.getEndDate(),
                            a.isCurrent()
                    );
                })
                .toList();

        List<PaymentHistoryItem> payments = paymentRepository
                .findByOrganizationIdAndBranchIdAndStudentIdOrderByPaymentDateDesc(orgId, branchId, studentId)
                .stream()
                .map(pay -> new PaymentHistoryItem(
                        pay.getId(),
                        pay.getReceiptNumber(),
                        pay.getTransactionType(),
                        pay.getTotalFee(),
                        pay.getAmountPaid(),
                        pay.getFeeDue(),
                        pay.getPaymentMode(),
                        pay.getPaymentDate(),
                        pay.getReceiptPdfKey(),
                        pay.getWaReceiptStatus()
                ))
                .toList();

        return new StudentDetailResponse(
                s.getId(), s.getMemberCode(), s.getName(), s.getPhone(), s.getWhatsappPhone(),
                s.getGender(), s.getDob(), s.getEmail(), s.getFatherName(), s.getEmergencyContact(),
                s.getAddress(), s.getQualification(), s.getExamGoal(), s.getRemarks(),
                s.getAadhaarLast4(), photoUrl, aadhaarDocUrl,
                s.getEnrollmentType(), s.getRegistrationSource(), s.getApprovalStatus(), s.getStatus(),
                s.getEndDate(), allocs, payments
        );
    }

    private Branch loadBranch(UUID orgId, UUID branchId) {
        return branchRepository.findByIdAndOrganizationId(branchId, orgId)
                .orElseThrow(() -> new ResourceNotFoundException("Branch not found: " + branchId));
    }

    private List<Shift> resolveShifts(List<UUID> shiftIds, UUID orgId, UUID branchId) {
        if (shiftIds == null || shiftIds.isEmpty()) {
            throw new IllegalArgumentException("At least one shiftId is required");
        }
        List<Shift> resolved = new ArrayList<>();
        for (UUID shiftId : shiftIds) {
            Shift shift = shiftRepository.findByIdAndOrganizationIdAndBranchId(shiftId, orgId, branchId)
                    .orElseThrow(() -> new ResourceNotFoundException("Shift not found: " + shiftId));
            if (!shift.isActive()) {
                throw new ConflictException("Shift " + shift.getName() + " is inactive");
            }
            resolved.add(shift);
        }
        return resolved;
    }

    private void validateSeatFreeForShifts(
            UUID orgId,
            UUID branchId,
            UUID seatId,
            List<Shift> targetShifts,
            LocalDate startDate,
            LocalDate endDate,
            UUID excludeAllocationId
    ) {
        validateSeatFreeExcludingIds(
                orgId, branchId, seatId, targetShifts, startDate, endDate,
                excludeAllocationId != null ? List.of(excludeAllocationId) : List.of());
    }

    private void validateSeatFreeExcludingIds(
            UUID orgId,
            UUID branchId,
            UUID seatId,
            List<Shift> targetShifts,
            LocalDate startDate,
            LocalDate endDate,
            List<UUID> excludedIds
    ) {
        Map<UUID, ShiftWindow> shiftMap = new LinkedHashMap<>();
        for (Shift s : shiftRepository.findByOrganizationIdAndBranchIdOrderByStartTimeAsc(orgId, branchId)) {
            shiftMap.put(s.getId(), new ShiftWindow(s.getId(), s.getName(), s.getStartTime(), s.getEndTime(), s.isOvernight()));
        }

        List<ShiftWindow> targetWindows = targetShifts.stream()
                .map(s -> new ShiftWindow(s.getId(), s.getName(), s.getStartTime(), s.getEndTime(), s.isOvernight()))
                .toList();

        List<ExistingAllocation> existing = seatAllocationRepository
                .findByOrganizationIdAndBranchIdAndCurrentTrue(orgId, branchId)
                .stream()
                .filter(a -> seatId.equals(a.getSeatId()) && !excludedIds.contains(a.getId()))
                .map(a -> new ExistingAllocation(
                        a.getId(),
                        a.getSeatId(),
                        a.getStudentId(),
                        a.getShiftId() != null
                                ? shiftMap.get(a.getShiftId())
                                : new ShiftWindow(null, "Custom", a.getCustomStartTime(), a.getCustomEndTime(), a.isEffectiveIsOvernight()),
                        a.getStartDate(),
                        a.getEndDate(),
                        a.isCurrent()
                ))
                .toList();

        SeatAvailabilityCheck check = clashService.checkSeatAvailability(
                seatId, existing, targetWindows, startDate, endDate, null);
        if (!check.available()) {
            throw new ConflictException("Seat clashes with existing booking: "
                    + check.clashes().getFirst().conflictingShiftName());
        }
    }

    private Student buildStudentEntity(
            UUID orgId,
            UUID branchId,
            String name,
            String phone,
            String whatsappPhone,
            Gender gender,
            LocalDate dob,
            String email,
            String fatherName,
            String emergencyContact,
            String address,
            String qualification,
            String examGoal,
            String remarks,
            String aadhaarNumber,
            String aadhaarDocKey,
            String photoKey,
            EnrollmentType enrollmentType,
            RegistrationSource source,
            ApprovalStatus approvalStatus,
            LocalDate endDate,
            int bufferDays
    ) {
        String normalizedPhone = PhoneNumberNormalizer.normalizeIndianMobile(phone);
        String normalizedWa = whatsappPhone != null && !whatsappPhone.isBlank()
                ? PhoneNumberNormalizer.normalizeIndianMobile(whatsappPhone)
                : normalizedPhone;

        String aadhaarEnc = null;
        String aadhaarLast4 = null;
        if (aadhaarNumber != null && !aadhaarNumber.isBlank()) {
            aadhaarLast4 = piiEncryptionService.extractAadhaarLast4(aadhaarNumber);
            aadhaarEnc = piiEncryptionService.encrypt(aadhaarNumber.replaceAll("[\\s-]", ""));
        }

        StudentStatus status = endDate != null
                ? clashService.computeSubscriptionBucket(
                endDate, bufferDays, LocalDate.now(DashboardCacheInvalidator.IST)).toStudentStatus()
                : StudentStatus.INACTIVE;

        Student s = Student.builder()
                .memberCode(generateMemberCode(branchId))
                .name(name.trim())
                .phone(normalizedPhone)
                .whatsappPhone(normalizedWa)
                .gender(gender)
                .dob(dob)
                .email(email)
                .fatherName(fatherName)
                .emergencyContact(emergencyContact)
                .address(address)
                .qualification(qualification)
                .examGoal(examGoal)
                .remarks(remarks)
                .aadhaarEncrypted(aadhaarEnc)
                .aadhaarLast4(aadhaarLast4)
                .aadhaarDocKey(aadhaarDocKey)
                .photoKey(photoKey)
                .enrollmentType(enrollmentType)
                .registrationSource(source)
                .approvalStatus(approvalStatus)
                .status(status)
                .endDate(endDate)
                .build();
        s.setOrganizationId(orgId);
        s.setBranchId(branchId);
        return s;
    }

    private Payment recordPaymentAndReceipt(
            Branch branch,
            Student student,
            UUID allocationId,
            TransactionType txType,
            BigDecimal totalFee,
            BigDecimal amountPaid,
            PaymentMode paymentMode,
            UUID receivedByUserId,
            String remarks,
            String seatLabel,
            String shiftSummary,
            LocalDate periodStart,
            LocalDate periodEnd,
            boolean sendWhatsAppReceipt,
            String languageCode
    ) {
        BigDecimal safeTotal = totalFee != null ? totalFee : BigDecimal.ZERO;
        BigDecimal safePaid = amountPaid != null ? amountPaid : BigDecimal.ZERO;
        BigDecimal feeDue = safeTotal.subtract(safePaid).max(BigDecimal.ZERO);

        Payment payment = Payment.builder()
                .studentId(student.getId())
                .allocationId(allocationId)
                .receiptNumber(generateReceiptNumber(branch.getId()))
                .transactionType(txType)
                .totalFee(safeTotal)
                .amountPaid(safePaid)
                .feeDue(feeDue)
                .paymentMode(paymentMode)
                .receivedByUserId(receivedByUserId)
                .paymentDate(Instant.now())
                .remarks(remarks)
                .waReceiptStatus(sendWhatsAppReceipt ? WaReceiptStatus.QUEUED : WaReceiptStatus.SKIPPED)
                .build();
        payment.setOrganizationId(branch.getOrganizationId());
        payment.setBranchId(branch.getId());
        payment = paymentRepository.save(payment);

        PdfReceiptService.GeneratedReceipt generated = pdfReceiptService.generateAndUploadFeeReceipt(
                branch, student, payment, seatLabel, shiftSummary, periodStart, periodEnd);
        payment.setReceiptPdfKey(generated.objectKey());
        payment = paymentRepository.save(payment);

        if (sendWhatsAppReceipt) {
            UUID paymentId = payment.getId();
            UUID studentId = student.getId();
            UUID orgId = branch.getOrganizationId();
            UUID branchId = branch.getId();
            String lang = languageCode != null ? languageCode : "en";
            try {
                jobScheduler.enqueue(() -> dispatchWhatsAppReceiptJob(
                        orgId, branchId, studentId, paymentId, seatLabel, shiftSummary, lang));
            } catch (Exception ex) {
                whatsAppCloudApiService.sendFeeReceiptTemplate(student, payment, seatLabel, shiftSummary, lang);
            }
        }
        return payment;
    }

    public void dispatchWhatsAppReceiptJob(
            UUID organizationId,
            UUID branchId,
            UUID studentId,
            UUID paymentId,
            String seatLabel,
            String shiftSummary,
            String languageCode
    ) {
        TenantContextHolder.runBypassingRls(() -> {
            Student st = studentRepository.findByIdAndOrganizationIdAndBranchId(studentId, organizationId, branchId).orElse(null);
            Payment pay = paymentRepository.findByIdAndOrganizationIdAndBranchId(paymentId, organizationId, branchId).orElse(null);
            if (st != null && pay != null) {
                whatsAppCloudApiService.sendFeeReceiptTemplate(st, pay, seatLabel, shiftSummary, languageCode);
            }
            return null;
        });
    }

    public String generateMemberCode(UUID branchId) {
        String code = "HL-" + UuidV7Generator.nextUuid().toString().substring(0, 8).toUpperCase();
        while (studentRepository.existsByBranchIdAndMemberCode(branchId, code)) {
            code = "HL-" + UuidV7Generator.nextUuid().toString().substring(0, 8).toUpperCase();
        }
        return code;
    }

    private String generateReceiptNumber(UUID branchId) {
        return "REC-" + LocalDate.now(DashboardCacheInvalidator.IST).toString().replace("-", "")
                + "-" + UuidV7Generator.nextUuid().toString().substring(0, 6).toUpperCase();
    }

    private String formatShiftSummary(List<Shift> shifts) {
        return shifts.stream()
                .map(s -> s.getName() + " (" + s.getStartTime() + "-" + s.getEndTime() + ")")
                .reduce((a, b) -> a + ", " + b)
                .orElse("Custom");
    }
}
