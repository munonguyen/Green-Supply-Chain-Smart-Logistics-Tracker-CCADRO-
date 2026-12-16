package com.ccadro.payment.observability;

import java.util.*;

import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

import com.ccadro.pagination.PageEnvelope;
import com.ccadro.security.ServiceActor;
import com.ccadro.security.ServicePermissions;

import lombok.AccessLevel;
import lombok.RequiredArgsConstructor;
import lombok.experimental.FieldDefaults;

@RestController
@RequiredArgsConstructor
@RequestMapping("/api/v1/payments")
@PreAuthorize(ServicePermissions.ADMIN)
@FieldDefaults(level = AccessLevel.PRIVATE, makeFinal = true)
public class PaymentJourneyController {
    PaymentJourneyApplicationService application;

    @GetMapping("/{code}/journey")
    @PreAuthorize(ServicePermissions.CUSTOMER_OPERATIONS)
    public PageEnvelope<Map<String, Object>> journey(
            @PathVariable String code, @AuthenticationPrincipal ServiceActor caller) {
        return PageEnvelope.of(application.journey(code, caller));
    }
}
