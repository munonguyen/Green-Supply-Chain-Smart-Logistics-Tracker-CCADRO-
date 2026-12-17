package com.ccadro.asset.repository.custom;

import java.util.List;
import java.util.Map;
import java.util.UUID;

/** Persistence operations for this feature. Transaction boundaries belong to the calling service. */
public interface ContainerProfileRepositoryCustom {
    List<Map<String, String>> findCompanies(UUID responsibleCompanyId);

    int insertContainerDispatchNote(String code, String content, String username);
}
