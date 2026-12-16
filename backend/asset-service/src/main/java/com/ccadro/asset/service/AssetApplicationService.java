package com.ccadro.asset.service;

import java.util.List;
import java.util.UUID;

import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.stereotype.Service;

import com.ccadro.asset.dto.request.*;
import com.ccadro.asset.dto.response.*;
import com.ccadro.asset.entity.enums.ContainerStatus;
import com.ccadro.asset.security.ContainerOperationsAccess;
import com.ccadro.security.ServiceActor;
import com.ccadro.security.ServicePermissions;

import lombok.AccessLevel;
import lombok.RequiredArgsConstructor;
import lombok.experimental.FieldDefaults;

@Service
@RequiredArgsConstructor
@FieldDefaults(level = AccessLevel.PRIVATE, makeFinal = true)
public class AssetApplicationService {
    AssetService assetService;
    private org.springframework.jdbc.core.JdbcTemplate jdbc;

    @PreAuthorize(ServicePermissions.FLEET_CUSTOMER_READ)
    public List<ContainerResponse> getContainers(
            ContainerStatus status, UUID driverId, String q, boolean includeDeleted, ServiceActor caller) {
        if (caller.hasRole("DRIVER")) {
            driverId = assetService
                    .getCurrentDriverProfile(caller.username(), caller.scope())
                    .getId();
            includeDeleted = false;
        }
        return assetService.getAllContainersResponse(status, driverId, q, includeDeleted);
    }

    @PreAuthorize(ServicePermissions.FLEET_READ)
    public ContainerResponse submitContainerEpod(
            String containerCode, ContainerEpodRequest request, ServiceActor caller) {
        if (hasDriverScope(caller.scope())) {
            UUID driverId = assetService
                    .getCurrentDriverProfile(caller.username(), caller.scope())
                    .getId();
            if (!Boolean.TRUE.equals(jdbc.queryForObject(
                    """
SELECT EXISTS(SELECT 1 FROM container c JOIN trip t ON t.shipment_id=c.assigned_shipment_id
  AND t.vehicle_id=c.assigned_vehicle_id AND t.driver_id=c.assigned_driver_id
  WHERE c.container_code=? AND c.assigned_driver_id=? AND NOT c.is_deleted
    AND NOT t.is_deleted AND t.status='EN_ROUTE')
""",
                    Boolean.class,
                    containerCode,
                    driverId)))
                throw new com.ccadro.asset.exception.AppException(
                        com.ccadro.asset.exception.ErrorCode.UNAUTHORIZED,
                        "Container không thuộc chuyến đang chạy được giao");
        } else if (!ContainerOperationsAccess.allows(caller.scope())) {
            throw new com.ccadro.asset.exception.AppException(com.ccadro.asset.exception.ErrorCode.UNAUTHORIZED);
        }
        return assetService.submitContainerEpod(containerCode, request);
    }

    @PreAuthorize(ServicePermissions.FLEET_OPERATIONS)
    public PreTripInspectionResponse inspection(
            PreTripInspectionRequest preTripInspectionRequest, ServiceActor caller) {
        if (hasDriverScope(caller.scope())) {
            UUID driverId = assetService
                    .getCurrentDriverProfile(caller.username(), caller.scope())
                    .getId();
            if (!driverId.equals(preTripInspectionRequest.getDriverId())
                    || !Boolean.TRUE.equals(jdbc.queryForObject(
                            """
SELECT EXISTS (SELECT 1 FROM dispatch_order WHERE driver_id = ? AND shipment_id = ?
    AND vehicle_id = ? AND status = 'ASSIGNED')
""",
                            Boolean.class,
                            driverId,
                            preTripInspectionRequest.getShipmentId(),
                            preTripInspectionRequest.getVehicleId()))) {
                throw new com.ccadro.asset.exception.AppException(
                        com.ccadro.asset.exception.ErrorCode.UNAUTHORIZED,
                        "Chỉ gửi biên bản cho xe và vận đơn đã phân công cho tài khoản này");
            }
        }
        return assetService.submitPreTripInspection(preTripInspectionRequest);
    }

    private boolean hasDriverScope(String scope) {
        return scope != null
                && java.util.Arrays.asList(scope.trim().split("\s+")).contains("ROLE_DRIVER");
    }
}
