package com.librarysaas.service;

import com.librarysaas.domain.entity.Floor;
import com.librarysaas.domain.entity.Seat;
import com.librarysaas.domain.entity.SeatAllocation;
import com.librarysaas.domain.entity.Shift;
import com.librarysaas.domain.entity.Student;
import com.librarysaas.domain.enums.StudentStatus;
import com.librarysaas.domain.service.SeatAllocationClashService;
import com.librarysaas.domain.service.SeatAllocationClashService.ExistingAllocation;
import com.librarysaas.domain.service.SeatAllocationClashService.SeatDescriptor;
import com.librarysaas.domain.service.SeatAllocationClashService.ShiftWindow;
import com.librarysaas.repository.FloorRepository;
import com.librarysaas.repository.SeatAllocationRepository;
import com.librarysaas.repository.SeatRepository;
import com.librarysaas.repository.ShiftRepository;
import com.librarysaas.repository.StudentRepository;
import com.librarysaas.security.TenantContextHolder;
import com.librarysaas.security.TenantPrincipal;
import com.librarysaas.security.exception.ResourceNotFoundException;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.time.LocalTime;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

@Service
@RequiredArgsConstructor
public class SeatMapService {

    public enum SeatOccupancyStatus {
        AVAILABLE,
        PARTIAL_SHIFT,
        FULL_DAY,
        EXPIRING_SOON,
        EXPIRED,
        INACTIVE
    }

    public record SeatOccupantSummary(
            UUID allocationId,
            UUID studentId,
            String studentName,
            String memberCode,
            String shiftName,
            LocalTime startTime,
            LocalTime endTime,
            LocalDate endDate,
            StudentStatus studentStatus
    ) {
    }

    public record SeatGridItem(
            UUID seatId,
            int seatNumber,
            String seatCode,
            boolean active,
            SeatOccupancyStatus occupancyStatus,
            int occupiedMinutesOfDay,
            List<SeatOccupantSummary> occupants
    ) {
    }

    public record FloorSeatGrid(
            UUID floorId,
            String floorName,
            String prefix,
            int sortOrder,
            List<SeatGridItem> seats
    ) {
    }

    public record SeatMapResponse(
            LocalDate date,
            UUID filterShiftId,
            int totalActiveSeats,
            int occupiedSeatsCount,
            double occupancyPercentage,
            List<FloorSeatGrid> floors
    ) {
    }

    private final FloorRepository floorRepository;
    private final SeatRepository seatRepository;
    private final ShiftRepository shiftRepository;
    private final SeatAllocationRepository seatAllocationRepository;
    private final StudentRepository studentRepository;
    private final SeatAllocationClashService clashService;

