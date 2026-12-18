package com.ccadro.routing.configuration.json;

import org.locationtech.jts.geom.LineString;
import org.springframework.boot.jackson2.JsonMixin;

import com.ccadro.routing.entity.RouteCandidate;
import com.fasterxml.jackson.annotation.JsonIgnore;

/** Keep database geometry out of the existing HTTP JSON contract. */
@JsonMixin(RouteCandidate.class)
public abstract class RouteCandidateJsonMixin {
    @JsonIgnore
    public abstract LineString getRouteGeometry();
}
