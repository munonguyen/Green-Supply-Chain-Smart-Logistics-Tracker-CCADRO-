package com.ccadro.hubshipper.dto.response;

import java.util.List;

import com.ccadro.hubshipper.entity.*;

import lombok.*;
import lombok.experimental.FieldDefaults;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
@FieldDefaults(level = AccessLevel.PRIVATE)
public class HubShipperWorkspaceResponse {
    java.util.List<java.util.Map<String, Object>> incomingHandovers;
    String isolatedHubCode;
    boolean strictHubIsolationEnforced;
    LocalDistributionHub hub;
    HubShipperPolicy policy;
    HubLocalShipper activeShipper;
    List<HubLocalShipper> hubShippers;
    List<HubTaskRangeAssignment> rangeAssignments;
    List<ContainerCargoManifestItem> manifestItems;
    List<HubShipperShiftSettlement> shiftSettlements;
    List<HubShipperCodRemittance> codRemittances;
}
