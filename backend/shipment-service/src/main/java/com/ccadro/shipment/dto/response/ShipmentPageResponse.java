package com.ccadro.shipment.dto.response;

import java.util.List;

import com.ccadro.pagination.PageResult;

/** Existing page fields plus an optional continuation for no-count shipment lists. */
public record ShipmentPageResponse(
        List<ShipmentResponse> content,
        int page,
        int size,
        Long totalElements,
        Long totalPages,
        boolean hasNext,
        String nextCursor) {
    public ShipmentPageResponse(PageResult<ShipmentResponse> page, String nextCursor) {
        this(
                page.content(),
                page.page(),
                page.size(),
                page.totalElements(),
                page.totalPages(),
                page.hasNext(),
                nextCursor);
    }
}
