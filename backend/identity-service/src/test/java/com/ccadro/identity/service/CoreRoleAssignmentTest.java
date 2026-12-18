package com.ccadro.identity.service;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.security.crypto.password.PasswordEncoder;

import com.ccadro.identity.dto.request.RoleRequest;
import com.ccadro.identity.dto.request.UserCreationRequest;
import com.ccadro.identity.dto.request.UserUpdateRequest;
import com.ccadro.identity.dto.response.RoleResponse;
import com.ccadro.identity.entity.Role;
import com.ccadro.identity.entity.User;
import com.ccadro.identity.exception.AppException;
import com.ccadro.identity.mapper.RoleMapper;
import com.ccadro.identity.mapper.UserMapper;
import com.ccadro.identity.repository.HubIamAccountRepository;
import com.ccadro.identity.repository.RoleRepository;
import com.ccadro.identity.repository.UserRepository;

@ExtendWith(MockitoExtension.class)
class CoreRoleAssignmentTest {
    @Mock
    UserRepository users;

    @Mock
    HubIamAccountRepository hubAccounts;

    @Mock
    RoleRepository roles;

    @Mock
    UserMapper mapper;

    @Mock
    PasswordEncoder passwords;

    @Mock
    AuthenticationService authentication;

    UserService service;

    @BeforeEach
    void setUp() {
        service = new UserService(
                users,
                hubAccounts,
                roles,
                null,
                mapper,
                passwords,
                org.mockito.Mockito.mock(AuthenticationService.class));
        org.springframework.test.util.ReflectionTestUtils.setField(service, "authenticationService", authentication);
    }

    @ParameterizedTest
    @ValueSource(strings = {"ADMIN", "OPERATOR", "REVIEWER", "DRIVER", "CUSTOMER"})
    void createsExactlyTheSelectedCoreRole(String role) {
        User user = new User();
        when(mapper.toEntity(any())).thenReturn(user);
        when(roles.findById(role))
                .thenReturn(Optional.of(Role.builder().name(role).build()));
        when(users.save(user)).thenReturn(user);
        service.createUser(UserCreationRequest.builder()
                .username("new-user")
                .password("Valid-fixture-password")
                .roles(Set.of(role.toLowerCase()))
                .build());
        assertEquals(
                Set.of(role), user.getRoles().stream().map(Role::getName).collect(java.util.stream.Collectors.toSet()));
        verify(users).save(user);
    }

    @ParameterizedTest
    @ValueSource(
            strings = {
                "DISPATCHER",
                "SAFETY_MANAGER",
                "ESG_AUDITOR",
                "HUB_MANAGER",
                "HUB_AUDITOR",
                "HUB_SHIPPER",
                "SHIPPER",
                "CUSTOM_ROLE"
            })
    void directApiCannotCreateSpecialistRoles(String role) {
        when(mapper.toEntity(any())).thenReturn(new User());
        assertThrows(
                AppException.class,
                () -> service.createUser(UserCreationRequest.builder()
                        .username("new-user")
                        .password("Valid-fixture-password")
                        .roles(Set.of(role))
                        .build()));
        verify(users, never()).save(any());
        verifyNoInteractions(roles);
    }

    @Test
    void defaultPublicAccountRemainsCustomerAndMultipleRolesAreRejected() {
        User user = new User();
        when(mapper.toEntity(any())).thenReturn(user);
        when(roles.findById("CUSTOMER"))
                .thenReturn(Optional.of(Role.builder().name("CUSTOMER").build()));
        when(users.save(user)).thenReturn(user);
        service.createUser(UserCreationRequest.builder()
                .username("customer")
                .password("Valid-fixture-password")
                .build());
        assertEquals("CUSTOMER", user.getRoles().iterator().next().getName());
        assertThrows(
                AppException.class,
                () -> service.createUser(UserCreationRequest.builder()
                        .username("new-user")
                        .password("Valid-fixture-password")
                        .roles(Set.of("ADMIN", "DRIVER"))
                        .build()));
        verify(users, times(1)).save(any());
    }

    @Test
    void editingLegacyAccountDoesNotPromoteItAndExplicitConversionRevokesSessions() {
        UUID id = UUID.randomUUID();
        Role auditor = Role.builder().name("ESG_AUDITOR").build();
        User user =
                User.builder().id(id).username("auditor").roles(Set.of(auditor)).build();
        when(users.findById(id)).thenReturn(Optional.of(user));
        when(users.save(user)).thenReturn(user);
        service.updateUser(
                id, UserUpdateRequest.builder().phoneNumber("0900000000").build(), "admin");
        assertEquals(Set.of(auditor), user.getRoles());
        verifyNoInteractions(authentication, roles);
        when(roles.findById("OPERATOR"))
                .thenReturn(Optional.of(Role.builder().name("OPERATOR").build()));
        service.updateUser(
                id, UserUpdateRequest.builder().roles(Set.of("OPERATOR")).build(), "admin");
        assertEquals("OPERATOR", user.getRoles().iterator().next().getName());
        verify(authentication).revokeAllSessionsForUser("auditor", "PROFILE_CHANGED");
    }

    @Test
    void changingAnExistingAccountToAnotherLegacyRoleIsRejected() {
        UUID id = UUID.randomUUID();
        User user = User.builder()
                .id(id)
                .username("driver")
                .roles(Set.of(Role.builder().name("DRIVER").build()))
                .build();
        when(users.findById(id)).thenReturn(Optional.of(user));
        assertThrows(
                AppException.class,
                () -> service.updateUser(
                        id,
                        UserUpdateRequest.builder()
                                .roles(Set.of("SAFETY_MANAGER"))
                                .build(),
                        "admin"));
        assertEquals("DRIVER", user.getRoles().iterator().next().getName());
        verify(users, never()).save(any());
        verifyNoInteractions(authentication);
    }

    @Test
    void catalogueOffersOnlyCoreRolesAndCannotBeOverwrittenOrDeleted() {
        RoleMapper roleMapper = mock(RoleMapper.class);
        RoleService catalogue = new RoleService(roles, roleMapper);
        when(roles.findAll())
                .thenReturn(List.of(
                        Role.builder().name("ESG_AUDITOR").build(),
                        Role.builder().name("OPERATOR").build(),
                        Role.builder().name("DRIVER").build()));
        when(roleMapper.toResponse(any())).thenAnswer(inv -> RoleResponse.builder()
                .name(((Role) inv.getArgument(0)).getName())
                .build());
        assertEquals(
                List.of("OPERATOR", "DRIVER"),
                catalogue.getAll().stream().map(RoleResponse::getName).toList());
        assertThrows(
                AppException.class,
                () -> catalogue.create(RoleRequest.builder().name("OPERATOR").build()));
        assertThrows(AppException.class, () -> catalogue.delete("ADMIN"));
        verify(roles, never()).save(any());
        verify(roles, never()).deleteById(any());
    }
}
