package com.librarysaas.worker;

import com.librarysaas.domain.entity.BulkImportJob;
import com.librarysaas.domain.entity.Seat;
import com.librarysaas.domain.entity.Shift;
import com.librarysaas.domain.enums.BulkImportStatus;
import com.librarysaas.domain.enums.EnrollmentType;
import com.librarysaas.domain.enums.Gender;
import com.librarysaas.domain.enums.PaymentMode;
import com.librarysaas.domain.enums.PermissionKey;
import com.librarysaas.repository.BulkImportJobRepository;
import com.librarysaas.repository.SeatRepository;
import com.librarysaas.repository.ShiftRepository;
import com.librarysaas.security.PrivateStorageService;
import com.librarysaas.security.PrivateStorageService.AssetCategory;
import com.librarysaas.security.TenantContextHolder;
import com.librarysaas.security.TenantPrincipal;
import com.librarysaas.service.StudentService;
import com.librarysaas.service.StudentService.FixedAdmissionRequest;
import com.librarysaas.service.StudentService.FloatingAdmissionRequest;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.apache.commons.csv.CSVFormat;
import org.apache.commons.csv.CSVParser;
import org.apache.commons.csv.CSVPrinter;
import org.apache.commons.csv.CSVRecord;
import org.jobrunr.jobs.annotations.Job;
import org.springframework.stereotype.Component;

