package com.ccadro.asset.service;

import static com.ccadro.pagination.JpaPages.filters;

import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import com.ccadro.asset.dto.response.ContainerResponse;
import com.ccadro.asset.dto.response.DriverResponse;
import com.ccadro.asset.dto.response.VehicleResponse;
import com.ccadro.asset.entity.Container;
import com.ccadro.asset.mapper.ContainerMapper;
import com.ccadro.asset.mapper.DriverMapper;
import com.ccadro.asset.mapper.VehicleMapper;
import com.ccadro.asset.repository.custom.AssetQueryRepositoryCustom;
import com.ccadro.pagination.PageInput;
import com.ccadro.pagination.PageResult;
import com.ccadro.pagination.validation.BatchSizeValidator;
import com.ccadro.security.ServiceActor;
import com.ccadro.security.ServicePermissions;

import lombok.AccessLevel;
import lombok.RequiredArgsConstructor;
import lombok.experimental.FieldDefaults;

@Service
@RequiredArgsConstructor
@FieldDefaults(level = AccessLevel.PRIVATE, makeFinal = true)
@Transactional(readOnly = true, isolation = Isolation.REPEATABLE_READ)
public class AssetListQueryService {
    private final AssetQueryRepositoryCustom queries;

    private final AssetService assets;

    private final VehicleMapper vehicles;
    private final DriverMapper drivers;
    private final ContainerMapper containers;

    @PreAuthorize(ServicePermissions.FLEET_READ)
    public PageResult<VehicleResponse> vehicles(PageInput input, String status) {
        return queries.findVehicles(input, filters("status", status)).map(vehicles::toResponse);
    }

    @PreAuthorize(ServicePermissions.FLEET_AUDIT)
    public PageResult<DriverResponse> drivers(PageInput input, String status, String licenseClass) {
        return queries.findDrivers(input, filters("status", status, "licenseClass", licenseClass))
                .map(drivers::toResponse);
    }

    @PreAuthorize(ServicePermissions.FLEET_CUSTOMER_READ)
    public PageResult<ContainerResponse> containers(
            PageInput input, String status, UUID driverId, Map<String, String> filters, ServiceActor caller) {
        if (driver(caller.scope())) {
            driverId = assets.getCurrentDriverProfile(caller.username(), caller.scope())
                    .getId();
            input.setIncludeDeleted(false);
            input.setDeletedOnly(false);
        }
        return queries.findContainers(input, status, driverId, filters).map(containers::toResponse);
    }

    @PreAuthorize(ServicePermissions.FLEET_CUSTOMER_READ)
    public Map<String, Object> containerSummary(ServiceActor caller) {
        UUID driverId = driver(caller.scope())
                ? assets.getCurrentDriverProfile(caller.username(), caller.scope())
                        .getId()
                : null;
        return queries.containerSummary(driverId);
    }

    @PreAuthorize(ServicePermissions.CUSTOMER)
    public List<ContainerResponse> ownContainers(List<UUID> shipmentIds, ServiceActor caller) {
        if (caller.customerId() == null || caller.customerId().isBlank() || !caller.hasRole("CUSTOMER"))
            throw new ResponseStatusException(HttpStatus.FORBIDDEN);
        BatchSizeValidator.requireAtMost(shipmentIds, 100, "Tối đa 100 vận đơn");
        if (shipmentIds.isEmpty()) return List.of();
        @SuppressWarnings("unchecked")
        List<Container> rows = queries.findContainer(caller.customerId(), shipmentIds);
        return rows.stream().map(containers::toResponse).toList();
    }

    @PreAuthorize(ServicePermissions.CUSTOMER)
    public PageResult<Map<String, Object>> ownDrivers(
            PageInput input, String status, String licenseClass, ServiceActor caller) {
        if (caller.customerId().isBlank() || !caller.hasRole("CUSTOMER"))
            throw new ResponseStatusException(HttpStatus.FORBIDDEN);
        return queries.ownDrivers(input, status, licenseClass, caller.customerId());
    }

    private boolean driver(String scope) {
        return scope != null && Arrays.asList(scope.split("\\s+")).contains("ROLE_DRIVER");
    }
}
