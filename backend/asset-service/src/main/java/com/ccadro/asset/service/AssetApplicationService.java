package com.ccadro.asset.service;

import java.util.Arrays;
import java.util.List;
import java.util.UUID;

import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.stereotype.Service;

import com.ccadro.asset.dto.request.ContainerEpodRequest;
import com.ccadro.asset.dto.request.PreTripInspectionRequest;
import com.ccadro.asset.dto.response.ContainerResponse;
import com.ccadro.asset.dto.response.PreTripInspectionResponse;
import com.ccadro.asset.entity.enums.ContainerStatus;
import com.ccadro.asset.exception.AppException;
import com.ccadro.asset.exception.ErrorCode;
import com.ccadro.asset.repository.custom.AssetRepositoryCustom;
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
    private final AssetRepositoryCustom queries;
    AssetService assetService;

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
            if (!Boolean.TRUE.equals(queries.existsContainer(containerCode, driverId)))
                throw new AppException(ErrorCode.UNAUTHORIZED, "Container không thuộc chuyến đang chạy được giao");
        } else if (!ContainerOperationsAccess.allows(caller.scope())) {
            throw new AppException(ErrorCode.UNAUTHORIZED);
        }
        return assetService.submitContainerEpod(containerCode, request);
    }

    @PreAuthorize(ServicePermissions.DRIVER)
    public PreTripInspectionResponse inspection(
            PreTripInspectionRequest preTripInspectionRequest, ServiceActor caller) {
        if (hasDriverScope(caller.scope())) {
            UUID driverId = assetService
                    .getCurrentDriverProfile(caller.username(), caller.scope())
                    .getId();
            if (!driverId.equals(preTripInspectionRequest.getDriverId())
                    || !Boolean.TRUE.equals(queries.existsDispatchOrder(
                            driverId,
                            preTripInspectionRequest.getShipmentId(),
                            preTripInspectionRequest.getVehicleId()))) {
                throw new AppException(
                        ErrorCode.UNAUTHORIZED, "Chỉ gửi biên bản cho xe và vận đơn đã phân công cho tài khoản này");
            }
        }
        return assetService.submitPreTripInspection(preTripInspectionRequest);
    }

    private boolean hasDriverScope(String scope) {
        return scope != null && Arrays.asList(scope.trim().split("\s+")).contains("ROLE_DRIVER");
    }
}
