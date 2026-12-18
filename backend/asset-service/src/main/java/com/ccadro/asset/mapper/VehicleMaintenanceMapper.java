package com.ccadro.asset.mapper;

import java.util.List;

import org.mapstruct.Mapper;

import com.ccadro.asset.dto.request.VehicleMaintenanceRequest;
import com.ccadro.asset.dto.response.VehicleMaintenanceResponse;
import com.ccadro.asset.entity.VehicleMaintenance;

@Mapper(componentModel = "spring")
public interface VehicleMaintenanceMapper {
    VehicleMaintenance toEntity(VehicleMaintenanceRequest request);

    VehicleMaintenanceResponse toResponse(VehicleMaintenance entity);

    List<VehicleMaintenanceResponse> toResponseList(List<VehicleMaintenance> entities);
}
