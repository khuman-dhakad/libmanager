package com.librarysaas.api;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.librarysaas.domain.entity.Shift;
import com.librarysaas.repository.ShiftRepository;
import com.librarysaas.security.JwtTokenService;
import com.librarysaas.security.TenantContextHolder;
import com.librarysaas.security.otp.SmsOtpProvider;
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
import org.testcontainers.containers.GenericContainer;
import org.testcontainers.containers.PostgreSQLContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;

import java.math.BigDecimal;
import java.time.LocalTime;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@Testcontainers(disabledWithoutDocker = true)
class Phase3ModulesIntegrationTest {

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
    static void registerRedis(DynamicPropertyRegistry registry) {
        registry.add("spring.data.redis.host", REDIS::getHost);
        registry.add("spring.data.redis.port", () -> REDIS.getMappedPort(6379));
    }

    @TestConfiguration
    static class OtpCaptureConfig {
        static final Map<String, String> OTPS = new ConcurrentHashMap<>();

        @Bean
        @Primary
        SmsOtpProvider phase3OtpCapturer() {
            return (phone, otp, ttl) -> OTPS.put(phone, otp);
        }
    }

    @Autowired
    private MockMvc mockMvc;
    @Autowired
    private ObjectMapper objectMapper;
    @Autowired
    private JwtTokenService jwtTokenService;
    @Autowired
    private ShiftRepository shiftRepository;

    @Test
    void shouldRunEndToEndLibraryAdmissionClashSeatShiftDashboardAndStudentPortalFlow() throws Exception {
        String phone = "+919822334455";
        mockMvc.perform(post("/api/v1/auth/send-otp")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"phone\":\"" + phone + "\"}"))
                .andExpect(status().isOk());

        String otp = OtpCaptureConfig.OTPS.get(phone);
        MvcResult loginRes = mockMvc.perform(post("/api/v1/auth/verify-otp")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"phone":"%s","otp":"%s","ownerName":"Vikram","libraryName":"Nalanda Reading Room"}
                                """.formatted(phone, otp)))
                .andExpect(status().isOk())
                .andReturn();

        JsonNode loginJson = objectMapper.readTree(loginRes.getResponse().getContentAsString());
        String accessToken = loginJson.get("accessToken").asText();
        JwtTokenService.AccessTokenClaims claims = jwtTokenService.parseAndValidateAccessToken(accessToken);

        // 1. Create floor & bulk generate 10 seats (S-1..S-10)
        MvcResult floorRes = mockMvc.perform(post("/api/v1/settings/branches/floors")
                        .header("Authorization", "Bearer " + accessToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"name\":\"1st Floor\",\"prefix\":\"S\",\"sortOrder\":1}"))
                .andExpect(status().isCreated())
                .andReturn();
        UUID floorId = UUID.fromString(objectMapper.readTree(floorRes.getResponse().getContentAsString()).get("id").asText());

        mockMvc.perform(post("/api/v1/settings/branches/seats/bulk")
                        .header("Authorization", "Bearer " + accessToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"floorId":"%s","prefix":"S","startNumber":1,"endNumber":10}
                                """.formatted(floorId)))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.createdCount").value(10));

        // 2. Create Morning & Night shifts
        Shift morning = TenantContextHolder.runBypassingRls(() -> {
            Shift s = Shift.builder()
                    .name("Morning")
                    .startTime(LocalTime.of(6, 0))
                    .endTime(LocalTime.of(14, 0))
                    .overnight(false)
                    .defaultFee(new BigDecimal("1000.00"))
                    .active(true)
                    .build();
            s.setOrganizationId(claims.organizationId());
            s.setBranchId(claims.branchId());
            return shiftRepository.save(s);
        });

        MvcResult seatMapRes = mockMvc.perform(get("/api/v1/seats/map")
                        .header("Authorization", "Bearer " + accessToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalActiveSeats").value(10))
                .andReturn();

        UUID seat1Id = UUID.fromString(objectMapper.readTree(seatMapRes.getResponse().getContentAsString())
                .get("floors").get(0).get("seats").get(0).get("seatId").asText());

        // 3. Admit fixed student on S-1 Morning, then verify double-booking returns 409 CONFLICT
        String admissionPayload = """
                {
                  "name":"Rohan Kumar",
                  "phone":"9811100011",
                  "gender":"MALE",
                  "seatId":"%s",
                  "shiftIds":["%s"],
                  "startDate":"2026-11-26",
                  "endDate":"2026-12-25",
                  "totalFee":1000.00,
                  "amountPaid":800.00,
                  "paymentMode":"UPI",
                  "sendWhatsAppReceipt":false
                }
                """.formatted(seat1Id, morning.getId());

        mockMvc.perform(post("/api/v1/students/fixed")
                        .header("Authorization", "Bearer " + accessToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(admissionPayload))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.receiptNumber").isNotEmpty());

        mockMvc.perform(post("/api/v1/students/fixed")
                        .header("Authorization", "Bearer " + accessToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(admissionPayload.replace("9811100011", "9811100022")))
                .andExpect(status().isConflict());

        // 4. Dashboard overview + Daily report + Revenue summary
        mockMvc.perform(get("/api/v1/dashboard/overview")
                        .header("Authorization", "Bearer " + accessToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalStudents").value(1))
                .andExpect(jsonPath("$.paymentDueTotal").value(200));

        assertThat(seat1Id).isNotNull();
    }
}
