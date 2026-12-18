package com.ccadro.asset.warehouse;

import java.util.UUID;

import jakarta.validation.Valid;

import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

import com.ccadro.asset.dto.ApiResponse;
import com.ccadro.pagination.PageInput;
import com.ccadro.security.ServiceActor;
import com.ccadro.security.ServicePermissions;

import lombok.AccessLevel;
import lombok.RequiredArgsConstructor;
import lombok.experimental.FieldDefaults;

@RestController
@RequestMapping("/api/v1/assets")
@RequiredArgsConstructor
@PreAuthorize(ServicePermissions.ADMIN)
@FieldDefaults(level = AccessLevel.PRIVATE, makeFinal = true)
public class WarehouseController {
    WarehouseService service;

    private WarehouseService.Actor actor(ServiceActor caller) {
        return new WarehouseService.Actor(caller.username(), caller.scope(), caller.customerId(), caller.hubCode());
    }

    @GetMapping("/warehouses")
    @PreAuthorize(ServicePermissions.CUSTOMER_OPERATIONS)
    public Object warehouses(@ModelAttribute PageInput page, @AuthenticationPrincipal ServiceActor caller) {
        return ApiResponse.success(service.warehouses(actor(caller), page));
    }

    @PostMapping("/warehouses")
    @PreAuthorize(ServicePermissions.ADMIN)
    public Object register(
            @Valid @RequestBody WarehouseDtos.Register body, @AuthenticationPrincipal ServiceActor caller) {
        return ApiResponse.success(service.register(body, actor(caller)));
    }

    @GetMapping("/warehouses/{code}/balances")
    @PreAuthorize(ServicePermissions.CUSTOMER_OPERATIONS)
    public Object balances(
            @PathVariable String code, @ModelAttribute PageInput page, @AuthenticationPrincipal ServiceActor caller) {
        return ApiResponse.success(service.balances(code, actor(caller), page));
    }

    @PostMapping("/warehouses/{code}/receipts")
    @PreAuthorize(ServicePermissions.OPERATIONS)
    public Object receive(
            @PathVariable String code,
            @Valid @RequestBody WarehouseDtos.StockReceipt body,
            @AuthenticationPrincipal ServiceActor caller) {
        return ApiResponse.success(service.receiveStock(code, body, actor(caller)));
    }

    @PostMapping("/warehouses/{code}/releases")
    @PreAuthorize(ServicePermissions.OPERATIONS)
    public Object allocate(
            @PathVariable String code,
            @Valid @RequestBody WarehouseDtos.Release body,
            @AuthenticationPrincipal ServiceActor caller) {
        return ApiResponse.success(service.allocate(code, body, actor(caller)));
    }

    @PostMapping(value = "/warehouses/{code}/external-releases", consumes = "application/json")
    @PreAuthorize(ServicePermissions.CUSTOMER_OPERATIONS)
    public Object external(
            @PathVariable String code,
            @RequestBody String body,
            @RequestHeader("X-WMS-Signature") String signature,
            @AuthenticationPrincipal ServiceActor caller) {
        return ApiResponse.success(service.importExternal(code, body, signature, actor(caller)));
    }

    @GetMapping("/warehouse-releases")
    @PreAuthorize(ServicePermissions.CUSTOMER_OPERATIONS)
    public Object releases(@ModelAttribute PageInput page, @AuthenticationPrincipal ServiceActor caller) {
        return ApiResponse.success(service.releases(actor(caller), page));
    }

    @GetMapping("/warehouse-releases/{id}")
    @PreAuthorize(ServicePermissions.CUSTOMER_OPERATIONS)
    public Object release(@PathVariable UUID id, @AuthenticationPrincipal ServiceActor caller) {
        return ApiResponse.success(service.release(id, actor(caller)));
    }

    @PostMapping("/warehouse-releases/{id}/load")
    @PreAuthorize(ServicePermissions.OPERATIONS)
    public Object load(
            @PathVariable UUID id,
            @Valid @RequestBody WarehouseDtos.Load body,
            @AuthenticationPrincipal ServiceActor caller) {
        return ApiResponse.success(service.load(id, body, actor(caller)));
    }

    @PostMapping("/warehouse-releases/{id}/cancel")
    @PreAuthorize(ServicePermissions.OPERATIONS)
    public Object cancel(
            @PathVariable UUID id,
            @Valid @RequestBody WarehouseDtos.Cancel body,
            @AuthenticationPrincipal ServiceActor caller) {
        return ApiResponse.success(service.cancel(id, body, actor(caller)));
    }

    @PostMapping("/warehouse-releases/{id}/returns")
    @PreAuthorize(ServicePermissions.OPERATIONS)
    public Object returns(
            @PathVariable UUID id,
            @Valid @RequestBody WarehouseDtos.StockReturn body,
            @AuthenticationPrincipal ServiceActor caller) {
        return ApiResponse.success(service.returnStock(id, body, actor(caller)));
    }

    @PostMapping("/containers/{code}/manifest-receipt")
    @PreAuthorize(ServicePermissions.HUB_OPERATIONS)
    public Object manifestReceipt(
            @PathVariable String code,
            @Valid @RequestBody WarehouseDtos.Receipt body,
            @AuthenticationPrincipal ServiceActor caller) {
        return ApiResponse.success(service.confirmReceipt(code, body, actor(caller)));
    }
}
