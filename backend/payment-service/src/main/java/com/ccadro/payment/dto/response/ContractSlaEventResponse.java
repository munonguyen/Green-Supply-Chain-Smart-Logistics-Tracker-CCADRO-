package com.ccadro.payment.dto.response;

import java.time.Instant;
import java.util.UUID;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class ContractSlaEventResponse {
    private UUID id;
    private String contractNumber;
    private String shipmentCode;
    private String eventType;
    private String severity;
    private Long penaltyAmountVnd;
    private String recordedBy;
    private String description;
    private Instant createdAt;
}
