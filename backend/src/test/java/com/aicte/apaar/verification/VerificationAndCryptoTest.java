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
import com.aicte.apaar.verification.entity.PlatformSigningKey;
import com.aicte.apaar.verification.entity.StudentConsent;
import com.aicte.apaar.verification.entity.VerifiableCredential;
import com.aicte.apaar.verification.repository.PlatformSigningKeyRepository;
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

import java.util.concurrent.atomic.AtomicReference;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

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
                credentialRepository, studentRecordRepository, institutionRepository,
                programRepository, rsaKeyProvider, auditLogService);
        verificationPortalService = new VerificationPortalService(
                credentialRepository, consentRepository, blindIndexService,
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
    void rsaKeyProviderPersistsAndReloadsKeypairAcrossRestarts() {
        PlatformSigningKeyRepository keyRepo = mock(PlatformSigningKeyRepository.class);
        AtomicReference<PlatformSigningKey> stored = new AtomicReference<>();

        when(keyRepo.findById(RsaKeyProvider.DEFAULT_KEY_ID))
                .thenAnswer(inv -> Optional.ofNullable(stored.get()));
        when(keyRepo.save(any(PlatformSigningKey.class))).thenAnswer(inv -> {
            PlatformSigningKey key = inv.getArgument(0);
            stored.set(key);
            return key;
        });

        RsaKeyProvider firstBoot = new RsaKeyProvider(keyRepo);
        firstBoot.init();
        String firstJwk = firstBoot.getPublicJwkJson();

        // Simulate backend restart reloading from PostgreSQL
        RsaKeyProvider secondBoot = new RsaKeyProvider(keyRepo);
        secondBoot.init();
        assertEquals(firstJwk, secondBoot.getPublicJwkJson());
    }

    @Test
    void staleCredentialFromDifferentKeyIsReissuedAndInvalidSignatureIncludesConsentScope() {
        UUID instId = UUID.randomUUID();
        UUID progId = UUID.randomUUID();
        UUID studentId = UUID.randomUUID();
        String apaar = "100000000065";
        String blind = blindIndexService.computeApaarIndex(apaar);

        StudentRecord student = StudentRecord.builder()
                .id(studentId).institutionId(instId).programId(progId)
                .academicYear("2026-27").quotaType(QuotaType.GENERAL).rollNumber("26COEP006")
                .apaarId(apaar).apaarIdBlindIndex(blind).fullName("Meera Deshmukh")
                .enrollmentStatus(EnrollmentStatus.VERIFIED).build();
        Institution inst = Institution.builder()
                .id(instId).aictePermanentId("1-101001001").name("COEP Tech").build();
        Program prog = Program.builder()
                .id(progId).institutionId(instId).programCode("BTECH-CSE")
                .programName("B.Tech CSE").level(ProgramLevel.UG).build();

        // Issue credential with an old/lost keypair
        RsaKeyProvider oldKeyProvider = new RsaKeyProvider();
        oldKeyProvider.init();
        CredentialService oldCredService = new CredentialService(
                credentialRepository, studentRecordRepository, institutionRepository,
                programRepository, oldKeyProvider, auditLogService);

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

        CredentialResponse oldIssued = oldCredService.issueOrGetCredential(studentId, null);
        VerifiableCredential staleVc = VerifiableCredential.builder()
                .id(oldIssued.getId()).studentRecordId(studentId).apaarIdBlindIndex(blind)
                .credentialHash(oldIssued.getCredentialHash()).jwsToken(oldIssued.getJwsToken())
                .issuedAt(oldIssued.getIssuedAt()).expiresAt(oldIssued.getExpiresAt()).revoked(false).build();

        // Verification against current key reports INVALID_SIGNATURE with verifierScope populated
        StudentConsent consent = StudentConsent.builder()
                .id(UUID.randomUUID()).studentRecordId(studentId).apaarIdBlindIndex(blind)
                .verifierScope("PUBLIC_QR").allowedFields("APAAR_ID,FULL_NAME")
                .consentToken("DPDP-PUBQR").grantedAt(Instant.now())
                .expiresAt(Instant.now().plus(30, ChronoUnit.DAYS)).active(true).build();
        when(credentialRepository.findFirstByApaarIdBlindIndexAndRevokedFalseOrderByIssuedAtDesc(blind))
                .thenReturn(Optional.of(staleVc));
        when(consentRepository.findByApaarIdBlindIndexAndActiveTrueOrderByGrantedAtDesc(blind))
                .thenReturn(List.of(consent));

        VerificationResultResponse mismatch = verificationPortalService.verify(apaar, null, "PUBLIC_QR_VERIFIER");
        assertFalse(mismatch.isVerified());
        assertFalse(mismatch.isJwsSignatureValid());
        assertTrue(mismatch.isConsentValid());
        assertEquals("INVALID_SIGNATURE", mismatch.getStatus());
        assertEquals("PUBLIC_QR", mismatch.getVerifierScope());
        assertEquals(oldIssued.getCredentialHash(), mismatch.getCredentialHash());

        // Malformed JWS also preserves credentialHash and verifierScope
        staleVc.setJwsToken("not-a-valid-jwt");
        VerificationResultResponse malformed = verificationPortalService.verify(apaar, null, "PUBLIC_QR_VERIFIER");
        assertFalse(malformed.isVerified());
        assertEquals("INVALID_SIGNATURE", malformed.getStatus());
        assertEquals("PUBLIC_QR", malformed.getVerifierScope());
        assertEquals(oldIssued.getCredentialHash(), malformed.getCredentialHash());

        // Re-issuing via current CredentialService revokes stale row and signs with active key
        staleVc.setJwsToken(oldIssued.getJwsToken());
        when(credentialRepository.findFirstByStudentRecordIdAndRevokedFalseOrderByIssuedAtDesc(studentId))
                .thenReturn(Optional.of(staleVc));
        CredentialResponse reissued = credentialService.issueOrGetCredential(studentId, null);
        assertTrue(staleVc.isRevoked());
        assertNotEquals(oldIssued.getCredentialHash(), reissued.getCredentialHash());

        VerifiableCredential freshVc = VerifiableCredential.builder()
                .id(reissued.getId()).studentRecordId(studentId).apaarIdBlindIndex(blind)
                .credentialHash(reissued.getCredentialHash()).jwsToken(reissued.getJwsToken())
                .issuedAt(reissued.getIssuedAt()).expiresAt(reissued.getExpiresAt()).revoked(false).build();
        when(credentialRepository.findFirstByApaarIdBlindIndexAndRevokedFalseOrderByIssuedAtDesc(blind))
                .thenReturn(Optional.of(freshVc));

        VerificationResultResponse verified = verificationPortalService.verify(apaar, null, "PUBLIC_QR_VERIFIER");
        assertTrue(verified.isVerified());
        assertTrue(verified.isJwsSignatureValid());
        assertEquals("PUBLIC_QR", verified.getVerifierScope());
    }
}
