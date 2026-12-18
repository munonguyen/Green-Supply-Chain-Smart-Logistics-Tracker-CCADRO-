package com.ccadro.asset.controller;

import java.util.List;
import java.util.UUID;

import jakarta.validation.Valid;

import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;

import com.ccadro.asset.dto.ApiResponse;
import com.ccadro.asset.dto.request.ContainerAssignTripRequest;
import com.ccadro.asset.dto.request.ContainerCreateRequest;
import com.ccadro.asset.dto.request.ContainerCscUpdateRequest;
import com.ccadro.asset.dto.request.ContainerEpodRequest;
import com.ccadro.asset.dto.request.ContainerManifestItemCreateRequest;
import com.ccadro.asset.dto.request.ContainerTelemetryUpdateRequest;
import com.ccadro.asset.dto.request.DriverCreateRequest;
import com.ccadro.asset.dto.request.DriverDispatchMessageRequest;
import com.ccadro.asset.dto.request.DriverReviewRequest;
import com.ccadro.asset.dto.request.DriverUpdateRequest;
import com.ccadro.asset.dto.request.ManifestItemAssignRequest;
import com.ccadro.asset.dto.request.ManifestItemStatusUpdateRequest;
import com.ccadro.asset.dto.request.PreTripInspectionRequest;
import com.ccadro.asset.dto.request.ThirdPartyHandoverUpdateRequest;
import com.ccadro.asset.dto.request.VehicleCreateRequest;
import com.ccadro.asset.dto.request.VehicleMaintenanceRequest;
import com.ccadro.asset.dto.response.ContainerCargoManifestItemResponse;
import com.ccadro.asset.dto.response.ContainerResponse;
import com.ccadro.asset.dto.response.DriverDispatchAssessment;
import com.ccadro.asset.dto.response.DriverDispatchMessageResponse;
import com.ccadro.asset.dto.response.DriverResponse;
import com.ccadro.asset.dto.response.DriverReviewResponse;
import com.ccadro.asset.dto.response.HubLocalShipperResponse;
import com.ccadro.asset.dto.response.LocalDistributionHubResponse;
import com.ccadro.asset.dto.response.PreTripInspectionResponse;
import com.ccadro.asset.dto.response.ReviewableTripResponse;
import com.ccadro.asset.dto.response.ThirdPartyHandoverResponse;
import com.ccadro.asset.dto.response.VehicleMaintenanceResponse;
import com.ccadro.asset.dto.response.VehicleResponse;
import com.ccadro.asset.entity.enums.ContainerStatus;
import com.ccadro.asset.entity.enums.DriverStatus;
import com.ccadro.asset.entity.enums.VehicleStatus;
import com.ccadro.asset.service.AssetApplicationService;
import com.ccadro.asset.service.AssetService;
import com.ccadro.asset.service.DriverDispatchEligibility;
import com.ccadro.asset.service.DriverDutyAccess;
import com.ccadro.security.ServiceActor;
import com.ccadro.security.ServicePermissions;

import lombok.AccessLevel;
import lombok.RequiredArgsConstructor;
import lombok.experimental.FieldDefaults;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;

@RestController
@RequestMapping("/api/v1/assets")
@RequiredArgsConstructor
@FieldDefaults(level = AccessLevel.PRIVATE, makeFinal = true)
@Tag(
        name = "Asset Management",
        description = "UC01, UC02, UC03 - Fleet vehicles, drivers, smart containers, maintenance & pre-trip"
                + " safety inspection")
@PreAuthorize(ServicePermissions.ADMIN)
public class AssetController {
    AssetApplicationService application;

    AssetService assetService;
    DriverDutyAccess driverDuty;

    // --- UC01: Vehicles ---
    @GetMapping("/vehicles")
    @Operation(summary = "List all vehicles with Elastic search (?q=) and soft-delete filter (UC01)")
    @PreAuthorize(ServicePermissions.FLEET_READ)
    public ApiResponse<List<VehicleResponse>> getVehicles(
            @RequestParam(required = false) String q,
            @RequestParam(required = false, defaultValue = "false") boolean includeDeleted) {
        return ApiResponse.success(assetService.getAllVehiclesResponse(q, includeDeleted));
    }

