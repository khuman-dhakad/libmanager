package com.librarysaas.api;

import com.librarysaas.domain.entity.BulkImportJob;
import com.librarysaas.domain.entity.Payment;
import com.librarysaas.domain.enums.EnrollmentType;
import com.librarysaas.domain.enums.Gender;
import com.librarysaas.domain.enums.PaymentMode;
import com.librarysaas.domain.enums.StudentStatus;
import com.librarysaas.repository.BulkImportJobRepository;
import com.librarysaas.repository.PaymentRepository;
import com.librarysaas.security.PrivateStorageService;
import com.librarysaas.security.PrivateStorageService.AssetCategory;
import com.librarysaas.security.PrivateStorageService.PresignedUrlResult;
import com.librarysaas.security.TenantContextHolder;
import com.librarysaas.security.TenantPrincipal;
import com.librarysaas.security.annotation.RequiresFeature;
import com.librarysaas.security.annotation.RequiresPermission;
import com.librarysaas.security.exception.ResourceNotFoundException;
import com.librarysaas.service.StudentService;
import com.librarysaas.service.StudentService.AdmissionResponse;
import com.librarysaas.service.StudentService.ApproveStudentRequest;
import com.librarysaas.service.StudentService.CollectDueRequest;
import com.librarysaas.service.StudentService.CursorPageResponse;
import com.librarysaas.service.StudentService.FixedAdmissionRequest;
import com.librarysaas.service.StudentService.FloatingAdmissionRequest;
import com.librarysaas.service.StudentService.RenewSubscriptionRequest;
import com.librarysaas.service.StudentService.ShiftSeatRequest;
import com.librarysaas.service.StudentService.StudentDetailResponse;
import com.librarysaas.service.StudentService.StudentListFilter;
import com.librarysaas.service.StudentService.StudentSummaryItem;
import com.librarysaas.worker.BulkStudentCsvImportJob;
import jakarta.validation.Valid;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import lombok.RequiredArgsConstructor;
import org.jobrunr.scheduling.JobScheduler;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.time.LocalTime;
import java.util.List;
import java.util.Map;
import java.util.UUID;

@RestController
@RequestMapping("/api/v1/students")
@RequiredArgsConstructor
public class StudentController {

    private final StudentService studentService;
    private final PaymentRepository paymentRepository;
    private final BulkImportJobRepository bulkImportJobRepository;
    private final PrivateStorageService privateStorageService;
    private final JobScheduler jobScheduler;
    private final BulkStudentCsvImportJob bulkStudentCsvImportJob;

    public record FixedAdmissionPayload(
            @NotBlank String name,
            @NotBlank String phone,
            String whatsappPhone,
            @NotNull Gender gender,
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
            @NotNull UUID seatId,
            @NotEmpty List<UUID> shiftIds,
            @NotNull LocalDate startDate,
            @NotNull LocalDate endDate,
            @NotNull @DecimalMin("0.00") BigDecimal totalFee,
            @NotNull @DecimalMin("0.00") BigDecimal amountPaid,
            @NotNull PaymentMode paymentMode,
            boolean sendWhatsAppReceipt,
            String languageCode
    ) {
    }

    public record FloatingAdmissionPayload(
            @NotBlank String name,
            @NotBlank String phone,
            String whatsappPhone,
            @NotNull Gender gender,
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
            @NotNull LocalTime customStartTime,
            @NotNull LocalTime customEndTime,
            @NotNull LocalDate startDate,
            @NotNull LocalDate endDate,
            @NotNull @DecimalMin("0.00") BigDecimal totalFee,
            @NotNull @DecimalMin("0.00") BigDecimal amountPaid,
            @NotNull PaymentMode paymentMode,
            boolean sendWhatsAppReceipt,
            String languageCode
    ) {
    }

    public record ShiftSeatPayload(
            @NotNull UUID targetSeatId,
            @NotEmpty List<UUID> targetShiftIds,
            LocalDate startDate,
            LocalDate endDate
    ) {
    }

    public record RenewPayload(
            @NotNull LocalDate startDate,
            @NotNull LocalDate endDate,
            @NotNull @DecimalMin("0.00") BigDecimal totalFee,
            @NotNull @DecimalMin("0.00") BigDecimal amountPaid,
            @NotNull PaymentMode paymentMode,
            String remarks,
            boolean sendWhatsAppReceipt,
            String languageCode
    ) {
    }

    public record CollectDuePayload(
            @NotNull @DecimalMin("0.01") BigDecimal amountPaid,
            @NotNull PaymentMode paymentMode,
            String remarks,
            boolean sendWhatsAppReceipt,
            String languageCode
    ) {
    }

    public record ApprovePayload(
            @NotNull EnrollmentType enrollmentType,
            UUID seatId,
            List<UUID> shiftIds,
            LocalTime customStartTime,
            LocalTime customEndTime,
            @NotNull LocalDate startDate,
            @NotNull LocalDate endDate,
            @NotNull @DecimalMin("0.00") BigDecimal totalFee,
            @NotNull @DecimalMin("0.00") BigDecimal amountPaid,
            @NotNull PaymentMode paymentMode,
            boolean sendWhatsAppReceipt,
            String languageCode
    ) {
    }

