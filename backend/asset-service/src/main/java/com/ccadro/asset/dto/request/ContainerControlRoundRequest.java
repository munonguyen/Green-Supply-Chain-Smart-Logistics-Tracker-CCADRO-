package com.ccadro.asset.dto.request;

import jakarta.validation.constraints.*;

import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@NoArgsConstructor
@AllArgsConstructor
public class ContainerControlRoundRequest {
    @NotNull
    @Min(0)
    private Integer expectedRoundNumber;
}
