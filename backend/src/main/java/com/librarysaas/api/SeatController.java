package com.librarysaas.api;

import com.librarysaas.domain.service.SeatAllocationClashService.SeatDescriptor;
import com.librarysaas.security.annotation.RequiresPermission;
import com.librarysaas.service.SeatMapService;
import com.librarysaas.service.SeatMapService.SeatMapResponse;
import lombok.RequiredArgsConstructor;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

@RestController
@RequestMapping("/api/v1/seats")
@RequiredArgsConstructor
public class SeatController {

    private final SeatMapService seatMapService;

    @GetMapping("/map")
    @RequiresPermission("ALLOCATION_ASSIGN_OR_SHIFT")
    public ResponseEntity<SeatMapResponse> getSeatMap(
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate date,
            @RequestParam(required = false) UUID shiftId
    ) {
        return ResponseEntity.ok(seatMapService.getSeatMap(date, shiftId));
    }

    @GetMapping("/available")
    @RequiresPermission("ALLOCATION_ASSIGN_OR_SHIFT")
    public ResponseEntity<List<SeatDescriptor>> getAvailableSeats(
            @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate startDate,
            @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate endDate,
            @RequestParam List<UUID> shiftIds,
            @RequestParam(required = false) UUID excludeAllocationId
    ) {
        return ResponseEntity.ok(seatMapService.findAvailableSeats(
                startDate, endDate, shiftIds, excludeAllocationId));
    }
}
