package com.librarysaas.service;

import com.librarysaas.config.AppRazorpayProperties;
import com.librarysaas.domain.entity.Branch;
import com.librarysaas.domain.entity.BranchFacilities;
import com.librarysaas.domain.entity.BranchMembership;
import com.librarysaas.domain.entity.FeedbackSubmission;
import com.librarysaas.domain.entity.Floor;
import com.librarysaas.domain.entity.Organization;
import com.librarysaas.domain.entity.SaasSubscriptionInvoice;
import com.librarysaas.domain.entity.Seat;
import com.librarysaas.domain.entity.Shift;
import com.librarysaas.domain.entity.User;
import com.librarysaas.domain.enums.BillingCycle;
import com.librarysaas.domain.enums.InvoiceStatus;
import com.librarysaas.domain.enums.MembershipRole;
import com.librarysaas.domain.enums.PaymentGateway;
import com.librarysaas.domain.enums.PlanTier;
import com.librarysaas.domain.enums.SeatBracket;
import com.librarysaas.domain.enums.StudentFormFieldRequirement;
import com.librarysaas.domain.enums.SubscriptionStatus;
import com.librarysaas.domain.service.PricingEntitlementService;
import com.librarysaas.domain.service.PricingEntitlementService.EntitlementContext;
import com.librarysaas.domain.service.PricingEntitlementService.PricingQuote;
import com.librarysaas.domain.util.UuidV7Generator;
import com.librarysaas.repository.BranchMembershipRepository;
import com.librarysaas.repository.BranchRepository;
import com.librarysaas.repository.FeedbackSubmissionRepository;
import com.librarysaas.repository.FloorRepository;
import com.librarysaas.repository.OrganizationRepository;
import com.librarysaas.repository.SaasSubscriptionInvoiceRepository;
import com.librarysaas.repository.SeatRepository;
import com.librarysaas.repository.ShiftRepository;
import com.librarysaas.repository.UserRepository;
import com.librarysaas.security.AuditLogService;
import com.librarysaas.security.PhoneNumberNormalizer;
import com.librarysaas.security.PrivateStorageService;
import com.librarysaas.security.PrivateStorageService.AssetCategory;
import com.librarysaas.security.PrivateStorageService.PresignedUrlResult;
import com.librarysaas.security.TenantContextHolder;
import com.librarysaas.security.TenantPrincipal;
import com.librarysaas.security.exception.ConflictException;
import com.librarysaas.security.exception.FeatureNotEntitledException;
import com.librarysaas.security.exception.ResourceNotFoundException;
import com.librarysaas.service.cache.DashboardCacheInvalidator;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.nio.charset.StandardCharsets;
import java.security.InvalidKeyException;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.Instant;
import java.time.LocalTime;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.HexFormat;
import java.util.List;
import java.util.Map;
import java.util.UUID;

@Service
@RequiredArgsConstructor
public class SettingsService {

    public record ProfileResponse(
            UUID userId,
            String name,
            String phone,
            String whatsappPhone,
            String email,
            UUID organizationId,
            String organizationName,
            PlanTier planTier,
            SeatBracket seatBracket,
            SubscriptionStatus subscriptionStatus,
            Instant trialEndsAt,
            int waMonthlyQuota,
            int waMonthlyUsed
    ) {
    }

    public record UpdateProfileRequest(String name, String whatsappPhone, String email, String organizationName) {
    }

    public record StaffAccessInviteRequest(
            String name,
            String phone,
            String email,
            MembershipRole role,
            UUID branchId,
            Map<String, Boolean> permissions
    ) {
    }

    public record CreateBranchRequest(
            String name,
            String address,
            String city,
            String state,
            String pincode,
            String contactPhone,
            String email,
            int bufferDays,
            BranchFacilities facilities,
            List<String> termsAndConditions
    ) {
    }

    public record CreateFloorRequest(String name, String prefix, int sortOrder) {
    }

    public record BulkGenerateSeatsRequest(UUID floorId, String prefix, int startNumber, int endNumber) {
    }

    public record BulkGenerateSeatsResult(int createdCount, SeatBracket newBracket, boolean bracketChanged) {
    }

    public record ShiftUpsertRequest(
            String name,
            LocalTime startTime,
            LocalTime endTime,
            boolean overnight,
            BigDecimal defaultFee,
            boolean active
    ) {
    }