    public record RejectPayload(String reason) {
    }

    public record KycPresignPayload(
            @NotNull AssetCategory category,
            @NotBlank String contentType,
            @NotBlank String fileExtension
    ) {
    }

    @PostMapping("/fixed")
    @RequiresPermission("STUDENT_CREATE")
    public ResponseEntity<AdmissionResponse> admitFixed(@Valid @RequestBody FixedAdmissionPayload body) {
        AdmissionResponse res = studentService.admitFixedStudent(new FixedAdmissionRequest(
                body.name(), body.phone(), body.whatsappPhone(), body.gender(), body.dob(), body.email(),
                body.fatherName(), body.emergencyContact(), body.address(), body.qualification(),
                body.examGoal(), body.remarks(), body.aadhaarNumber(), body.aadhaarDocKey(), body.photoKey(),
                body.seatId(), body.shiftIds(), body.startDate(), body.endDate(),
                body.totalFee(), body.amountPaid(), body.paymentMode(),
                body.sendWhatsAppReceipt(), body.languageCode()
        ));
        return ResponseEntity.status(HttpStatus.CREATED).body(res);
    }

    @PostMapping("/floating")
    @RequiresPermission("STUDENT_CREATE")
    public ResponseEntity<AdmissionResponse> admitFloating(@Valid @RequestBody FloatingAdmissionPayload body) {
        AdmissionResponse res = studentService.admitFloatingStudent(new FloatingAdmissionRequest(
                body.name(), body.phone(), body.whatsappPhone(), body.gender(), body.dob(), body.email(),
                body.fatherName(), body.emergencyContact(), body.address(), body.qualification(),
                body.examGoal(), body.remarks(), body.aadhaarNumber(), body.aadhaarDocKey(), body.photoKey(),
                body.customStartTime(), body.customEndTime(), body.startDate(), body.endDate(),
                body.totalFee(), body.amountPaid(), body.paymentMode(),
                body.sendWhatsAppReceipt(), body.languageCode()
        ));
        return ResponseEntity.status(HttpStatus.CREATED).body(res);
    }

    @PostMapping("/{id}/shift-seat")
    @RequiresPermission("ALLOCATION_ASSIGN_OR_SHIFT")
    public ResponseEntity<Map<String, Object>> shiftSeat(
            @PathVariable UUID id,
            @Valid @RequestBody ShiftSeatPayload body
    ) {
        List<UUID> allocationIds = studentService.shiftSeat(id, new ShiftSeatRequest(
                body.targetSeatId(), body.targetShiftIds(), body.startDate(), body.endDate()));
        return ResponseEntity.ok(Map.of("studentId", id, "allocationIds", allocationIds));
    }

    @PostMapping("/{id}/renew")
    @RequiresPermission("PAYMENT_RECORD")
    public ResponseEntity<AdmissionResponse> renew(
            @PathVariable UUID id,
            @Valid @RequestBody RenewPayload body
    ) {
        return ResponseEntity.ok(studentService.renewSubscription(id, new RenewSubscriptionRequest(
                body.startDate(), body.endDate(), body.totalFee(), body.amountPaid(),
                body.paymentMode(), body.remarks(), body.sendWhatsAppReceipt(), body.languageCode()
        )));
    }

    @PostMapping("/{id}/collect-due")
    @RequiresPermission("PAYMENT_RECORD")
    public ResponseEntity<AdmissionResponse> collectDue(
            @PathVariable UUID id,
            @Valid @RequestBody CollectDuePayload body
    ) {
        return ResponseEntity.ok(studentService.collectDue(id, new CollectDueRequest(
                body.amountPaid(), body.paymentMode(), body.remarks(),
                body.sendWhatsAppReceipt(), body.languageCode()
        )));
    }

    @PostMapping("/{id}/approve")
    @RequiresPermission("STUDENT_APPROVE_QR")
    public ResponseEntity<AdmissionResponse> approvePending(
            @PathVariable UUID id,
            @Valid @RequestBody ApprovePayload body
    ) {
        return ResponseEntity.ok(studentService.approvePendingStudent(id, new ApproveStudentRequest(
                body.enrollmentType(), body.seatId(), body.shiftIds(),
                body.customStartTime(), body.customEndTime(), body.startDate(), body.endDate(),
                body.totalFee(), body.amountPaid(), body.paymentMode(),
                body.sendWhatsAppReceipt(), body.languageCode()
        )));
    }

    @PostMapping("/{id}/reject")
    @RequiresPermission("STUDENT_APPROVE_QR")
    public ResponseEntity<Void> rejectPending(
            @PathVariable UUID id,
            @RequestBody(required = false) RejectPayload body
    ) {
        studentService.rejectPendingStudent(id, body != null ? body.reason() : null);
        return ResponseEntity.noContent().build();
    }

