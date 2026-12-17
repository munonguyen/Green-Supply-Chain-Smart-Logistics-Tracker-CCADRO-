package com.ccadro.identity.repository.custom;

/** Persistence operations for this feature. Transaction boundaries belong to the calling service. */
public interface SystemStatusRepositoryCustom {
    String findCheckhealth();
}
