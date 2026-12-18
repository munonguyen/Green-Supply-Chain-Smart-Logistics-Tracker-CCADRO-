package com.ccadro.asset.mapper;

import java.util.List;

import org.mapstruct.Mapper;
import org.mapstruct.Mapping;

import com.ccadro.asset.dto.request.PreTripInspectionRequest;
import com.ccadro.asset.dto.response.PreTripInspectionResponse;
import com.ccadro.asset.entity.PreTripInspection;

@Mapper(componentModel = "spring")
public interface PreTripInspectionMapper {

    PreTripInspection toEntity(PreTripInspectionRequest request);

    @Mapping(
            target = "isPassed",
            expression = "java(entity.getStatus() == com.ccadro.asset.entity.enums.InspectionStatus.PASSED)")
    @Mapping(target = "inspectedAt", source = "inspectionTime")
    PreTripInspectionResponse toResponse(PreTripInspection entity);

    List<PreTripInspectionResponse> toResponseList(List<PreTripInspection> entities);
}
