package com.librarysaas.api;

import com.librarysaas.domain.entity.InAppAnnouncement;
import com.librarysaas.domain.enums.WaTemplateCategory;
import com.librarysaas.security.annotation.RequiresFeature;
import com.librarysaas.security.annotation.RequiresPermission;
import com.librarysaas.service.MessageService;
import com.librarysaas.service.MessageService.AnnouncementRequest;
import com.librarysaas.service.MessageService.MessagesOverviewResponse;
import com.librarysaas.service.MessageService.WhatsAppUtilityDispatchRequest;
import com.librarysaas.service.whatsapp.WhatsAppCloudApiService.DispatchResult;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.UUID;

@RestController
@RequestMapping("/api/v1/messages")
@RequiredArgsConstructor
public class MessageController {

    private final MessageService messageService;

    public record PublishAnnouncementPayload(
            @NotBlank String audienceSegment,
            UUID targetShiftId,
            @NotBlank String title,
            @NotBlank String body
    ) {
    }

    public record SendUtilityReminderPayload(
            @NotNull UUID studentId,
            @NotNull WaTemplateCategory templateCategory,
            String languageCode
    ) {
    }

    @GetMapping
    @RequiresPermission("STUDENT_UPDATE")
    public ResponseEntity<MessagesOverviewResponse> getMessagesOverview() {
        return ResponseEntity.ok(messageService.getMessagesOverview());
    }

    @PostMapping("/announcement")
    @RequiresPermission("STUDENT_UPDATE")
    public ResponseEntity<InAppAnnouncement> publishInAppAnnouncement(
            @Valid @RequestBody PublishAnnouncementPayload body
    ) {
        InAppAnnouncement saved = messageService.publishInAppAnnouncement(new AnnouncementRequest(
                body.audienceSegment(), body.targetShiftId(), body.title(), body.body()));
        return ResponseEntity.status(HttpStatus.CREATED).body(saved);
    }

    @PostMapping("/whatsapp-due")
    @RequiresPermission("PAYMENT_RECORD")
    @RequiresFeature("WHATSAPP_DUE")
    public ResponseEntity<DispatchResult> sendDueNotice(@Valid @RequestBody SendUtilityReminderPayload body) {
        return ResponseEntity.ok(messageService.sendUtilityReminder(
                new WhatsAppUtilityDispatchRequest(body.studentId(), WaTemplateCategory.UTILITY_DUE, body.languageCode())));
    }

    @PostMapping("/whatsapp-expiry")
    @RequiresPermission("STUDENT_UPDATE")
    @RequiresFeature("WHATSAPP_EXPIRY")
    public ResponseEntity<DispatchResult> sendExpiryReminder(@Valid @RequestBody SendUtilityReminderPayload body) {
        return ResponseEntity.ok(messageService.sendUtilityReminder(
                new WhatsAppUtilityDispatchRequest(body.studentId(), WaTemplateCategory.UTILITY_EXPIRY, body.languageCode())));
    }
}
