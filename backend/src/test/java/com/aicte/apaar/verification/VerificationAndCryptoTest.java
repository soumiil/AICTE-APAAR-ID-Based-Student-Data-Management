package com.aicte.apaar.verification;

import com.aicte.apaar.audit.service.AuditLogService;
import com.aicte.apaar.common.crypto.AesGcmAttributeConverter;
import com.aicte.apaar.common.crypto.BlindIndexService;
import com.aicte.apaar.common.crypto.CryptoKeyProvider;
import com.aicte.apaar.institution.entity.Institution;
import com.aicte.apaar.institution.entity.Program;
import com.aicte.apaar.institution.entity.ProgramLevel;
import com.aicte.apaar.institution.entity.QuotaType;
import com.aicte.apaar.institution.repository.InstitutionRepository;
import com.aicte.apaar.institution.repository.ProgramRepository;
import com.aicte.apaar.student.entity.EnrollmentStatus;
import com.aicte.apaar.student.entity.StudentRecord;
import com.aicte.apaar.student.repository.StudentRecordRepository;
import com.aicte.apaar.verification.dto.CredentialResponse;
import com.aicte.apaar.verification.dto.VerificationResultResponse;
import com.aicte.apaar.verification.entity.StudentConsent;
import com.aicte.apaar.verification.entity.VerifiableCredential;
import com.aicte.apaar.verification.repository.StudentConsentRepository;
import com.aicte.apaar.verification.repository.VerifiableCredentialRepository;
import com.aicte.apaar.verification.service.CredentialService;
import com.aicte.apaar.verification.service.RsaKeyProvider;
import com.aicte.apaar.verification.service.VerificationCache;
import com.aicte.apaar.verification.service.VerificationPortalService;
import org.junit.jupiter.api.BeforeEach;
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
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class VerificationAndCryptoTest {

    @Mock private VerifiableCredentialRepository credentialRepository;
    @Mock private StudentConsentRepository consentRepository;
    @Mock private StudentRecordRepository studentRecordRepository;
    @Mock private InstitutionRepository institutionRepository;
    @Mock private ProgramRepository programRepository;

    private AuditLogService auditLogService;
    private RsaKeyProvider rsaKeyProvider;
    private BlindIndexService blindIndexService;
    private VerificationCache verificationCache;
    private CredentialService credentialService;
    private VerificationPortalService verificationPortalService;

    @BeforeEach
    void setUp() {
        CryptoKeyProvider.getAesKey();
        auditLogService = new AuditLogService(null, null) {
            @Override
            public com.aicte.apaar.audit.entity.AuditLog record(
                    UUID actorId, String actorEmail, String actorRole, UUID institutionId,
                    String actionType, String entityType, String entityId, String payloadSummary) {
                return null;
            }
        };
        rsaKeyProvider = new RsaKeyProvider();
        rsaKeyProvider.init();
        blindIndexService = new BlindIndexService();
        verificationCache = new VerificationCache();

        credentialService = new CredentialService(
                credentialRepository, consentRepository, studentRecordRepository, institutionRepository,
                programRepository, rsaKeyProvider, verificationCache, auditLogService);
        verificationPortalService = new VerificationPortalService(
                credentialRepository, consentRepository, studentRecordRepository, blindIndexService,
                rsaKeyProvider, verificationCache, auditLogService);
    }

    @Test
    void aes256GcmEncryptDecryptAndBlindIndexRoundtrip() {
        AesGcmAttributeConverter converter = new AesGcmAttributeConverter();
        String plain = "100000000018";

        String enc1 = converter.convertToDatabaseColumn(plain);
        String enc2 = converter.convertToDatabaseColumn(plain);

        assertNotNull(enc1);
        assertTrue(enc1.startsWith("ENC:v1:"));
        assertNotEquals(enc1, enc2, "Random 96-bit IV must produce distinct ciphertexts");
        assertEquals(plain, converter.convertToEntityAttribute(enc1));
        assertEquals(plain, converter.convertToEntityAttribute(enc2));

        String idx1 = blindIndexService.computeApaarIndex("100000000018");
        String idx2 = blindIndexService.computeApaarIndex(" 1000-0000-0018 ");
        assertEquals(64, idx1.length());
        assertEquals(idx1, idx2, "Blind index must be deterministic after normalization");
    }

    @Test
    void jwsCredentialSigningAndConsentGatedVerificationSucceedsUnder500Ms() {
        UUID instId = UUID.randomUUID();
        UUID progId = UUID.randomUUID();
        UUID studentId = UUID.randomUUID();
        String apaar = "100000000018";
        String blind = blindIndexService.computeApaarIndex(apaar);

        StudentRecord student = StudentRecord.builder()
                .id(studentId).institutionId(instId).programId(progId)
                .academicYear("2026-27").quotaType(QuotaType.GENERAL).rollNumber("26COEP001")
                .apaarId(apaar).apaarIdBlindIndex(blind).fullName("Aarav Sharma")
                .enrollmentStatus(EnrollmentStatus.VERIFIED).build();

        Institution inst = Institution.builder()
                .id(instId).aictePermanentId("1-101001001").name("COEP Tech").build();
        Program prog = Program.builder()
                .id(progId).institutionId(instId).programCode("BTECH-CSE")
                .programName("B.Tech CSE").level(ProgramLevel.UG).build();

        when(studentRecordRepository.findById(studentId)).thenReturn(Optional.of(student));
        when(institutionRepository.findById(instId)).thenReturn(Optional.of(inst));
        when(programRepository.findById(progId)).thenReturn(Optional.of(prog));
        when(credentialRepository.findFirstByStudentRecordIdAndRevokedFalseOrderByIssuedAtDesc(studentId))
                .thenReturn(Optional.empty());
        when(credentialRepository.save(any())).thenAnswer(inv -> {
            VerifiableCredential vc = inv.getArgument(0);
            vc.setId(UUID.randomUUID());
            return vc;
        });

        CredentialResponse issued = credentialService.issueOrGetCredential(studentId, null);
        assertNotNull(issued.getJwsToken());
        assertEquals(64, issued.getCredentialHash().length());

        VerifiableCredential storedVc = VerifiableCredential.builder()
                .id(issued.getId())
                .studentRecordId(studentId)
                .apaarIdBlindIndex(blind)
                .credentialHash(issued.getCredentialHash())
                .jwsToken(issued.getJwsToken())
                .issuedAt(issued.getIssuedAt())
                .expiresAt(issued.getExpiresAt())
                .revoked(false)
                .build();

        when(credentialRepository.findByCredentialHash(issued.getCredentialHash()))
                .thenReturn(Optional.of(storedVc));

        // 1. Without consent -> blocked
        when(consentRepository.findByApaarIdBlindIndexAndActiveTrueOrderByGrantedAtDesc(blind))
                .thenReturn(List.of());
        VerificationResultResponse denied = verificationPortalService.verify(issued.getCredentialHash(), null, "TEST");
        assertFalse(denied.isVerified());
        assertFalse(denied.isConsentValid());
        assertEquals("CONSENT_REVOKED_OR_MISSING", denied.getStatus());

        // 2. With active consent -> verified < 500 ms
        StudentConsent activeConsent = StudentConsent.builder()
                .id(UUID.randomUUID())
                .studentRecordId(studentId)
                .apaarIdBlindIndex(blind)
                .verifierScope("PUBLIC_QR")
                .allowedFields("APAAR_ID,FULL_NAME,INSTITUTION,ROLL_NUMBER")
                .consentToken("DPDP-TESTTOKEN")
                .grantedAt(Instant.now())
                .expiresAt(Instant.now().plus(30, ChronoUnit.DAYS))
                .active(true)
                .build();

        when(consentRepository.findByApaarIdBlindIndexAndActiveTrueOrderByGrantedAtDesc(blind))
                .thenReturn(List.of(activeConsent));

        VerificationResultResponse verified = verificationPortalService.verify(
                "AICTE-APAAR|HASH:" + issued.getCredentialHash(), null, "INFOSYS");

        assertTrue(verified.isVerified());
        assertTrue(verified.isJwsSignatureValid());
        assertTrue(verified.isConsentValid());
        assertTrue(verified.getResponseTimeMs() < 500);
        assertEquals("26COEP001", verified.getDisclosedAttributes().get("rollNumber"));
        assertFalse(verified.getDisclosedAttributes().containsKey("quotaType"));

        // 3. Hyphenated APAAR lookup normalizes cleanly and hits cache on repeat
        when(credentialRepository.findFirstByApaarIdBlindIndexAndRevokedFalseOrderByIssuedAtDesc(blind))
                .thenReturn(Optional.of(storedVc));
        VerificationResultResponse hyphenated = verificationPortalService.verify("1000-0000-0018", null, "INFOSYS");
        assertTrue(hyphenated.isVerified());
        assertFalse(hyphenated.isCacheHit());

        VerificationResultResponse cachedHit = verificationPortalService.verify("1000 0000 0018", null, "INFOSYS");
        assertTrue(cachedHit.isVerified());
        assertTrue(cachedHit.isCacheHit());
    }

    @Test
    void revokedOrTransferredCredentialIsRejectedAndEvictsCache() {
        UUID instId = UUID.randomUUID();
        UUID progId = UUID.randomUUID();
        UUID studentId = UUID.randomUUID();
        String apaar = "100000000018";
        String blind = blindIndexService.computeApaarIndex(apaar);

        StudentRecord student = StudentRecord.builder()
                .id(studentId).institutionId(instId).programId(progId)
                .academicYear("2026-27").quotaType(QuotaType.GENERAL).rollNumber("26COEP001")
                .apaarId(apaar).apaarIdBlindIndex(blind).fullName("Aarav Sharma")
                .enrollmentStatus(EnrollmentStatus.VERIFIED).build();
        Institution inst = Institution.builder()
                .id(instId).aictePermanentId("1-101001001").name("COEP Tech").build();
        Program prog = Program.builder()
                .id(progId).institutionId(instId).programCode("BTECH-CSE")
                .programName("B.Tech CSE").level(ProgramLevel.UG).build();

        when(studentRecordRepository.findById(studentId)).thenReturn(Optional.of(student));
        when(institutionRepository.findById(instId)).thenReturn(Optional.of(inst));
        when(programRepository.findById(progId)).thenReturn(Optional.of(prog));
        when(credentialRepository.findFirstByStudentRecordIdAndRevokedFalseOrderByIssuedAtDesc(studentId))
                .thenReturn(Optional.empty());
        when(credentialRepository.save(any())).thenAnswer(inv -> {
            VerifiableCredential vc = inv.getArgument(0);
            if (vc.getId() == null) vc.setId(UUID.randomUUID());
            return vc;
        });

        CredentialResponse issued = credentialService.issueOrGetCredential(studentId, null);
        VerifiableCredential storedVc = VerifiableCredential.builder()
                .id(issued.getId())
                .studentRecordId(studentId)
                .apaarIdBlindIndex(blind)
                .credentialHash(issued.getCredentialHash())
                .jwsToken(issued.getJwsToken())
                .issuedAt(issued.getIssuedAt())
                .expiresAt(issued.getExpiresAt())
                .revoked(false)
                .build();
        StudentConsent activeConsent = StudentConsent.builder()
                .id(UUID.randomUUID())
                .studentRecordId(studentId)
                .apaarIdBlindIndex(blind)
                .verifierScope("PUBLIC_QR")
                .allowedFields("APAAR_ID,FULL_NAME")
                .consentToken("DPDP-CACHE1")
                .grantedAt(Instant.now())
                .expiresAt(Instant.now().plus(30, ChronoUnit.DAYS))
                .active(true)
                .build();

        when(credentialRepository.findByCredentialHash(issued.getCredentialHash())).thenReturn(Optional.of(storedVc));
        when(consentRepository.findByApaarIdBlindIndexAndActiveTrueOrderByGrantedAtDesc(blind))
                .thenReturn(List.of(activeConsent));

        // Populate cache while VERIFIED
        VerificationResultResponse ok = verificationPortalService.verify(issued.getCredentialHash(), null, "TEST");
        assertTrue(ok.isVerified());
        assertNotNull(verificationCache.get(issued.getCredentialHash() + "|"));

        // Revoke on transfer -> marks VC revoked, deactivates consent, and flushes cache
        when(credentialRepository.findByStudentRecordIdAndRevokedFalse(studentId)).thenReturn(List.of(storedVc));
        when(consentRepository.findByStudentRecordIdAndActiveTrueOrderByGrantedAtDesc(studentId))
                .thenReturn(List.of(activeConsent));

        int revokedCount = credentialService.revokeCredentialsForStudentRecord(studentId, "Student transferred", null);
        assertEquals(1, revokedCount);
        assertTrue(storedVc.isRevoked());
        assertFalse(activeConsent.isActive());
        assertNotNull(activeConsent.getRevokedAt());
        assertNull(verificationCache.get(issued.getCredentialHash() + "|"));

        VerificationResultResponse revokedResp = verificationPortalService.verify(issued.getCredentialHash(), null, "TEST");
        assertFalse(revokedResp.isVerified());
        assertEquals("CREDENTIAL_REVOKED", revokedResp.getStatus());

        // Defense-in-depth: even if a VC were unrevoked, TRANSFERRED StudentRecord blocks verification
        storedVc.setRevoked(false);
        student.setEnrollmentStatus(EnrollmentStatus.TRANSFERRED);
        VerificationResultResponse transferredBlock = verificationPortalService.verify(issued.getCredentialHash(), null, "TEST");
        assertFalse(transferredBlock.isVerified());
        assertEquals("CREDENTIAL_REVOKED", transferredBlock.getStatus());
    }
}
