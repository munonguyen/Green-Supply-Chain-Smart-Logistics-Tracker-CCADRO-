package com.ccadro.tracking.service;

import static com.ccadro.security.support.TestActors.actor;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

import java.util.Collections;
import java.util.List;
import java.util.UUID;

import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.web.server.ResponseStatusException;

import com.ccadro.pagination.PageInput;
import com.ccadro.pagination.PageResult;
import com.ccadro.tracking.entity.Trip;
import com.ccadro.tracking.repository.criteria.TripSearchCriteria;
import com.ccadro.tracking.repository.custom.TrackingQueryRepositoryCustom;

class TrackingSearchScopeTest {
    private final TrackingQueryRepositoryCustom queries = mock(TrackingQueryRepositoryCustom.class);
    private final DriverTripAccess access = mock(DriverTripAccess.class);
    private final TrackingListQueryService service = new TrackingListQueryService(queries, access);

    @Test
    void driverCannotSelectAnotherDriverOrReadDeletedTripsThroughSearchCriteria() {
        UUID own = UUID.randomUUID(), other = UUID.randomUUID();
        var input = new PageInput();
        input.setIncludeDeleted(true);
        input.setDeletedOnly(true);
        var response = PageResult.<Trip>slice(List.of(), new PageInput());
        when(access.isDriver("ROLE_DRIVER")).thenReturn(true);
        when(access.resolve("driver")).thenReturn(own);
        when(queries.findTrips(eq(input), any())).thenReturn(response);
        assertSame(response, service.trips(input, other, null, List.of(), "SCHEDULED", actor("driver", "ROLE_DRIVER")));
        var criteria = ArgumentCaptor.forClass(TripSearchCriteria.class);
        verify(queries).findTrips(eq(input), criteria.capture());
        assertEquals(own, criteria.getValue().driverId());
        assertTrue(criteria.getValue().shipmentIds().isEmpty());
        assertFalse(input.isIncludeDeleted());
        assertFalse(input.isDeletedOnly());
    }

    @Test
    void operatorRetainsRequestedScopeAndTheAbsenceOfABatchFilter() {
        UUID selected = UUID.randomUUID();
        var input = new PageInput();
        input.setIncludeDeleted(true);
        service.trips(input, selected, null, null, "SCHEDULED", actor("operator", "ROLE_OPERATOR"));
        var criteria = ArgumentCaptor.forClass(TripSearchCriteria.class);
        verify(queries).findTrips(eq(input), criteria.capture());
        assertEquals(selected, criteria.getValue().driverId());
        assertNull(criteria.getValue().shipmentIds());
        assertTrue(input.isIncludeDeleted());
        verify(access, never()).resolve(anyString());
    }

    @Test
    void oversizedBatchIsRejectedBeforeDiscoveryOrPersistence() {
        var ids = Collections.nCopies(101, UUID.randomUUID());
        var error = assertThrows(
                ResponseStatusException.class,
                () -> service.trips(new PageInput(), null, null, ids, null, actor("driver", "ROLE_DRIVER")));
        assertEquals(400, error.getStatusCode().value());
        verifyNoInteractions(queries, access);
    }
}
