package com.ccadro.payment.dto.request;

import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@NoArgsConstructor
@AllArgsConstructor
public class SignContractRequest {
    private String signedByUsername;
    private String signerTitle;
    private String notes;
}
