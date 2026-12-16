package com.ccadro.tracking.configuration.json;

import org.locationtech.jts.geom.LineString;
import org.springframework.boot.jackson2.JsonMixin;

import com.ccadro.tracking.entity.RerouteProposal;
import com.fasterxml.jackson.annotation.JsonIgnore;

/** Keep database geometry out of the existing HTTP JSON contract. */
@JsonMixin(RerouteProposal.class)
public abstract class RerouteProposalJsonMixin {
    @JsonIgnore
    public abstract LineString getProposedGeometry();
}