    @DeleteMapping("/vehicles/{id}")
    @Operation(summary = "Soft delete vehicle")
    @PreAuthorize(ServicePermissions.FLEET_OPERATIONS)
    public ApiResponse<VehicleResponse> softDeleteVehicle(
            @PathVariable UUID id, @AuthenticationPrincipal ServiceActor caller) {
        return ApiResponse.success("Đã xóa mềm phương tiện", assetService.softDeleteVehicle(id, caller.username()));
    }

    @PostMapping("/vehicles/{id}/restore")
    @Operation(summary = "Restore soft-deleted vehicle")
    @PreAuthorize(ServicePermissions.FLEET_OPERATIONS)
    public ApiResponse<VehicleResponse> restoreVehicle(@PathVariable UUID id) {
        return ApiResponse.success("Đã khôi phục phương tiện", assetService.restoreVehicle(id));
    }

    @GetMapping("/vehicles/{id}")
    @Operation(summary = "Get vehicle by ID")
    @PreAuthorize("hasAuthority('INTERNAL_SERVICE') or " + ServicePermissions.FLEET_READ)
    public ApiResponse<VehicleResponse> getVehicleById(@PathVariable UUID id) {
        return ApiResponse.success(assetService.getVehicleResponseById(id));
    }

    @PostMapping("/vehicles")
    @Operation(summary = "Register new vehicle (UC01, BRULE-02)")
    @PreAuthorize(ServicePermissions.FLEET_OPERATIONS)
    public ApiResponse<VehicleResponse> createVehicle(@RequestBody @Valid VehicleCreateRequest request) {
        return ApiResponse.success("Đăng ký phương tiện thành công", assetService.createVehicle(request));
    }

    @PutMapping("/vehicles/{id}/status")
    @Operation(summary = "Update vehicle operational status")
    @PreAuthorize("hasAuthority('INTERNAL_SERVICE') or " + ServicePermissions.FLEET_OPERATIONS)
    public ApiResponse<VehicleResponse> updateVehicleStatus(@PathVariable UUID id, @RequestParam VehicleStatus status) {
        return ApiResponse.success(
                "Cập nhật trạng thái phương tiện thành công", assetService.updateVehicleStatus(id, status));
    }

    // --- UC01: Drivers & Grab Driver Profile Operations ---
    private DriverDispatchEligibility driverEligibility;

    @GetMapping("/drivers/dispatch-eligibility")
    @PreAuthorize(ServicePermissions.FLEET_OPERATIONS)
    public ApiResponse<List<DriverDispatchAssessment>> getDispatchDrivers() {
        return ApiResponse.success(driverEligibility.list());
    }

    @GetMapping("/drivers/dispatch-eligibility/{id}")
    @PreAuthorize("hasAuthority('INTERNAL_SERVICE') or " + ServicePermissions.FLEET_OPERATIONS)
    public ApiResponse<DriverDispatchAssessment> getDriverEligibility(@PathVariable UUID id) {
        return ApiResponse.success(driverEligibility.get(id));
    }

    @GetMapping("/drivers")
    @Operation(
            summary = "List all drivers with Elastic search (?q=), soft-delete, status and licenseClass filters"
                    + " (UC01)")
    @PreAuthorize(ServicePermissions.FLEET_CUSTOMER_READ)
    public ApiResponse<List<DriverResponse>> getDrivers(
            @RequestParam(required = false) DriverStatus status,
            @RequestParam(required = false) String licenseClass,
            @RequestParam(required = false) String q,
            @RequestParam(required = false, defaultValue = "false") boolean includeDeleted) {
        return ApiResponse.success(assetService.getAllDriversResponse(status, licenseClass, q, includeDeleted));
    }

    @DeleteMapping("/drivers/{id}")
    @Operation(summary = "Soft delete driver profile")
    @PreAuthorize(ServicePermissions.FLEET_OPERATIONS)
    public ApiResponse<DriverResponse> softDeleteDriver(
            @PathVariable UUID id, @AuthenticationPrincipal ServiceActor caller) {
        return ApiResponse.success("Đã xóa mềm hồ sơ tài xế", assetService.softDeleteDriver(id, caller.username()));
    }

