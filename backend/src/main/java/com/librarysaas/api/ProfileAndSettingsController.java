package com.librarysaas.api;

import com.librarysaas.domain.entity.Branch;
import com.librarysaas.domain.entity.BranchFacilities;
import com.librarysaas.domain.entity.BranchMembership;
import com.librarysaas.domain.entity.FeedbackSubmission;
import com.librarysaas.domain.entity.Floor;
import com.librarysaas.domain.entity.SaasSubscriptionInvoice;
import com.librarysaas.domain.entity.Shift;
import com.librarysaas.domain.enums.BillingCycle;
import com.librarysaas.domain.enums.MembershipRole;
import com.librarysaas.domain.enums.PlanTier;
import com.librarysaas.domain.enums.StudentFormFieldRequirement;
import com.librarysaas.domain.service.PricingEntitlementService.PricingQuote;
import com.librarysaas.security.PrivateStorageService.AssetCategory;
import com.librarysaas.security.PrivateStorageService.PresignedUrlResult;
import com.librarysaas.security.annotation.RequiresPermission;
import com.librarysaas.service.SettingsService;
import com.librarysaas.service.SettingsService.BulkGenerateSeatsRequest;
import com.librarysaas.service.SettingsService.BulkGenerateSeatsResult;
import com.librarysaas.service.SettingsService.CheckoutSessionResponse;
import com.librarysaas.service.SettingsService.CreateBranchRequest;
import com.librarysaas.service.SettingsService.CreateFloorRequest;
import com.librarysaas.service.SettingsService.ProfileResponse;
import com.librarysaas.service.SettingsService.ShiftUpsertRequest;
import com.librarysaas.service.SettingsService.StaffAccessInviteRequest;
import com.librarysaas.service.SettingsService.UpdateProfileRequest;
import jakarta.validation.Valid;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.math.BigDecimal;
import java.time.LocalTime;
import java.util.List;
import java.util.Map;
import java.util.UUID;

@RestController
@RequestMapping("/api/v1")
@RequiredArgsConstructor
public class ProfileAndSettingsController {

    private final SettingsService settingsService;

    public record UpdateProfilePayload(String name, String whatsappPhone, String email, String organizationName) {
    }

    public record StaffInvitePayload(
            @NotBlank String name,
            @NotBlank String phone,
            String email,
            @NotNull MembershipRole role,
            UUID branchId,
            Map<String, Boolean> permissions
    ) {
    }

    public record UpdateAccessPayload(
            @NotNull MembershipRole role,
            Map<String, Boolean> permissions,
            boolean active
    ) {
    }

    public record BranchPayload(
            @NotBlank String name,
            @NotBlank String address,
            @NotBlank String city,
            @NotBlank String state,
            @NotBlank String pincode,
            @NotBlank String contactPhone,
            String email,
            @Min(0) int bufferDays,
            BranchFacilities facilities,
            List<String> termsAndConditions
    ) {
    }

    public record FloorPayload(@NotBlank String name, @NotBlank String prefix, int sortOrder) {
    }

    public record BulkSeatsPayload(@NotNull UUID floorId, String prefix, @Min(1) int startNumber, @Min(1) int endNumber) {
    }

    public record ShiftPayload(
            @NotBlank String name,
            @NotNull LocalTime startTime,
            @NotNull LocalTime endTime,
            boolean overnight,
            @NotNull @DecimalMin("0.00") BigDecimal defaultFee,
            boolean active
    ) {
    }

    public record AssetPresignPayload(
            @NotNull AssetCategory category,
            String contentType,
            String fileExtension,
            String confirmObjectKey
    ) {
    }

    public record TermsPayload(@NotNull List<String> terms) {
    }

    public record FeedbackPayload(@Min(1) @Max(5) int rating, @NotBlank String category, @NotBlank String message) {
    }

    public record CheckoutPayload(@NotNull PlanTier planTier, @NotNull BillingCycle billingCycle) {
    }