    @Transactional(readOnly = true)
    public SeatMapResponse getSeatMap(LocalDate date, UUID shiftId) {
        TenantPrincipal principal = TenantContextHolder.requireAuthenticated();
        UUID orgId = principal.organizationId();
        UUID branchId = principal.branchId();
        LocalDate targetDate = date != null ? date : LocalDate.now(com.librarysaas.service.cache.DashboardCacheInvalidator.IST);

        Shift filterShift = shiftId != null
                ? shiftRepository.findByIdAndOrganizationIdAndBranchId(shiftId, orgId, branchId)
                .orElseThrow(() -> new ResourceNotFoundException("Shift not found: " + shiftId))
                : null;
        ShiftWindow filterWindow = filterShift != null
                ? new ShiftWindow(filterShift.getId(), filterShift.getName(),
                filterShift.getStartTime(), filterShift.getEndTime(), filterShift.isOvernight())
                : null;

        List<Floor> floors = floorRepository.findByOrganizationIdAndBranchIdOrderBySortOrderAscCreatedAtAsc(orgId, branchId);
        List<Seat> seats = seatRepository.findByOrganizationIdAndBranchIdOrderBySeatNumberAscSeatCodeAsc(orgId, branchId);
        List<Shift> allShifts = shiftRepository.findByOrganizationIdAndBranchIdOrderByStartTimeAsc(orgId, branchId);
        Map<UUID, Shift> shiftById = new LinkedHashMap<>();
        allShifts.forEach(s -> shiftById.put(s.getId(), s));

        List<SeatAllocation> activeAllocations = seatAllocationRepository
                .findByOrganizationIdAndBranchIdAndCurrentTrueAndStartDateLessThanEqualAndEndDateGreaterThanEqual(
                        orgId, branchId, targetDate, targetDate);

        Map<UUID, Student> studentMap = new LinkedHashMap<>();
        List<UUID> studentIds = activeAllocations.stream().map(SeatAllocation::getStudentId).distinct().toList();
        if (!studentIds.isEmpty()) {
            studentRepository.findAllById(studentIds).forEach(st -> studentMap.put(st.getId(), st));
        }

        Map<UUID, List<SeatAllocation>> allocsBySeat = new LinkedHashMap<>();
        for (SeatAllocation alloc : activeAllocations) {
            if (alloc.getSeatId() != null) {
                allocsBySeat.computeIfAbsent(alloc.getSeatId(), k -> new ArrayList<>()).add(alloc);
            }
        }

        Map<UUID, List<Seat>> seatsByFloor = new LinkedHashMap<>();
        for (Seat s : seats) {
            seatsByFloor.computeIfAbsent(s.getFloorId(), k -> new ArrayList<>()).add(s);
        }

        int totalActiveSeats = 0;
        int occupiedCount = 0;
        List<FloorSeatGrid> floorGrids = new ArrayList<>();

        for (Floor floor : floors) {
            List<Seat> floorSeats = seatsByFloor.getOrDefault(floor.getId(), List.of());
            List<SeatGridItem> gridItems = new ArrayList<>();
            for (Seat seat : floorSeats) {
                if (seat.isActive()) {
                    totalActiveSeats++;
                }
                List<SeatAllocation> seatAllocs = allocsBySeat.getOrDefault(seat.getId(), List.of());
                List<SeatOccupantSummary> occupants = new ArrayList<>();
                int occupiedMinutes = 0;
                boolean matchesFilter = false;
                boolean anyExpiring = false;
                boolean anyExpired = false;

                for (SeatAllocation alloc : seatAllocs) {
                    Shift shift = alloc.getShiftId() != null ? shiftById.get(alloc.getShiftId()) : null;
                    LocalTime startT = shift != null ? shift.getStartTime() : alloc.getCustomStartTime();
                    LocalTime endT = shift != null ? shift.getEndTime() : alloc.getCustomEndTime();
                    boolean overnight = shift != null ? shift.isOvernight() : alloc.isEffectiveIsOvernight();
                    String shiftName = shift != null ? shift.getName() : "Custom";

                    if (startT != null && endT != null) {
                        ShiftWindow w = new ShiftWindow(
                                alloc.getShiftId(), shiftName, startT, endT, overnight);
                        if (filterWindow == null || clashService.shiftWindowsOverlap(filterWindow, w)) {
                            matchesFilter = true;
                        }
                        occupiedMinutes += clashService.toUnwrappedMinuteInterval(startT, endT, overnight).durationMinutes();
                    }

                    Student st = studentMap.get(alloc.getStudentId());
                    StudentStatus stStatus = st != null ? st.getStatus() : StudentStatus.ACTIVE;
                    if (stStatus == StudentStatus.EXPIRING_SOON || stStatus == StudentStatus.BUFFER) {
                        anyExpiring = true;
                    } else if (stStatus == StudentStatus.EXPIRED) {
                        anyExpired = true;
                    }
                    occupants.add(new SeatOccupantSummary(
                            alloc.getId(),
                            alloc.getStudentId(),
                            st != null ? st.getName() : "Student",
                            st != null ? st.getMemberCode() : "-",
                            shiftName,
                            startT,
                            endT,
                            alloc.getEndDate(),
                            stStatus
                    ));
                }

                SeatOccupancyStatus status;
                if (!seat.isActive()) {
                    status = SeatOccupancyStatus.INACTIVE;
                } else if (occupants.isEmpty() || (filterWindow != null && !matchesFilter)) {
                    status = SeatOccupancyStatus.AVAILABLE;
                } else {
                    occupiedCount++;
                    if (anyExpired) {
                        status = SeatOccupancyStatus.EXPIRED;
                    } else if (anyExpiring) {
                        status = SeatOccupancyStatus.EXPIRING_SOON;
                    } else if (occupiedMinutes >= 1440) {
                        status = SeatOccupancyStatus.FULL_DAY;
                    } else {
                        status = SeatOccupancyStatus.PARTIAL_SHIFT;
                    }
                }

                gridItems.add(new SeatGridItem(
                        seat.getId(),
                        seat.getSeatNumber(),
                        seat.getSeatCode(),
                        seat.isActive(),
                        status,
                        Math.min(occupiedMinutes, 1440),
                        occupants
                ));
            }
            floorGrids.add(new FloorSeatGrid(
                    floor.getId(), floor.getName(), floor.getPrefix(), floor.getSortOrder(), gridItems));
        }

        double pct = totalActiveSeats == 0 ? 0.0 : Math.round((occupiedCount * 10000.0) / totalActiveSeats) / 100.0;
        return new SeatMapResponse(targetDate, shiftId, totalActiveSeats, occupiedCount, pct, floorGrids);
    }