    public record CheckoutSessionResponse(
            UUID invoiceId,
            String gatewayOrderId,
            String razorpayKeyId,
            BigDecimal subtotalInr,
            BigDecimal gstInr,
            BigDecimal totalInr,
            long amountPaise,
            PlanTier planTier,
            BillingCycle billingCycle,
            SeatBracket seatBracket
    ) {
    }

    private final UserRepository userRepository;
    private final OrganizationRepository organizationRepository;
    private final BranchRepository branchRepository;
    private final BranchMembershipRepository branchMembershipRepository;
    private final FloorRepository floorRepository;
    private final SeatRepository seatRepository;
    private final ShiftRepository shiftRepository;
    private final FeedbackSubmissionRepository feedbackRepository;
    private final SaasSubscriptionInvoiceRepository invoiceRepository;
    private final PricingEntitlementService pricingEntitlementService;
    private final PrivateStorageService privateStorageService;
    private final AuditLogService auditLogService;
    private final DashboardCacheInvalidator cacheInvalidator;
    private final AppRazorpayProperties razorpayProperties;

    @Transactional(readOnly = true)
    public ProfileResponse getProfile() {
        TenantPrincipal p = TenantContextHolder.requireAuthenticated();
        User user = userRepository.findById(p.userId())
                .orElseThrow(() -> new ResourceNotFoundException("User not found"));
        Organization org = organizationRepository.findById(p.organizationId())
                .orElseThrow(() -> new ResourceNotFoundException("Organization not found"));
        return new ProfileResponse(
                user.getId(), user.getName(), user.getPhone(), user.getWhatsappPhone(), user.getEmail(),
                org.getId(), org.getName(), org.getPlanTier(), org.getSeatBracket(),
                org.getSubscriptionStatus(), org.getTrialEndsAt(),
                org.getWaMonthlyQuota(), org.getWaMonthlyUsed()
        );
    }

    @Transactional
    public ProfileResponse updateProfile(UpdateProfileRequest req) {
        TenantPrincipal p = TenantContextHolder.requireAuthenticated();
        User user = userRepository.findById(p.userId())
                .orElseThrow(() -> new ResourceNotFoundException("User not found"));
        if (req.name() != null && !req.name().isBlank()) {
            user.setName(req.name().trim());
        }
        if (req.whatsappPhone() != null && !req.whatsappPhone().isBlank()) {
            user.setWhatsappPhone(PhoneNumberNormalizer.normalizeIndianMobile(req.whatsappPhone()));
        }
        if (req.email() != null) {
            user.setEmail(req.email().trim());
        }
        userRepository.save(user);

        if (req.organizationName() != null && !req.organizationName().isBlank()) {
            Organization org = organizationRepository.findById(p.organizationId())
                    .orElseThrow(() -> new ResourceNotFoundException("Organization not found"));
            org.setName(req.organizationName().trim());
            organizationRepository.save(org);
        }
        return getProfile();
    }

    @Transactional(readOnly = true)
    public List<BranchMembership> listStaffMemberships() {
        TenantPrincipal p = TenantContextHolder.requireAuthenticated();
        return branchMembershipRepository.findAll().stream()
                .filter(m -> p.organizationId().equals(m.getOrganizationId()))
                .toList();
    }

    @Transactional
    public BranchMembership inviteStaff(StaffAccessInviteRequest req) {
        TenantPrincipal p = TenantContextHolder.requireAuthenticated();
        Organization org = organizationRepository.findById(p.organizationId())
                .orElseThrow(() -> new ResourceNotFoundException("Organization not found"));
        int activeBranches = branchRepository.countByOrganizationIdAndActiveTrue(org.getId());
        int activeStaff = branchMembershipRepository.countByOrganizationIdAndActiveTrue(org.getId());
        EntitlementContext ctx = EntitlementContext.fromOrganization(org, activeBranches, activeStaff);
        if (!pricingEntitlementService.canAddStaffMember(ctx, Instant.now())) {
            throw new FeatureNotEntitledException(pricingEntitlementService.checkFeatureEntitlement(
                    ctx, com.librarysaas.domain.enums.FeatureKey.MULTI_STAFF, Instant.now()));
        }

        String phone = PhoneNumberNormalizer.normalizeIndianMobile(req.phone());
        User staffUser = TenantContextHolder.runBypassingRls(() ->
                userRepository.findByPhone(phone).orElseGet(() -> userRepository.save(User.builder()
                        .name(req.name().trim())
                        .phone(phone)
                        .whatsappPhone(phone)
                        .email(req.email())
                        .build())));

        UUID targetBranch = req.role() == MembershipRole.ORG_OWNER ? null
                : (req.branchId() != null ? req.branchId() : p.branchId());
        BranchMembership membership = BranchMembership.builder()
                .branchId(targetBranch)
                .userId(staffUser.getId())
                .role(req.role())
                .permissions(req.permissions() != null ? req.permissions() : Map.of())
                .active(true)
                .build();
        membership.setOrganizationId(org.getId());
        BranchMembership saved = branchMembershipRepository.save(membership);
        auditLogService.recordCurrentContext(
                "STAFF_ADDED", "BRANCH_MEMBERSHIP", saved.getId(),
                null, Map.of("userId", staffUser.getId().toString(), "role", req.role().name()));
        return saved;
    }

