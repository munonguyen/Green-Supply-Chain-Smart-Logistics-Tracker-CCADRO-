package com.ccadro.hubshipper.service;

import java.util.List;
import java.util.Map;

import org.springframework.stereotype.Component;

import com.ccadro.hubshipper.repository.custom.HubInboundQueryRepositoryCustom;

import lombok.RequiredArgsConstructor;

/** Inbound display projection; hub scope is resolved and authorized by WorkspaceService. */
@Component
@RequiredArgsConstructor
public class HubInboundQuery {
    private final HubInboundQueryRepositoryCustom queries;

    public List<Map<String, Object>> forHub(String hub) {
        return queries.findInboundForHub(hub);
    }
}
