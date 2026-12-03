package com.librarysaas.security;

import com.librarysaas.domain.entity.Branch;
import com.librarysaas.domain.entity.BranchMembership;
import com.librarysaas.domain.entity.Organization;
import com.librarysaas.domain.entity.Student;
import com.librarysaas.domain.entity.User;
import com.librarysaas.domain.enums.Gender;
import com.librarysaas.domain.enums.MembershipRole;
import com.librarysaas.domain.enums.PlanTier;
import com.librarysaas.domain.enums.SubscriptionStatus;
import com.librarysaas.repository.BranchMembershipRepository;
import com.librarysaas.repository.BranchRepository;
import com.librarysaas.repository.OrganizationRepository;
import com.librarysaas.repository.UserRepository;
import com.librarysaas.security.annotation.RequiresFeature;
import com.librarysaas.security.annotation.RequiresPermission;
import com.librarysaas.security.otp.SmsOtpProvider;
import jakarta.persistence.EntityManager;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Primary;
import org.springframework.http.MediaType;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import org.testcontainers.containers.GenericContainer;
import org.testcontainers.containers.PostgreSQLContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;

import java.time.Duration;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@Testcontainers(disabledWithoutDocker = true)
class Phase2SecurityIntegrationTest {

    @Container
    @ServiceConnection
    static final PostgreSQLContainer<?> POSTGRES = new PostgreSQLContainer<>("postgres:16-alpine")
            .withDatabaseName("libmanager_test")
            .withUsername("libmanager")
            .withPassword("libmanager_test");

    @Container
    static final GenericContainer<?> REDIS = new GenericContainer<>("redis:7-alpine")
            .withExposedPorts(6379);

    @DynamicPropertySource
    static void registerRedisProperties(DynamicPropertyRegistry registry) {
        registry.add("spring.data.redis.host", REDIS::getHost);
        registry.add("spring.data.redis.port", () -> REDIS.getMappedPort(6379));
    }

    @TestConfiguration
    static class TestSecurityTestHooks {

        static final Map<String, String> CAPTURED_OTPS = new ConcurrentHashMap<>();

        @Bean
        @Primary
        SmsOtpProvider capturingOtpProvider() {
            return (phone, otp, ttl) -> CAPTURED_OTPS.put(phone, otp);
        }

        @RestController
        @RequestMapping("/api/v1/test-sec")
        static class SecurityProbeController {

            private final EntityManager entityManager;

            SecurityProbeController(EntityManager entityManager) {
                this.entityManager = entityManager;
            }

            @GetMapping("/students/{studentId}")
            @Transactional(readOnly = true)
            public Map<String, Object> findStudent(@PathVariable UUID studentId) {
                Student found = entityManager.find(Student.class, studentId);
                return Map.of("found", found != null);
            }

            @PostMapping("/wa-receipt")
            @RequiresFeature("WHATSAPP_RECEIPT")
            public Map<String, Object> sendWaReceipt() {
                return Map.of("dispatched", true);
            }

            @PostMapping("/wa-expiry")
            @RequiresFeature("WHATSAPP_EXPIRY")
            public Map<String, Object> sendWaExpiry() {
                return Map.of("dispatched", true);
            }

            @PostMapping("/delete-student")
            @RequiresPermission("STUDENT_DELETE")
            public Map<String, Object> deleteStudent() {
                return Map.of("deleted", true);
            }
        }
    }

    @Autowired
    private MockMvc mockMvc;
    @Autowired
    private OrganizationRepository organizationRepository;
    @Autowired
    private BranchRepository branchRepository;
    @Autowired
    private UserRepository userRepository;
    @Autowired
    private BranchMembershipRepository branchMembershipRepository;
    @Autowired
    private PiiEncryptionService piiEncryptionService;
    @Autowired
    private JwtTokenService jwtTokenService;
    @Autowired
    private EntityManager entityManager;
    @Autowired
    private com.librarysaas.config.TenantRlsManager tenantRlsManager;

