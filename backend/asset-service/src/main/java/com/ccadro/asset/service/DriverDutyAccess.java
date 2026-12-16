package com.ccadro.asset.service;

import java.util.*;

import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import com.ccadro.asset.dto.response.DriverResponse;
import com.ccadro.asset.entity.enums.DriverStatus;
import com.ccadro.asset.repository.DriverRepository;

import lombok.RequiredArgsConstructor;

/** Duty choices cannot replace the dispatch/start/complete workflow. */
@Service
@RequiredArgsConstructor
public class DriverDutyAccess {
    private final DriverRepository drivers;
    private final DriverService service;

    @Transactional
    public DriverResponse change(UUID id, DriverStatus next, String actor, String scope) {
        Set<String> roles = scope == null ? Set.of() : new HashSet<>(Arrays.asList(scope.split("\\s+")));
        boolean staff =
                roles.contains("ROLE_ADMIN") || roles.contains("ROLE_OPERATOR") || roles.contains("ROLE_DISPATCHER");
        if (actor == null || (!staff && !roles.contains("ROLE_DRIVER"))) throw error(HttpStatus.FORBIDDEN);
        var driver = drivers.findForAssignment(id).orElseThrow(() -> error(HttpStatus.NOT_FOUND));
        if (!staff && !actor.equalsIgnoreCase(Objects.toString(driver.getAccountUsername(), "")))
            throw error(HttpStatus.FORBIDDEN);
        if (!Set.of(DriverStatus.AVAILABLE, DriverStatus.INACTIVE).contains(next)
                || Set.of(DriverStatus.ASSIGNED, DriverStatus.ON_TRIP).contains(driver.getStatus())
                || drivers.countOpenTrips(id) > 0)
            throw new ResponseStatusException(
                    HttpStatus.CONFLICT, "Trạng thái chuyến phải đổi qua điều phối/xuất phát/kết thúc");
        return service.updateDriverStatus(id, next);
    }

    private static ResponseStatusException error(HttpStatus status) {
        return new ResponseStatusException(status);
    }
}
