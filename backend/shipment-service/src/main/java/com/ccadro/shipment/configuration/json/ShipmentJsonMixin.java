package com.ccadro.shipment.configuration.json;

import org.locationtech.jts.geom.Point;
import org.springframework.boot.jackson2.JsonMixin;

import com.ccadro.shipment.entity.Shipment;
import com.fasterxml.jackson.annotation.JsonIgnore;

/** Keep database geometry out of the existing HTTP JSON contract. */
@JsonMixin(Shipment.class)
public abstract class ShipmentJsonMixin {
    @JsonIgnore
    public abstract Point getOriginGeom();

    @JsonIgnore
    public abstract Point getDestinationGeom();
}
