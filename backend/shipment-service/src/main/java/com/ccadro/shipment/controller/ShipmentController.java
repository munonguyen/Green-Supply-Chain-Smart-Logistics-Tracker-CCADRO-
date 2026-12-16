package com.ccadro.shipment.controller;

import java.util.List;
import java.util.UUID;

import jakarta.validation.Valid;

import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

import com.ccadro.security.ServiceActor;
import com.ccadro.security.ServicePermissions;
import com.ccadro.shipment.dto.ApiResponse;
import com.ccadro.shipment.dto.request.DispatchOrderRequest;
import com.ccadro.shipment.dto.request.ShipmentCreationRequest;
import com.ccadro.shipment.dto.response.DispatchOrderResponse;
import com.ccadro.shipment.dto.response.ShipmentResponse;
import com.ccadro.shipment.service.ShipmentApplicationService;
import com.ccadro.shipment.service.ShipmentService;

import lombok.AccessLevel;
import lombok.RequiredArgsConstructor;
import lombok.experimental.FieldDefaults;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;

@RestController
@RequestMapping("/api/v1/shipments")
@RequiredArgsConstructor
@FieldDefaults(level = AccessLevel.PRIVATE, makeFinal = true)
@Tag(
        name = "Shipment & Dispatch Management",
        description = "UC04, UC06 - Freight shipments, MySQL Spatial spatial coordinates, and dispatch orders"
                + " (BRULE-01, BRULE-03, BRULE-16)")
@PreAuthorize(ServicePermissions.ADMIN)
public class ShipmentController {
    private final ShipmentApplicationService application;

    ShipmentService shipmentService;

    @GetMapping
    @Operation(summary = "List all shipments with Elastic search (?q=) and soft-delete filter (UC04)")
    @PreAuthorize(ServicePermissions.TRANSPORT_READ)
    public ApiResponse<List<ShipmentResponse>> getAll(
            @RequestParam(required = false) String q,
            @RequestParam(required = false, defaultValue = "false") boolean includeDeleted,
            @RequestParam(required = false) Integer page,
            @RequestParam(required = false) Integer size) {
        return ApiResponse.success(shipmentService.getAllShipmentResponses(q, includeDeleted, page, size));
    }

    @GetMapping("/customer/{customerId}")
    @Operation(
            summary = "List shipments for a specific customer with Elastic search (BRULE-16 Customer" + " Isolation)")
    @PreAuthorize("hasRole('ADMIN') or (hasRole('CUSTOMER') and #customerId.equalsIgnoreCase(principal.customerId()))")
    public ApiResponse<List<ShipmentResponse>> getByCustomer(
            @PathVariable String customerId,
            @RequestParam(required = false) String q,
            @RequestParam(required = false, defaultValue = "false") boolean includeDeleted,
            @RequestParam(required = false) Integer page,
            @RequestParam(required = false) Integer size) {
        return ApiResponse.success(shipmentService.getShipmentsByCustomerId(customerId, q, includeDeleted, page, size));
    }

    @DeleteMapping("/{id}")
    @Operation(summary = "Soft delete shipment")
    @PreAuthorize(ServicePermissions.OPERATIONS)
    public ApiResponse<ShipmentResponse> softDelete(
            @PathVariable UUID id, @AuthenticationPrincipal ServiceActor caller) {
        return ApiResponse.success("Đã xóa mềm đơn vận tải", shipmentService.softDeleteShipment(id, caller.username()));
    }

    @PostMapping("/{id}/restore")
    @Operation(summary = "Restore soft-deleted shipment")
    @PreAuthorize(ServicePermissions.OPERATIONS)
    public ApiResponse<ShipmentResponse> restore(@PathVariable UUID id) {
        return ApiResponse.success("Đã khôi phục đơn vận tải", shipmentService.restoreShipment(id));
    }

    @GetMapping("/{id}")
    @Operation(summary = "Get shipment by ID")
    @PreAuthorize("hasAuthority('INTERNAL_SERVICE') or " + ServicePermissions.TRANSPORT_READ)
    public ApiResponse<ShipmentResponse> getById(@PathVariable UUID id) {
        return ApiResponse.success(shipmentService.getShipmentResponseById(id));
    }

    @PostMapping
    @Operation(summary = "Create a new shipment with MySQL Spatial spatial points (UC04, BRULE-02)")
    @PreAuthorize(ServicePermissions.CUSTOMER_OPERATIONS)
    public ApiResponse<ShipmentResponse> create(
            @Valid @RequestBody ShipmentCreationRequest request,
            @RequestHeader(value = "Idempotency-Key", required = false) String requestKey,
            @AuthenticationPrincipal ServiceActor caller) {
        return ApiResponse.success("Tạo đơn vận tải thành công", application.create(request, requestKey, caller));
    }

    @PostMapping("/dispatch")
    @Operation(
            summary = "Create dispatch order with weight and safety eligibility checks (UC06, BRULE-01," + " BRULE-03)")
    @PreAuthorize(ServicePermissions.OPERATIONS)
    public ApiResponse<DispatchOrderResponse> createDispatchOrder(@Valid @RequestBody DispatchOrderRequest request) {
        return ApiResponse.success(
                "Phát hành lệnh điều phối xuất bến thành công", shipmentService.createDispatchOrder(request));
    }

    @GetMapping("/{shipmentId}/dispatch")
    @Operation(summary = "Get dispatch order by shipment ID (UC06)")
    @PreAuthorize(ServicePermissions.TRANSPORT_READ)
    public ApiResponse<DispatchOrderResponse> getDispatchOrder(@PathVariable UUID shipmentId) {
        return ApiResponse.success(shipmentService.getDispatchOrderByShipmentId(shipmentId));
    }
}
