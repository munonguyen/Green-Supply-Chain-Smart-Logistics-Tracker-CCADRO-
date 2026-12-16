package com.ccadro.tracking.configuration.json;

import org.locationtech.jts.geom.Point;
import org.springframework.boot.jackson2.JsonMixin;

import com.ccadro.tracking.entity.TelemetryEvent;
import com.fasterxml.jackson.annotation.JsonIgnore;

/** Keep database geometry out of the existing HTTP JSON contract. */
@JsonMixin(TelemetryEvent.class)
public abstract class TelemetryEventJsonMixin {
    @JsonIgnore
    public abstract Point getLocationGeom();
}
