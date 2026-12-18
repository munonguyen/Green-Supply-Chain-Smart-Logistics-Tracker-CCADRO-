package com.ccadro.hubshipper.service;

import java.util.List;

import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.stereotype.Service;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;

import com.ccadro.hubshipper.dto.HubAuthContext;
import com.ccadro.hubshipper.dto.request.*;
import com.ccadro.hubshipper.dto.response.HubShipperWorkspaceResponse;
import com.ccadro.hubshipper.entity.*;
import com.ccadro.hubshipper.mapper.HubWorkspaceMapper;
import com.ccadro.security.ServiceActor;
import com.ccadro.security.ServicePermissions;

import lombok.AccessLevel;
import lombok.RequiredArgsConstructor;
import lombok.experimental.FieldDefaults;

@Service
@RequiredArgsConstructor
@FieldDefaults(level = AccessLevel.PRIVATE, makeFinal = true)
@PreAuthorize(ServicePermissions.ADMIN)
public class HubShipperApplicationService {
    HubPagedWorkspaceService pagedWorkspace;
    HubWorkspaceMapper workspaceMapper;
    HubShipperWorkspaceService workspaceService;

    @PreAuthorize(ServicePermissions.HUB_READ)
    public SseEmitter streamWorkspaceEvents(String hubCode, ServiceActor caller) {
        HubAuthContext authContext = workspaceMapper.authContext(caller);
        return workspaceService.subscribeWorkspaceStream(hubCode, authContext);
    }

    @PreAuthorize(ServicePermissions.HUB_READ)
    public HubShipperWorkspaceResponse getIsolatedWorkspace(
            String username,
            String hubCode,
            String shipperCode,
            String q,
            boolean includeDeleted,
            ServiceActor caller) {
        HubAuthContext authContext = workspaceMapper.authContext(caller);
        return workspaceService.getIsolatedWorkspace(username, hubCode, shipperCode, q, includeDeleted, authContext);
    }

    @PreAuthorize(ServicePermissions.HUB_READ)
    public HubPagedWorkspaceService.Result pagedWorkspace(java.util.Map<String, String> params, ServiceActor caller) {
        return pagedWorkspace.read(params, workspaceMapper.authContext(caller));
    }

    @PreAuthorize(ServicePermissions.HUB_READ)
    public ContainerCargoManifestItem item(String itemCode, ServiceActor caller) {
        return pagedWorkspace.item(itemCode, workspaceMapper.authContext(caller));
    }

    @PreAuthorize(ServicePermissions.HUB_WORK)
    public HubLocalShipper checkInHubShift(String shipperCode, ServiceActor caller) {
        HubAuthContext authContext = workspaceMapper.authContext(caller);
        return workspaceService.checkInHubShift(shipperCode, authContext);
    }

    @PreAuthorize(ServicePermissions.HUB_WORK)
    public HubLocalShipper endShiftCheckout(String shipperCode, ServiceActor caller) {
        HubAuthContext authContext = workspaceMapper.authContext(caller);
        return workspaceService.endShiftCheckout(shipperCode, authContext);
    }

    @PreAuthorize(ServicePermissions.HUB_WORK)
    public HubShipperCodRemittance remitCodCash(RemitCodCashRequest request, ServiceActor caller) {
        HubAuthContext authContext = workspaceMapper.authContext(caller);
        return workspaceService.remitCodCash(request, authContext);
    }

    @PreAuthorize(ServicePermissions.HUB_WORK)
    public HubShipperCodRemittance confirmCash(String receiptCode, ConfirmCodRequest request, ServiceActor caller) {
        return workspaceService.confirmCodRemittance(receiptCode, request, workspaceMapper.authContext(caller));
    }

    @PreAuthorize(ServicePermissions.HUB_WORK)
    public ContainerCargoManifestItem confirmQr(String itemCode, ConfirmCodRequest request, ServiceActor caller) {
        return workspaceService.confirmQrCod(itemCode, request, workspaceMapper.authContext(caller));
    }

    @PreAuthorize(ServicePermissions.HUB_WORK)
    public HubTaskRangeAssignment assignTaskByCodeRange(AssignTaskRangeRequest request, ServiceActor caller) {
        HubAuthContext authContext = workspaceMapper.authContext(caller);
        return workspaceService.assignTaskByCodeRange(request, authContext);
    }

    @PreAuthorize(ServicePermissions.HUB_WORK)
    public List<ContainerCargoManifestItem> batchPickupItems(BatchPickupScanRequest request, ServiceActor caller) {
        HubAuthContext authContext = workspaceMapper.authContext(caller);
        return workspaceService.batchPickupItems(request, authContext);
    }

    @PreAuthorize(ServicePermissions.HUB_WORK)
    public ContainerCargoManifestItem executeItemFieldAction(
            String itemCode, ItemFieldActionRequest request, ServiceActor caller) {
        HubAuthContext authContext = workspaceMapper.authContext(caller);
        return workspaceService.executeItemFieldAction(itemCode, request, authContext);
    }

    @PreAuthorize(ServicePermissions.HUB_WORK)
    public ContainerCargoManifestItem submitItemTrackingAndPhotoPod(
            String itemCode, SubmitPhotoPodRequest request, ServiceActor caller) {
        HubAuthContext authContext = workspaceMapper.authContext(caller);
        return workspaceService.submitItemTrackingAndPhotoPod(itemCode, request, authContext);
    }

    @PreAuthorize(ServicePermissions.HUB_WORK)
    public HubLocalShipper updateShipperTelemetryAndShift(
            String shipperCode, ShipperTelemetryUpdateRequest request, ServiceActor caller) {
        HubAuthContext authContext = workspaceMapper.authContext(caller);
        return workspaceService.updateShipperTelemetryAndShift(shipperCode, request, authContext);
    }

    @PreAuthorize(ServicePermissions.HUB_WORK)
    public HubShipperShiftSettlement settleShiftPod(SettleShiftPodRequest request, ServiceActor caller) {
        HubAuthContext authContext = workspaceMapper.authContext(caller);
        return workspaceService.settleShiftPod(request, authContext);
    }

    @PreAuthorize(ServicePermissions.HUB_WORK)
    public ContainerCargoManifestItem softDeleteManifestItem(String itemCode, ServiceActor caller) {
        HubAuthContext authContext = workspaceMapper.authContext(caller);
        return workspaceService.softDeleteManifestItem(itemCode, authContext);
    }

    @PreAuthorize(ServicePermissions.HUB_WORK)
    public ContainerCargoManifestItem restoreManifestItem(String itemCode, ServiceActor caller) {
        HubAuthContext authContext = workspaceMapper.authContext(caller);
        return workspaceService.restoreManifestItem(itemCode, authContext);
    }

    @PreAuthorize(ServicePermissions.HUB_WORK)
    public HubLocalShipper updateShipperProfile(
            String shipperCode, UpdateShipperProfileRequest request, ServiceActor caller) {
        HubAuthContext authContext = workspaceMapper.authContext(caller);
        return workspaceService.updateShipperProfile(shipperCode, request, authContext);
    }

    @PreAuthorize(ServicePermissions.HUB_WORK)
    public HubLocalShipper verifyShipperKyc(String shipperCode, VerifyShipperKycRequest request, ServiceActor caller) {
        HubAuthContext authContext = workspaceMapper.authContext(caller);
        return workspaceService.verifyShipperKyc(shipperCode, request, authContext);
    }
}
