package com.ccadro.hubshipper.repository.custom;

import java.util.List;
import java.util.Map;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

import lombok.RequiredArgsConstructor;

@Repository
@RequiredArgsConstructor
public class HubInboundQueryRepositoryCustomImpl implements HubInboundQueryRepositoryCustom {
    private final JdbcTemplate db;

    @Override
    public List<Map<String, Object>> findInboundForHub(String hub) {
        return db.queryForList(HubInboundSql.SELECT + " WHERE hub_code=? ORDER BY updated_at DESC,id DESC", hub);
    }
}
