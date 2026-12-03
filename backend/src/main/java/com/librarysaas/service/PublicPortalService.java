package com.librarysaas.service;

import com.librarysaas.config.AppSecurityProperties;
import com.librarysaas.domain.entity.AttendanceLog;
import com.librarysaas.domain.entity.Branch;
import com.librarysaas.domain.entity.BranchFacilities;
import com.librarysaas.domain.entity.InAppAnnouncement;
import com.librarysaas.domain.entity.Payment;
import com.librarysaas.domain.entity.SeatAllocation;
import com.librarysaas.domain.entity.Shift;
import com.librarysaas.domain.entity.Student;
import com.librarysaas.domain.enums.ApprovalStatus;
import com.librarysaas.domain.enums.EnrollmentType;
import com.librarysaas.domain.enums.Gender;
import com.librarysaas.domain.enums.RegistrationSource;
import com.librarysaas.domain.enums.StudentFormFieldRequirement;
import com.librarysaas.domain.enums.StudentStatus;
import com.librarysaas.repository.BranchRepository;
import com.librarysaas.repository.InAppAnnouncementRepository;
import com.librarysaas.repository.PaymentRepository;
import com.librarysaas.repository.SeatAllocationRepository;
import com.librarysaas.repository.SeatRepository;
import com.librarysaas.repository.ShiftRepository;
import com.librarysaas.repository.StudentRepository;
import com.librarysaas.security.JwtTokenService;
import com.librarysaas.security.PhoneNumberNormalizer;
import com.librarysaas.security.PiiEncryptionService;
import com.librarysaas.security.PrivateStorageService;
import com.librarysaas.security.PrivateStorageService.PresignedUrlResult;
import com.librarysaas.security.TenantContextHolder;
import com.librarysaas.security.TenantPrincipal;
import com.librarysaas.security.exception.InvalidOtpException;
import com.librarysaas.security.exception.OtpMaxAttemptsExceededException;
import com.librarysaas.security.exception.RateLimitExceededException;
import com.librarysaas.security.exception.ResourceNotFoundException;
import com.librarysaas.security.otp.SmsOtpProvider;
import com.librarysaas.service.cache.DashboardCacheInvalidator;
import lombok.RequiredArgsConstructor;
import org.springframework.data.redis.core.HashOperations;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.security.SecureRandom;
import java.time.Duration;
import java.time.LocalDate;
import java.time.LocalTime;
import java.util.List;
import java.util.Map;
import java.util.UUID;

@Service
@RequiredArgsConstructor
public class PublicPortalService {

    private static final String STUDENT_OTP_PREFIX = "student:otp:challenge:";
    private static final String STUDENT_OTP_RL_PREFIX = "student:otp:rl:";

    public record PublicShiftOption(UUID id, String name, LocalTime startTime, LocalTime endTime, BigDecimal defaultFee) {
    }

    public record PublicBranchInfoResponse(
            UUID branchId,
            String branchName,
            String address,
            String city,
            String state,
            String contactPhone,
            BranchFacilities facilities,
            List<String> termsAndConditions,
            Map<String, StudentFormFieldRequirement> studentFormConfig,
            List<PublicShiftOption> shifts
    ) {
    }

    public record PublicRegistrationRequest(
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
            String aadhaarNumber,
            UUID preferredShiftId,
            String remarks
    ) {
    }

    public record PublicRegistrationResponse(
            UUID studentId,
            String memberCode,
            ApprovalStatus approvalStatus,
            String message
    ) {
    }

    public record StudentDigitalIdCardResponse(
            UUID studentId,
            String memberCode,
            String name,
            String phone,
            String branchName,
            EnrollmentType enrollmentType,
            StudentStatus status,
            LocalDate endDate,
            String seatCode,
            String shiftSummary
    ) {
    }

