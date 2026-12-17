package com.ccadro.asset.service;

import java.sql.Timestamp;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.ccadro.asset.dto.request.ContainerNoteRequest;
import com.ccadro.asset.dto.response.ContainerNoteResponse;
import com.ccadro.asset.exception.AppException;
import com.ccadro.asset.exception.ErrorCode;
import com.ccadro.asset.repository.ContainerRepository;
import com.ccadro.asset.repository.custom.ContainerDispatchNoteRepositoryCustom;
import com.ccadro.security.ServiceActor;
import com.ccadro.security.ServicePermissions;

import lombok.AccessLevel;
import lombok.RequiredArgsConstructor;
import lombok.experimental.FieldDefaults;

@Service
@RequiredArgsConstructor
@FieldDefaults(level = AccessLevel.PRIVATE, makeFinal = true)
public class ContainerDispatchNoteApplicationService {
    private final ContainerDispatchNoteRepositoryCustom queries;

    private final ContainerRepository containers;

    @PreAuthorize(ServicePermissions.FLEET_OPERATIONS)
    public List<ContainerNoteResponse> list(String code, ServiceActor caller) {
        if (containers
                .findByContainerCode(code)
                .filter(c -> !Boolean.TRUE.equals(c.getIsDeleted()))
                .isEmpty()) {
            throw new AppException(ErrorCode.CONTAINER_NOT_FOUND);
        }
        return queries.findContainerDispatchNote(code);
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
        queries.insertContainerDispatchNote(
                note.id(), code, note.category(), note.content(), note.createdBy(), Timestamp.from(note.createdAt()));
        return note;
    }
}
