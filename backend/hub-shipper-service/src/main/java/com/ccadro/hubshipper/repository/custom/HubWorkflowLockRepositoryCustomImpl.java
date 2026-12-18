package com.ccadro.hubshipper.repository.custom;

import java.util.List;
import java.util.Map;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

import lombok.RequiredArgsConstructor;

@Repository
@RequiredArgsConstructor
public class HubWorkflowLockRepositoryCustomImpl implements HubWorkflowLockRepositoryCustom {
    private final JdbcTemplate db;

    @Override
    public List<String> lockLocalDistributionHub(String code) {
        return db.queryForList(
                "SELECT hub_code FROM local_distribution_hub WHERE hub_code=? FOR UPDATE", String.class, code);
    }

    @Override
    public List<String> lockHubLocalShipper(String code) {
        return db.queryForList(
                "SELECT shipper_code FROM hub_local_shipper WHERE shipper_code=? FOR UPDATE", String.class, code);
    }

    @Override
    public List<Map<String, Object>> findContainerCargoManifestItem(String key) {
        return db.queryForList(
                "SELECT assigned_shipper_code FROM container_cargo_manifest_item WHERE item_code=?", key);
    }

    @Override
    public List<Map<String, Object>> lockContainerCargoManifestItem(String key) {
        return db.queryForList(
                "SELECT assigned_shipper_code FROM container_cargo_manifest_item WHERE item_code=?" + " FOR UPDATE",
                key);
    }
}
