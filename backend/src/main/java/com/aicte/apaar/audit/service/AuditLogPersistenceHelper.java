package com.aicte.apaar.audit.service;

import com.aicte.apaar.audit.entity.AuditLog;
import com.aicte.apaar.audit.repository.AuditLogRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.time.Instant;
import java.time.format.DateTimeFormatter;
import java.time.temporal.ChronoUnit;
import java.util.HexFormat;
import java.util.Optional;
import java.util.UUID;

@Component
@RequiredArgsConstructor
public class AuditLogPersistenceHelper {

    public static final String GENESIS_HASH = "0000000000000000000000000000000000000000000000000000000000000000";

    private final AuditLogRepository auditLogRepository;

    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public AuditLog appendEntry(
            UUID actorId,
            String actorEmail,
            String actorRole,
            UUID institutionId,
            String ipAddress,
            String actionType,
            String entityType,
            String entityId,
            String payloadSummary
    ) {
        Optional<AuditLog> lastOpt = auditLogRepository.findTopByOrderBySequenceNumberDesc();
        long nextSeq = lastOpt.map(l -> l.getSequenceNumber() + 1L).orElse(1L);
        String previousHash = lastOpt.map(AuditLog::getCurrentHash).orElse(GENESIS_HASH);

        Instant nowMillis = Instant.now().truncatedTo(ChronoUnit.MILLIS);
        String resolvedRole = (actorRole == null || actorRole.isBlank()) ? "SYSTEM" : actorRole;

        String currentHash = computeRecordHash(
                previousHash,
                nextSeq,
                nowMillis,
                actorId,
                resolvedRole,
                institutionId,
                ipAddress,
                actionType,
                entityType,
                entityId,
                payloadSummary
        );

        AuditLog entry = AuditLog.builder()
                .sequenceNumber(nextSeq)
                .timestamp(nowMillis)
                .actorId(actorId)
                .actorEmail(actorEmail)
                .actorRole(resolvedRole)
                .institutionId(institutionId)
                .ipAddress(ipAddress)
                .actionType(actionType)
                .entityType(entityType)
                .entityId(entityId)
                .payloadSummary(payloadSummary)
                .previousHash(previousHash)
                .currentHash(currentHash)
                .build();

        return auditLogRepository.saveAndFlush(entry);
    }

    public static String computeRecordHash(
            String previousHash,
            long sequenceNumber,
            Instant timestamp,
            UUID actorId,
            String actorRole,
            UUID institutionId,
            String ipAddress,
            String actionType,
            String entityType,
            String entityId,
            String payloadSummary
    ) {
        String canonical = String.join("|",
                nullSafe(previousHash),
                String.valueOf(sequenceNumber),
                DateTimeFormatter.ISO_INSTANT.format(timestamp.truncatedTo(ChronoUnit.MILLIS)),
                nullSafe(actorId),
                nullSafe(actorRole),
                nullSafe(institutionId),
                nullSafe(ipAddress),
                nullSafe(actionType),
                nullSafe(entityType),
                nullSafe(entityId),
                nullSafe(payloadSummary)
        );
        try {
            MessageDigest digest = MessageDigest.getInstance("SHA-256");
            byte[] hash = digest.digest(canonical.getBytes(StandardCharsets.UTF_8));
            return HexFormat.of().formatHex(hash);
        } catch (Exception ex) {
            throw new IllegalStateException("Failed to compute SHA-256 audit hash", ex);
        }
    }

    private static String nullSafe(Object val) {
        return val == null ? "" : val.toString();
    }
}
