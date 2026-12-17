package com.ccadro.hubshipper.repository.custom;

import java.util.List;
import java.util.Map;

/** Persistence operations for this feature. Transaction boundaries belong to the calling service. */
public interface HubWorkflowLockRepositoryCustom {
    List<String> lockLocalDistributionHub(String code);

    List<String> lockHubLocalShipper(String code);

    List<Map<String, Object>> findContainerCargoManifestItem(String key);

    List<Map<String, Object>> lockContainerCargoManifestItem(String key);
}
