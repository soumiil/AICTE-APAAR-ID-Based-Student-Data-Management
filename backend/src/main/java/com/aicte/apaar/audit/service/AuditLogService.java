package com.aicte.apaar.audit.service;

import com.aicte.apaar.audit.dto.AuditLogResponse;
import com.aicte.apaar.audit.dto.ChainVerificationResponse;
import com.aicte.apaar.audit.entity.AuditLog;
import com.aicte.apaar.audit.repository.AuditLogRepository;
import jakarta.servlet.http.HttpServletRequest;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.context.request.RequestContextHolder;
import org.springframework.web.context.request.ServletRequestAttributes;

import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.locks.ReentrantLock;

@Service
@RequiredArgsConstructor
public class AuditLogService {

    private final AuditLogRepository auditLogRepository;
    private final AuditLogPersistenceHelper persistenceHelper;
    private final ReentrantLock chainLock = new ReentrantLock(true);

    public AuditLog record(
            UUID actorId,
            String actorEmail,
            String actorRole,
            UUID institutionId,
            String actionType,
            String entityType,
            String entityId,
            String payloadSummary
    ) {
        String ipAddress = resolveClientIp();
        chainLock.lock();
        try {
            return persistenceHelper.appendEntry(
                    actorId,
                    actorEmail,
                    actorRole,
                    institutionId,
                    ipAddress,
                    actionType,
                    entityType,
                    entityId,
                    payloadSummary
            );
        } finally {
            chainLock.unlock();
        }
    }

    @Transactional(readOnly = true)
    public Page<AuditLogResponse> getAllLogs(String actionType, Pageable pageable) {
        Page<AuditLog> page = (actionType != null && !actionType.isBlank())
                ? auditLogRepository.findByActionTypeOrderBySequenceNumberDesc(actionType.trim(), pageable)
                : auditLogRepository.findAllByOrderBySequenceNumberDesc(pageable);
        return page.map(this::toResponse);
    }

    @Transactional(readOnly = true)
    public Page<AuditLogResponse> getInstitutionLogs(UUID institutionId, Pageable pageable) {
        return auditLogRepository.findByInstitutionIdOrderBySequenceNumberDesc(institutionId, pageable)
                .map(this::toResponse);
    }

