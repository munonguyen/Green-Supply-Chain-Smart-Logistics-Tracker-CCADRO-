package com.ccadro.shipment.controller;

import java.util.Map;

import jakarta.validation.Valid;
import jakarta.validation.constraints.*;

import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

import com.ccadro.security.ServiceActor;
import com.ccadro.security.ServicePermissions;
import com.ccadro.shipment.saga.DispatchRecoveryService;

import lombok.AccessLevel;
import lombok.RequiredArgsConstructor;
import lombok.experimental.FieldDefaults;

@RestController
@RequiredArgsConstructor
@RequestMapping("/api/v1/shipments/dispatch")
@PreAuthorize(ServicePermissions.ADMIN)
@FieldDefaults(level = AccessLevel.PRIVATE, makeFinal = true)
public class DispatchRecoveryController {
    DispatchRecoveryService recovery;

    public record Request(@NotBlank @Size(min = 10, max = 500) String evidenceReference) {}

    @PostMapping("/{code}/recover")
    @PreAuthorize(ServicePermissions.ADMIN)
    public Map<String, Object> recover(
            @PathVariable String code,
            @Valid @RequestBody Request request,
            @AuthenticationPrincipal ServiceActor caller) {
        recovery.recover(code, caller.username(), caller.scope(), request.evidenceReference());
        return Map.of("code", 1000, "message", "Đã đối soát; gửi lại cùng mã điều phối để tiếp tục");
    }
}
