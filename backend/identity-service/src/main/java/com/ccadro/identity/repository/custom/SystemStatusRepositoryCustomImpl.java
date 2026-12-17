package com.ccadro.identity.repository.custom;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

import lombok.RequiredArgsConstructor;

@Repository
@RequiredArgsConstructor
public class SystemStatusRepositoryCustomImpl implements SystemStatusRepositoryCustom {
    private final JdbcTemplate jdbcTemplate;

    @Override
    public String findCheckhealth() {
        return jdbcTemplate.queryForObject(
                "SELECT CONCAT(VERSION(),' SRID=',ST_SRID(ST_SRID(POINT(106.7,10.8),4326)))", String.class);
    }
}
