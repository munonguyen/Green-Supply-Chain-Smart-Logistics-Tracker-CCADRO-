package com.ccadro.asset.repository.custom;

import java.util.List;
import java.util.Map;
import java.util.UUID;

import com.ccadro.asset.entity.Container;
import com.ccadro.asset.entity.Driver;
import com.ccadro.asset.entity.Vehicle;
import com.ccadro.pagination.PageInput;
import com.ccadro.pagination.PageResult;

/** Persistence operations for this feature. Transaction boundaries belong to the calling service. */
public interface AssetQueryRepositoryCustom {
    PageResult<Map<String, Object>> ownDrivers(PageInput input, String status, String licenseClass, String customerId);

    Map<String, Object> containerSummary(UUID driverId);

    PageResult<Vehicle> findVehicles(PageInput input, Map<String, Object> parameters);

    PageResult<Driver> findDrivers(PageInput input, Map<String, Object> parameters);

    PageResult<Container> findContainers(PageInput input, String status, UUID driverId, Map<String, String> options);

    List<Container> findContainer(String customerId, List<UUID> shipmentIds);
}
