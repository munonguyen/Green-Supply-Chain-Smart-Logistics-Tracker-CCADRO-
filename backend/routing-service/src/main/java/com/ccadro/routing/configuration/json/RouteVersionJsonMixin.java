package com.ccadro.routing.configuration.json;

import org.locationtech.jts.geom.LineString;
import org.springframework.boot.jackson2.JsonMixin;

import com.ccadro.routing.entity.RouteVersion;
import com.fasterxml.jackson.annotation.JsonIgnore;

/** Keep database geometry out of the existing HTTP JSON contract. */
@JsonMixin(RouteVersion.class)
public abstract class RouteVersionJsonMixin {
    @JsonIgnore
    public abstract LineString getRouteGeometry();
}
