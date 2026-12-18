package com.ccadro.hubshipper.service;

import java.util.List;
import java.util.Locale;
import java.util.Objects;
import java.util.TreeMap;

import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;
import org.springframework.web.server.ResponseStatusException;

import com.ccadro.hubshipper.repository.custom.HubWorkflowLockRepositoryCustom;

import lombok.RequiredArgsConstructor;

/**
 * READ_COMMITTED writes lock shippers, then items, in sorted order. Assignment also locks the hub.
 */
@Component
@RequiredArgsConstructor
public class HubWorkflowLock {
    private final HubWorkflowLockRepositoryCustom queries;

    public void hub(String code) {
        if (code == null || queries.lockLocalDistributionHub(code.trim()).isEmpty())
            throw new IllegalArgumentException("Không tìm thấy Trụ sở");
    }

    public void shipper(String code) {
        if (code == null || queries.lockHubLocalShipper(code.trim()).isEmpty())
            throw new IllegalArgumentException("Không tìm thấy Shipper");
    }

    public void items(List<String> codes) {
        var bindings = new TreeMap<String, String>();
        for (String code : codes) {
            String key = code.trim().toUpperCase(Locale.ROOT);
            var rows = queries.findContainerCargoManifestItem(key);
            if (rows.isEmpty()) throw new IllegalArgumentException("Không tìm thấy kiện hàng");
            bindings.put(key, (String) rows.get(0).get("assigned_shipper_code"));
        }
        bindings.values().stream().filter(Objects::nonNull).distinct().sorted().forEach(this::shipper);
        for (var binding : bindings.entrySet()) {
            var rows = queries.lockContainerCargoManifestItem(binding.getKey());
            if (rows.isEmpty() || !Objects.equals(rows.get(0).get("assigned_shipper_code"), binding.getValue()))
                throw new ResponseStatusException(
                        HttpStatus.CONFLICT, "Phân công vừa thay đổi; hãy tải lại và thử lại");
        }
    }
}
