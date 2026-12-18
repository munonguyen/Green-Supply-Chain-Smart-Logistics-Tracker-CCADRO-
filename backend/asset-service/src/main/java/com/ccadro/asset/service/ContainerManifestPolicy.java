package com.ccadro.asset.service;

import java.util.List;
import java.util.Objects;

import org.springframework.stereotype.Component;

import com.ccadro.asset.entity.Container;
import com.ccadro.asset.entity.ContainerCargoManifestItem;
import com.ccadro.asset.entity.enums.ContainerStatus;
import com.ccadro.asset.exception.AppException;
import com.ccadro.asset.exception.ErrorCode;
import com.ccadro.asset.repository.ContainerCargoManifestItemRepository;
import com.ccadro.asset.repository.ContainerRepository;

import lombok.RequiredArgsConstructor;

/** Serializes manifest changes with preparation/departure on the parent container row. */
@Component
@RequiredArgsConstructor
public class ContainerManifestPolicy {
    private final ContainerRepository containers;
    private final ContainerCargoManifestItemRepository items;
    private final ContainerControlService control;
    private final com.ccadro.asset.warehouse.WarehouseService warehouse;

    public Container lock(String code) {
        Container c = containers
                .findForControlUpdate(code)
                .orElseThrow(() -> new AppException(ErrorCode.CONTAINER_NOT_FOUND));
        require(!Boolean.TRUE.equals(c.getIsDeleted()), "Container đã bị xóa");
        return c;
    }

    public ContainerCargoManifestItem editable(String itemCode) {
        String parent = items.findContainerCodeByItemCode(itemCode.trim())
                .orElseThrow(() -> new AppException(ErrorCode.INVALID_REQUEST_ARGUMENT, "Không tìm thấy mã kiện"));
        Container c = lock(parent);
        require(
                c.getStatus() == ContainerStatus.AVAILABLE || c.getStatus() == ContainerStatus.ASSIGNED,
                "Không sửa manifest sau khi xuất bến");
        require(
                !control.hasRound(parent) || control.hasActiveRound(parent),
                "Đợt kiểm soát đã đóng; không sửa lịch sử hàng hóa");
        require(
                !control.hasActiveRound(parent) || !control.isConfirmed(parent, "PREPARATION"),
                "Manifest đã chốt chuẩn bị; cần quy trình điều chỉnh có xác nhận lại");
        ContainerCargoManifestItem item = items.findForUpdate(itemCode.trim())
                .orElseThrow(() -> new AppException(ErrorCode.INVALID_REQUEST_ARGUMENT));
        require(Objects.equals(item.getContainerCode(), parent), "Kiện đã chuyển container; tải lại");
        require(
                c.getAssignedShipmentCode() == null
                        || Objects.equals(c.getAssignedShipmentCode(), item.getShipmentCode()),
                "Không sửa manifest của vận đơn khác");
        warehouse.assertManifestEditable(item.getId());
        return item;
    }

    public List<ContainerCargoManifestItem> current(Container c) {
        require(
                c.getAssignedShipmentCode() != null
                        && !c.getAssignedShipmentCode().isBlank(),
                "Container chưa có vận đơn hiện hành");
        return items.findByContainerCodeOrderByItemCodeAsc(c.getContainerCode()).stream()
                .filter(i -> !Boolean.TRUE.equals(i.getIsDeleted())
                        && Objects.equals(c.getAssignedShipmentCode(), i.getShipmentCode()))
                .toList();
    }

    private static void require(boolean ok, String message) {
        if (!ok) throw new AppException(ErrorCode.CONTAINER_CONTROL_CONFLICT, message);
    }
}
