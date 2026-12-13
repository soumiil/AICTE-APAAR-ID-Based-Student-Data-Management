package com.aicte.apaar.audit.dto;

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
public class AuditLogResponse {
    private UUID id;
    private Long sequenceNumber;
    private Instant timestamp;
    private UUID actorId;
    private String actorEmail;
    private String actorRole;
    private UUID institutionId;
    private String ipAddress;
    private String actionType;
    private String entityType;
    private String entityId;
    private String payloadSummary;
    private String previousHash;
    private String currentHash;
}
