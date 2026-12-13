package com.aicte.apaar.audit;

import com.aicte.apaar.audit.dto.ChainVerificationResponse;
import com.aicte.apaar.audit.entity.AuditLog;
import com.aicte.apaar.audit.repository.AuditLogRepository;
import com.aicte.apaar.audit.service.AuditLogPersistenceHelper;
import com.aicte.apaar.audit.service.AuditLogService;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class AuditChainTest {

    @Mock
    private AuditLogRepository auditLogRepository;

    @Test
    void detectsTamperedAuditRecordInHashChain() {
        AuditLogService service = new AuditLogService(auditLogRepository, null);

        Instant t1 = Instant.now().truncatedTo(ChronoUnit.MILLIS);
        String h1 = AuditLogPersistenceHelper.computeRecordHash(
                AuditLogPersistenceHelper.GENESIS_HASH, 1L, t1, null, "SUPER_ADMIN",
                null, "127.0.0.1", "USER_LOGIN", "USER", "1", "ok");

        AuditLog row1 = AuditLog.builder()
                .id(UUID.randomUUID()).sequenceNumber(1L).timestamp(t1)
                .actorRole("SUPER_ADMIN").ipAddress("127.0.0.1")
                .actionType("USER_LOGIN").entityType("USER").entityId("1")
                .payloadSummary("ok")
                .previousHash(AuditLogPersistenceHelper.GENESIS_HASH)
                .currentHash(h1)
                .build();

        Instant t2 = t1.plusSeconds(5);
        String h2 = AuditLogPersistenceHelper.computeRecordHash(
                h1, 2L, t2, null, "SUPER_ADMIN",
                null, "127.0.0.1", "STUDENT_APPROVED", "STUDENT", "2", "valid");

        AuditLog row2 = AuditLog.builder()
                .id(UUID.randomUUID()).sequenceNumber(2L).timestamp(t2)
                .actorRole("SUPER_ADMIN").ipAddress("127.0.0.1")
                .actionType("STUDENT_APPROVED").entityType("STUDENT").entityId("2")
                .payloadSummary("valid")
                .previousHash(h1)
                .currentHash(h2)
                .build();

        when(auditLogRepository.findTopByOrderBySequenceNumberDesc()).thenReturn(Optional.of(row2));
        when(auditLogRepository.findBySequenceNumberBetweenOrderBySequenceNumberAsc(1L, 2L))
                .thenReturn(List.of(row1, row2));

        ChainVerificationResponse intact = service.verifyChain(1L, 2L);
        assertTrue(intact.isIntact());
        assertEquals(2L, intact.getCheckedCount());

        // Simulate tampering with payloadSummary on row 2
        row2.setPayloadSummary("TAMPERED_BY_ATTACKER");
        ChainVerificationResponse broken = service.verifyChain(1L, 2L);
        assertFalse(broken.isIntact());
        assertEquals(2L, broken.getBrokenAtSequence());
    }
}