    @Transactional
    public BranchMembership updateStaffAccess(UUID membershipId, MembershipRole role, Map<String, Boolean> perms, boolean active) {
        TenantPrincipal p = TenantContextHolder.requireAuthenticated();
        BranchMembership m = branchMembershipRepository.findById(membershipId)
                .filter(bm -> p.organizationId().equals(bm.getOrganizationId()))
                .orElseThrow(() -> new ResourceNotFoundException("Membership not found: " + membershipId));
        m.setRole(role);
        m.setPermissions(perms != null ? perms : Map.of());
        m.setActive(active);
        return branchMembershipRepository.save(m);
    }

    @Transactional(readOnly = true)
    public List<Branch> listBranches() {
        return branchRepository.findByOrganizationIdOrderByCreatedAtAsc(
                TenantContextHolder.requireAuthenticated().organizationId());
    }

    @Transactional
    public Branch createBranch(CreateBranchRequest req) {
        TenantPrincipal p = TenantContextHolder.requireAuthenticated();
        Organization org = organizationRepository.findById(p.organizationId())
                .orElseThrow(() -> new ResourceNotFoundException("Organization not found"));
        int activeBranches = branchRepository.countByOrganizationIdAndActiveTrue(org.getId());
        int activeStaff = branchMembershipRepository.countByOrganizationIdAndActiveTrue(org.getId());
        EntitlementContext ctx = EntitlementContext.fromOrganization(org, activeBranches, activeStaff);
        if (!pricingEntitlementService.canAddBranch(ctx, Instant.now())) {
            throw new FeatureNotEntitledException(pricingEntitlementService.checkFeatureEntitlement(
                    ctx, com.librarysaas.domain.enums.FeatureKey.MULTI_BRANCH, Instant.now()));
        }

        Branch branch = Branch.builder()
                .name(req.name().trim())
                .address(req.address().trim())
                .city(req.city().trim())
                .state(req.state().trim())
                .pincode(req.pincode().trim())
                .contactPhone(PhoneNumberNormalizer.normalizeIndianMobile(req.contactPhone()))
                .email(req.email())
                .bufferDays(Math.max(req.bufferDays(), 0))
                .facilities(req.facilities() != null ? req.facilities() : BranchFacilities.defaults())
                .termsAndConditions(req.termsAndConditions() != null ? req.termsAndConditions() : List.of())
                .qrRegistrationSlug("lib-" + UuidV7Generator.nextUuid().toString().substring(0, 12))
                .active(true)
                .build();
        branch.setOrganizationId(org.getId());
        Branch saved = branchRepository.save(branch);
        auditLogService.recordCurrentContext(
                "BRANCH_CREATED", "BRANCH", saved.getId(),
                null, Map.of("name", saved.getName(), "slug", saved.getQrRegistrationSlug()));
        return saved;
    }

    @Transactional
    public Branch updateCurrentBranch(CreateBranchRequest req) {
        TenantPrincipal p = TenantContextHolder.requireAuthenticated();
        Branch branch = branchRepository.findByIdAndOrganizationId(p.branchId(), p.organizationId())
                .orElseThrow(() -> new ResourceNotFoundException("Branch not found"));
        branch.setName(req.name().trim());
        branch.setAddress(req.address().trim());
        branch.setCity(req.city().trim());
        branch.setState(req.state().trim());
        branch.setPincode(req.pincode().trim());
        branch.setContactPhone(PhoneNumberNormalizer.normalizeIndianMobile(req.contactPhone()));
        branch.setEmail(req.email());
        branch.setBufferDays(Math.max(req.bufferDays(), 0));
        if (req.facilities() != null) {
            branch.setFacilities(req.facilities());
        }
        if (req.termsAndConditions() != null) {
            branch.setTermsAndConditions(req.termsAndConditions());
        }
        Branch saved = branchRepository.save(branch);
        cacheInvalidator.invalidateBranch(p.organizationId(), p.branchId());
        return saved;
    }

