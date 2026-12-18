package com.ccadro.carbon.mapper;

import java.util.List;

import org.mapstruct.Mapper;
import org.mapstruct.Mapping;

import com.ccadro.carbon.dto.request.PodSubmissionRequest;
import com.ccadro.carbon.dto.response.PodResponse;
import com.ccadro.carbon.entity.ProofOfDelivery;

@Mapper(componentModel = "spring")
public interface PodMapper {

    @Mapping(target = "id", ignore = true)
    @Mapping(target = "deliveryTime", ignore = true)
    @Mapping(target = "distanceSource", constant = "DRIVER_DECLARED")
    ProofOfDelivery toEntity(PodSubmissionRequest request);

    PodResponse toResponse(ProofOfDelivery entity);

    List<PodResponse> toResponseList(List<ProofOfDelivery> entities);
}