    @GetMapping("/profile")
    public ResponseEntity<ProfileResponse> getProfile() {
        return ResponseEntity.ok(settingsService.getProfile());
    }

    @PutMapping("/profile")
    public ResponseEntity<ProfileResponse> updateProfile(@Valid @RequestBody UpdateProfilePayload body) {
        return ResponseEntity.ok(settingsService.updateProfile(new UpdateProfileRequest(
                body.name(), body.whatsappPhone(), body.email(), body.organizationName())));
    }

    @GetMapping("/settings/access")
    @RequiresPermission("ORG_MANAGE_STAFF")
    public ResponseEntity<List<BranchMembership>> listAccess() {
        return ResponseEntity.ok(settingsService.listStaffMemberships());
    }

    @PostMapping("/settings/access")
    @RequiresPermission("ORG_MANAGE_STAFF")
    public ResponseEntity<BranchMembership> inviteStaff(@Valid @RequestBody StaffInvitePayload body) {
        BranchMembership saved = settingsService.inviteStaff(new StaffAccessInviteRequest(
                body.name(), body.phone(), body.email(), body.role(), body.branchId(), body.permissions()));
        return ResponseEntity.status(HttpStatus.CREATED).body(saved);
    }

    @PatchMapping("/settings/access/{membershipId}")
    @RequiresPermission("ORG_MANAGE_STAFF")
    public ResponseEntity<BranchMembership> updateAccess(
            @PathVariable UUID membershipId,
            @Valid @RequestBody UpdateAccessPayload body
    ) {
        return ResponseEntity.ok(settingsService.updateStaffAccess(
                membershipId, body.role(), body.permissions(), body.active()));
    }

    @GetMapping("/settings/branches")
    @RequiresPermission("BRANCH_SETTINGS_UPDATE")
    public ResponseEntity<List<Branch>> listBranches() {
        return ResponseEntity.ok(settingsService.listBranches());
    }

    @PostMapping("/settings/branches")
    @RequiresPermission("ORG_MANAGE_BRANCHES")
    public ResponseEntity<Branch> createBranch(@Valid @RequestBody BranchPayload body) {
        Branch created = settingsService.createBranch(new CreateBranchRequest(
                body.name(), body.address(), body.city(), body.state(), body.pincode(),
                body.contactPhone(), body.email(), body.bufferDays(),
                body.facilities(), body.termsAndConditions()));
        return ResponseEntity.status(HttpStatus.CREATED).body(created);
    }

    @PutMapping("/settings/branches/current")
    @RequiresPermission("BRANCH_SETTINGS_UPDATE")
    public ResponseEntity<Branch> updateCurrentBranch(@Valid @RequestBody BranchPayload body) {
        return ResponseEntity.ok(settingsService.updateCurrentBranch(new CreateBranchRequest(
                body.name(), body.address(), body.city(), body.state(), body.pincode(),
                body.contactPhone(), body.email(), body.bufferDays(),
                body.facilities(), body.termsAndConditions())));
    }

    @PostMapping("/settings/branches/floors")
    @RequiresPermission("SEAT_LAYOUT_MANAGE")
    public ResponseEntity<Floor> createFloor(@Valid @RequestBody FloorPayload body) {
        return ResponseEntity.status(HttpStatus.CREATED).body(settingsService.createFloor(
                new CreateFloorRequest(body.name(), body.prefix(), body.sortOrder())));
    }

    @PostMapping("/settings/branches/seats/bulk")
    @RequiresPermission("SEAT_LAYOUT_MANAGE")
    public ResponseEntity<BulkGenerateSeatsResult> bulkGenerateSeats(@Valid @RequestBody BulkSeatsPayload body) {
        return ResponseEntity.status(HttpStatus.CREATED).body(settingsService.bulkGenerateSeats(
                new BulkGenerateSeatsRequest(body.floorId(), body.prefix(), body.startNumber(), body.endNumber())));
    }

