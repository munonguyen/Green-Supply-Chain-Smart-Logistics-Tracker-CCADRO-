package com.ccadro.identity.mapper;

import static org.junit.jupiter.api.Assertions.*;

import java.util.Set;
import java.util.UUID;

import org.junit.jupiter.api.Test;
import org.mapstruct.factory.Mappers;

import com.ccadro.identity.dto.request.UserUpdateRequest;

class OwnProfileMappingTest {
    @Test
    void ownProfileMappingCannotSetPrivilegesCompanyOrHubEvenWithAdminFieldsInThePayload() {
        var input = UserUpdateRequest.builder()
                .firstName("Alice")
                .lastName("Nguyen")
                .email("alice@example.test")
                .phoneNumber("0901234567")
                .roles(Set.of("ADMIN"))
                .companyId(UUID.randomUUID())
                .status("ACTIVE")
                .assignedHubCode("HUB-OTHER")
                .assignedShipperCode("SHIPPER-OTHER")
                .nationalId("private")
                .kycStatus("VERIFIED")
                .notes("admin-only")
                .build();
        var safe = Mappers.getMapper(UserMapper.class).toOwnProfileUpdate(input);
        assertEquals(input.getFirstName(), safe.getFirstName());
        assertEquals(input.getLastName(), safe.getLastName());
        assertEquals(input.getEmail(), safe.getEmail());
        assertEquals(input.getPhoneNumber(), safe.getPhoneNumber());
        assertNull(safe.getRoles());
        assertNull(safe.getCompanyId());
        assertNull(safe.getStatus());
        assertNull(safe.getAssignedHubCode());
        assertNull(safe.getAssignedShipperCode());
        assertNull(safe.getNationalId());
        assertNull(safe.getKycStatus());
        assertNull(safe.getNotes());
    }
}
