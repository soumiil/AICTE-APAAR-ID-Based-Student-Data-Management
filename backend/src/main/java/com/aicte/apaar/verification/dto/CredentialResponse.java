package com.aicte.apaar.verification.dto;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.Instant;
import java.util.UUID;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class CredentialResponse {
    private UUID id;
    private UUID studentRecordId;
    private String credentialHash;
    private String jwsToken;
    private String qrPayload;
    private Instant issuedAt;
    private Instant expiresAt;
    private boolean revoked;
}
