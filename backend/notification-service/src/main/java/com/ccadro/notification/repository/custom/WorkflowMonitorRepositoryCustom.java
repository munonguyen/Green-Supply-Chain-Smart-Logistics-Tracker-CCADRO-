package com.ccadro.notification.repository.custom;

import java.util.List;
import java.util.Map;

import com.ccadro.pagination.PageInput;
import com.ccadro.pagination.PageResult;

/** Persistence operations for this feature. Transaction boundaries belong to the calling service. */
public interface WorkflowMonitorRepositoryCustom {
    PageResult<Map<String, Object>> findings(PageInput input, String severity, int reviewHours, int deliverySeconds);

    List<Map<String, Object>> findFindings(int reviewHours, int deliverySeconds);

    List<Map<String, Object>> countFindings(int reviewHours, int deliverySeconds);

    List<Map<String, Object>> countCompanyApplications();
}
