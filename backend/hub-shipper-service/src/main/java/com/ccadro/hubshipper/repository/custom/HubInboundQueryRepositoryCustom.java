package com.ccadro.hubshipper.repository.custom;

import java.util.List;
import java.util.Map;

/** Persistence operations for this feature. Transaction boundaries belong to the calling service. */
public interface HubInboundQueryRepositoryCustom {
    List<Map<String, Object>> findInboundForHub(String hub);
}
