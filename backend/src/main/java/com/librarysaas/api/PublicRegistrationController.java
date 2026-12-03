package com.librarysaas.api;

import com.librarysaas.domain.enums.Gender;
import com.librarysaas.service.PublicPortalService;
import com.librarysaas.service.PublicPortalService.PublicBranchInfoResponse;
import com.librarysaas.service.PublicPortalService.PublicRegistrationRequest;
import com.librarysaas.service.PublicPortalService.PublicRegistrationResponse;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.time.LocalDate;
import java.util.UUID;

@RestController
@RequestMapping("/api/v1/public/register")
@RequiredArgsConstructor
public class PublicRegistrationController {

    private final PublicPortalService publicPortalService;

    public record PublicRegisterPayload(
            @NotBlank String name,
            @NotBlank String phone,
            String whatsappPhone,
            @NotNull Gender gender,
            LocalDate dob,
            String email,
            String fatherName,
            String emergencyContact,
            String address,
            String qualification,
            String examGoal,
            String aadhaarNumber,
            UUID preferredShiftId,
            String remarks
    ) {
    }

    @GetMapping("/{slug}")
    public ResponseEntity<PublicBranchInfoResponse> getBranchInfo(@PathVariable String slug) {
        return ResponseEntity.ok(publicPortalService.getPublicBranchInfo(slug));
    }

    @PostMapping("/{slug}")
    public ResponseEntity<PublicRegistrationResponse> submitRegistration(
            @PathVariable String slug,
            @Valid @RequestBody PublicRegisterPayload body
    ) {
        PublicRegistrationResponse res = publicPortalService.submitPublicRegistration(slug,
                new PublicRegistrationRequest(
                        body.name(), body.phone(), body.whatsappPhone(), body.gender(),
                        body.dob(), body.email(), body.fatherName(), body.emergencyContact(),
                        body.address(), body.qualification(), body.examGoal(),
                        body.aadhaarNumber(), body.preferredShiftId(), body.remarks()
                ));
        return ResponseEntity.status(HttpStatus.CREATED).body(res);
    }
}
