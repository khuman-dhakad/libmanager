package com.librarysaas.domain.service;

import com.librarysaas.domain.enums.StudentStatus;
import com.librarysaas.domain.enums.SubscriptionBucket;
import com.librarysaas.domain.service.SeatAllocationClashService.ExistingAllocation;
import com.librarysaas.domain.service.SeatAllocationClashService.MinuteInterval;
import com.librarysaas.domain.service.SeatAllocationClashService.SeatAvailabilityCheck;
import com.librarysaas.domain.service.SeatAllocationClashService.SeatDescriptor;
import com.librarysaas.domain.service.SeatAllocationClashService.ShiftWindow;
import com.librarysaas.domain.service.SeatAllocationClashService.UnwrappedMinuteInterval;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.time.LocalDate;
import java.time.LocalTime;
import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class SeatAllocationClashServiceTest {

    private final SeatAllocationClashService service = new SeatAllocationClashService();

    private static final ShiftWindow MORNING_06_14 = new ShiftWindow(
            UUID.randomUUID(), "Morning", LocalTime.of(6, 0), LocalTime.of(14, 0), false);
    private static final ShiftWindow AFTERNOON_14_22 = new ShiftWindow(
            UUID.randomUUID(), "Afternoon", LocalTime.of(14, 0), LocalTime.of(22, 0), false);
    private static final ShiftWindow NIGHT_22_06 = new ShiftWindow(
            UUID.randomUUID(), "Night", LocalTime.of(22, 0), LocalTime.of(6, 0), true);
    private static final ShiftWindow EARLY_MORNING_05_11 = new ShiftWindow(
            UUID.randomUUID(), "Early Morning", LocalTime.of(5, 0), LocalTime.of(11, 0), false);
    private static final ShiftWindow LATE_EVENING_18_23 = new ShiftWindow(
            UUID.randomUUID(), "Late Evening", LocalTime.of(18, 0), LocalTime.of(23, 0), false);
    private static final ShiftWindow FULL_24_HR = new ShiftWindow(
            UUID.randomUUID(), "24 Hour", LocalTime.of(0, 0), LocalTime.of(0, 0), true);

    @Test
    @DisplayName("Back-to-back daytime and overnight boundary shifts do not clash")
    void shouldAllowBackToBackShiftsWithoutClash() {
        assertThat(service.shiftWindowsOverlap(MORNING_06_14, AFTERNOON_14_22)).isFalse();
        assertThat(service.shiftWindowsOverlap(AFTERNOON_14_22, NIGHT_22_06)).isFalse();
        assertThat(service.shiftWindowsOverlap(NIGHT_22_06, MORNING_06_14)).isFalse();

        ShiftWindow tillMidnight = new ShiftWindow(
                UUID.randomUUID(), "Evening", LocalTime.of(18, 0), LocalTime.of(0, 0), true);
        ShiftWindow afterMidnight = new ShiftWindow(
                UUID.randomUUID(), "Dawn", LocalTime.of(0, 0), LocalTime.of(6, 0), false);
        assertThat(service.shiftWindowsOverlap(tillMidnight, afterMidnight)).isFalse();
    }

    @Test
    @DisplayName("Overnight shift correctly detects clashes both before midnight and after midnight")
    void shouldDetectOvernightShiftClashesAcrossMidnightBoundary() {
        assertThat(service.shiftWindowsOverlap(NIGHT_22_06, EARLY_MORNING_05_11)).isTrue();
        assertThat(service.shiftWindowsOverlap(NIGHT_22_06, LATE_EVENING_18_23)).isTrue();

        ShiftWindow overlappingNight = new ShiftWindow(
                UUID.randomUUID(), "Late Night", LocalTime.of(23, 0), LocalTime.of(7, 0), true);
        assertThat(service.shiftWindowsOverlap(NIGHT_22_06, overlappingNight)).isTrue();

        assertThat(service.shiftWindowsOverlap(FULL_24_HR, MORNING_06_14)).isTrue();
        assertThat(service.shiftWindowsOverlap(FULL_24_HR, NIGHT_22_06)).isTrue();
    }

    @Test
    @DisplayName("Converts overnight shifts cleanly into cyclic [0,1440) and unwrapped [0,2880) intervals")
    void shouldConvertIntervalsAndComputeDurationsAccurately() {
        List<MinuteInterval> nightCyclic = service.toCyclicMinuteIntervals(
                LocalTime.of(22, 0), LocalTime.of(6, 0), true);
        assertThat(nightCyclic).containsExactly(
                new MinuteInterval(0, 360),
                new MinuteInterval(1320, 1440)
        );

        UnwrappedMinuteInterval nightUnwrapped = service.toUnwrappedMinuteInterval(
                LocalTime.of(22, 0), LocalTime.of(6, 0), true);
        assertThat(nightUnwrapped.startMinute()).isEqualTo(1320);
        assertThat(nightUnwrapped.endMinute()).isEqualTo(1800);
        assertThat(nightUnwrapped.durationMinutes()).isEqualTo(480);

        UnwrappedMinuteInterval fullDay = service.toUnwrappedMinuteInterval(
                LocalTime.of(0, 0), LocalTime.of(0, 0), true);
        assertThat(fullDay.durationMinutes()).isEqualTo(1440);
    }

    @Test
    @DisplayName("Finds clash-free seats across multi-shift bookings, inactive seats, non-current history, and seat shifting")
    void shouldFindAvailableSeatsWithMultiShiftAndSeatShiftExclusion() {
        UUID floorId = UUID.randomUUID();
        SeatDescriptor seat1 = new SeatDescriptor(UUID.randomUUID(), floorId, 1, "S-1", true);
        SeatDescriptor seat2 = new SeatDescriptor(UUID.randomUUID(), floorId, 2, "S-2", true);
        SeatDescriptor seat3 = new SeatDescriptor(UUID.randomUUID(), floorId, 3, "S-3", true);
        SeatDescriptor seat4Inactive = new SeatDescriptor(UUID.randomUUID(), floorId, 4, "S-4", false);

        UUID allocSeat1Morning = UUID.randomUUID();
        UUID allocSeat2Night = UUID.randomUUID();
        UUID allocSeat3Historical = UUID.randomUUID();
        UUID allocFloating = UUID.randomUUID();

        LocalDate mayStart = LocalDate.of(2026, 5, 1);
        LocalDate mayEnd = LocalDate.of(2026, 5, 31);
        LocalDate aprStart = LocalDate.of(2026, 4, 1);
        LocalDate aprEnd = LocalDate.of(2026, 4, 30);

        List<ExistingAllocation> allocations = List.of(
                // S-1 occupied in Morning during May
                new ExistingAllocation(allocSeat1Morning, seat1.seatId(), UUID.randomUUID(),
                        MORNING_06_14, mayStart, mayEnd, true),
                // S-2 occupied in Night (22:00-06:00) during May -> clashes with Early Morning 05:00-11:00
                new ExistingAllocation(allocSeat2Night, seat2.seatId(), UUID.randomUUID(),
                        NIGHT_22_06, mayStart, mayEnd, true),
                // S-3 had an allocation in April (non-overlapping dates) and a non-current historical record in May
                new ExistingAllocation(allocSeat3Historical, seat3.seatId(), UUID.randomUUID(),
                        MORNING_06_14, aprStart, aprEnd, true),
                new ExistingAllocation(UUID.randomUUID(), seat3.seatId(), UUID.randomUUID(),
                        MORNING_06_14, mayStart, mayEnd, false),
                // Floating student has seatId = null
                new ExistingAllocation(allocFloating, null, UUID.randomUUID(),
                        MORNING_06_14, mayStart, mayEnd, true)
        );

        // Requesting Morning + Afternoon combo on May 1..31
        List<SeatDescriptor> availableForCombo = service.findAvailableSeats(
                List.of(seat4Inactive, seat3, seat2, seat1),
                allocations,
                List.of(MORNING_06_14, AFTERNOON_14_22),
                mayStart,
                mayEnd
        );
        // S-1 clashes in Morning, S-4 is inactive; S-2 is free 06:00-22:00 (Night is 22:00-06:00!), S-3 is free
        assertThat(availableForCombo).extracting(SeatDescriptor::seatCode).containsExactly("S-2", "S-3");

        // Requesting Early Morning (05:00-11:00) -> S-2 clashes with Night (05:00-06:00), S-1 clashes (06:00-11:00)
        List<SeatDescriptor> availableForEarly = service.findAvailableSeats(
                List.of(seat1, seat2, seat3, seat4Inactive),
                allocations,
                List.of(EARLY_MORNING_05_11),
                mayStart,
                mayEnd
        );
        assertThat(availableForEarly).extracting(SeatDescriptor::seatCode).containsExactly("S-3");

        // Renewal / seat-shift excluding S-1's existing allocation allows S-1 again
        SeatAvailabilityCheck renewalCheck = service.checkSeatAvailability(
                seat1.seatId(),
                allocations,
                List.of(MORNING_06_14),
                mayStart,
                mayEnd,
                allocSeat1Morning
        );
        assertThat(renewalCheck.available()).isTrue();
        assertThat(renewalCheck.clashes()).isEmpty();
    }

    @Test
    @DisplayName("Rejects self-overlapping target shifts in multi-shift request")
    void shouldRejectSelfOverlappingTargetShifts() {
        SeatDescriptor seat1 = new SeatDescriptor(UUID.randomUUID(), UUID.randomUUID(), 1, "S-1", true);
        assertThatThrownBy(() -> service.findAvailableSeats(
                List.of(seat1),
                List.of(),
                List.of(MORNING_06_14, EARLY_MORNING_05_11),
                LocalDate.of(2026, 5, 1),
                LocalDate.of(2026, 5, 31)
        )).isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("overlapping");
    }

    @Test
    @DisplayName("Computes exact subscription expiry buckets across ACTIVE, 4-5d, 1-3d/today, BUFFER_DAYS, and EXPIRED")
    void shouldComputeSubscriptionBucketsAcrossAllBoundaryDays() {
        LocalDate endDate = LocalDate.of(2026, 5, 10);
        int bufferDays = 3;

        assertThat(service.computeSubscriptionBucket(endDate, bufferDays, LocalDate.of(2026, 5, 4)))
                .isEqualTo(SubscriptionBucket.ACTIVE);
        assertThat(service.computeSubscriptionBucket(endDate, bufferDays, LocalDate.of(2026, 5, 5)))
                .isEqualTo(SubscriptionBucket.EXPIRING_4_TO_5_DAYS);
        assertThat(service.computeSubscriptionBucket(endDate, bufferDays, LocalDate.of(2026, 5, 6)))
                .isEqualTo(SubscriptionBucket.EXPIRING_4_TO_5_DAYS);
        assertThat(service.computeSubscriptionBucket(endDate, bufferDays, LocalDate.of(2026, 5, 7)))
                .isEqualTo(SubscriptionBucket.EXPIRING_1_TO_3_DAYS);
        assertThat(service.computeSubscriptionBucket(endDate, bufferDays, LocalDate.of(2026, 5, 9)))
                .isEqualTo(SubscriptionBucket.EXPIRING_1_TO_3_DAYS);
        assertThat(service.computeSubscriptionBucket(endDate, bufferDays, LocalDate.of(2026, 5, 10)))
                .isEqualTo(SubscriptionBucket.EXPIRING_1_TO_3_DAYS);

        assertThat(service.computeSubscriptionBucket(endDate, bufferDays, LocalDate.of(2026, 5, 11)))
                .isEqualTo(SubscriptionBucket.BUFFER_DAYS);
        assertThat(service.computeSubscriptionBucket(endDate, bufferDays, LocalDate.of(2026, 5, 13)))
                .isEqualTo(SubscriptionBucket.BUFFER_DAYS);
        assertThat(service.computeSubscriptionBucket(endDate, bufferDays, LocalDate.of(2026, 5, 14)))
                .isEqualTo(SubscriptionBucket.EXPIRED);

        // Zero buffer days transitions directly to EXPIRED on endDate + 1
        assertThat(service.computeSubscriptionBucket(endDate, 0, LocalDate.of(2026, 5, 11)))
                .isEqualTo(SubscriptionBucket.EXPIRED);

        // Status mappings
        assertThat(SubscriptionBucket.ACTIVE.toStudentStatus()).isEqualTo(StudentStatus.ACTIVE);
        assertThat(SubscriptionBucket.EXPIRING_1_TO_3_DAYS.toStudentStatus()).isEqualTo(StudentStatus.EXPIRING_SOON);
        assertThat(SubscriptionBucket.EXPIRING_4_TO_5_DAYS.toStudentStatus()).isEqualTo(StudentStatus.EXPIRING_SOON);
        assertThat(SubscriptionBucket.BUFFER_DAYS.toStudentStatus()).isEqualTo(StudentStatus.BUFFER);
        assertThat(SubscriptionBucket.EXPIRED.toStudentStatus()).isEqualTo(StudentStatus.EXPIRED);
    }
}