    @Transactional(readOnly = true)
    public ChainVerificationResponse verifyChain(Long fromSeq, Long toSeq) {
        Optional<AuditLog> latestOpt = auditLogRepository.findTopByOrderBySequenceNumberDesc();
        if (latestOpt.isEmpty()) {
            return ChainVerificationResponse.builder()
                    .intact(true)
                    .checkedCount(0)
                    .fromSequence(0L)
                    .toSequence(0L)
                    .message("Audit log chain is empty (0 records).")
                    .verifiedAt(Instant.now())
                    .build();
        }

        long start = (fromSeq == null || fromSeq < 1) ? 1L : fromSeq;
        long end = (toSeq == null || toSeq > latestOpt.get().getSequenceNumber())
                ? latestOpt.get().getSequenceNumber()
                : toSeq;

        if (start > end) {
            return ChainVerificationResponse.builder()
                    .intact(false)
                    .checkedCount(0)
                    .fromSequence(start)
                    .toSequence(end)
                    .message("Invalid sequence range: fromSequence must be <= toSequence.")
                    .verifiedAt(Instant.now())
                    .build();
        }

        List<AuditLog> logs = auditLogRepository.findBySequenceNumberBetweenOrderBySequenceNumberAsc(start, end);
        if (logs.isEmpty()) {
            return ChainVerificationResponse.builder()
                    .intact(false)
                    .checkedCount(0)
                    .fromSequence(start)
                    .toSequence(end)
                    .message("No audit records found in requested range.")
                    .verifiedAt(Instant.now())
                    .build();
        }

        String expectedPreviousHash;
        if (start == 1L) {
            expectedPreviousHash = AuditLogPersistenceHelper.GENESIS_HASH;
        } else {
            expectedPreviousHash = auditLogRepository.findBySequenceNumber(start - 1L)
                    .map(AuditLog::getCurrentHash)
                    .orElse(null);
            if (expectedPreviousHash == null) {
                return ChainVerificationResponse.builder()
                        .intact(false)
                        .checkedCount(0)
                        .fromSequence(start)
                        .toSequence(end)
                        .brokenAtSequence(start)
                        .message("Missing predecessor record at sequence " + (start - 1L))
                        .verifiedAt(Instant.now())
                        .build();
            }
        }

        long expectedSeq = start;
        long checked = 0;
        for (AuditLog entry : logs) {
            if (!entry.getSequenceNumber().equals(expectedSeq)) {
                return ChainVerificationResponse.builder()
                        .intact(false)
                        .checkedCount(checked)
                        .fromSequence(start)
                        .toSequence(end)
                        .brokenAtSequence(expectedSeq)
                        .message("Sequence gap detected: expected " + expectedSeq + " but found " + entry.getSequenceNumber())
                        .verifiedAt(Instant.now())
                        .build();
            }
            if (!expectedPreviousHash.equals(entry.getPreviousHash())) {
                return ChainVerificationResponse.builder()
                        .intact(false)
                        .checkedCount(checked)
                        .fromSequence(start)
                        .toSequence(end)
                        .brokenAtSequence(entry.getSequenceNumber())
                        .message("Previous hash mismatch at sequence " + entry.getSequenceNumber())
                        .verifiedAt(Instant.now())
                        .build();
            }

            String recomputed = AuditLogPersistenceHelper.computeRecordHash(
                    entry.getPreviousHash(),
                    entry.getSequenceNumber(),
                    entry.getTimestamp(),
                    entry.getActorId(),
                    entry.getActorRole(),
                    entry.getInstitutionId(),
                    entry.getIpAddress(),
                    entry.getActionType(),
                    entry.getEntityType(),
                    entry.getEntityId(),
                    entry.getPayloadSummary()
            );

            if (!recomputed.equals(entry.getCurrentHash())) {
                return ChainVerificationResponse.builder()
                        .intact(false)
                        .checkedCount(checked)
                        .fromSequence(start)
                        .toSequence(end)
                        .brokenAtSequence(entry.getSequenceNumber())
                        .message("Hash tampering detected at sequence " + entry.getSequenceNumber())
                        .verifiedAt(Instant.now())
                        .build();
            }

            expectedPreviousHash = entry.getCurrentHash();
            expectedSeq++;
            checked++;
        }

        return ChainVerificationResponse.builder()
                .intact(true)
                .checkedCount(checked)
                .fromSequence(start)
                .toSequence(end)
                .message("SHA-256 hash chain verified intact across " + checked + " audit records.")
                .verifiedAt(Instant.now())
                .build();
    }

    private AuditLogResponse toResponse(AuditLog log) {
        return AuditLogResponse.builder()
                .id(log.getId())
                .sequenceNumber(log.getSequenceNumber())
                .timestamp(log.getTimestamp())
                .actorId(log.getActorId())
                .actorEmail(log.getActorEmail())
                .actorRole(log.getActorRole())
                .institutionId(log.getInstitutionId())
                .ipAddress(log.getIpAddress())
                .actionType(log.getActionType())
                .entityType(log.getEntityType())
                .entityId(log.getEntityId())
                .payloadSummary(log.getPayloadSummary())
                .previousHash(log.getPreviousHash())
                .currentHash(log.getCurrentHash())
                .build();
    }

    private String resolveClientIp() {
        try {
            ServletRequestAttributes attrs = (ServletRequestAttributes) RequestContextHolder.getRequestAttributes();
            if (attrs == null) {
                return "SYSTEM";
            }
            HttpServletRequest req = attrs.getRequest();
            String forwarded = req.getHeader("X-Forwarded-For");
            if (forwarded != null && !forwarded.isBlank()) {
                return forwarded.split(",")[0].trim();
            }
            return req.getRemoteAddr();
        } catch (Exception ex) {
            return "SYSTEM";
        }
    }
}
