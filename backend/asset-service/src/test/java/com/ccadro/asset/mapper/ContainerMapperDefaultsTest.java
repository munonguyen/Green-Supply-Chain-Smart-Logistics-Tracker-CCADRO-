package com.ccadro.asset.mapper;

import static org.junit.jupiter.api.Assertions.*;

import org.junit.jupiter.api.Test;
import org.mapstruct.factory.Mappers;

import com.ccadro.asset.dto.request.ContainerCreateRequest;
import com.ccadro.asset.entity.enums.ContainerType;

class ContainerMapperDefaultsTest {
    private final ContainerMapper mapper = Mappers.getMapper(ContainerMapper.class);

    @Test
    void omittedReeferFlagUsesTheDatabaseCompatibleDefault() {
        var request = ContainerCreateRequest.builder()
                .containerType(ContainerType.DRY_40FT)
                .build();
        assertEquals(Boolean.FALSE, mapper.toEntity(request).getIsReefer());
    }

    @Test
    void anExplicitReeferFlagIsPreserved() {
        var request = ContainerCreateRequest.builder()
                .containerType(ContainerType.REEFER_40FT)
                .isReefer(true)
                .build();
        assertEquals(Boolean.TRUE, mapper.toEntity(request).getIsReefer());
    }
}
