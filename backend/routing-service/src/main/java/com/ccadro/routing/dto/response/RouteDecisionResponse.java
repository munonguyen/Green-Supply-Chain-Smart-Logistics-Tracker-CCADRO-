package com.ccadro.routing.dto.response;

import java.time.Instant;
import java.util.UUID;

import lombok.*;
import lombok.experimental.FieldDefaults;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
@FieldDefaults(level = AccessLevel.PRIVATE)
public class RouteDecisionResponse {
    UUID id;
    UUID shipmentId;
    UUID selectedCandidateId;
    String decisionType;
    String dispatcherNotes;
    String decidedBy;
    Instant decidedAt;
}