    @PostMapping("/drivers/{id}/restore")
    @Operation(summary = "Restore soft-deleted driver profile")
    @PreAuthorize(ServicePermissions.FLEET_OPERATIONS)
    public ApiResponse<DriverResponse> restoreDriver(@PathVariable UUID id) {
        return ApiResponse.success("Đã khôi phục hồ sơ tài xế", assetService.restoreDriver(id));
    }

    @GetMapping("/drivers/me")
    @Operation(summary = "Resolve driver profile from the verified principal")
    @PreAuthorize(ServicePermissions.FLEET_CUSTOMER_READ)
    public ApiResponse<DriverResponse> getCurrentDriver(@AuthenticationPrincipal ServiceActor caller) {
        return ApiResponse.success(assetService.getCurrentDriverProfile(caller.username(), caller.scope()));
    }

    @GetMapping("/drivers/{id}")
    @Operation(summary = "Get full Grab-style driver profile by ID")
    @PreAuthorize("hasAuthority('INTERNAL_SERVICE') or " + ServicePermissions.FLEET_CUSTOMER_READ)
    public ApiResponse<DriverResponse> getDriverById(@PathVariable UUID id) {
        return ApiResponse.success(assetService.getDriverResponseById(id));
    }

    @PostMapping("/drivers")
    @Operation(summary = "Register new driver profile (UC01, BRULE-02)")
    @PreAuthorize(ServicePermissions.ADMIN)
    public ApiResponse<DriverResponse> createDriver(@RequestBody @Valid DriverCreateRequest request) {
        return ApiResponse.success("Đăng ký hồ sơ tài xế thành công", assetService.createDriver(request));
    }

    @PutMapping("/drivers/{id}")
    @Operation(summary = "Update driver personal info, license FC dossier, HOS hours & pre-trip status")
    @PreAuthorize(ServicePermissions.FLEET_OPERATIONS)
    public ApiResponse<DriverResponse> updateDriverProfile(
            @PathVariable UUID id, @RequestBody @Valid DriverUpdateRequest request) {
        return ApiResponse.success("Cập nhật hồ sơ tài xế thành công", assetService.updateDriverProfile(id, request));
    }

    @PutMapping("/drivers/{id}/status")
    @Operation(summary = "Update driver duty status with HOS validation")
    @PreAuthorize("hasAuthority('INTERNAL_SERVICE') or " + ServicePermissions.FLEET_READ)
    public ApiResponse<DriverResponse> updateDriverStatus(
            @PathVariable UUID id, @RequestParam DriverStatus status, @AuthenticationPrincipal ServiceActor caller) {
        return ApiResponse.success(
                "Cập nhật trạng thái tài xế thành công",
                driverDuty.change(id, status, caller.username(), caller.scope()));
    }

    @GetMapping("/drivers/{id}/reviews")
    @Operation(summary = "List B2B customer star reviews for a driver")
    @PreAuthorize(ServicePermissions.CUSTOMER_OPERATIONS)
    public ApiResponse<List<DriverReviewResponse>> getDriverReviews(@PathVariable UUID id) {
        return ApiResponse.success(assetService.getDriverReviews(id));
    }

    @GetMapping("/drivers/{id}/reviewable-trips")
    @PreAuthorize("hasRole('CUSTOMER')")
    public ApiResponse<List<ReviewableTripResponse>> reviewableTrips(
            @PathVariable UUID id, @AuthenticationPrincipal ServiceActor caller) {
        return ApiResponse.success(assetService.getReviewableTrips(id, caller.username()));
    }

    @PostMapping("/drivers/{id}/reviews")
    @Operation(summary = "Submit Grab-style star rating and review for a driver")
    @PreAuthorize("hasRole('CUSTOMER')")
    public ApiResponse<DriverReviewResponse> addDriverReview(
            @PathVariable UUID id,
            @RequestBody @Valid DriverReviewRequest request,
            @AuthenticationPrincipal ServiceActor caller) {
        return ApiResponse.success(
                "Ghi nhận đánh giá tài xế thành công", assetService.addDriverReview(id, request, caller.username()));
    }

