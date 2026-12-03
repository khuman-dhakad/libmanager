package com.librarysaas.domain.service;

import com.librarysaas.domain.enums.SubscriptionBucket;
import org.springframework.stereotype.Service;

import java.time.LocalDate;
import java.time.LocalTime;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Objects;
import java.util.UUID;

/**
 * Pure deterministic domain engine for multi-shift seat clash prevention
 * and daily student subscription status bucketing.
 *
 * <p>Interval semantics match PostgreSQL's {@code daterange(start_date, end_date, '[]')}
 * and cyclic {@code int4multirange} in {@code [0, 1440)} minutes-of-day:
 * <ul>
 *   <li>Regular shift {@code 06:00-14:00} -> {@code [360, 840)}</li>
 *   <li>Back-to-back {@code 06:00-14:00} vs {@code 14:00-22:00} -> adjacent at 840, NO clash</li>
 *   <li>Overnight shift {@code 22:00-06:00} -> {@code [0, 360) U [1320, 1440)}</li>
 *   <li>Full-day 24hr shift {@code 00:00-00:00} -> {@code [0, 1440)}</li>
 * </ul>
 */
@Service
public class SeatAllocationClashService {

    public static final int MINUTES_PER_DAY = 1440;
    public static final int UNWRAPPED_TIMELINE_MINUTES = 2880;

    /**
     * Half-open minute-of-day interval {@code [startMinute, endMinute)} within {@code [0, 1440]}.
     */
    public record MinuteInterval(int startMinute, int endMinute) {
        public MinuteInterval {
            if (startMinute < 0 || endMinute > MINUTES_PER_DAY || startMinute >= endMinute) {
                throw new IllegalArgumentException(
                        "Invalid minute interval [" + startMinute + ", " + endMinute + ")");
            }
        }

        public boolean overlaps(MinuteInterval other) {
            Objects.requireNonNull(other, "other interval must not be null");
            return this.startMinute < other.endMinute && other.startMinute < this.endMinute;
        }
    }

    /**
     * Linear unwrapped interval within {@code [0, 2880)} for duration and display math.
     */
    public record UnwrappedMinuteInterval(int startMinute, int endMinute) {
        public UnwrappedMinuteInterval {
            if (startMinute < 0 || endMinute > UNWRAPPED_TIMELINE_MINUTES || startMinute >= endMinute) {
                throw new IllegalArgumentException(
                        "Invalid unwrapped interval [" + startMinute + ", " + endMinute + ")");
            }
        }

        public int durationMinutes() {
            return endMinute - startMinute;
        }
    }

    public record ShiftWindow(
            UUID shiftId,
            String name,
            LocalTime startTime,
            LocalTime endTime,
            boolean overnight
    ) {
        public ShiftWindow {
            Objects.requireNonNull(startTime, "startTime must not be null");
            Objects.requireNonNull(endTime, "endTime must not be null");
        }
    }

    public record SeatDescriptor(
            UUID seatId,
            UUID floorId,
            int seatNumber,
            String seatCode,
            boolean active
    ) {
        public SeatDescriptor {
            Objects.requireNonNull(seatId, "seatId must not be null");
            Objects.requireNonNull(seatCode, "seatCode must not be null");
        }
    }

    public record ExistingAllocation(
            UUID allocationId,
            UUID seatId,
            UUID studentId,
            ShiftWindow shiftWindow,
            LocalDate startDate,
            LocalDate endDate,
            boolean current
    ) {
        public ExistingAllocation {
            Objects.requireNonNull(allocationId, "allocationId must not be null");
            Objects.requireNonNull(startDate, "startDate must not be null");
            Objects.requireNonNull(endDate, "endDate must not be null");
            if (endDate.isBefore(startDate)) {
                throw new IllegalArgumentException("Allocation endDate cannot be before startDate");
            }
        }
    }

    public record SeatClashDetail(
            UUID conflictingAllocationId,
            UUID conflictingStudentId,
            String conflictingShiftName,
            LocalDate overlapStartDate,
            LocalDate overlapEndDate
    ) {
    }

    public record SeatAvailabilityCheck(
            boolean available,
            List<SeatClashDetail> clashes
    ) {
    }

