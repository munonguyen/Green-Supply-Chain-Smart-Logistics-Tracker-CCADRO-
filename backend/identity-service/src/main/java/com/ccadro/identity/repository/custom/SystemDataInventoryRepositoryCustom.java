package com.ccadro.identity.repository.custom;

import java.util.Map;

import org.springframework.web.bind.annotation.*;

/** Persistence operations for this feature. Transaction boundaries belong to the calling service. */
public interface SystemDataInventoryRepositoryCustom {
    Map<String, Object> inventory();
}
