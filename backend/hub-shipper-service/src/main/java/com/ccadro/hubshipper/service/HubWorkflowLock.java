package com.ccadro.hubshipper.service;

import java.util.*;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;

/** Serialize writes within one hub. Used inside the caller's READ_COMMITTED transaction. */
@Component
public class HubWorkflowLock {
  private final JdbcTemplate db;

  public HubWorkflowLock(JdbcTemplate db) {
    this.db = db;
  }

  public void hub(String code) {
    if (code == null
        || db.queryForList(
                "SELECT hub_code FROM local_distribution_hub WHERE hub_code=? FOR UPDATE",
                String.class,
                code.trim())
            .isEmpty()) throw new IllegalArgumentException("Không tìm thấy Trụ sở");
  }

  public void shipper(String code) {
    var rows =
        db.queryForList(
            "SELECT hub_code FROM hub_local_shipper WHERE shipper_code=?",
            String.class,
            code.trim());
    if (rows.isEmpty()) throw new IllegalArgumentException("Không tìm thấy Shipper");
    hub(rows.get(0));
  }

  public void items(List<String> codes) {
    var hubs = new TreeSet<String>();
    for (String code : codes) {
      var rows =
          db.queryForList(
              "SELECT hub_code FROM container_cargo_manifest_item WHERE item_code=?",
              String.class,
              code.trim().toUpperCase(Locale.ROOT));
      if (rows.isEmpty()) throw new IllegalArgumentException("Không tìm thấy kiện hàng");
      hubs.add(rows.get(0));
    }
    hubs.forEach(this::hub);
  }
}
