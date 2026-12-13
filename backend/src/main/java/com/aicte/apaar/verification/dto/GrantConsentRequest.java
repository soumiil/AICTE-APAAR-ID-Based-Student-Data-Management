package com.aicte.apaar.verification.dto;

import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import lombok.Data;

import java.util.List;
import java.util.UUID;

@Data
public class GrantConsentRequest {
    @NotNull(message = "studentRecordId is required")
    private UUID studentRecordId;

    @NotBlank(message = "verifierScope is required")
    private String verifierScope; // e.g., PUBLIC_QR or Infosys BGV

    private List<String> allowedFields;

    @Min(value = 1, message = "expiresInDays must be at least 1")
    private int expiresInDays = 30;
}
