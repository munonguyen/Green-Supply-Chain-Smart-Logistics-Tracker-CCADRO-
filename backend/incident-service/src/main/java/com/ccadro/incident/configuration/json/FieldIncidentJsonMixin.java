package com.ccadro.incident.configuration.json;

import org.locationtech.jts.geom.Point;
import org.springframework.boot.jackson2.JsonMixin;

import com.ccadro.incident.entity.FieldIncident;
import com.fasterxml.jackson.annotation.JsonIgnore;

/** Keep database geometry out of the existing HTTP JSON contract. */
@JsonMixin(FieldIncident.class)
public abstract class FieldIncidentJsonMixin {
    @JsonIgnore
    public abstract Point getIncidentLocation();
}
