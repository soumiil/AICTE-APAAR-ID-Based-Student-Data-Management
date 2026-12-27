package com.aicte.apaar.verification;

import com.aicte.apaar.audit.entity.AuditLog;
import com.aicte.apaar.audit.service.AuditLogService;
import com.aicte.apaar.auth.entity.Role;
import com.aicte.apaar.auth.entity.User;
import com.aicte.apaar.auth.security.UserPrincipal;
import com.aicte.apaar.common.crypto.BlindIndexService;
import com.aicte.apaar.common.crypto.LocalDateAesGcmAttributeConverter;
import com.aicte.apaar.common.exception.BadRequestException;
import com.aicte.apaar.common.exception.UnauthorizedException;
import com.aicte.apaar.institution.entity.*;
import com.aicte.apaar.institution.repository.InstitutionRepository;
import com.aicte.apaar.institution.repository.ProgramQuotaRepository;
import com.aicte.apaar.institution.repository.ProgramRepository;
import com.aicte.apaar.integration.dto.AicteSyncResponse;
import com.aicte.apaar.integration.service.MockAictePortalSyncService;
import com.aicte.apaar.student.entity.EnrollmentStatus;
import com.aicte.apaar.student.entity.StudentRecord;
import com.aicte.apaar.student.repository.StudentRecordRepository;
import com.aicte.apaar.verification.dto.GrantConsentRequest;
import com.aicte.apaar.verification.dto.VerificationResultResponse;
import com.aicte.apaar.verification.entity.PlatformSigningKey;
import com.aicte.apaar.verification.entity.StudentConsent;
import com.aicte.apaar.verification.entity.VerifiableCredential;
import com.aicte.apaar.verification.repository.PlatformSigningKeyRepository;
import com.aicte.apaar.verification.repository.StudentConsentRepository;
import com.aicte.apaar.verification.repository.VerifiableCredentialRepository;
import com.aicte.apaar.verification.service.ConsentService;
import com.aicte.apaar.verification.service.CredentialService;
import com.aicte.apaar.verification.service.RsaKeyProvider;
import com.aicte.apaar.verification.service.VerificationCache;
import com.nimbusds.jose.JWSAlgorithm;
import com.nimbusds.jose.JWSHeader;
import com.nimbusds.jwt.JWTClaimsSet;
import com.nimbusds.jwt.SignedJWT;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicReference;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class ConsentAndVerificationExtrasTest {

    @Mock private StudentConsentRepository consentRepository;
    @Mock private StudentRecordRepository studentRecordRepository;
    @Mock private VerifiableCredentialRepository credentialRepository;
    @Mock private InstitutionRepository institutionRepository;
    @Mock private ProgramRepository programRepository;
    @Mock private ProgramQuotaRepository programQuotaRepository;

    private AuditLogService auditLogService;
    private BlindIndexService blindIndexService;
    private VerificationCache verificationCache;
    private ConsentService consentService;
    private CredentialService credentialService;

    @BeforeEach
    void setUp() {
        auditLogService = new AuditLogService(null, null) {
            @Override
            public AuditLog record(UUID actorId, String actorEmail, String actorRole, UUID institutionId,
                                   String actionType, String entityType, String entityId, String payloadSummary) {
                return null;
            }
        };
        blindIndexService = new BlindIndexService();
        verificationCache = new VerificationCache();
        consentService = new ConsentService(
                consentRepository, studentRecordRepository, blindIndexService, verificationCache, auditLogService);
        RsaKeyProvider rsaKeyProvider = new RsaKeyProvider();
        rsaKeyProvider.init();
        credentialService = new CredentialService(
                credentialRepository, consentRepository, studentRecordRepository, institutionRepository,
                programRepository, rsaKeyProvider, verificationCache, auditLogService);
    }

    @Test
    void localDateAesGcmConverterRoundtripsWithDistinctCiphertexts() {
        LocalDateAesGcmAttributeConverter converter = new LocalDateAesGcmAttributeConverter();
        LocalDate dob = LocalDate.of(2005, 4, 15);

        String c1 = converter.convertToDatabaseColumn(dob);
        String c2 = converter.convertToDatabaseColumn(dob);

        assertNotNull(c1);
        assertTrue(c1.startsWith("ENC:v1:"));
        assertNotEquals(c1, c2);
        assertEquals(dob, converter.convertToEntityAttribute(c1));
        assertEquals(dob, converter.convertToEntityAttribute(c2));
        assertNull(converter.convertToDatabaseColumn(null));
        assertNull(converter.convertToEntityAttribute(" "));
    }

    @Test
    void dpdpConsentGrantAndRevokeEnforcesOwnershipAndInvalidatesCache() {
        UUID studentRecId = UUID.randomUUID();
        UUID ownerUserId = UUID.randomUUID();
        String apaar = "100000000016";

        UserPrincipal owner = new UserPrincipal(User.builder()
                .id(ownerUserId).email("aarav@student.edu").passwordHash("x")
                .role(Role.STUDENT).apaarId(apaar).active(true).build());
        UserPrincipal intruder = new UserPrincipal(User.builder()
                .id(UUID.randomUUID()).email("intruder@student.edu").passwordHash("x")
                .role(Role.STUDENT).apaarId("100000000024").active(true).build());

        StudentRecord pending = StudentRecord.builder()
                .id(studentRecId).apaarId(apaar).submittedByUserId(ownerUserId)
                .enrollmentStatus(EnrollmentStatus.PENDING_INSTITUTION_APPROVAL).build();
        when(studentRecordRepository.findById(studentRecId)).thenReturn(Optional.of(pending));

        GrantConsentRequest req = new GrantConsentRequest();
        req.setStudentRecordId(studentRecId);
        req.setVerifierScope("PUBLIC_QR");
        req.setExpiresInDays(30);

        // Cannot grant consent before VERIFIED
        assertThrows(BadRequestException.class, () -> consentService.grantConsent(req, owner));

        pending.setEnrollmentStatus(EnrollmentStatus.VERIFIED);
        // Intruder student cannot grant consent for another student
        assertThrows(UnauthorizedException.class, () -> consentService.grantConsent(req, intruder));

        when(consentRepository.save(any(StudentConsent.class))).thenAnswer(inv -> {
            StudentConsent c = inv.getArgument(0);
            if (c.getId() == null) c.setId(UUID.randomUUID());
            return c;
        });

        verificationCache.put("key1", VerificationResultResponse.builder().verified(true).build(),
                Instant.now().plusSeconds(60));
        assertNotNull(verificationCache.get("key1"));

        StudentConsent granted = consentService.grantConsent(req, owner);
        assertTrue(granted.isActive());
        assertTrue(granted.getConsentToken().startsWith("DPDP-"));
        assertNull(verificationCache.get("key1"));

        when(consentRepository.findById(granted.getId())).thenReturn(Optional.of(granted));
        assertThrows(UnauthorizedException.class, () -> consentService.revokeConsent(granted.getId(), intruder));

        StudentConsent revoked = consentService.revokeConsent(granted.getId(), owner);
        assertFalse(revoked.isActive());
        assertNotNull(revoked.getRevokedAt());
    }

    @Test
    void generatesQrPngAndOpenPdfEnrollmentCertificate() {
        UUID studentId = UUID.randomUUID();
        UUID instId = UUID.randomUUID();
        UUID progId = UUID.randomUUID();
        String apaar = "100000000016";

        StudentRecord student = StudentRecord.builder()
                .id(studentId).institutionId(instId).programId(progId)
                .academicYear("2026-27").quotaType(QuotaType.GENERAL).rollNumber("26COEP001")
                .apaarId(apaar).apaarIdBlindIndex(blindIndexService.computeApaarIndex(apaar))
                .fullName("Aarav Sharma").enrollmentStatus(EnrollmentStatus.VERIFIED).build();
        Institution inst = Institution.builder().id(instId).aictePermanentId("1-101").name("COEP Tech").build();
        Program prog = Program.builder().id(progId).institutionId(instId)
                .programCode("BTECH-CSE").programName("B.Tech CSE").level(ProgramLevel.UG).build();

        when(studentRecordRepository.findById(studentId)).thenReturn(Optional.of(student));
        when(institutionRepository.findById(instId)).thenReturn(Optional.of(inst));
        when(programRepository.findById(progId)).thenReturn(Optional.of(prog));
        when(credentialRepository.findFirstByStudentRecordIdAndRevokedFalseOrderByIssuedAtDesc(studentId))
                .thenReturn(Optional.of(VerifiableCredential.builder()
                        .id(UUID.randomUUID()).studentRecordId(studentId)
                        .credentialHash("abc123def456").jwsToken("header.payload.sig")
                        .issuedAt(Instant.now()).expiresAt(Instant.now().plusSeconds(3600))
                        .revoked(false).build()));

        byte[] qrPng = credentialService.generateQrCodePng(studentId, null);
        assertTrue(qrPng.length > 50);
        assertEquals((byte) 0x89, qrPng[0]);
        assertEquals((byte) 'P', qrPng[1]);
        assertEquals((byte) 'N', qrPng[2]);
        assertEquals((byte) 'G', qrPng[3]);

        byte[] certPdf = credentialService.generateCertificatePdf(studentId, null);
        assertTrue(certPdf.length > 200);
        assertEquals("%PDF-", new String(certPdf, 0, 5, StandardCharsets.US_ASCII));
    }

    @Test
    void mockAictePortalSyncPullsAndPushesInstitutionData() {
        MockAictePortalSyncService syncService = new MockAictePortalSyncService(
                institutionRepository, programRepository, programQuotaRepository, auditLogService);

        UUID instId = UUID.randomUUID();
        UUID progId = UUID.randomUUID();
        when(institutionRepository.findByAictePermanentId("1-9876543210")).thenReturn(Optional.empty());
        when(institutionRepository.save(any(Institution.class))).thenAnswer(inv -> {
            Institution i = inv.getArgument(0);
            i.setId(instId);
            return i;
        });
        when(programRepository.findByInstitutionIdAndProgramCodeAndAcademicYear(instId, "BTECH-CSBS", "2026-27"))
                .thenReturn(Optional.empty());
        when(programRepository.save(any(Program.class))).thenAnswer(inv -> {
            Program p = inv.getArgument(0);
            p.setId(progId);
            return p;
        });
        when(institutionRepository.count()).thenReturn(1L);
        when(programRepository.count()).thenReturn(1L);

        AicteSyncResponse pullResp = syncService.pullApprovedInstitutionsAndIntakes("2026-27", null);
        assertEquals("PULL", pullResp.getDirection());
        assertEquals("SUCCESS", pullResp.getStatus());

        when(institutionRepository.findById(instId)).thenReturn(Optional.of(
                Institution.builder().id(instId).aictePermanentId("1-9876543210").name("NIET Pune").build()));
        when(programRepository.findByInstitutionId(instId)).thenReturn(List.of(
                Program.builder().id(progId).institutionId(instId).academicYear("2026-27").build()));
        when(programQuotaRepository.findByProgramIdIn(List.of(progId))).thenReturn(List.of(
                ProgramQuota.builder().programId(progId).quotaType(QuotaType.GENERAL).sanctionedSeats(54).filledSeats(40).build()));

        AicteSyncResponse pushResp = syncService.pushEnrollmentSummary(instId, "2026-27", null);
        assertEquals("PUSH", pushResp.getDirection());
        assertEquals(40, pushResp.getVerifiedEnrollmentsPushed());
    }

    @Test
    void rsaKeyProviderPersistsAndReloadsSameKeypairAcrossRestarts() throws Exception {
        PlatformSigningKeyRepository keyRepo = mock(PlatformSigningKeyRepository.class);
        AtomicReference<PlatformSigningKey> persisted = new AtomicReference<>();

        when(keyRepo.findById(RsaKeyProvider.DEFAULT_KEY_ID)).thenAnswer(inv -> Optional.ofNullable(persisted.get()));
        when(keyRepo.save(any(PlatformSigningKey.class))).thenAnswer(inv -> {
            PlatformSigningKey saved = inv.getArgument(0);
            persisted.set(saved);
            return saved;
        });

        RsaKeyProvider firstBoot = new RsaKeyProvider(keyRepo);
        firstBoot.init();
        assertNotNull(persisted.get());

        SignedJWT signed = new SignedJWT(
                new JWSHeader.Builder(JWSAlgorithm.RS256).keyID(firstBoot.getKeyId()).build(),
                new JWTClaimsSet.Builder().subject("100000000016").build());
        signed.sign(firstBoot.getSigner());

        // Simulate restart/redeploy loading from PostgreSQL
        RsaKeyProvider secondBoot = new RsaKeyProvider(keyRepo);
        secondBoot.init();

        assertEquals(firstBoot.getPublicJwkJson(), secondBoot.getPublicJwkJson());
        assertTrue(SignedJWT.parse(signed.serialize()).verify(secondBoot.getVerifier()));
    }

    @Test
    void consentListingEnforcesTenantAndMergesAcrossTransfers() {
        UUID instA = UUID.randomUUID();
        UUID instB = UUID.randomUUID();
        UUID recordA = UUID.randomUUID();
        UUID recordB = UUID.randomUUID();
        UUID userId = UUID.randomUUID();
        String apaar = "100000000016";
        String blind = blindIndexService.computeApaarIndex(apaar);

        StudentRecord studentRecordA = StudentRecord.builder()
                .id(recordA).institutionId(instA).apaarId(apaar).submittedByUserId(userId).build();
        when(studentRecordRepository.findById(recordA)).thenReturn(Optional.of(studentRecordA));

        StudentConsent consentA = StudentConsent.builder()
                .id(UUID.randomUUID()).studentRecordId(recordA).studentUserId(userId)
                .apaarIdBlindIndex(blind).grantedAt(Instant.now().minusSeconds(60)).active(false).build();
        StudentConsent consentB = StudentConsent.builder()
                .id(UUID.randomUUID()).studentRecordId(recordB).studentUserId(null)
                .apaarIdBlindIndex(blind).grantedAt(Instant.now()).active(true).build();

        when(consentRepository.findByStudentRecordIdOrderByGrantedAtDesc(recordA)).thenReturn(List.of(consentA));
        when(consentRepository.findByStudentUserIdOrderByGrantedAtDesc(userId)).thenReturn(List.of(consentA));
        when(consentRepository.findByApaarIdBlindIndexOrderByGrantedAtDesc(blind)).thenReturn(List.of(consentB, consentA));

        UserPrincipal sameInstAdmin = new UserPrincipal(User.builder()
                .id(UUID.randomUUID()).email("coep@aicte.org").passwordHash("x")
                .role(Role.COLLEGE_ADMINISTRATION).institutionId(instA).active(true).build());
        UserPrincipal otherInstAdmin = new UserPrincipal(User.builder()
                .id(UUID.randomUUID()).email("rvce@aicte.org").passwordHash("x")
                .role(Role.COLLEGE_ADMINISTRATION).institutionId(instB).active(true).build());
        UserPrincipal studentOwner = new UserPrincipal(User.builder()
                .id(userId).email("aarav@student.edu").passwordHash("x")
                .role(Role.STUDENT).apaarId(apaar).active(true).build());

        assertEquals(1, consentService.listConsentsForStudentRecord(recordA, sameInstAdmin).size());
        assertThrows(UnauthorizedException.class, () -> consentService.listConsentsForStudentRecord(recordA, otherInstAdmin));

        List<StudentConsent> merged = consentService.listConsentsForUser(studentOwner);
        assertEquals(2, merged.size());
        assertEquals(consentB.getId(), merged.get(0).getId());
        assertEquals(consentA.getId(), merged.get(1).getId());
    }
}
