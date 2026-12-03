package com.librarysaas.api;

import com.librarysaas.domain.entity.AttendanceLog;
import com.librarysaas.domain.entity.InAppAnnouncement;
import com.librarysaas.domain.entity.Payment;
import com.librarysaas.security.JwtTokenService;
import com.librarysaas.security.PrivateStorageService.PresignedUrlResult;
import com.librarysaas.security.ratelimit.ApiRateLimitFilter;
import com.librarysaas.service.PublicPortalService;
import com.librarysaas.service.PublicPortalService.StudentDigitalIdCardResponse;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import java.util.Map;
import java.util.UUID;

@RestController
@RequestMapping("/api/v1/student-portal")
@RequiredArgsConstructor
public class StudentPortalController {

    private final PublicPortalService publicPortalService;

    public record StudentSendOtpPayload(@NotBlank String phone) {
    }

    public record StudentVerifyOtpPayload(@NotBlank String phone, @NotBlank String otp) {
    }

    public record StudentQrCheckInPayload(UUID shiftId, @NotBlank String qrToken) {
    }

    @PostMapping("/auth/send-otp")
    public ResponseEntity<Map<String, String>> sendOtp(@Valid @RequestBody StudentSendOtpPayload body) {
        publicPortalService.sendStudentPortalOtp(body.phone());
        return ResponseEntity.ok(Map.of("message", "Student OTP dispatched"));
    }

    @PostMapping("/auth/verify-otp")
    public ResponseEntity<JwtTokenService.TokenPair> verifyOtp(
            @Valid @RequestBody StudentVerifyOtpPayload body,
            HttpServletRequest request
    ) {
        String ip = ApiRateLimitFilter.extractClientIp(request);
        return ResponseEntity.ok(publicPortalService.verifyStudentPortalOtp(body.phone(), body.otp(), ip));
    }

    @GetMapping("/me")
    public ResponseEntity<StudentDigitalIdCardResponse> getDigitalIdCard() {
        return ResponseEntity.ok(publicPortalService.getStudentPortalIdCard());
    }

    @PostMapping("/check-in")
    public ResponseEntity<AttendanceLog> qrCheckIn(@Valid @RequestBody StudentQrCheckInPayload body) {
        return ResponseEntity.ok(publicPortalService.selfCheckIn(body.shiftId(), body.qrToken()));
    }

    @GetMapping("/receipts")
    public ResponseEntity<List<Payment>> listReceipts() {
        return ResponseEntity.ok(publicPortalService.listStudentReceipts());
    }

    @GetMapping("/receipts/{paymentId}/download")
    public ResponseEntity<PresignedUrlResult> getReceiptDownloadUrl(@PathVariable UUID paymentId) {
        return ResponseEntity.ok(publicPortalService.getStudentReceiptDownloadUrl(paymentId));
    }

    @GetMapping("/announcements")
    public ResponseEntity<List<InAppAnnouncement>> listAnnouncements() {
        return ResponseEntity.ok(publicPortalService.listStudentAnnouncements());
    }
}