    @GetMapping("/settings/shifts")
    @RequiresPermission("SHIFT_MANAGE")
    public ResponseEntity<List<Shift>> listShifts() {
        return ResponseEntity.ok(settingsService.listShifts());
    }

    @PostMapping("/settings/shifts")
    @RequiresPermission("SHIFT_MANAGE")
    public ResponseEntity<Shift> createShift(@Valid @RequestBody ShiftPayload body) {
        return ResponseEntity.status(HttpStatus.CREATED).body(settingsService.createShift(
                new ShiftUpsertRequest(body.name(), body.startTime(), body.endTime(),
                        body.overnight(), body.defaultFee(), body.active())));
    }

    @PutMapping("/settings/shifts/{shiftId}")
    @RequiresPermission("SHIFT_MANAGE")
    public ResponseEntity<Shift> updateShift(
            @PathVariable UUID shiftId,
            @Valid @RequestBody ShiftPayload body
    ) {
        return ResponseEntity.ok(settingsService.updateShift(shiftId,
                new ShiftUpsertRequest(body.name(), body.startTime(), body.endTime(),
                        body.overnight(), body.defaultFee(), body.active())));
    }

    @GetMapping("/settings/student-form")
    @RequiresPermission("BRANCH_SETTINGS_UPDATE")
    public ResponseEntity<Map<String, StudentFormFieldRequirement>> getStudentFormConfig() {
        return ResponseEntity.ok(settingsService.getStudentFormConfig());
    }

    @PutMapping("/settings/student-form")
    @RequiresPermission("BRANCH_SETTINGS_UPDATE")
    public ResponseEntity<Map<String, StudentFormFieldRequirement>> updateStudentFormConfig(
            @RequestBody Map<String, StudentFormFieldRequirement> config
    ) {
        return ResponseEntity.ok(settingsService.updateStudentFormConfig(config));
    }

    @PostMapping("/settings/assets/presign")
    @RequiresPermission("BRANCH_SETTINGS_UPDATE")
    public ResponseEntity<PresignedUrlResult> presignAsset(@Valid @RequestBody AssetPresignPayload body) {
        return ResponseEntity.ok(settingsService.presignBranchAssetUpload(
                body.category(), body.contentType(), body.fileExtension(), body.confirmObjectKey()));
    }

    @PutMapping("/settings/terms")
    @RequiresPermission("BRANCH_SETTINGS_UPDATE")
    public ResponseEntity<Branch> updateTerms(@Valid @RequestBody TermsPayload body) {
        return ResponseEntity.ok(settingsService.updateTermsAndConditions(body.terms()));
    }

    @PostMapping("/settings/feedback")
    public ResponseEntity<FeedbackSubmission> submitFeedback(@Valid @RequestBody FeedbackPayload body) {
        return ResponseEntity.status(HttpStatus.CREATED).body(
                settingsService.submitFeedback(body.rating(), body.category(), body.message()));
    }

    @GetMapping("/settings/subscription/quote")
    @RequiresPermission("ORG_MANAGE_BILLING")
    public ResponseEntity<PricingQuote> getQuote(
            @RequestParam PlanTier planTier,
            @RequestParam BillingCycle billingCycle
    ) {
        return ResponseEntity.ok(settingsService.getSubscriptionQuote(planTier, billingCycle));
    }

    @PostMapping("/settings/subscription/checkout")
    @RequiresPermission("ORG_MANAGE_BILLING")
    public ResponseEntity<CheckoutSessionResponse> checkout(@Valid @RequestBody CheckoutPayload body) {
        return ResponseEntity.ok(settingsService.createSubscriptionCheckout(body.planTier(), body.billingCycle()));
    }

    @GetMapping("/settings/subscription/invoices")
    @RequiresPermission("ORG_MANAGE_BILLING")
    public ResponseEntity<List<SaasSubscriptionInvoice>> listInvoices() {
        return ResponseEntity.ok(settingsService.listInvoices());
    }
}
