package com.ccadro.hubshipper.repository.custom;

import java.util.Map;

import com.ccadro.pagination.PageInput;
import com.ccadro.pagination.PageResult;

public interface HubPagedWorkspaceRepositoryCustom {
    <T> PageResult<T> page(
            Class<T> type,
            String hub,
            String shipper,
            PageInput input,
            boolean deletedOnly,
            String search,
            String status);

    PageResult<Map<String, Object>> inbound(String hub, PageInput input);

    Map<String, Object> summary(String hub, String shipper);
}