    @GetMapping("/drivers/{id}/messages")
    @Operation(summary = "List dispatch commands/messages sent to driver Cabin OS")
    @PreAuthorize(ServicePermissions.MESSAGING)
    public ApiResponse<List<DriverDispatchMessageResponse>> getDriverMessages(@PathVariable UUID id) {
        return ApiResponse.success(assetService.getDriverDispatchMessages(id));
    }

    @PostMapping("/drivers/{id}/messages")
    @Operation(summary = "Send 2-way Grab/XanhSM chat message between Customer/Dispatcher and Driver Cabin OS")
    @PreAuthorize(ServicePermissions.MESSAGING)
    public ApiResponse<DriverDispatchMessageResponse> sendDispatchMessage(
            @PathVariable UUID id, @RequestBody @Valid DriverDispatchMessageRequest request) {
        return ApiResponse.success(
                "Đã gửi tin nhắn tới kênh giao tiếp tài xế", assetService.sendDispatchMessage(id, request));
    }

    @PutMapping("/drivers/{id}/messages/read")
    @Operation(summary = "Mark chat messages from counterparty as read")
    @PreAuthorize(ServicePermissions.MESSAGING)
    public ApiResponse<Integer> markDriverMessagesAsRead(
            @PathVariable UUID id, @RequestParam(defaultValue = "CUSTOMER") String viewerRole) {
        return ApiResponse.success(assetService.markDriverMessagesAsRead(id, viewerRole));
    }

    // --- UC01: Smart Containers & IoT Telematics ---
    @GetMapping("/containers")
    @Operation(
            summary =
                    "List all containers with Elastic search (?q=), soft-delete, status and driver filters" + " (UC01)")
    @PreAuthorize(ServicePermissions.FLEET_CUSTOMER_READ)
    public ApiResponse<List<ContainerResponse>> getContainers(
            @RequestParam(required = false) ContainerStatus status,
            @RequestParam(required = false) UUID driverId,
            @RequestParam(required = false) String q,
            @RequestParam(required = false, defaultValue = "false") boolean includeDeleted,
            @AuthenticationPrincipal ServiceActor caller) {
        return ApiResponse.success(application.getContainers(status, driverId, q, includeDeleted, caller));
    }

    @DeleteMapping("/containers/{containerCode}")
    @Operation(summary = "Soft delete container by code")
    @PreAuthorize(ServicePermissions.FLEET_OPERATIONS)
    public ApiResponse<ContainerResponse> softDeleteContainer(
            @PathVariable String containerCode, @AuthenticationPrincipal ServiceActor caller) {
        return ApiResponse.success(
                "Đã xóa mềm container", assetService.softDeleteContainer(containerCode, caller.username()));
    }

    @PostMapping("/containers/{containerCode}/restore")
    @Operation(summary = "Restore soft-deleted container")
    @PreAuthorize(ServicePermissions.FLEET_OPERATIONS)
    public ApiResponse<ContainerResponse> restoreContainer(@PathVariable String containerCode) {
        return ApiResponse.success("Đã khôi phục container", assetService.restoreContainer(containerCode));
    }

    @GetMapping("/containers/{containerCode}")
    @Operation(summary = "Get container details & telematics by ISO container code (UC01)")
    @PreAuthorize(ServicePermissions.FLEET_CUSTOMER_READ)
    public ApiResponse<ContainerResponse> getContainerByCode(@PathVariable String containerCode) {
        return ApiResponse.success(assetService.getContainerByCode(containerCode));
    }

    @PostMapping("/containers")
    @Operation(summary = "Register new container (UC01, BRULE-02)")
    @PreAuthorize(ServicePermissions.FLEET_OPERATIONS)
    public ApiResponse<ContainerResponse> createContainer(@RequestBody @Valid ContainerCreateRequest request) {
        return ApiResponse.success("Đăng ký container thành công", assetService.createContainer(request));
    }

    @PutMapping("/containers/{containerCode}/csc")
    @Operation(summary = "Update CSC safety plate and examination programme details")
    @PreAuthorize(ServicePermissions.FLEET_OPERATIONS)
    public ApiResponse<ContainerResponse> updateContainerCscData(
            @PathVariable String containerCode, @RequestBody @Valid ContainerCscUpdateRequest request) {
        return ApiResponse.success(
                "Đã cập nhật thông tin biển CSC", assetService.updateContainerCscData(containerCode, request));
    }

