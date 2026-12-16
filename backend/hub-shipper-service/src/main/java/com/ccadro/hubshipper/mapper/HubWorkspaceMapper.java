package com.ccadro.hubshipper.mapper;

import java.util.List;

import org.mapstruct.*;

import com.ccadro.hubshipper.dto.HubAuthContext;
import com.ccadro.hubshipper.dto.response.HubShipperWorkspaceResponse;
import com.ccadro.hubshipper.entity.*;

@Mapper(componentModel = "spring", unmappedTargetPolicy = ReportingPolicy.ERROR)
public interface HubWorkspaceMapper {
    @Mapping(target = "incomingHandovers", ignore = true)
    @Mapping(target = "isolatedHubCode", source = "hubCode")
    @Mapping(target = "strictHubIsolationEnforced", constant = "true")
    @Mapping(target = "shiftSettlements", ignore = true)
    @Mapping(target = "codRemittances", ignore = true)
    HubShipperWorkspaceResponse workspace(
            String hubCode,
            LocalDistributionHub hub,
            HubShipperPolicy policy,
            HubLocalShipper activeShipper,
            List<HubLocalShipper> hubShippers,
            List<HubTaskRangeAssignment> rangeAssignments,
            List<ContainerCargoManifestItem> manifestItems);

    @Mapping(target = "incomingHandovers", ignore = true)
    @Mapping(target = "isolatedHubCode", source = "hubCode")
    @Mapping(target = "strictHubIsolationEnforced", constant = "true")
    @Mapping(target = "codRemittances", ignore = true)
    HubShipperWorkspaceResponse workspace(
            String hubCode,
            LocalDistributionHub hub,
            HubShipperPolicy policy,
            HubLocalShipper activeShipper,
            List<HubLocalShipper> hubShippers,
            List<HubTaskRangeAssignment> rangeAssignments,
            List<ContainerCargoManifestItem> manifestItems,
            List<HubShipperShiftSettlement> shiftSettlements);

    @Mapping(target = "incomingHandovers", ignore = true)
    @Mapping(target = "isolatedHubCode", source = "hubCode")
    @Mapping(target = "strictHubIsolationEnforced", constant = "true")
    HubShipperWorkspaceResponse workspace(
            String hubCode,
            LocalDistributionHub hub,
            HubShipperPolicy policy,
            HubLocalShipper activeShipper,
            List<HubLocalShipper> hubShippers,
            List<HubTaskRangeAssignment> rangeAssignments,
            List<ContainerCargoManifestItem> manifestItems,
            List<HubShipperShiftSettlement> shiftSettlements,
            List<HubShipperCodRemittance> codRemittances);

    @Mapping(target = "username", source = "username")
    @Mapping(target = "scope", source = "scope")
    @Mapping(target = "assignedHubCode", source = "hubCode")
    @Mapping(target = "assignedShipperCode", source = "shipperCode")
    HubAuthContext authContext(String username, String scope, String hubCode, String shipperCode);

    @Mapping(target = "username", source = "username")
    @Mapping(target = "scope", expression = "java(caller.scope())")
    @Mapping(target = "assignedHubCode", source = "hubCode")
    @Mapping(target = "assignedShipperCode", source = "shipperCode")
    HubAuthContext authContext(com.ccadro.security.ServiceActor caller);
}
