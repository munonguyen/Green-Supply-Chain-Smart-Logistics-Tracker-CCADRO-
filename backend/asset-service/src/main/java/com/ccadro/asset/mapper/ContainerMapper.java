package com.ccadro.asset.mapper;

import java.util.List;

import org.mapstruct.Mapper;
import org.mapstruct.Mapping;

import com.ccadro.asset.dto.request.ContainerCreateRequest;
import com.ccadro.asset.dto.response.ContainerResponse;
import com.ccadro.asset.entity.Container;

@Mapper(componentModel = "spring")
public interface ContainerMapper {
    // Lombok's getESeal… accessors expose the JavaBeans property ESeal…,
    // while Lombok builders use the field name eSeal…. Map explicitly.
    @Mapping(target = "eSealNumber", source = "ESealNumber")
    @Mapping(target = "isReefer", source = "isReefer", defaultValue = "false")
    Container toEntity(ContainerCreateRequest request);

    @Mapping(target = "eSealNumber", source = "ESealNumber")
    @Mapping(target = "eSealStatus", source = "ESealStatus")
    @Mapping(target = "eSealIntegrityPct", source = "ESealIntegrityPct")
    ContainerResponse toResponse(Container entity);

    List<ContainerResponse> toResponseList(List<Container> entities);
}
