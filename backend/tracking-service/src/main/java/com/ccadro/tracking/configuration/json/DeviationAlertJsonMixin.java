package com.ccadro.tracking.configuration.json;

import org.locationtech.jts.geom.Point;
import org.springframework.boot.jackson2.JsonMixin;

import com.ccadro.tracking.entity.DeviationAlert;
import com.fasterxml.jackson.annotation.JsonIgnore;

/** Keep database geometry out of the existing HTTP JSON contract. */
@JsonMixin(DeviationAlert.class)
public abstract class DeviationAlertJsonMixin {
    @JsonIgnore
    public abstract Point getLocationGeom();
}
