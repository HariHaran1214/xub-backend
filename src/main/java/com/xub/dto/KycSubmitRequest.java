package com.xub.dto;

import jakarta.validation.constraints.NotBlank;
import lombok.Data;

@Data
public class KycSubmitRequest {
    @NotBlank(message = "Document type is required")
    private String documentType; // PAN, AADHAAR, BANK

    @NotBlank(message = "Document number is required")
    private String documentNumber;

    private String bankAccountLast4;
    private String bankIfsc;
}