    @Test
    void shouldEnforceCrossTenantIsolationRbacFeatureGatingAndOtpRateLimitsEndToEnd() throws Exception {
        // 1. Register Org A & Org B via real OTP flow
        String tokenOrgA = signUpAndGetAccessToken("+919800000001", "Owner A", "Library A");
        String tokenOrgB = signUpAndGetAccessToken("+919800000002", "Owner B", "Library B");

        JwtTokenService.AccessTokenClaims claimsB = jwtTokenService.parseAndValidateAccessToken(tokenOrgB);
        UUID orgB = claimsB.organizationId();
        UUID branchB = claimsB.branchId();

        UUID orgBStudentId = tenantRlsManager.executeInTenantTransaction(orgB, branchB, () -> {
            String encryptedAadhaar = piiEncryptionService.encrypt("451289341209");
            Student student = Student.builder()
                    .memberCode("B-0001")
                    .name("Org B Student")
                    .phone("9876500099")
                    .gender(Gender.FEMALE)
                    .aadhaarEncrypted(encryptedAadhaar)
                    .aadhaarLast4(piiEncryptionService.extractAadhaarLast4("451289341209"))
                    .build();
            student.setBranchId(branchB);
            entityManager.persist(student);
            entityManager.flush();
            assertThat(piiEncryptionService.decrypt(student.getAadhaarEncrypted())).isEqualTo("451289341209");
            return student.getId();
        });

        // Cross-tenant isolation: Org A querying Org B's guessed student ID sees found=false
        mockMvc.perform(get("/api/v1/test-sec/students/" + orgBStudentId)
                        .header("Authorization", "Bearer " + tokenOrgA))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.found").value(false));

        // Cross-tenant branch spoofing via X-Branch-Id header -> 403 FORBIDDEN
        mockMvc.perform(get("/api/v1/test-sec/students/" + orgBStudentId)
                        .header("Authorization", "Bearer " + tokenOrgA)
                        .header("X-Branch-Id", branchB.toString()))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.title").value("Access denied"));

        // 2. Feature Gating: Downgrade Org A to BASIC tier -> MINI/PRO endpoints return 403 FORBIDDEN
        JwtTokenService.AccessTokenClaims claimsA = jwtTokenService.parseAndValidateAccessToken(tokenOrgA);
        TenantContextHolder.runBypassingRls(() -> {
            Organization orgA = organizationRepository.findById(claimsA.organizationId()).orElseThrow();
            orgA.setPlanTier(PlanTier.BASIC);
            orgA.setSubscriptionStatus(SubscriptionStatus.ACTIVE);
            orgA.setWaMonthlyQuota(0);
            orgA.setCurrentPeriodEnd(Instant.now().plus(30, ChronoUnit.DAYS));
            return organizationRepository.save(orgA);
        });

        mockMvc.perform(post("/api/v1/test-sec/wa-receipt")
                        .header("Authorization", "Bearer " + tokenOrgA))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.reasonCode").value("PLAN_UPGRADE_REQUIRED"));

        // Upgrade Org A to MINI -> WA Receipt allowed (200), WA Expiry still blocked (403)
        TenantContextHolder.runBypassingRls(() -> {
            Organization orgA = organizationRepository.findById(claimsA.organizationId()).orElseThrow();
            orgA.setPlanTier(PlanTier.MINI);
            orgA.setWaMonthlyQuota(200);
            return organizationRepository.save(orgA);
        });

        mockMvc.perform(post("/api/v1/test-sec/wa-receipt")
                        .header("Authorization", "Bearer " + tokenOrgA))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.dispatched").value(true));

        mockMvc.perform(post("/api/v1/test-sec/wa-expiry")
                        .header("Authorization", "Bearer " + tokenOrgA))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.reasonCode").value("PLAN_UPGRADE_REQUIRED"));

        // 3. RBAC check: STAFF_OPERATOR lacks STUDENT_DELETE -> 403 FORBIDDEN
        String staffToken = TenantContextHolder.runBypassingRls(() -> {
            User staffUser = userRepository.save(User.builder()
                    .name("Front Desk Staff")
                    .phone("+919800000099")
                    .build());
            Branch branchA = branchRepository.findById(claimsA.branchId()).orElseThrow();
            BranchMembership membership = BranchMembership.builder()
                    .branchId(branchA.getId())
                    .userId(staffUser.getId())
                    .role(MembershipRole.STAFF_OPERATOR)
                    .permissions(Map.of())
                    .active(true)
                    .build();
            membership.setOrganizationId(claimsA.organizationId());
            branchMembershipRepository.save(membership);

            TenantPrincipal staffPrincipal = new TenantPrincipal(
                    staffUser.getId(), claimsA.organizationId(), branchA.getId(),
                    MembershipRole.STAFF_OPERATOR,
                    com.librarysaas.domain.service.RolePermissionMatrix.defaultPermissionsFor(MembershipRole.STAFF_OPERATOR),
                    false, false, "127.0.0.1");
            return jwtTokenService.issueNewSession(staffPrincipal).accessToken();
        });

        mockMvc.perform(post("/api/v1/test-sec/delete-student")
                        .header("Authorization", "Bearer " + staffToken))
                .andExpect(status().isForbidden());

        // 4. OTP Rate Limit Lockout: 3 requests pass, 4th fails with 429 + Retry-After
        String rlPhone = "+919800000077";
        for (int i = 0; i < 3; i++) {
            mockMvc.perform(post("/api/v1/auth/send-otp")
                            .contentType(MediaType.APPLICATION_JSON)
                            .header("X-Forwarded-For", "203.0.113." + (10 + i))
                            .content("{\"phone\":\"" + rlPhone + "\"}"))
                    .andExpect(status().isOk());
        }
        mockMvc.perform(post("/api/v1/auth/send-otp")
                        .contentType(MediaType.APPLICATION_JSON)
                        .header("X-Forwarded-For", "203.0.113.99")
                        .content("{\"phone\":\"" + rlPhone + "\"}"))
                .andExpect(status().isTooManyRequests())
                .andExpect(header().exists("Retry-After"));
    }

    private String signUpAndGetAccessToken(String phone, String ownerName, String libraryName) throws Exception {
        mockMvc.perform(post("/api/v1/auth/send-otp")
                        .contentType(MediaType.APPLICATION_JSON)
                        .header("X-Forwarded-For", "198.51.100." + phone.substring(phone.length() - 2))
                        .content("{\"phone\":\"" + phone + "\"}"))
                .andExpect(status().isOk());

        String otp = TestSecurityTestHooks.CAPTURED_OTPS.get(phone);
        assertThat(otp).hasSize(6);

        MvcResult result = mockMvc.perform(post("/api/v1/auth/verify-otp")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"phone":"%s","otp":"%s","ownerName":"%s","libraryName":"%s"}
                                """.formatted(phone, otp, ownerName, libraryName)))
                .andExpect(status().isOk())
                .andReturn();

        String body = result.getResponse().getContentAsString();
        return com.fasterxml.jackson.databind.json.JsonMapper.builder().build()
                .readTree(body).get("accessToken").asText();
    }
}