    private final BranchRepository branchRepository;
    private final ShiftRepository shiftRepository;
    private final StudentRepository studentRepository;
    private final SeatAllocationRepository seatAllocationRepository;
    private final SeatRepository seatRepository;
    private final PaymentRepository paymentRepository;
    private final InAppAnnouncementRepository announcementRepository;
    private final StudentService studentService;
    private final AttendanceService attendanceService;
    private final PiiEncryptionService piiEncryptionService;
    private final PrivateStorageService privateStorageService;
    private final DashboardCacheInvalidator cacheInvalidator;
    private final StringRedisTemplate redisTemplate;
    private final AppSecurityProperties securityProperties;
    private final SmsOtpProvider smsOtpProvider;
    private final JwtTokenService jwtTokenService;
    private final SecureRandom secureRandom = new SecureRandom();

    @Transactional(readOnly = true)
    public PublicBranchInfoResponse getPublicBranchInfo(String slug) {
        return TenantContextHolder.runBypassingRls(() -> {
            Branch branch = branchRepository.findByQrRegistrationSlugAndActiveTrue(slug)
                    .orElseThrow(() -> new ResourceNotFoundException("Branch registration link not found"));
            List<PublicShiftOption> shifts = shiftRepository
                    .findByOrganizationIdAndBranchIdAndActiveTrueOrderByStartTimeAsc(
                            branch.getOrganizationId(), branch.getId())
                    .stream()
                    .map(s -> new PublicShiftOption(
                            s.getId(), s.getName(), s.getStartTime(), s.getEndTime(), s.getDefaultFee()))
                    .toList();

            return new PublicBranchInfoResponse(
                    branch.getId(),
                    branch.getName(),
                    branch.getAddress(),
                    branch.getCity(),
                    branch.getState(),
                    branch.getContactPhone(),
                    branch.getFacilities(),
                    branch.getTermsAndConditions(),
                    branch.getStudentFormConfig(),
                    shifts
            );
        });
    }

    @Transactional
    public PublicRegistrationResponse submitPublicRegistration(String slug, PublicRegistrationRequest req) {
        return TenantContextHolder.runBypassingRls(() -> {
            Branch branch = branchRepository.findByQrRegistrationSlugAndActiveTrue(slug)
                    .orElseThrow(() -> new ResourceNotFoundException("Branch registration link not found"));

            String normalizedPhone = PhoneNumberNormalizer.normalizeIndianMobile(req.phone());
            String normalizedWa = req.whatsappPhone() != null && !req.whatsappPhone().isBlank()
                    ? PhoneNumberNormalizer.normalizeIndianMobile(req.whatsappPhone())
                    : normalizedPhone;

            String aadhaarEnc = null;
            String aadhaarLast4 = null;
            if (req.aadhaarNumber() != null && !req.aadhaarNumber().isBlank()) {
                aadhaarLast4 = piiEncryptionService.extractAadhaarLast4(req.aadhaarNumber());
                aadhaarEnc = piiEncryptionService.encrypt(req.aadhaarNumber().replaceAll("[\\s-]", ""));
            }

            Map<String, Object> snapshot = new java.util.LinkedHashMap<>();
            snapshot.put("formConfig", branch.getStudentFormConfig());
            if (req.preferredShiftId() != null) {
                snapshot.put("preferredShiftId", req.preferredShiftId().toString());
            }

            Student pending = Student.builder()
                    .memberCode(studentService.generateMemberCode(branch.getId()))
                    .name(req.name().trim())
                    .phone(normalizedPhone)
                    .whatsappPhone(normalizedWa)
                    .gender(req.gender())
                    .dob(req.dob())
                    .email(req.email())
                    .fatherName(req.fatherName())
                    .emergencyContact(req.emergencyContact())
                    .address(req.address())
                    .qualification(req.qualification())
                    .examGoal(req.examGoal())
                    .remarks(req.remarks())
                    .aadhaarEncrypted(aadhaarEnc)
                    .aadhaarLast4(aadhaarLast4)
                    .customFormConfigSnapshot(snapshot)
                    .enrollmentType(EnrollmentType.FIXED)
                    .registrationSource(RegistrationSource.QR_SELF)
                    .approvalStatus(ApprovalStatus.PENDING)
                    .status(StudentStatus.INACTIVE)
                    .build();
            pending.setOrganizationId(branch.getOrganizationId());
            pending.setBranchId(branch.getId());
            pending = studentRepository.save(pending);

            cacheInvalidator.invalidateBranch(branch.getOrganizationId(), branch.getId());
            return new PublicRegistrationResponse(
                    pending.getId(),
                    pending.getMemberCode(),
                    ApprovalStatus.PENDING,
                    "Registration submitted and awaiting library owner approval."
            );
        });
    }