    @Transactional
    public Floor createFloor(CreateFloorRequest req) {
        TenantPrincipal p = TenantContextHolder.requireAuthenticated();
        String prefix = req.prefix().trim().toUpperCase();
        if (floorRepository.existsByBranchIdAndPrefix(p.branchId(), prefix)) {
            throw new ConflictException("Floor prefix already exists in branch: " + prefix);
        }
        Floor floor = Floor.builder()
                .name(req.name().trim())
                .prefix(prefix)
                .sortOrder(req.sortOrder())
                .build();
        floor.setOrganizationId(p.organizationId());
        floor.setBranchId(p.branchId());
        return floorRepository.save(floor);
    }

    @Transactional
    public BulkGenerateSeatsResult bulkGenerateSeats(BulkGenerateSeatsRequest req) {
        TenantPrincipal p = TenantContextHolder.requireAuthenticated();
        if (req.endNumber() < req.startNumber() || req.startNumber() <= 0 || (req.endNumber() - req.startNumber() + 1) > 1000) {
            throw new IllegalArgumentException("Seat range must be positive and at most 1000 seats per batch");
        }
        Floor floor = floorRepository.findByIdAndOrganizationIdAndBranchId(req.floorId(), p.organizationId(), p.branchId())
                .orElseThrow(() -> new ResourceNotFoundException("Floor not found: " + req.floorId()));
        String prefix = (req.prefix() != null && !req.prefix().isBlank())
                ? req.prefix().trim().toUpperCase()
                : floor.getPrefix();

        List<Seat> toSave = new ArrayList<>();
        for (int num = req.startNumber(); num <= req.endNumber(); num++) {
            String code = prefix + "-" + num;
            if (!seatRepository.existsByBranchIdAndSeatCode(p.branchId(), code)) {
                Seat seat = Seat.builder()
                        .floorId(floor.getId())
                        .seatNumber(num)
                        .seatCode(code)
                        .active(true)
                        .build();
                seat.setOrganizationId(p.organizationId());
                seat.setBranchId(p.branchId());
                toSave.add(seat);
            }
        }
        seatRepository.saveAll(toSave);
        seatRepository.flush();

        int totalOrgSeats = seatRepository.countByOrganizationIdAndActiveTrue(p.organizationId());
        Organization org = organizationRepository.findById(p.organizationId())
                .orElseThrow(() -> new ResourceNotFoundException("Organization not found"));
        SeatBracket previousBracket = org.getSeatBracket();
        SeatBracket newBracket = pricingEntitlementService.resolveSeatBracket(totalOrgSeats);
        boolean changed = newBracket != previousBracket;
        if (changed) {
            org.setSeatBracket(newBracket);
            organizationRepository.save(org);
        }
        cacheInvalidator.invalidateBranch(p.organizationId(), p.branchId());
        return new BulkGenerateSeatsResult(toSave.size(), newBracket, changed);
    }

    @Transactional(readOnly = true)
    public List<Shift> listShifts() {
        TenantPrincipal p = TenantContextHolder.requireAuthenticated();
        return shiftRepository.findByOrganizationIdAndBranchIdOrderByStartTimeAsc(p.organizationId(), p.branchId());
    }

    @Transactional
    public Shift createShift(ShiftUpsertRequest req) {
        TenantPrincipal p = TenantContextHolder.requireAuthenticated();
        Shift shift = Shift.builder()
                .name(req.name().trim())
                .startTime(req.startTime())
                .endTime(req.endTime())
                .overnight(req.overnight())
                .defaultFee(req.defaultFee())
                .active(req.active())
                .build();
        shift.setOrganizationId(p.organizationId());
        shift.setBranchId(p.branchId());
        return shiftRepository.save(shift);
    }