    @PutMapping("/containers/{containerCode}/telemetry")
    @Operation(summary = "Update live IoT telematics, sensor data, and e-seal status")
    @PreAuthorize(ServicePermissions.FLEET_READ)
    public ApiResponse<ContainerResponse> updateContainerTelemetry(
            @PathVariable String containerCode, @RequestBody ContainerTelemetryUpdateRequest request) {
        return ApiResponse.success(
                "Cập nhật dữ liệu viễn thông container thành công",
                assetService.updateContainerTelemetry(containerCode, request));
    }

    @PutMapping("/containers/{containerCode}/assign-trip")
    @Operation(summary = "Assign container to shipment, driver, and prime mover vehicle")
    @PreAuthorize(ServicePermissions.FLEET_OPERATIONS)
    public ApiResponse<ContainerResponse> assignContainerTrip(
            @PathVariable String containerCode, @RequestBody ContainerAssignTripRequest request) {
        return ApiResponse.success(
                "Gán chuyến vận chuyển cho container thành công",
                assetService.assignContainerTrip(containerCode, request));
    }

    @PostMapping("/containers/{containerCode}/epod")
    @Operation(summary = "Submit electronic proof of delivery (ePOD) and mark container delivered")
    @PreAuthorize(ServicePermissions.FLEET_READ)
    public ApiResponse<ContainerResponse> submitContainerEpod(
            @PathVariable String containerCode,
            @RequestBody @Valid ContainerEpodRequest request,
            @AuthenticationPrincipal ServiceActor caller) {
        return ApiResponse.success(
                "Ký nhận biên bản giao hàng điện tử (ePOD) thành công",
                application.submitContainerEpod(containerCode, request, caller));
    }

    @PutMapping("/containers/{containerCode}/status")
    @Operation(summary = "Update container lifecycle status")
    @PreAuthorize(ServicePermissions.FLEET_OPERATIONS)
    public ApiResponse<ContainerResponse> updateContainerStatus(
            @PathVariable String containerCode, @RequestParam ContainerStatus status) {
        return ApiResponse.success(
                "Cập nhật trạng thái container thành công", assetService.updateContainerStatus(containerCode, status));
    }

    // --- UC02 & BRULE-01: Vehicle Maintenance ---
    @GetMapping("/vehicles/{vehicleId}/maintenances")
    @Operation(summary = "Get maintenance history for a vehicle (UC02)")
    @PreAuthorize(ServicePermissions.SAFETY)
    public ApiResponse<List<VehicleMaintenanceResponse>> getVehicleMaintenances(@PathVariable UUID vehicleId) {
        return ApiResponse.success(assetService.getVehicleMaintenances(vehicleId));
    }

    @PostMapping("/maintenances")
    @Operation(summary = "Schedule or start vehicle maintenance (UC02, BRULE-01)")
    @PreAuthorize(ServicePermissions.SAFETY)
    public ApiResponse<VehicleMaintenanceResponse> scheduleMaintenance(
            @RequestBody @Valid VehicleMaintenanceRequest request) {
        return ApiResponse.success(
                "Đã ghi nhận phiếu bảo dưỡng phương tiện", assetService.scheduleMaintenance(request));
    }

    @PutMapping("/maintenances/{maintenanceId}/complete")
    @Operation(summary = "Complete maintenance and restore vehicle availability (UC02, BRULE-01)")
    @PreAuthorize(ServicePermissions.SAFETY)
    public ApiResponse<VehicleMaintenanceResponse> completeMaintenance(@PathVariable UUID maintenanceId) {
        return ApiResponse.success(
                "Hoàn tất bảo dưỡng, phương tiện đã sẵn sàng (AVAILABLE)",
                assetService.completeMaintenance(maintenanceId));
    }

    // --- UC03 & BRULE-01: Pre-Trip Safety Inspection ---
    @PostMapping({"/inspections", "/inspections/pre-trip"})
    @Operation(summary = "Submit 6-point pre-trip safety inspection (UC03, BRULE-01)")
    @PreAuthorize(ServicePermissions.DRIVER)
    public ApiResponse<PreTripInspectionResponse> inspection(
            @RequestBody @Valid PreTripInspectionRequest preTripInspectionRequest,
            @AuthenticationPrincipal ServiceActor caller) {
        return ApiResponse.success(
                "Kiểm tra an toàn trước chuyến đạt yêu cầu", application.inspection(preTripInspectionRequest, caller));
    }