    @GetMapping
    @RequiresPermission("STUDENT_UPDATE")
    public ResponseEntity<CursorPageResponse<StudentSummaryItem>> searchStudents(
            @RequestParam(defaultValue = "ALL") StudentListFilter filter,
            @RequestParam(required = false) StudentStatus status,
            @RequestParam(required = false) String q,
            @RequestParam(required = false) UUID cursor,
            @RequestParam(defaultValue = "25") int limit
    ) {
        return ResponseEntity.ok(studentService.searchStudents(filter, status, q, cursor, limit));
    }

    @GetMapping("/{id}")
    @RequiresPermission("STUDENT_UPDATE")
    public ResponseEntity<StudentDetailResponse> getStudentDetail(@PathVariable UUID id) {
        return ResponseEntity.ok(studentService.getStudentDetail(id));
    }

    @PostMapping("/kyc/presign-upload")
    @RequiresPermission("STUDENT_CREATE")
    @RequiresFeature("CUSTOM_KYC_FIELDS")
    public ResponseEntity<PresignedUrlResult> presignKycUpload(@Valid @RequestBody KycPresignPayload body) {
        TenantPrincipal p = TenantContextHolder.requireAuthenticated();
        return ResponseEntity.ok(privateStorageService.generateUploadUrl(
                p.organizationId(), p.branchId(), body.category(), body.contentType(), body.fileExtension()));
    }

    @GetMapping("/{studentId}/payments/{paymentId}/receipt-url")
    @RequiresPermission("PAYMENT_VIEW_HISTORY")
    public ResponseEntity<PresignedUrlResult> getReceiptUrl(
            @PathVariable UUID studentId,
            @PathVariable UUID paymentId
    ) {
        TenantPrincipal p = TenantContextHolder.requireAuthenticated();
        Payment payment = paymentRepository.findByIdAndOrganizationIdAndBranchId(
                        paymentId, p.organizationId(), p.branchId())
                .filter(pay -> studentId.equals(pay.getStudentId()))
                .orElseThrow(() -> new ResourceNotFoundException("Payment receipt not found"));
        return ResponseEntity.ok(privateStorageService.generateDownloadUrl(
                p.organizationId(), p.branchId(), payment.getReceiptPdfKey()));
    }

    @PostMapping(value = "/bulk-import", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    @RequiresPermission("STUDENT_CREATE")
    public ResponseEntity<BulkImportJob> triggerBulkImport(@RequestParam("file") MultipartFile file)
            throws IOException {
        TenantPrincipal p = TenantContextHolder.requireAuthenticated();
        String csvContent = new String(file.getBytes(), StandardCharsets.UTF_8);

        BulkImportJob job = BulkImportJob.builder()
                .createdByUserId(p.userId())
                .build();
        job.setOrganizationId(p.organizationId());
        job.setBranchId(p.branchId());
        job = bulkImportJobRepository.save(job);

        UUID jobId = job.getId();
        UUID orgId = p.organizationId();
        UUID branchId = p.branchId();
        UUID userId = p.userId();
        jobScheduler.enqueue(() -> bulkStudentCsvImportJob.processCsvImport(
                jobId, orgId, branchId, userId, csvContent));

        return ResponseEntity.status(HttpStatus.ACCEPTED).body(job);
    }

    @GetMapping("/bulk-import/{jobId}")
    @RequiresPermission("STUDENT_CREATE")
    public ResponseEntity<BulkImportJob> getBulkImportStatus(@PathVariable UUID jobId) {
        TenantPrincipal p = TenantContextHolder.requireAuthenticated();
        BulkImportJob job = bulkImportJobRepository.findByIdAndOrganizationIdAndBranchId(
                        jobId, p.organizationId(), p.branchId())
                .orElseThrow(() -> new ResourceNotFoundException("Bulk import job not found: " + jobId));
        return ResponseEntity.ok(job);
    }

    @GetMapping("/bulk-import/{jobId}/errors.csv")
    @RequiresPermission("STUDENT_CREATE")
    public ResponseEntity<byte[]> downloadBulkImportErrors(@PathVariable UUID jobId) {
        TenantPrincipal p = TenantContextHolder.requireAuthenticated();
        BulkImportJob job = bulkImportJobRepository.findByIdAndOrganizationIdAndBranchId(
                        jobId, p.organizationId(), p.branchId())
                .orElseThrow(() -> new ResourceNotFoundException("Bulk import job not found: " + jobId));

        byte[] csvBytes;
        if (job.getErrorSummary() != null) {
            csvBytes = job.getErrorSummary().getBytes(StandardCharsets.UTF_8);
        } else if (job.getErrorReportKey() != null) {
            csvBytes = privateStorageService.getObjectBytes(p.organizationId(), p.branchId(), job.getErrorReportKey());
        } else {
            csvBytes = "RowNumber,Name,Phone,Error\n".getBytes(StandardCharsets.UTF_8);
        }

        return ResponseEntity.ok()
                .header(HttpHeaders.CONTENT_DISPOSITION, "attachment; filename=\"import-errors-" + jobId + ".csv\"")
                .contentType(MediaType.parseMediaType("text/csv"))
                .body(csvBytes);
    }
}
