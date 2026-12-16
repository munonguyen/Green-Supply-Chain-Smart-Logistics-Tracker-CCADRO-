package com.ccadro.asset.service;

import java.time.Instant;
import java.util.*;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.ccadro.asset.dto.request.ContainerNoteRequest;
import com.ccadro.asset.dto.response.ContainerNoteResponse;
import com.ccadro.asset.exception.AppException;
import com.ccadro.asset.exception.ErrorCode;
import com.ccadro.asset.repository.ContainerRepository;
import com.ccadro.security.ServiceActor;
import com.ccadro.security.ServicePermissions;

import lombok.AccessLevel;
import lombok.RequiredArgsConstructor;
import lombok.experimental.FieldDefaults;

@Service
@RequiredArgsConstructor
@FieldDefaults(level = AccessLevel.PRIVATE, makeFinal = true)
public class ContainerDispatchNoteApplicationService {
    private final JdbcTemplate jdbc;
    private final ContainerRepository containers;

    @PreAuthorize(ServicePermissions.FLEET_OPERATIONS)
    public List<ContainerNoteResponse> list(String code, ServiceActor caller) {
        if (containers
                .findByContainerCode(code)
                .filter(c -> !Boolean.TRUE.equals(c.getIsDeleted()))
                .isEmpty()) {
            throw new AppException(ErrorCode.CONTAINER_NOT_FOUND);
        }
        return jdbc.query(
                """
                SELECT id, category, content, created_by, created_at FROM container_dispatch_note
                 WHERE container_code = ? ORDER BY created_at DESC, id DESC LIMIT 30
                """,
                (row, index) -> new ContainerNoteResponse(
                        com.ccadro.database.SqlValues.uuid(row, "id"),
                        row.getString("category"),
                        row.getString("content"),
                        row.getString("created_by"),
                        row.getTimestamp("created_at").toInstant()),
                code);
    }

    @PreAuthorize(ServicePermissions.FLEET_OPERATIONS)
    @Transactional
    public ContainerNoteResponse create(String code, ContainerNoteRequest request, ServiceActor caller) {
        if (caller.username() == null || caller.username().isBlank()) throw new AppException(ErrorCode.UNAUTHENTICATED);
        var container = containers
                .findForControlUpdate(code)
                .orElseThrow(() -> new AppException(ErrorCode.CONTAINER_NOT_FOUND));
        if (Boolean.TRUE.equals(container.getIsDeleted())) throw new AppException(ErrorCode.CONTAINER_NOT_FOUND);
        ContainerNoteResponse note = new ContainerNoteResponse(
                UUID.randomUUID(), request.category(), request.content().trim(), caller.username(), Instant.now());
        jdbc.update(
                """
                INSERT INTO container_dispatch_note(id, container_code, category, content, created_by, created_at)
                VALUES (?, ?, ?, ?, ?, ?)
                """,
                note.id(),
                code,
                note.category(),
                note.content(),
                note.createdBy(),
                java.sql.Timestamp.from(note.createdAt()));
        return note;
    }
}
