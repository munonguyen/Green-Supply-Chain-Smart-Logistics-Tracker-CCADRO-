package com.ccadro.hubshipper.service;

import java.util.List;
import java.util.Map;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;

/** Inbound display projection; hub scope is resolved and authorized by WorkspaceService. */
@Component
public class HubInboundQuery {
  public static final String SELECT =
      """
SELECT container_code AS containerCode, shipment_code AS shipmentCode, hub_code AS hubCode,
  destination_hub AS destinationHub, shipper_company AS shipperCompany,
  external_system_name AS externalSystemName, external_tracking_ref AS externalTrackingRef,
  dock_gate AS dockGate, handover_status AS handoverStatus,
  manifest_parcel_count AS manifestParcelCount, manifest_total_weight_kg AS manifestTotalWeightKg,
  manifest_ingested AS manifestIngested, manifest_ingested_at AS manifestIngestedAt,
  updated_at AS updatedAt
FROM third_party_shipper_handover
""";
  private final JdbcTemplate db;

  public HubInboundQuery(JdbcTemplate db) {
    this.db = db;
  }

  public List<Map<String, Object>> forHub(String hub) {
    return db.queryForList(SELECT + " WHERE hub_code=? ORDER BY updated_at DESC,id DESC", hub);
  }
}