    public List<MinuteInterval> toCyclicMinuteIntervals(
            LocalTime startTime,
            LocalTime endTime,
            boolean overnight
    ) {
        Objects.requireNonNull(startTime, "startTime must not be null");
        Objects.requireNonNull(endTime, "endTime must not be null");

        int startMin = startTime.getHour() * 60 + startTime.getMinute();
        int endMin = endTime.getHour() * 60 + endTime.getMinute();

        if (startMin == endMin) {
            return List.of(new MinuteInterval(0, MINUTES_PER_DAY));
        }

        if (overnight || endMin < startMin) {
            if (endMin == 0) {
                return List.of(new MinuteInterval(startMin, MINUTES_PER_DAY));
            }
            return List.of(
                    new MinuteInterval(0, endMin),
                    new MinuteInterval(startMin, MINUTES_PER_DAY)
            );
        }

        return List.of(new MinuteInterval(startMin, endMin));
    }

    public UnwrappedMinuteInterval toUnwrappedMinuteInterval(
            LocalTime startTime,
            LocalTime endTime,
            boolean overnight
    ) {
        Objects.requireNonNull(startTime, "startTime must not be null");
        Objects.requireNonNull(endTime, "endTime must not be null");

        int startMin = startTime.getHour() * 60 + startTime.getMinute();
        int endMin = endTime.getHour() * 60 + endTime.getMinute();

        if (startMin == endMin) {
            return new UnwrappedMinuteInterval(0, MINUTES_PER_DAY);
        }
        if (overnight || endMin < startMin) {
            return new UnwrappedMinuteInterval(startMin, endMin + MINUTES_PER_DAY);
        }
        return new UnwrappedMinuteInterval(startMin, endMin);
    }

    public boolean shiftWindowsOverlap(ShiftWindow first, ShiftWindow second) {
        Objects.requireNonNull(first, "first shiftWindow must not be null");
        Objects.requireNonNull(second, "second shiftWindow must not be null");

        List<MinuteInterval> firstIntervals = toCyclicMinuteIntervals(
                first.startTime(), first.endTime(), first.overnight());
        List<MinuteInterval> secondIntervals = toCyclicMinuteIntervals(
                second.startTime(), second.endTime(), second.overnight());

        for (MinuteInterval a : firstIntervals) {
            for (MinuteInterval b : secondIntervals) {
                if (a.overlaps(b)) {
                    return true;
                }
            }
        }
        return false;
    }

    public boolean hasSelfOverlappingShifts(List<ShiftWindow> targetShifts) {
        Objects.requireNonNull(targetShifts, "targetShifts must not be null");
        for (int i = 0; i < targetShifts.size(); i++) {
            for (int j = i + 1; j < targetShifts.size(); j++) {
                if (shiftWindowsOverlap(targetShifts.get(i), targetShifts.get(j))) {
                    return true;
                }
            }
        }
        return false;
    }

    public boolean dateRangesOverlap(
            LocalDate startA,
            LocalDate endA,
            LocalDate startB,
            LocalDate endB
    ) {
        Objects.requireNonNull(startA, "startA must not be null");
        Objects.requireNonNull(endA, "endA must not be null");
        Objects.requireNonNull(startB, "startB must not be null");
        Objects.requireNonNull(endB, "endB must not be null");
        if (endA.isBefore(startA) || endB.isBefore(startB)) {
            throw new IllegalArgumentException("endDate cannot be before startDate");
        }
        return !endA.isBefore(startB) && !endB.isBefore(startA);
    }

    public SeatAvailabilityCheck checkSeatAvailability(
            UUID seatId,
            List<ExistingAllocation> activeAllocations,
            List<ShiftWindow> targetShifts,
            LocalDate startDate,
            LocalDate endDate,
            UUID excludeAllocationId
    ) {
        Objects.requireNonNull(seatId, "seatId must not be null");
        Objects.requireNonNull(activeAllocations, "activeAllocations must not be null");
        Objects.requireNonNull(targetShifts, "targetShifts must not be null");
        Objects.requireNonNull(startDate, "startDate must not be null");
        Objects.requireNonNull(endDate, "endDate must not be null");

        if (endDate.isBefore(startDate)) {
            throw new IllegalArgumentException("endDate cannot be before startDate");
        }
        if (targetShifts.isEmpty()) {
            throw new IllegalArgumentException("targetShifts must not be empty");
        }
        if (hasSelfOverlappingShifts(targetShifts)) {
            throw new IllegalArgumentException("targetShifts contain overlapping time windows");
        }

        List<SeatClashDetail> clashes = new ArrayList<>();
        for (ExistingAllocation allocation : activeAllocations) {
            if (!allocation.current() || allocation.seatId() == null) {
                continue;
            }
            if (!seatId.equals(allocation.seatId())) {
                continue;
            }
            if (excludeAllocationId != null && excludeAllocationId.equals(allocation.allocationId())) {
                continue;
            }
            if (allocation.shiftWindow() == null) {
                continue;
            }
            if (!dateRangesOverlap(allocation.startDate(), allocation.endDate(), startDate, endDate)) {
                continue;
            }

            for (ShiftWindow targetShift : targetShifts) {
                if (shiftWindowsOverlap(allocation.shiftWindow(), targetShift)) {
                    LocalDate overlapStart = allocation.startDate().isAfter(startDate)
                            ? allocation.startDate() : startDate;
                    LocalDate overlapEnd = allocation.endDate().isBefore(endDate)
                            ? allocation.endDate() : endDate;
                    clashes.add(new SeatClashDetail(
                            allocation.allocationId(),
                            allocation.studentId(),
                            allocation.shiftWindow().name(),
                            overlapStart,
                            overlapEnd
                    ));
                    break;
                }
            }
        }

        return new SeatAvailabilityCheck(clashes.isEmpty(), List.copyOf(clashes));
    }