    public void sendStudentPortalOtp(String rawPhone) {
        String phone = PhoneNumberNormalizer.normalizeIndianMobile(rawPhone);
        List<Student> matches = TenantContextHolder.runBypassingRls(() ->
                studentRepository.findByPhoneAndDeletedAtIsNull(phone));
        if (matches.isEmpty()) {
            throw new ResourceNotFoundException("No active library membership found for this phone number");
        }

        String rlKey = STUDENT_OTP_RL_PREFIX + phone;
        Long count = redisTemplate.opsForValue().increment(rlKey);
        if (count != null && count == 1L) {
            redisTemplate.expire(rlKey, Duration.ofSeconds(securityProperties.getOtp().getRateLimitWindowSeconds()));
        }
        if (count != null && count > securityProperties.getOtp().getMaxRequestsPerWindow()) {
            throw new RateLimitExceededException("Too many student OTP requests", 600L);
        }

        AppSecurityProperties.Otp otpCfg = securityProperties.getOtp();
        String otp = ("mock".equalsIgnoreCase(otpCfg.getProvider())
                && otpCfg.getMockFixedCode() != null
                && otpCfg.getMockFixedCode().matches("^\\d{" + otpCfg.getLength() + "}$"))
                ? otpCfg.getMockFixedCode()
                : String.format("%06d", secureRandom.nextInt(1_000_000));
        String challengeKey = STUDENT_OTP_PREFIX + phone;
        HashOperations<String, String, String> hashOps = redisTemplate.opsForHash();
        hashOps.putAll(challengeKey, Map.of("hash", sha256(phone + ":" + otp), "attempts", "0"));
        Duration ttl = Duration.ofSeconds(securityProperties.getOtp().getTtlSeconds());
        redisTemplate.expire(challengeKey, ttl);

        smsOtpProvider.sendOtp(phone, otp, ttl);
    }

    @Transactional(readOnly = true)
    public JwtTokenService.TokenPair verifyStudentPortalOtp(String rawPhone, String otp, String clientIp) {
        String phone = PhoneNumberNormalizer.normalizeIndianMobile(rawPhone);
        String challengeKey = STUDENT_OTP_PREFIX + phone;
        HashOperations<String, String, String> hashOps = redisTemplate.opsForHash();
        String expected = hashOps.get(challengeKey, "hash");
        if (expected == null) {
            throw new InvalidOtpException("Student OTP expired or not requested");
        }
        Long attempts = hashOps.increment(challengeKey, "attempts", 1L);
        if (attempts != null && attempts > securityProperties.getOtp().getMaxVerifyAttempts()) {
            redisTemplate.delete(challengeKey);
            throw new OtpMaxAttemptsExceededException("Maximum student OTP attempts exceeded");
        }
        if (!MessageDigest.isEqual(expected.getBytes(StandardCharsets.UTF_8),
                sha256(phone + ":" + otp).getBytes(StandardCharsets.UTF_8))) {
            throw new InvalidOtpException("Invalid OTP code");
        }
        redisTemplate.delete(challengeKey);

        List<Student> matches = TenantContextHolder.runBypassingRls(() ->
                studentRepository.findByPhoneAndDeletedAtIsNull(phone));
        Student student = matches.stream()
                .filter(s -> s.getApprovalStatus() == ApprovalStatus.APPROVED)
                .findFirst()
                .orElseThrow(() -> new ResourceNotFoundException("No approved membership found"));

        return jwtTokenService.issueStudentSession(
                student.getId(), student.getOrganizationId(), student.getBranchId(), clientIp);
    }

