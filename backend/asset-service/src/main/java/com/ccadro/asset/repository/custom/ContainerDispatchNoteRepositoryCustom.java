package com.ccadro.asset.repository.custom;

import java.sql.Timestamp;
import java.util.List;
import java.util.UUID;

import com.ccadro.asset.dto.response.ContainerNoteResponse;

/** Persistence operations for this feature. Transaction boundaries belong to the calling service. */
public interface ContainerDispatchNoteRepositoryCustom {
    List<ContainerNoteResponse> findContainerDispatchNote(String code);

    int insertContainerDispatchNote(
            UUID id, String code, String category, String content, String createdBy, Timestamp createdAt);
}
