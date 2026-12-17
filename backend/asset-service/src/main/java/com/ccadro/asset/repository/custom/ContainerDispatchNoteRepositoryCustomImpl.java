package com.ccadro.asset.repository.custom;

import java.sql.Timestamp;
import java.util.List;
import java.util.UUID;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

import com.ccadro.asset.dto.response.ContainerNoteResponse;
import com.ccadro.database.utils.SqlValues;

import lombok.RequiredArgsConstructor;

@Repository
@RequiredArgsConstructor
public class ContainerDispatchNoteRepositoryCustomImpl implements ContainerDispatchNoteRepositoryCustom {
    private final JdbcTemplate jdbc;

    @Override
    public List<ContainerNoteResponse> findContainerDispatchNote(String code) {
        return jdbc.query(
                """
                SELECT id, category, content, created_by, created_at FROM container_dispatch_note
                 WHERE container_code = ? ORDER BY created_at DESC, id DESC LIMIT 30
                """,
                (row, index) -> new ContainerNoteResponse(
                        SqlValues.uuid(row, "id"),
                        row.getString("category"),
                        row.getString("content"),
                        row.getString("created_by"),
                        row.getTimestamp("created_at").toInstant()),
                code);
    }

    @Override
    public int insertContainerDispatchNote(
            UUID id, String code, String category, String content, String createdBy, Timestamp createdAt) {
        return jdbc.update(
                """
                INSERT INTO container_dispatch_note(id, container_code, category, content, created_by, created_at)
                VALUES (?, ?, ?, ?, ?, ?)
                """,
                id,
                code,
                category,
                content,
                createdBy,
                createdAt);
    }
}
