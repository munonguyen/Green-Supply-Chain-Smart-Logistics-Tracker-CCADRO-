package com.ccadro.asset.dto.request;

import java.util.List;

import jakarta.validation.constraints.*;

import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@NoArgsConstructor
@AllArgsConstructor
public class ContainerControlStageRequest {
    @NotNull
    @Min(1)
    private Integer roundNumber;

    @NotEmpty
    @Size(max = 20)
    private List<@NotBlank String> checkedKeys;

    @Size(max = 2000)
    private String notes;
}
