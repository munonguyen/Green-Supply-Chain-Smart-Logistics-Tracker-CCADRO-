package com.ccadro.gateway.mapper;

import org.mapstruct.Mapper;
import org.mapstruct.Mapping;
import org.mapstruct.ReportingPolicy;

import com.ccadro.gateway.dto.request.IntrospectRequest;

@Mapper(componentModel = "spring", unmappedTargetPolicy = ReportingPolicy.ERROR)
public interface IdentityRequestMapper {
    @Mapping(target = "token", source = "token")
    IntrospectRequest introspect(String token);
}