    @Transactional
    public Shift updateShift(UUID shiftId, ShiftUpsertRequest req) {
        TenantPrincipal p = TenantContextHolder.requireAuthenticated();
        Shift shift = shiftRepository.findByIdAndOrganizationIdAndBranchId(shiftId, p.organizationId(), p.branchId())
                .orElseThrow(() -> new ResourceNotFoundException("Shift not found: " + shiftId));
        shift.setName(req.name().trim());
        shift.setStartTime(req.startTime());
        shift.setEndTime(req.endTime());
        shift.setOvernight(req.overnight());
        shift.setDefaultFee(req.defaultFee());
        shift.setActive(req.active());
        return shiftRepository.save(shift);
    }

    @Transactional(readOnly = true)
    public Map<String, StudentFormFieldRequirement> getStudentFormConfig() {
        TenantPrincipal p = TenantContextHolder.requireAuthenticated();
        Branch branch = branchRepository.findByIdAndOrganizationId(p.branchId(), p.organizationId())
                .orElseThrow(() -> new ResourceNotFoundException("Branch not found"));
        return branch.getStudentFormConfig();
    }

    @Transactional
    public Map<String, StudentFormFieldRequirement> updateStudentFormConfig(
            Map<String, StudentFormFieldRequirement> config
    ) {
        TenantPrincipal p = TenantContextHolder.requireAuthenticated();
        Branch branch = branchRepository.findByIdAndOrganizationId(p.branchId(), p.organizationId())
                .orElseThrow(() -> new ResourceNotFoundException("Branch not found"));
        branch.setStudentFormConfig(config);
        return branchRepository.save(branch).getStudentFormConfig();
    }

    @Transactional
    public PresignedUrlResult presignBranchAssetUpload(
            AssetCategory category,
            String contentType,
            String fileExtension,
            String confirmObjectKey
    ) {
        TenantPrincipal p = TenantContextHolder.requireAuthenticated();
        if (confirmObjectKey != null && !confirmObjectKey.isBlank()) {
            privateStorageService.assertKeyBelongsToTenant(confirmObjectKey, p.organizationId(), p.branchId());
            Branch branch = branchRepository.findByIdAndOrganizationId(p.branchId(), p.organizationId())
                    .orElseThrow(() -> new ResourceNotFoundException("Branch not found"));
            if (category == AssetCategory.BRANCH_LOGO) {
                branch.setLogoKey(confirmObjectKey);
            } else if (category == AssetCategory.BRANCH_SIGNATURE) {
                branch.setSignatureKey(confirmObjectKey);
            }
            branchRepository.save(branch);
            return privateStorageService.generateDownloadUrl(p.organizationId(), p.branchId(), confirmObjectKey);
        }
        return privateStorageService.generateUploadUrl(
                p.organizationId(), p.branchId(), category, contentType, fileExtension);
    }

    @Transactional
    public Branch updateTermsAndConditions(List<String> terms) {
        TenantPrincipal p = TenantContextHolder.requireAuthenticated();
        Branch branch = branchRepository.findByIdAndOrganizationId(p.branchId(), p.organizationId())
                .orElseThrow(() -> new ResourceNotFoundException("Branch not found"));
        branch.setTermsAndConditions(terms != null ? terms : List.of());
        return branchRepository.save(branch);
    }

    @Transactional
    public FeedbackSubmission submitFeedback(int rating, String category, String message) {
        TenantPrincipal p = TenantContextHolder.requireAuthenticated();
        FeedbackSubmission submission = FeedbackSubmission.builder()
                .branchId(p.branchId())
                .userId(p.userId())
                .rating(rating)
                .category(category.trim())
                .message(message.trim())
                .build();
        submission.setOrganizationId(p.organizationId());
        return feedbackRepository.save(submission);
    }

    @Transactional(readOnly = true)
    public PricingQuote getSubscriptionQuote(PlanTier tier, BillingCycle cycle) {
        TenantPrincipal p = TenantContextHolder.requireAuthenticated();
        int totalSeats = Math.max(1, seatRepository.countByOrganizationIdAndActiveTrue(p.organizationId()));
        return pricingEntitlementService.calculatePricingQuote(tier, cycle, totalSeats);
    }