    @GetMapping("/vehicles/{vehicleId}/inspections/latest")
    @Operation(summary = "Get latest pre-trip inspection for vehicle (UC03)")
    @PreAuthorize(ServicePermissions.DRIVER_SAFETY)
    public ApiResponse<PreTripInspectionResponse> getLatestInspection(@PathVariable UUID vehicleId) {
        return ApiResponse.success(assetService.getLatestInspectionByVehicle(vehicleId));
    }

    // --- Third-Party Destination Shipper (3PL / WMS Integration) ---
    @GetMapping("/shipper-handovers")
    @Operation(summary = "List inbound container handovers for third-party destination Shipper (3PL/WMS)")
    @PreAuthorize(ServicePermissions.HUB_DELIVERY_READ)
    public ApiResponse<List<ThirdPartyHandoverResponse>> getShipperHandovers() {
        return ApiResponse.success(assetService.getAllShipperHandovers());
    }

    @PutMapping("/shipper-handovers/{containerCode}/status")
    @Operation(summary = "Update destination dock/handover/ePOD status from third-party Shipper system")
    @PreAuthorize(ServicePermissions.HUB_DELIVERY)
    public ApiResponse<ThirdPartyHandoverResponse> updateShipperHandoverStatus(
            @PathVariable String containerCode, @RequestBody @Valid ThirdPartyHandoverUpdateRequest request) {
        return ApiResponse.success(
                "Đã cập nhật trạng thái giao nhận tại bãi điểm đích",
                assetService.updateShipperHandoverStatus(containerCode, request));
    }

    @PostMapping("/shipper-handovers/{containerCode}/sync-webhook")
    @Operation(summary = "Dispatch webhook status payload to external third-party WMS/3PL system")
    @PreAuthorize(ServicePermissions.HUB_DELIVERY)
    public ApiResponse<ThirdPartyHandoverResponse> syncShipperWebhook(@PathVariable String containerCode) {
        return ApiResponse.success(
                "Đã đồng bộ dữ liệu sang hệ thống thứ 3 (3PL Webhook)", assetService.syncShipperWebhook(containerCode));
    }

    // --- Local Distribution Hub & Geo-Proximity Last-Mile Shipper Dispatch ---
    @GetMapping("/shipper-hubs")
    @Operation(summary = "List regional distribution hubs (Trụ sở điều phối giao nhận khu vực)")
    @PreAuthorize(ServicePermissions.HUB_CATALOGUE)
    public ApiResponse<List<LocalDistributionHubResponse>> getDistributionHubs() {
        return ApiResponse.success(assetService.getAllDistributionHubs());
    }

    @GetMapping("/shipper-hubs/shippers")
    @Operation(summary = "List local shippers assigned to a hub with their assigned geo-positions")
    @PreAuthorize(ServicePermissions.HUB_DELIVERY_READ)
    public ApiResponse<List<HubLocalShipperResponse>> getHubLocalShippers(
            @RequestParam(required = false) String hubCode) {
        return ApiResponse.success(assetService.getHubLocalShippers(hubCode));
    }

    @GetMapping("/shipper-hubs/manifest-items")
    @Operation(
            summary = "List cargo manifest items deconsolidated from containers at a hub with Elastic search"
                    + " (?q=) & soft-delete")
    @PreAuthorize(ServicePermissions.HUB_CATALOGUE)
    public ApiResponse<List<ContainerCargoManifestItemResponse>> getContainerManifestItems(
            @RequestParam(required = false) String hubCode,
            @RequestParam(required = false) String containerCode,
            @RequestParam(required = false) String q,
            @RequestParam(required = false, defaultValue = "false") boolean includeDeleted) {
        return ApiResponse.success(assetService.getContainerManifestItems(hubCode, containerCode, q, includeDeleted));
    }