    public List<SeatDescriptor> findAvailableSeats(
            List<SeatDescriptor> allBranchSeats,
            List<ExistingAllocation> activeAllocations,
            List<ShiftWindow> targetShifts,
            LocalDate startDate,
            LocalDate endDate
    ) {
        return findAvailableSeats(allBranchSeats, activeAllocations, targetShifts, startDate, endDate, null);
    }

    public List<SeatDescriptor> findAvailableSeats(
            List<SeatDescriptor> allBranchSeats,
            List<ExistingAllocation> activeAllocations,
            List<ShiftWindow> targetShifts,
            LocalDate startDate,
            LocalDate endDate,
            UUID excludeAllocationId
    ) {
        Objects.requireNonNull(allBranchSeats, "allBranchSeats must not be null");
        Objects.requireNonNull(activeAllocations, "activeAllocations must not be null");
        Objects.requireNonNull(targetShifts, "targetShifts must not be null");
        Objects.requireNonNull(startDate, "startDate must not be null");
        Objects.requireNonNull(endDate, "endDate must not be null");

        if (endDate.isBefore(startDate)) {
            throw new IllegalArgumentException("endDate cannot be before startDate");
        }
        if (targetShifts.isEmpty()) {
            throw new IllegalArgumentException("targetShifts must not be empty");
        }
        if (hasSelfOverlappingShifts(targetShifts)) {
            throw new IllegalArgumentException("targetShifts contain overlapping time windows");
        }

        return allBranchSeats.stream()
                .filter(SeatDescriptor::active)
                .filter(seat -> checkSeatAvailability(
                        seat.seatId(),
                        activeAllocations,
                        targetShifts,
                        startDate,
                        endDate,
                        excludeAllocationId
                ).available())
                .sorted(Comparator.comparingInt(SeatDescriptor::seatNumber)
                        .thenComparing(SeatDescriptor::seatCode))
                .toList();
    }

    /**
     * Classifies a student subscription relative to {@code today} (typically IST business date)
     * and branch {@code bufferDays}:
     * <ul>
     *   <li>{@code daysUntilExpiry > 5} -> {@link SubscriptionBucket#ACTIVE}</li>
     *   <li>{@code 4 <= daysUntilExpiry <= 5} -> {@link SubscriptionBucket#EXPIRING_4_TO_5_DAYS}</li>
     *   <li>{@code 0 <= daysUntilExpiry <= 3} -> {@link SubscriptionBucket#EXPIRING_1_TO_3_DAYS}</li>
     *   <li>{@code 1 <= daysPastExpiry <= bufferDays} -> {@link SubscriptionBucket#BUFFER_DAYS}</li>
     *   <li>{@code daysPastExpiry > bufferDays} -> {@link SubscriptionBucket#EXPIRED}</li>
     * </ul>
     */
    public SubscriptionBucket computeSubscriptionBucket(LocalDate endDate, int bufferDays, LocalDate today) {
        Objects.requireNonNull(endDate, "endDate must not be null");
        Objects.requireNonNull(today, "today must not be null");
        if (bufferDays < 0) {
            throw new IllegalArgumentException("bufferDays cannot be negative: " + bufferDays);
        }

        long daysUntilExpiry = ChronoUnit.DAYS.between(today, endDate);
        if (daysUntilExpiry > 5) {
            return SubscriptionBucket.ACTIVE;
        }
        if (daysUntilExpiry >= 4) {
            return SubscriptionBucket.EXPIRING_4_TO_5_DAYS;
        }
        if (daysUntilExpiry >= 0) {
            return SubscriptionBucket.EXPIRING_1_TO_3_DAYS;
        }

        long daysPastExpiry = -daysUntilExpiry;
        if (daysPastExpiry <= bufferDays) {
            return SubscriptionBucket.BUFFER_DAYS;
        }
        return SubscriptionBucket.EXPIRED;
    }
}
