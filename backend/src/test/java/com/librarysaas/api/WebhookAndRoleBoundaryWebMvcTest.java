package com.librarysaas.api;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.librarysaas.config.AppRazorpayProperties;
import com.librarysaas.config.AppSecurityProperties;
import com.librarysaas.config.AppWhatsAppProperties;
import com.librarysaas.domain.enums.MembershipRole;
import com.librarysaas.domain.enums.PermissionKey;
import com.librarysaas.repository.BranchMembershipRepository;
import com.librarysaas.repository.BranchRepository;
import com.librarysaas.security.GlobalExceptionHandler;
import com.librarysaas.security.JwtAuthenticationFilter;
import com.librarysaas.security.JwtTokenService;
import com.librarysaas.security.SecurityConfig;
import com.librarysaas.security.ratelimit.ApiRateLimitFilter;
import com.librarysaas.security.ratelimit.RateLimitService;
import com.librarysaas.service.SettingsService;
import com.librarysaas.service.StudentService;
import com.librarysaas.service.whatsapp.WhatsAppCloudApiService;
import com.librarysaas.repository.BulkImportJobRepository;
import com.librarysaas.repository.PaymentRepository;
import com.librarysaas.security.PrivateStorageService;
import com.librarysaas.worker.BulkStudentCsvImportJob;
import org.jobrunr.scheduling.JobScheduler;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import java.time.Instant;
import java.util.Set;
import java.util.UUID;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@WebMvcTest(controllers = {WebhookController.class, StudentController.class})
@Import({SecurityConfig.class, AppSecurityProperties.class, AppWhatsAppProperties.class,
        AppRazorpayProperties.class, ApiRateLimitFilter.class,
        JwtAuthenticationFilter.class, GlobalExceptionHandler.class})
class WebhookAndRoleBoundaryWebMvcTest {

    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private WhatsAppCloudApiService whatsAppCloudApiService;
    @MockitoBean
    private SettingsService settingsService;
    @MockitoBean
    private StudentService studentService;
    @MockitoBean
    private PaymentRepository paymentRepository;
    @MockitoBean
    private BulkImportJobRepository bulkImportJobRepository;
    @MockitoBean
    private PrivateStorageService privateStorageService;
    @MockitoBean
    private JobScheduler jobScheduler;
    @MockitoBean
    private BulkStudentCsvImportJob bulkStudentCsvImportJob;
    @MockitoBean
    private JwtTokenService jwtTokenService;
    @MockitoBean
    private RateLimitService rateLimitService;
    @MockitoBean
    private BranchRepository branchRepository;
    @MockitoBean
    private BranchMembershipRepository branchMembershipRepository;

    @Autowired
    private AppWhatsAppProperties whatsAppProperties;

    @Test
    void shouldEnforceStudentVsStaffRoleBoundaryAndVerifyWebhookSignatures() throws Exception {
        when(rateLimitService.tryConsume(anyString(), anyInt(), any()))
                .thenReturn(new RateLimitService.RateLimitProbe(true, 100, 0));

        // 1. Student JWT cannot access /api/v1/students -> 403 FORBIDDEN
        when(jwtTokenService.parseAndValidateAccessToken("student.jwt")).thenReturn(
                new JwtTokenService.AccessTokenClaims(
                        null, UUID.randomUUID(), UUID.randomUUID(), null,
                        Set.of(), false, UUID.randomUUID(), "jti-1", Instant.now().plusSeconds(600)));

        mockMvc.perform(get("/api/v1/students")
                        .header("Authorization", "Bearer student.jwt"))
                .andExpect(status().isForbidden());

        // 2. Staff JWT with STUDENT_UPDATE permission can access /api/v1/students -> 200 OK
        when(jwtTokenService.parseAndValidateAccessToken("staff.jwt")).thenReturn(
                new JwtTokenService.AccessTokenClaims(
                        UUID.randomUUID(), UUID.randomUUID(), UUID.randomUUID(), MembershipRole.STAFF_OPERATOR,
                        Set.of(PermissionKey.STUDENT_UPDATE), false, null, "jti-2", Instant.now().plusSeconds(600)));
        when(studentService.searchStudents(any(), any(), any(), any(), anyInt()))
                .thenReturn(new StudentService.CursorPageResponse<>(java.util.List.of(), null, false));

        mockMvc.perform(get("/api/v1/students")
                        .header("Authorization", "Bearer staff.jwt"))
                .andExpect(status().isOk());

        // 3. WhatsApp Meta GET challenge verification
        whatsAppProperties.setWebhookVerifyToken("my-verify-token");
        mockMvc.perform(get("/api/v1/webhooks/whatsapp")
                        .param("hub.mode", "subscribe")
                        .param("hub.verify_token", "my-verify-token")
                        .param("hub.challenge", "challenge_12345"))
                .andExpect(status().isOk())
                .andExpect(content().string("challenge_12345"));

        // 4. WhatsApp POST webhook rejects invalid signature -> 403
        when(whatsAppCloudApiService.verifyMetaSignature(any(), any())).thenReturn(false);
        mockMvc.perform(post("/api/v1/webhooks/whatsapp")
                        .content("{\"entry\":[]}"))
                .andExpect(status().isForbidden());

        // 5. Razorpay POST webhook with valid signature captures payment
        when(settingsService.verifyRazorpaySignature(any(), any())).thenReturn(true);
        mockMvc.perform(post("/api/v1/webhooks/razorpay")
                        .header("X-Razorpay-Signature", "valid-sig")
                        .content("{\"event\":\"payment.captured\",\"payload\":{\"payment\":{\"entity\":{\"id\":\"pay_1\",\"order_id\":\"order_1\"}}}}"))
                .andExpect(status().isOk());
        verify(settingsService).handleRazorpayPaymentCaptured("order_1", "pay_1");
    }
}