    @Transactional
    public CheckoutSessionResponse createSubscriptionCheckout(PlanTier tier, BillingCycle cycle) {
        TenantPrincipal p = TenantContextHolder.requireAuthenticated();
        if (tier == PlanTier.TRIAL) {
            throw new IllegalArgumentException("Cannot purchase TRIAL tier");
        }
        int totalSeats = Math.max(1, seatRepository.countByOrganizationIdAndActiveTrue(p.organizationId()));
        PricingQuote quote = pricingEntitlementService.calculatePricingQuote(tier, cycle, totalSeats);
        BigDecimal subtotal = quote.amountInr();
        BigDecimal gst = subtotal.multiply(razorpayProperties.getGstRate()).setScale(2, RoundingMode.HALF_UP);
        BigDecimal total = subtotal.add(gst);
        long amountPaise = total.multiply(BigDecimal.valueOf(100)).longValueExact();

        Instant now = Instant.now();
        Instant periodEnd = cycle == BillingCycle.YEARLY
                ? now.plus(365, ChronoUnit.DAYS)
                : now.plus(30, ChronoUnit.DAYS);
        String orderId = "order_" + UuidV7Generator.nextUuid().toString().replace("-", "").substring(0, 14);

        SaasSubscriptionInvoice invoice = SaasSubscriptionInvoice.builder()
                .planTier(tier)
                .billingCycle(cycle)
                .seatBracket(quote.seatBracket())
                .seatCountSnapshot(totalSeats)
                .amountInr(subtotal)
                .gstInr(gst)
                .totalInr(total)
                .gateway(PaymentGateway.RAZORPAY)
                .gatewayOrderId(orderId)
                .periodStart(now)
                .periodEnd(periodEnd)
                .status(InvoiceStatus.PENDING)
                .build();
        invoice.setOrganizationId(p.organizationId());
        invoice = invoiceRepository.save(invoice);

        return new CheckoutSessionResponse(
                invoice.getId(),
                orderId,
                razorpayProperties.getKeyId(),
                subtotal,
                gst,
                total,
                amountPaise,
                tier,
                cycle,
                quote.seatBracket()
        );
    }

    @Transactional(readOnly = true)
    public List<SaasSubscriptionInvoice> listInvoices() {
        return invoiceRepository.findByOrganizationIdOrderByCreatedAtDesc(
                TenantContextHolder.requireAuthenticated().organizationId());
    }

    public boolean verifyRazorpaySignature(byte[] rawPayload, String signatureHeader) {
        String secret = razorpayProperties.getWebhookSecret();
        if (secret == null || secret.isBlank() || signatureHeader == null || signatureHeader.isBlank()) {
            return false;
        }
        try {
            Mac mac = Mac.getInstance("HmacSHA256");
            mac.init(new SecretKeySpec(secret.getBytes(StandardCharsets.UTF_8), "HmacSHA256"));
            String expectedHex = HexFormat.of().formatHex(mac.doFinal(rawPayload));
            return MessageDigest.isEqual(
                    expectedHex.getBytes(StandardCharsets.UTF_8),
                    signatureHeader.trim().getBytes(StandardCharsets.UTF_8)
            );
        } catch (NoSuchAlgorithmException | InvalidKeyException ex) {
            throw new IllegalStateException("Failed to verify Razorpay signature", ex);
        }
    }

    @Transactional
    public void handleRazorpayPaymentCaptured(String orderId, String paymentId) {
        TenantContextHolder.runBypassingRls(() -> {
            SaasSubscriptionInvoice invoice = invoiceRepository.findByGatewayOrderId(orderId)
                    .orElseThrow(() -> new ResourceNotFoundException("Subscription invoice not found for order: " + orderId));
            if (invoice.getStatus() == InvoiceStatus.PAID) {
                return null;
            }
            invoice.setStatus(InvoiceStatus.PAID);
            invoice.setGatewayPaymentId(paymentId);
            invoiceRepository.save(invoice);

            Organization org = organizationRepository.findById(invoice.getOrganizationId())
                    .orElseThrow(() -> new ResourceNotFoundException("Organization not found"));
            PricingQuote quote = pricingEntitlementService.calculatePricingQuote(
                    invoice.getPlanTier(), invoice.getBillingCycle(), invoice.getSeatCountSnapshot());
            org.setPlanTier(invoice.getPlanTier());
            org.setBillingCycle(invoice.getBillingCycle());
            org.setSeatBracket(quote.seatBracket());
            org.setSubscriptionStatus(SubscriptionStatus.ACTIVE);
            org.setCurrentPeriodStart(invoice.getPeriodStart());
            org.setCurrentPeriodEnd(invoice.getPeriodEnd());
            org.setWaMonthlyQuota(quote.waMonthlyQuota());
            org.setWaMonthlyUsed(0);
            organizationRepository.save(org);
            return null;
        });
    }
}
