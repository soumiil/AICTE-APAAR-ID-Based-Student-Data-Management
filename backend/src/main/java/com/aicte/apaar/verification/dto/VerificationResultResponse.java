package com.aicte.apaar.verification.dto;

import com.fasterxml.jackson.annotation.JsonInclude;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.Instant;
import java.util.Map;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
@JsonInclude(JsonInclude.Include.NON_NULL)
public class VerificationResultResponse {
    private boolean verified;
    private boolean jwsSignatureValid;
    private boolean consentValid;
    private String status; // VERIFIED, CONSENT_REVOKED_OR_MISSING, CREDENTIAL_NOT_FOUND, INVALID_SIGNATURE
    private String message;
    private String credentialHash;
    private String verifierScope;
    private Map<String, Object> disclosedAttributes;
    private Instant issuedAt;
    private Instant verifiedAt;
    private long responseTimeMs;
    private boolean cacheHit;
}
