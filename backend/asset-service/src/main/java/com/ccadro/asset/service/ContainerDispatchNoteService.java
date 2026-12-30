package com.ccadro.asset.service;

import com.ccadro.asset.controller.ContainerDispatchNoteController.Note;
import com.ccadro.asset.controller.ContainerDispatchNoteController.NoteRequest;
import com.ccadro.asset.entity.Container;
import com.ccadro.asset.exception.AppException;
import com.ccadro.asset.exception.ErrorCode;
import com.ccadro.asset.repository.ContainerRepository;
import com.ccadro.database.SqlValues;
import java.sql.Timestamp;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
public class ContainerDispatchNoteService {

    private final JdbcTemplate jdbc;
    private final ContainerRepository containers;

    public List<Note> list(String code) {
        if (containers.findByContainerCode(code).filter(c -> !Boolean.TRUE.equals(c.getIsDeleted())).isEmpty()) {
            throw new AppException(ErrorCode.CONTAINER_NOT_FOUND);
        }
        return jdbc.query(
                """
                SELECT id, category, content, created_by, created_at FROM container_dispatch_note
                 WHERE container_code = ? ORDER BY created_at DESC, id DESC LIMIT 30
                """,
                (row, index) -> new Note(
                        SqlValues.uuid(row, "id"),
                        row.getString("category"),
                        row.getString("content"),
                        row.getString("created_by"),
                        row.getTimestamp("created_at").toInstant()),
                code);
    }

    @Transactional
    public Note create(String code, NoteRequest request, String username) {
        Container container = containers
                .findForControlUpdate(code)
                .orElseThrow(() -> new AppException(ErrorCode.CONTAINER_NOT_FOUND));
        if (Boolean.TRUE.equals(container.getIsDeleted())) {
            throw new AppException(ErrorCode.CONTAINER_NOT_FOUND);
        }
        Note note = new Note(UUID.randomUUID(), request.category(), request.content().trim(), username, Instant.now());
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
                Timestamp.from(note.createdAt()));
        return note;
    }
}