import java.io.StringReader;
import java.io.StringWriter;
import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalTime;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/**
 * JobRunr background worker streaming bulk student CSV imports row-by-row,
 * validating seat/shift clashes, and generating a downloadable error report CSV for failed rows.
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class BulkStudentCsvImportJob {

    private final BulkImportJobRepository importJobRepository;
    private final SeatRepository seatRepository;
    private final ShiftRepository shiftRepository;
    private final StudentService studentService;
    private final PrivateStorageService privateStorageService;

    @Job(name = "Bulk Student CSV Import")
    public void processCsvImport(
            UUID jobId,
            UUID organizationId,
            UUID branchId,
            UUID actorUserId,
            String csvContent
    ) {
        TenantPrincipal jobPrincipal = new TenantPrincipal(
                actorUserId,
                organizationId,
                branchId,
                com.librarysaas.domain.enums.MembershipRole.ORG_OWNER,
                Set.of(PermissionKey.STUDENT_CREATE),
                false,
                false,
                "127.0.0.1"
        );

        TenantContextHolder.runWithPrincipal(jobPrincipal, () -> {
            BulkImportJob job = importJobRepository.findByIdAndOrganizationIdAndBranchId(jobId, organizationId, branchId)
                    .orElseThrow();
            job.setStatus(BulkImportStatus.PROCESSING);
            importJobRepository.save(job);

            Map<String, Seat> seatsByCode = new LinkedHashMap<>();
            seatRepository.findByOrganizationIdAndBranchIdOrderBySeatNumberAscSeatCodeAsc(organizationId, branchId)
                    .forEach(s -> seatsByCode.put(s.getSeatCode().toUpperCase(), s));

            Map<String, Shift> shiftsByName = new LinkedHashMap<>();
            shiftRepository.findByOrganizationIdAndBranchIdOrderByStartTimeAsc(organizationId, branchId)
                    .forEach(sh -> shiftsByName.put(sh.getName().toUpperCase(), sh));

            int total = 0;
            int imported = 0;
            int failed = 0;
            StringWriter errorCsv = new StringWriter();

            try (CSVParser parser = CSVFormat.DEFAULT.builder()
                    .setHeader()
                    .setSkipHeaderRecord(true)
                    .setTrim(true)
                    .build()
                    .parse(new StringReader(csvContent));
                 CSVPrinter errPrinter = new CSVPrinter(errorCsv, CSVFormat.DEFAULT.builder()
                         .setHeader("RowNumber", "Name", "Phone", "Error")
                         .build())) {

                for (CSVRecord row : parser) {
                    total++;
                    String name = getField(row, "name");
                    String phone = getField(row, "phone");
                    try {
                        Gender gender = Gender.valueOf(getFieldOrDefault(row, "gender", "MALE").toUpperCase());
                        EnrollmentType enrollmentType = EnrollmentType.valueOf(
                                getFieldOrDefault(row, "enrollment_type", "FIXED").toUpperCase());
                        LocalDate startDate = LocalDate.parse(getField(row, "start_date"));
                        LocalDate endDate = LocalDate.parse(getField(row, "end_date"));
                        BigDecimal totalFee = new BigDecimal(getFieldOrDefault(row, "total_fee", "0"));
                        BigDecimal amountPaid = new BigDecimal(getFieldOrDefault(row, "amount_paid", totalFee.toPlainString()));
                        PaymentMode paymentMode = PaymentMode.valueOf(
                                getFieldOrDefault(row, "payment_mode", "CASH").toUpperCase());
                        String aadhaar = getField(row, "aadhaar");

                        if (enrollmentType == EnrollmentType.FIXED) {
                            String seatCode = getField(row, "seat_code").toUpperCase();
                            String shiftName = getField(row, "shift_name").toUpperCase();
                            Seat seat = seatsByCode.get(seatCode);
                            Shift shift = shiftsByName.get(shiftName);
                            if (seat == null) {
                                throw new IllegalArgumentException("Unknown seat_code: " + seatCode);
                            }
                            if (shift == null) {
                                throw new IllegalArgumentException("Unknown shift_name: " + shiftName);
                            }
                            studentService.admitFixedStudent(new FixedAdmissionRequest(
                                    name, phone, phone, gender, null, null, null, null, null, null, null,
                                    "Bulk CSV Import", aadhaar, null, null,
                                    seat.getId(), List.of(shift.getId()), startDate, endDate,
                                    totalFee, amountPaid, paymentMode, false, "en"
                            ));
                        } else {
                            LocalTime customStart = LocalTime.parse(getFieldOrDefault(row, "custom_start_time", "08:00"));
                            LocalTime customEnd = LocalTime.parse(getFieldOrDefault(row, "custom_end_time", "14:00"));
                            studentService.admitFloatingStudent(new FloatingAdmissionRequest(
                                    name, phone, phone, gender, null, null, null, null, null, null, null,
                                    "Bulk CSV Import", aadhaar, null, null,
                                    customStart, customEnd, startDate, endDate,
                                    totalFee, amountPaid, paymentMode, false, "en"
                            ));
                        }
                        imported++;
                    } catch (Exception rowEx) {
                        failed++;
                        errPrinter.printRecord(total, name, phone, rowEx.getMessage());
                    }
                }
                errPrinter.flush();

                String errorKey = null;
                if (failed > 0) {
                    try {
                        errorKey = privateStorageService.putObjectBytes(
                                organizationId, branchId, AssetCategory.IMPORT_ERROR_CSV,
                                "import-errors-" + jobId + ".csv",
                                errorCsv.toString().getBytes(StandardCharsets.UTF_8),
                                "text/csv"
                        );
                    } catch (Exception s3Ex) {
                        log.warn("Could not upload CSV error report to S3: {}", s3Ex.getMessage());
                    }
                }

                job.setStatus(BulkImportStatus.COMPLETED);
                job.setTotalRows(total);
                job.setImportedRows(imported);
                job.setFailedRows(failed);
                job.setErrorReportKey(errorKey);
                job.setErrorSummary(failed > 0 ? errorCsv.toString() : null);
                job.setCompletedAt(Instant.now());
                importJobRepository.save(job);
            } catch (Exception fatalEx) {
                log.error("Bulk CSV import job {} failed", jobId, fatalEx);
                job.setStatus(BulkImportStatus.FAILED);
                job.setTotalRows(total);
                job.setImportedRows(imported);
                job.setFailedRows(failed);
                job.setErrorSummary(fatalEx.getMessage());
                job.setCompletedAt(Instant.now());
                importJobRepository.save(job);
            }
            return null;
        });
    }

    private String getField(CSVRecord row, String col) {
        return row.isMapped(col) ? row.get(col) : "";
    }

    private String getFieldOrDefault(CSVRecord row, String col, String fallback) {
        if (!row.isMapped(col)) {
            return fallback;
        }
        String val = row.get(col);
        return (val == null || val.isBlank()) ? fallback : val;
    }
}
