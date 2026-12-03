package com.librarysaas.persistence;

import com.librarysaas.config.TenantRlsManager;
import com.librarysaas.domain.entity.Branch;
import com.librarysaas.domain.entity.Floor;
import com.librarysaas.domain.entity.Organization;
import com.librarysaas.domain.entity.Seat;
import com.librarysaas.domain.entity.Shift;
import com.librarysaas.domain.entity.Student;
import com.librarysaas.domain.entity.User;
import com.librarysaas.domain.enums.Gender;
import jakarta.persistence.EntityManager;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.dao.DataAccessException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;
import org.testcontainers.containers.PostgreSQLContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalTime;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

@SpringBootTest
@ActiveProfiles("test")
@Testcontainers(disabledWithoutDocker = true)
class SchemaValidationIntegrationTest {

    @Container
    @ServiceConnection
    static final PostgreSQLContainer<?> POSTGRES = new PostgreSQLContainer<>("postgres:16-alpine")
            .withDatabaseName("libmanager_test")
            .withUsername("libmanager")
            .withPassword("libmanager_test");

    @Autowired
    private EntityManager entityManager;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @Autowired
    private TenantRlsManager tenantRlsManager;

    @Test
    void shouldValidateFlywaySchemaGistExclusionAuditImmutabilityAndRlsIsolation() {
        UUID ownerId = tenantRlsManager.executeBypassingRls(() -> {
            User owner = User.builder()
                    .name("Test Owner")
                    .phone("+919876543210")
                    .build();
            entityManager.persist(owner);
            entityManager.flush();
            return owner.getId();
        });

        UUID org1Id = tenantRlsManager.executeBypassingRls(() -> {
            Organization org = Organization.builder()
                    .name("Apex Study Hall")
                    .ownerUserId(ownerId)
                    .build();
            entityManager.persist(org);
            entityManager.flush();
            return org.getId();
        });

        UUID org2Id = tenantRlsManager.executeBypassingRls(() -> {
            Organization org = Organization.builder()
                    .name("Scholar Zone")
                    .ownerUserId(ownerId)
                    .build();
            entityManager.persist(org);
            entityManager.flush();
            return org.getId();
        });

        UUID branchId = tenantRlsManager.executeInTenantTransaction(org1Id, null, () -> {
            Branch branch = Branch.builder()
                    .name("Main Branch")
                    .address("123 Civil Lines")
                    .city("Prayagraj")
                    .state("Uttar Pradesh")
                    .pincode("211001")
                    .contactPhone("+919876543210")
                    .qrRegistrationSlug("apex-main")
                    .build();
            entityManager.persist(branch);
            entityManager.flush();
            return branch.getId();
        });

        tenantRlsManager.executeInTenantTransaction(org1Id, branchId, () -> {
            Floor floor = Floor.builder().name("Ground").prefix("S").sortOrder(1).build();
            floor.setBranchId(branchId);
            entityManager.persist(floor);

            Seat seat = Seat.builder().floorId(floor.getId()).seatNumber(1).seatCode("S-1").build();
            seat.setBranchId(branchId);
            entityManager.persist(seat);

            Shift nightShift = Shift.builder()
                    .name("Night")
                    .startTime(LocalTime.of(22, 0))
                    .endTime(LocalTime.of(6, 0))
                    .overnight(true)
                    .defaultFee(new BigDecimal("900.00"))
                    .build();
            nightShift.setBranchId(branchId);
            entityManager.persist(nightShift);

            Shift earlyMorningShift = Shift.builder()
                    .name("Early Morning")
                    .startTime(LocalTime.of(5, 0))
                    .endTime(LocalTime.of(11, 0))
                    .overnight(false)
                    .defaultFee(new BigDecimal("800.00"))
                    .build();
            earlyMorningShift.setBranchId(branchId);
            entityManager.persist(earlyMorningShift);

            Student s1 = Student.builder()
                    .memberCode("HL-0001")
                    .name("Aarav Sharma")
                    .phone("9876543211")
                    .gender(Gender.MALE)
                    .build();
            s1.setBranchId(branchId);
            entityManager.persist(s1);

            Student s2 = Student.builder()
                    .memberCode("HL-0002")
                    .name("Priya Verma")
                    .phone("9876543212")
                    .gender(Gender.FEMALE)
                    .build();
            s2.setBranchId(branchId);
            entityManager.persist(s2);
            entityManager.flush();

            LocalDate start = LocalDate.of(2026, 5, 1);
            LocalDate end = LocalDate.of(2026, 5, 31);

            jdbcTemplate.update(
                    "INSERT INTO seat_allocations (organization_id, branch_id, student_id, seat_id, shift_id, start_date, end_date, buffer_end_date) VALUES (?, ?, ?, ?, ?, ?, ?, ?)",
                    org1Id, branchId, s1.getId(), seat.getId(), nightShift.getId(), start, end, end);

            // Overnight 22:00-06:00 vs Early Morning 05:00-11:00 must fail PostgreSQL GiST exclusion!
            assertThatThrownBy(() -> jdbcTemplate.update(
                    "INSERT INTO seat_allocations (organization_id, branch_id, student_id, seat_id, shift_id, start_date, end_date, buffer_end_date) VALUES (?, ?, ?, ?, ?, ?, ?, ?)",
                    org1Id, branchId, s2.getId(), seat.getId(), earlyMorningShift.getId(), start, end, end
            )).isInstanceOf(DataAccessException.class);

            // Audit log immutability trigger verification
            UUID auditId = UUID.randomUUID();
            jdbcTemplate.update(
                    "INSERT INTO audit_logs (id, organization_id, branch_id, action, entity_type, entity_id) VALUES (?, ?, ?, 'TEST_ACTION', 'STUDENT', ?)",
                    auditId, org1Id, branchId, s1.getId());
            assertThatThrownBy(() -> jdbcTemplate.update(
                    "DELETE FROM audit_logs WHERE id = ?", auditId
            )).isInstanceOf(DataAccessException.class);

            return null;
        });

        Integer org2VisibleStudents = tenantRlsManager.executeInTenantTransaction(org2Id, null, () ->
                entityManager.createQuery("SELECT s FROM Student s", Student.class).getResultList().size());
        assertThat(org2VisibleStudents).isZero();
    }
}
