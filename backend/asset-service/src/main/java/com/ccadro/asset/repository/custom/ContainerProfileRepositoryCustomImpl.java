package com.ccadro.asset.repository.custom;

import java.util.List;
import java.util.Map;
import java.util.UUID;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

import lombok.RequiredArgsConstructor;

@Repository
@RequiredArgsConstructor
public class ContainerProfileRepositoryCustomImpl implements ContainerProfileRepositoryCustom {
    private final JdbcTemplate jdbc;

    @Override
    public List<Map<String, String>> findCompanies(UUID responsibleCompanyId) {
        return jdbc.query(
                """
                    SELECT company_code, company_name FROM companies WHERE id = ? AND NOT is_deleted
                    """,
                (row, index) -> Map.of("code", row.getString(1), "name", row.getString(2)),
                responsibleCompanyId);
    }

    @Override
    public int insertContainerDispatchNote(String code, String content, String username) {
        return jdbc.update(
                """
                INSERT INTO container_dispatch_note(container_code, category, content, created_by)
                VALUES (?, 'OPERATIONS', ?, ?)
                """,
                code,
                content,
                username);
    }
}
