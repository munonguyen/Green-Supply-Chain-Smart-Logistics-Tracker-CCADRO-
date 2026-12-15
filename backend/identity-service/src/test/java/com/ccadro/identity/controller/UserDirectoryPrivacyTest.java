package com.ccadro.identity.controller;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;
import com.ccadro.identity.dto.response.*;
import com.ccadro.identity.service.UserService;
import java.util.*;
import org.junit.jupiter.api.Test;

class UserDirectoryPrivacyTest {
    @Test void operatorReceivesOnlyDirectoryFieldsAndCannotReadDeletedAccounts() {
        var service = mock(UserService.class);
        var source = UserResponse.builder().id(UUID.randomUUID()).username("driver")
                .nationalId("sensitive-document").workAddress("private-address").notes("HR notes")
                .email("private-contact").failedLoginAttempts(5)
                .roles(Set.of(RoleResponse.builder().name("DRIVER").description("private-policy").build())).build();
        when(service.getUsers(null, false)).thenReturn(List.of(source));
        var result = new UserController(service).getUsers(null, true, "ROLE_OPERATOR");
        var json = new com.fasterxml.jackson.databind.ObjectMapper().findAndRegisterModules().valueToTree(result);
        var row = json.path("result").get(0);
        assertEquals("driver", row.path("username").asText());
        assertEquals("DRIVER", row.path("roles").get(0).path("name").asText());
        for (var key : List.of("nationalId", "workAddress", "notes", "email", "lockedUntil", "failedLoginAttempts", "passwordChangedAt"))
            assertFalse(row.has(key), key);
        verify(service).getUsers(null, false);
        var admin = new UserController(service).getUsers(null, false, "ROLE_ADMIN");
        assertEquals("sensitive-document", new com.fasterxml.jackson.databind.ObjectMapper().findAndRegisterModules()
                .valueToTree(admin).path("result").get(0).path("nationalId").asText());
    }
}