    @PostMapping("/containers/{containerCode}/manifest-items")
    @Operation(summary = "Add an identified product/package to a container manifest")
    @PreAuthorize(ServicePermissions.FLEET_OPERATIONS)
    public ApiResponse<ContainerCargoManifestItemResponse> createContainerManifestItem(
            @PathVariable String containerCode, @RequestBody @Valid ContainerManifestItemCreateRequest request) {
        return ApiResponse.success(
                "Đã thêm mặt hàng vào manifest container",
                assetService.createContainerManifestItem(containerCode, request));
    }

    @DeleteMapping("/shipper-hubs/manifest-items/{itemCode}")
    @Operation(deprecated = true, summary = "API ghi cũ đã ngừng; dùng /api/v1/hub-shipper")
    @PreAuthorize(ServicePermissions.HUB_DELIVERY)
    public ApiResponse<ContainerCargoManifestItemResponse> softDeleteManifestItem(@PathVariable String itemCode) {
        throw new ResponseStatusException(
                HttpStatus.GONE, "API ghi cũ đã ngừng; dùng /api/v1/hub-shipper/items để quản lý kiện hàng.");
    }

    @PostMapping("/shipper-hubs/manifest-items/{itemCode}/restore")
    @Operation(deprecated = true, summary = "API ghi cũ đã ngừng; dùng /api/v1/hub-shipper")
    @PreAuthorize(ServicePermissions.HUB_DELIVERY)
    public ApiResponse<ContainerCargoManifestItemResponse> restoreManifestItem(@PathVariable String itemCode) {
        throw new ResponseStatusException(
                HttpStatus.GONE, "API ghi cũ đã ngừng; dùng /api/v1/hub-shipper/items để quản lý kiện hàng.");
    }

    @PostMapping("/shipper-hubs/containers/{containerCode}/ingest-manifest")
    @Operation(summary = "Send container cargo manifest data to the destination hub system")
    @PreAuthorize(ServicePermissions.HUB_DELIVERY)
    public ApiResponse<List<ContainerCargoManifestItemResponse>> ingestContainerManifest(
            @PathVariable String containerCode) {
        return ApiResponse.success(
                "Đã truyền dữ liệu danh mục hàng hóa (Cargo Manifest) từ Container sang hệ thống Trụ sở",
                assetService.ingestContainerManifestToHub(containerCode));
    }

    @PostMapping("/shipper-hubs/auto-dispatch")
    @Operation(deprecated = true, summary = "API ghi cũ đã ngừng; dùng /api/v1/hub-shipper")
    @PreAuthorize(ServicePermissions.HUB_DELIVERY)
    public ApiResponse<List<ContainerCargoManifestItemResponse>> autoDispatchByProximity(
            @RequestParam(required = false) String hubCode, @RequestParam(required = false) String containerCode) {
        throw new ResponseStatusException(
                HttpStatus.GONE, "API ghi cũ đã ngừng; dùng /api/v1/hub-shipper để phân công và cập nhật kiện hàng.");
    }

    @PutMapping("/shipper-hubs/manifest-items/{itemCode}/assign")
    @Operation(deprecated = true, summary = "API ghi cũ đã ngừng; dùng /api/v1/hub-shipper")
    @PreAuthorize(ServicePermissions.HUB_DELIVERY)
    public ApiResponse<ContainerCargoManifestItemResponse> assignManifestItemToShipper(
            @PathVariable String itemCode, @RequestBody @Valid ManifestItemAssignRequest request) {
        throw new ResponseStatusException(
                HttpStatus.GONE, "API ghi cũ đã ngừng; dùng /api/v1/hub-shipper để phân công và cập nhật kiện hàng.");
    }

    @PutMapping("/shipper-hubs/manifest-items/{itemCode}/status")
    @Operation(deprecated = true, summary = "API ghi cũ đã ngừng; dùng /api/v1/hub-shipper")
    @PreAuthorize(ServicePermissions.HUB_DELIVERY)
    public ApiResponse<ContainerCargoManifestItemResponse> updateManifestItemStatus(
            @PathVariable String itemCode, @RequestBody @Valid ManifestItemStatusUpdateRequest request) {
        throw new ResponseStatusException(
                HttpStatus.GONE, "API ghi cũ đã ngừng; dùng /api/v1/hub-shipper để phân công và cập nhật kiện hàng.");
    }
}
