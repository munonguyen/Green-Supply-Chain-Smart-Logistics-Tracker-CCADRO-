package com.ccadro.notification.controller;

import java.util.*;

import jakarta.validation.Valid;

import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

import com.ccadro.notification.dto.request.PaymentEvidenceRequest;
import com.ccadro.notification.service.PaymentEvidenceInbox;
import com.ccadro.security.ServicePermissions;

import lombok.AccessLevel;
import lombok.experimental.FieldDefaults;

@RestController
@RequestMapping("/internal/payment-evidence")
@PreAuthorize(ServicePermissions.ADMIN)
@lombok.RequiredArgsConstructor
@FieldDefaults(level = AccessLevel.PRIVATE, makeFinal = true)
public class PaymentEvidenceController {
    PaymentEvidenceInbox inbox;

    @PutMapping("/{id}")
    @PreAuthorize(ServicePermissions.INTERNAL)
    public Map<String, Object> accept(@PathVariable UUID id, @Valid @RequestBody PaymentEvidenceRequest r) {
        return inbox.accept(id, r);
    }

    @PostMapping("/{id}/retry")
    @PreAuthorize(ServicePermissions.INTERNAL)
    public void retry(@PathVariable UUID id) {
        inbox.retry(id);
    }

    @GetMapping("/{id}")
    @PreAuthorize(ServicePermissions.INTERNAL)
    public Map<String, Object> status(@PathVariable UUID id) {
        return inbox.status(id);
    }
}
