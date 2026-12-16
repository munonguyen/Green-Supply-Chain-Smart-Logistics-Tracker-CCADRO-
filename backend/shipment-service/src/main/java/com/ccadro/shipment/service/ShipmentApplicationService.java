package com.ccadro.shipment.service;

import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.stereotype.Service;

import com.ccadro.security.ServiceActor;
import com.ccadro.security.ServicePermissions;
import com.ccadro.shipment.dto.request.ShipmentCreationRequest;
import com.ccadro.shipment.dto.response.ShipmentResponse;
import com.ccadro.shipment.exception.AppException;
import com.ccadro.shipment.exception.ErrorCode;

import lombok.AccessLevel;
import lombok.RequiredArgsConstructor;
import lombok.experimental.FieldDefaults;

@Service
@RequiredArgsConstructor
@FieldDefaults(level = AccessLevel.PRIVATE, makeFinal = true)
public class ShipmentApplicationService {
    ShipmentBookingService shipmentBookingService;

    @PreAuthorize(ServicePermissions.CUSTOMER_OPERATIONS)
    public ShipmentResponse create(ShipmentCreationRequest request, String requestKey, ServiceActor caller) {
        if (caller.scope() != null && caller.hasRole("CUSTOMER")) {
            if (caller.customerId() == null || caller.customerId().isBlank()) {
                throw new AppException(
                        ErrorCode.INVALID_REQUEST_ARGUMENT, "Tài khoản khách hàng chưa được gắn mã doanh nghiệp.");
            }
            request.setCustomerId(caller.customerId());
        }
        return shipmentBookingService.create(request, requestKey);
    }
}
