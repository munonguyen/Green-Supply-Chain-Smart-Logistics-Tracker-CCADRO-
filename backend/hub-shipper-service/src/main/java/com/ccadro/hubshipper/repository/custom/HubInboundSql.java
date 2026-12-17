package com.ccadro.hubshipper.repository.custom;

final class HubInboundSql {
    private HubInboundSql() {}

    static final String SELECT =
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
}