    @Transactional(readOnly = true)
    public StudentDigitalIdCardResponse getStudentPortalIdCard() {
        TenantPrincipal p = TenantContextHolder.get();
        if (p == null || !p.isStudent()) {
            throw new ResourceNotFoundException("Student session required");
        }
        Student student = studentRepository.findByIdAndOrganizationIdAndBranchId(
                        p.studentId(), p.organizationId(), p.branchId())
                .orElseThrow(() -> new ResourceNotFoundException("Student profile not found"));
        Branch branch = branchRepository.findByIdAndOrganizationId(p.branchId(), p.organizationId())
                .orElseThrow(() -> new ResourceNotFoundException("Branch not found"));
        List<SeatAllocation> allocs = seatAllocationRepository
                .findByOrganizationIdAndBranchIdAndStudentIdAndCurrentTrue(
                        p.organizationId(), p.branchId(), p.studentId());

        String seatCode = "FLOATING";
        StringBuilder shiftSummary = new StringBuilder();
        for (SeatAllocation a : allocs) {
            if (a.getSeatId() != null) {
                seatCode = seatRepository.findById(a.getSeatId()).map(s -> s.getSeatCode()).orElse("FIXED");
            }
            if (a.getShiftId() != null) {
                shiftRepository.findById(a.getShiftId()).ifPresent(sh -> {
                    if (!shiftSummary.isEmpty()) {
                        shiftSummary.append(" + ");
                    }
                    shiftSummary.append(sh.getName()).append(" (").append(sh.getStartTime())
                            .append("-").append(sh.getEndTime()).append(")");
                });
            }
        }
        return new StudentDigitalIdCardResponse(
                student.getId(),
                student.getMemberCode(),
                student.getName(),
                student.getPhone(),
                branch.getName(),
                student.getEnrollmentType(),
                student.getStatus(),
                student.getEndDate(),
                seatCode,
                shiftSummary.isEmpty() ? "Flexible Hours" : shiftSummary.toString()
        );
    }

    @Transactional
    public AttendanceLog selfCheckIn(UUID shiftId, String qrToken) {
        TenantPrincipal p = TenantContextHolder.get();
        return attendanceService.checkInStudentByQr(
                p.organizationId(), p.branchId(), p.studentId(), shiftId, qrToken);
    }

    @Transactional(readOnly = true)
    public List<Payment> listStudentReceipts() {
        TenantPrincipal p = TenantContextHolder.get();
        return paymentRepository.findByStudentIdOrderByPaymentDateDesc(p.studentId());
    }

    @Transactional(readOnly = true)
    public PresignedUrlResult getStudentReceiptDownloadUrl(UUID paymentId) {
        TenantPrincipal p = TenantContextHolder.get();
        Payment payment = paymentRepository.findByIdAndStudentId(paymentId, p.studentId())
                .orElseThrow(() -> new ResourceNotFoundException("Receipt not found"));
        return privateStorageService.generateDownloadUrl(
                p.organizationId(), p.branchId(), payment.getReceiptPdfKey());
    }

    @Transactional(readOnly = true)
    public List<InAppAnnouncement> listStudentAnnouncements() {
        TenantPrincipal p = TenantContextHolder.get();
        return announcementRepository.findTop50ByOrganizationIdAndBranchIdOrderByCreatedAtDesc(
                p.organizationId(), p.branchId());
    }

    private static String sha256(String input) {
        try {
            MessageDigest md = MessageDigest.getInstance("SHA-256");
            byte[] bytes = md.digest(input.getBytes(StandardCharsets.UTF_8));
            StringBuilder sb = new StringBuilder();
            for (byte b : bytes) {
                sb.append(String.format("%02x", b));
            }
            return sb.toString();
        } catch (NoSuchAlgorithmException ex) {
            throw new IllegalStateException(ex);
        }
    }
}