    @Transactional(readOnly = true)
    public List<SeatDescriptor> findAvailableSeats(
            LocalDate startDate,
            LocalDate endDate,
            List<UUID> shiftIds,
            UUID excludeAllocationId
    ) {
        TenantPrincipal principal = TenantContextHolder.requireAuthenticated();
        UUID orgId = principal.organizationId();
        UUID branchId = principal.branchId();

        List<SeatDescriptor> branchSeats = seatRepository
                .findByOrganizationIdAndBranchIdOrderBySeatNumberAscSeatCodeAsc(orgId, branchId)
                .stream()
                .map(s -> new SeatDescriptor(s.getId(), s.getFloorId(), s.getSeatNumber(), s.getSeatCode(), s.isActive()))
                .toList();

        Map<UUID, ShiftWindow> shiftMap = new LinkedHashMap<>();
        for (Shift s : shiftRepository.findByOrganizationIdAndBranchIdOrderByStartTimeAsc(orgId, branchId)) {
            shiftMap.put(s.getId(), new ShiftWindow(s.getId(), s.getName(), s.getStartTime(), s.getEndTime(), s.isOvernight()));
        }

        List<ShiftWindow> targetWindows = shiftIds.stream()
                .map(id -> {
                    ShiftWindow w = shiftMap.get(id);
                    if (w == null) {
                        throw new ResourceNotFoundException("Shift not found: " + id);
                    }
                    return w;
                })
                .toList();

        List<ExistingAllocation> existing = seatAllocationRepository
                .findByOrganizationIdAndBranchIdAndCurrentTrue(orgId, branchId)
                .stream()
                .filter(a -> a.getSeatId() != null)
                .map(a -> {
                    ShiftWindow w = a.getShiftId() != null
                            ? shiftMap.get(a.getShiftId())
                            : (a.getCustomStartTime() != null && a.getCustomEndTime() != null
                            ? new ShiftWindow(null, "Custom", a.getCustomStartTime(), a.getCustomEndTime(), a.isEffectiveIsOvernight())
                            : null);
                    return new ExistingAllocation(
                            a.getId(), a.getSeatId(), a.getStudentId(), w, a.getStartDate(), a.getEndDate(), a.isCurrent());
                })
                .toList();

        return clashService.findAvailableSeats(
                branchSeats, existing, targetWindows, startDate, endDate, excludeAllocationId);
    }
}
