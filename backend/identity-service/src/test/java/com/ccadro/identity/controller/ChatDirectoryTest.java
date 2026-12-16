package com.ccadro.identity.controller;

import static org.assertj.core.api.Assertions.*;
import static org.mockito.Mockito.*;

import java.time.Instant;
import java.util.*;

import org.junit.jupiter.api.Test;

import com.ccadro.identity.entity.*;
import com.ccadro.identity.repository.UserRepository;

class ChatDirectoryTest {
    @Test
    void directoryIsAuthenticatedAndProjectsOnlyMinimalActiveAccountFields() {
        var users = mock(UserRepository.class);
        var service = new com.ccadro.identity.service.ChatDirectoryService(users);
        User active = User.builder()
                .username("alice")
                .firstName("Alice")
                .lastName("Nguyen")
                .email("private@example.com")
                .password("private-hash")
                .nationalId("private-id")
                .roles(Set.of(Role.builder().name("DRIVER").build()))
                .build();
        User deleted = User.builder().username("deleted").isDeleted(true).build();
        User disabled = User.builder().username("disabled").status("SUSPENDED").build();
        User locked = User.builder()
                .username("locked")
                .lockedUntil(Instant.now().plusSeconds(60))
                .build();
        when(users.findAll()).thenReturn(List.of(active, deleted, disabled, locked));
        var result = service.listActiveAccounts();
        assertThat(result).hasSize(1);
        assertThat(result.get(0))
                .containsExactlyInAnyOrderEntriesOf(
                        Map.of("username", "alice", "fullName", "Alice Nguyen", "role", "DRIVER"));
    }
}
