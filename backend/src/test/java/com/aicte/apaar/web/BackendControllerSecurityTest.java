package com.aicte.apaar.web;

import com.aicte.apaar.analytics.controller.ReportController;
import com.aicte.apaar.analytics.repository.AnomalyAlertRepository;
import com.aicte.apaar.analytics.repository.HistoricalEnrollmentBaselineRepository;
import com.aicte.apaar.analytics.service.AnalyticsService;
import com.aicte.apaar.analytics.service.AnomalyDetectionService;
import com.aicte.apaar.analytics.service.ReportExportService;
import com.aicte.apaar.apaar.service.MockApaarVerificationService;
import com.aicte.apaar.audit.controller.AuditLogController;
import com.aicte.apaar.audit.entity.AuditLog;
import com.aicte.apaar.audit.repository.AuditLogRepository;
import com.aicte.apaar.audit.service.AuditLogService;
import com.aicte.apaar.auth.controller.AuthController;
import com.aicte.apaar.auth.entity.RefreshToken;
import com.aicte.apaar.auth.entity.Role;
import com.aicte.apaar.auth.entity.User;
import com.aicte.apaar.auth.repository.MfaChallengeRepository;
import com.aicte.apaar.auth.repository.RefreshTokenRepository;
import com.aicte.apaar.auth.repository.UserRepository;
import com.aicte.apaar.auth.security.JwtAuthenticationFilter;
import com.aicte.apaar.auth.security.JwtService;
import com.aicte.apaar.auth.security.SecurityConfig;
import com.aicte.apaar.auth.security.TenantSecurityService;
import com.aicte.apaar.auth.service.AuthService;
import com.aicte.apaar.common.crypto.BlindIndexService;
import com.aicte.apaar.common.exception.GlobalExceptionHandler;
import com.aicte.apaar.institution.controller.InstitutionController;
import com.aicte.apaar.institution.entity.Institution;
import com.aicte.apaar.institution.repository.InstitutionRepository;
import com.aicte.apaar.institution.repository.ProgramQuotaRepository;
import com.aicte.apaar.institution.repository.ProgramRepository;
import com.aicte.apaar.institution.service.InstitutionService;
import com.aicte.apaar.student.controller.StudentController;
import com.aicte.apaar.student.repository.StudentRecordRepository;
import com.aicte.apaar.student.repository.UploadBatchErrorRepository;
import com.aicte.apaar.student.repository.UploadBatchJobRepository;
import com.aicte.apaar.student.service.StudentIngestionService;
import com.aicte.apaar.validation.service.BatchErrorReportService;
import com.aicte.apaar.validation.service.ValidationEngine;
import com.aicte.apaar.verification.controller.PublicVerificationController;
import com.aicte.apaar.verification.entity.StudentConsent;
import com.aicte.apaar.verification.entity.VerifiableCredential;
import com.aicte.apaar.verification.repository.StudentConsentRepository;
import com.aicte.apaar.verification.repository.VerifiableCredentialRepository;
import com.aicte.apaar.verification.service.CredentialService;
import com.aicte.apaar.verification.service.RsaKeyProvider;
import com.aicte.apaar.verification.service.VerificationCache;
import com.aicte.apaar.verification.service.VerificationPortalService;
import com.nimbusds.jose.JOSEObjectType;
import com.nimbusds.jose.JWSAlgorithm;
import com.nimbusds.jose.JWSHeader;
import com.nimbusds.jwt.JWTClaimsSet;
import com.nimbusds.jwt.SignedJWT;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.Date;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@WebMvcTest(controllers = {
        AuthController.class,
        AuditLogController.class,
        InstitutionController.class,
        StudentController.class,
        PublicVerificationController.class,
        ReportController.class
})
@Import({
        SecurityConfig.class,
        JwtService.class,
        JwtAuthenticationFilter.class,
        BlindIndexService.class,
        TenantSecurityService.class,
        GlobalExceptionHandler.class,
        BackendControllerSecurityTest.TestServicesConfig.class
})
@TestPropertySource(properties = {
        "app.security.jwt.secret=TEST_JWT_SECRET_KEY_AT_LEAST_32_BYTES_LONG_2026",
        "app.security.jwt.access-token-expiration-ms=3600000",
        "app.security.jwt.refresh-token-expiration-ms=604800000",
        "app.cors.allowed-origins=http://localhost:5173"
})
class BackendControllerSecurityTest {

    @TestConfiguration
    static class TestServicesConfig {

        @Bean
        AuditLogService auditLogService(AuditLogRepository auditLogRepository) {
            return new AuditLogService(auditLogRepository, null) {
                @Override
                public AuditLog record(UUID actorId, String actorEmail, String actorRole, UUID institutionId,
                                       String actionType, String entityType, String entityId, String payloadSummary) {
                    return null;
                }
            };
        }

        @Bean
        MockApaarVerificationService mockApaarVerificationService() {
            MockApaarVerificationService svc = new MockApaarVerificationService();
            svc.initDefaultRegistry();
            return svc;
        }

        @Bean
        ValidationEngine validationEngine(
                MockApaarVerificationService apaar,
                ProgramRepository programRepository,
                ProgramQuotaRepository programQuotaRepository,
                StudentRecordRepository studentRecordRepository,
                BlindIndexService blindIndexService
        ) {
            return new ValidationEngine(apaar, programRepository, programQuotaRepository, studentRecordRepository, blindIndexService);
        }

        @Bean
        AuthService authService(
                UserRepository userRepository,
                MfaChallengeRepository mfaChallengeRepository,
                RefreshTokenRepository refreshTokenRepository,
                BlindIndexService blindIndexService,
                PasswordEncoder passwordEncoder,
                AuthenticationManager authenticationManager,
                JwtService jwtService,
                AuditLogService auditLogService
        ) {
            return new AuthService(userRepository, mfaChallengeRepository, refreshTokenRepository,
                    blindIndexService, passwordEncoder, authenticationManager, jwtService, auditLogService);
        }

        @Bean
        InstitutionService institutionService(
                InstitutionRepository institutionRepository,
                ProgramRepository programRepository,
                ProgramQuotaRepository programQuotaRepository,
                AuditLogService auditLogService
        ) {
            return new InstitutionService(institutionRepository, programRepository, programQuotaRepository, auditLogService);
        }

        @Bean
        CredentialService credentialService(
                VerifiableCredentialRepository credentialRepository,
                StudentConsentRepository consentRepository,
                StudentRecordRepository studentRecordRepository,
                InstitutionRepository institutionRepository,
                ProgramRepository programRepository,
                RsaKeyProvider rsaKeyProvider,
                VerificationCache verificationCache,
                AuditLogService auditLogService
        ) {
            return new CredentialService(credentialRepository, consentRepository, studentRecordRepository,
                    institutionRepository, programRepository, rsaKeyProvider, verificationCache, auditLogService);
        }

        @Bean
        StudentIngestionService studentIngestionService(
                StudentRecordRepository studentRecordRepository,
                UploadBatchJobRepository uploadBatchJobRepository,
                UploadBatchErrorRepository uploadBatchErrorRepository,
                InstitutionRepository institutionRepository,
                ProgramRepository programRepository,
                ProgramQuotaRepository programQuotaRepository,
                ValidationEngine validationEngine,
                BlindIndexService blindIndexService,
                CredentialService credentialService,
                AuditLogService auditLogService
        ) {
            return new StudentIngestionService(studentRecordRepository, uploadBatchJobRepository,
                    uploadBatchErrorRepository, institutionRepository, programRepository,
                    programQuotaRepository, validationEngine, blindIndexService, credentialService, auditLogService);
        }

        @Bean
        BatchErrorReportService batchErrorReportService() {
            return new BatchErrorReportService();
        }

        @Bean
        RsaKeyProvider rsaKeyProvider() {
            RsaKeyProvider provider = new RsaKeyProvider();
            provider.init();
            return provider;
        }

        @Bean
        VerificationCache verificationCache() {
            return new VerificationCache();
        }

        @Bean
        VerificationPortalService verificationPortalService(
                VerifiableCredentialRepository credentialRepository,
                StudentConsentRepository consentRepository,
                StudentRecordRepository studentRecordRepository,
                BlindIndexService blindIndexService,
                RsaKeyProvider rsaKeyProvider,
                VerificationCache verificationCache,
                AuditLogService auditLogService
        ) {
            return new VerificationPortalService(credentialRepository, consentRepository,
                    studentRecordRepository, blindIndexService, rsaKeyProvider, verificationCache, auditLogService);
        }

        @Bean
        AnomalyDetectionService anomalyDetectionService(
                InstitutionRepository institutionRepository,
                HistoricalEnrollmentBaselineRepository baselineRepository,
                StudentRecordRepository studentRecordRepository,
                UploadBatchJobRepository uploadBatchJobRepository,
                AnomalyAlertRepository anomalyAlertRepository,
                AuditLogService auditLogService
        ) {
            return new AnomalyDetectionService(institutionRepository, baselineRepository,
                    studentRecordRepository, uploadBatchJobRepository, anomalyAlertRepository, auditLogService);
        }

        @Bean
        AnalyticsService analyticsService(
                InstitutionRepository institutionRepository,
                ProgramRepository programRepository,
                ProgramQuotaRepository programQuotaRepository,
                StudentRecordRepository studentRecordRepository,
                UploadBatchJobRepository uploadBatchJobRepository,
                UploadBatchErrorRepository uploadBatchErrorRepository,
                AnomalyAlertRepository anomalyAlertRepository,
                AnomalyDetectionService anomalyDetectionService
        ) {
            return new AnalyticsService(institutionRepository, programRepository, programQuotaRepository,
                    studentRecordRepository, uploadBatchJobRepository, uploadBatchErrorRepository,
                    anomalyAlertRepository, anomalyDetectionService);
        }

        @Bean
        ReportExportService reportExportService(AnalyticsService analyticsService, AuditLogService auditLogService) {
            return new ReportExportService(analyticsService, auditLogService);
        }
    }

    @Autowired private MockMvc mockMvc;
    @Autowired private JwtService jwtService;
    @Autowired private BlindIndexService blindIndexService;
    @Autowired private PasswordEncoder passwordEncoder;
    @Autowired private RsaKeyProvider rsaKeyProvider;

    @MockitoBean private UserRepository userRepository;
    @MockitoBean private MfaChallengeRepository mfaChallengeRepository;
    @MockitoBean private RefreshTokenRepository refreshTokenRepository;
    @MockitoBean private InstitutionRepository institutionRepository;
    @MockitoBean private ProgramRepository programRepository;
    @MockitoBean private ProgramQuotaRepository programQuotaRepository;
    @MockitoBean private StudentRecordRepository studentRecordRepository;
    @MockitoBean private UploadBatchJobRepository uploadBatchJobRepository;
    @MockitoBean private UploadBatchErrorRepository uploadBatchErrorRepository;
    @MockitoBean private VerifiableCredentialRepository credentialRepository;
    @MockitoBean private StudentConsentRepository consentRepository;
    @MockitoBean private HistoricalEnrollmentBaselineRepository baselineRepository;
    @MockitoBean private AnomalyAlertRepository anomalyAlertRepository;
    @MockitoBean private AuditLogRepository auditLogRepository;

    @Test
    void publicVerifyEndpointWorksWithoutAuthentication() throws Exception {
        String apaar = "100000000016";
        String blind = blindIndexService.computeApaarIndex(apaar);

        JWTClaimsSet claims = new JWTClaimsSet.Builder()
                .issuer("https://aicte-india.org/apaar")
                .subject(apaar)
                .issueTime(new Date())
                .expirationTime(Date.from(Instant.now().plus(30, ChronoUnit.DAYS)))
                .claim("apaarId", apaar)
                .claim("rollNumber", "26COEP001")
                .claim("fullName", "Aarav Sharma")
                .claim("institutionName", "COEP Tech")
                .claim("programCode", "BTECH-CSE")
                .claim("academicYear", "2026-27")
                .claim("enrollmentStatus", "VERIFIED")
                .build();
        SignedJWT signedJWT = new SignedJWT(
                new JWSHeader.Builder(JWSAlgorithm.RS256).keyID(rsaKeyProvider.getKeyId()).type(JOSEObjectType.JWT).build(),
                claims);
        signedJWT.sign(rsaKeyProvider.getSigner());

        VerifiableCredential vc = VerifiableCredential.builder()
                .id(UUID.randomUUID())
                .studentRecordId(UUID.randomUUID())
                .apaarIdBlindIndex(blind)
                .credentialHash("hash-demo-123")
                .jwsToken(signedJWT.serialize())
                .issuedAt(Instant.now())
                .expiresAt(Instant.now().plus(30, ChronoUnit.DAYS))
                .revoked(false)
                .build();
        StudentConsent consent = StudentConsent.builder()
                .id(UUID.randomUUID())
                .studentRecordId(vc.getStudentRecordId())
                .apaarIdBlindIndex(blind)
                .verifierScope("PUBLIC_QR")
                .allowedFields("APAAR_ID,FULL_NAME,INSTITUTION,ROLL_NUMBER")
                .consentToken("DPDP-PUBLICTEST")
                .grantedAt(Instant.now())
                .expiresAt(Instant.now().plus(30, ChronoUnit.DAYS))
                .active(true)
                .build();

        when(credentialRepository.findFirstByApaarIdBlindIndexAndRevokedFalseOrderByIssuedAtDesc(blind))
                .thenReturn(Optional.of(vc));
        when(consentRepository.findByApaarIdBlindIndexAndActiveTrueOrderByGrantedAtDesc(blind))
                .thenReturn(List.of(consent));

        mockMvc.perform(get("/api/v1/verify/" + apaar))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true))
                .andExpect(jsonPath("$.data.verified").value(true))
                .andExpect(jsonPath("$.data.jwsSignatureValid").value(true))
                .andExpect(jsonPath("$.data.status").value("VERIFIED"));
    }

    @Test
    void authLoginValidatesPayloadAndAuthenticatesValidStudent() throws Exception {
        // Invalid email/missing password triggers MethodArgumentNotValidException -> 400
        mockMvc.perform(post("/api/v1/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"not-an-email\",\"password\":\"\"}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.success").value(false));

        String email = "aarav@student.edu";
        String blind = blindIndexService.computeEmailIndex(email);
        User student = User.builder()
                .id(UUID.randomUUID())
                .fullName("Aarav Sharma")
                .email(email)
                .emailBlindIndex(blind)
                .passwordHash(passwordEncoder.encode("Student@1234"))
                .role(Role.STUDENT)
                .mfaEnabled(false)
                .active(true)
                .build();

        when(userRepository.findByEmailBlindIndex(blind)).thenReturn(Optional.of(student));
        when(refreshTokenRepository.save(any(RefreshToken.class))).thenAnswer(inv -> inv.getArgument(0));

        mockMvc.perform(post("/api/v1/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"aarav@student.edu\",\"password\":\"Student@1234\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true))
                .andExpect(jsonPath("$.data.mfaRequired").value(false))
                .andExpect(jsonPath("$.data.accessToken").isNotEmpty());
    }

    @Test
    void protectedEndpointsRejectUnauthenticatedAndEnforceRbacAndTenantIsolation() throws Exception {
        UUID instA = UUID.randomUUID();
        UUID instB = UUID.randomUUID();

        // Unauthenticated access to protected endpoint is rejected (403 in stateless SecurityConfig)
        mockMvc.perform(get("/api/v1/institutions"))
                .andExpect(status().isForbidden());

        User collegeAdmin = User.builder()
                .id(UUID.randomUUID())
                .email("nodal@coep.edu")
                .passwordHash("x")
                .role(Role.COLLEGE_ADMINISTRATION)
                .institutionId(instA)
                .active(true)
                .build();
        when(userRepository.findById(collegeAdmin.getId())).thenReturn(Optional.of(collegeAdmin));
        String collegeJwt = jwtService.generateAccessToken(collegeAdmin, true);

        // College admin can access own institution
        when(institutionRepository.findById(instA))
                .thenReturn(Optional.of(Institution.builder().id(instA).name("COEP Tech").aictePermanentId("1-101").build()));
        mockMvc.perform(get("/api/v1/institutions/" + instA)
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + collegeJwt))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.name").value("COEP Tech"));

        // College admin cannot access another institution -> 403 Forbidden
        mockMvc.perform(get("/api/v1/institutions/" + instB)
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + collegeJwt))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.success").value(false));

        // College admin cannot create a new AICTE institution (SUPER_ADMIN only) -> 403 Forbidden
        mockMvc.perform(post("/api/v1/institutions")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + collegeJwt)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"aictePermanentId\":\"1-999\",\"name\":\"Test\",\"state\":\"MH\",\"district\":\"Pune\",\"universityName\":\"SPPU\",\"institutionType\":\"GOVT\"}"))
                .andExpect(status().isForbidden());

        // Super admin can list institutions and export regulatory CSV reports
        User superAdmin = User.builder()
                .id(UUID.randomUUID())
                .email("bureau@aicte-india.org")
                .passwordHash("x")
                .role(Role.SUPER_ADMIN)
                .active(true)
                .build();
        when(userRepository.findById(superAdmin.getId())).thenReturn(Optional.of(superAdmin));
        String superJwt = jwtService.generateAccessToken(superAdmin, true);

        when(institutionRepository.findAll()).thenReturn(List.of(
                Institution.builder().id(instA).aictePermanentId("1-101").name("COEP Tech")
                        .state("Maharashtra").universityName("SPPU").build()));
        when(programRepository.findAll()).thenReturn(List.of());
        when(anomalyAlertRepository.findByResolvedFalseOrderByDetectedAtDesc()).thenReturn(List.of());

        mockMvc.perform(get("/api/v1/institutions")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + superJwt))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data[0].name").value("COEP Tech"));

        mockMvc.perform(get("/api/v1/reports/export")
                        .param("reportType", "INTAKE_COMPLIANCE")
                        .param("format", "CSV")
                        .param("academicYear", "2026-27")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + superJwt))
                .andExpect(status().isOk())
                .andExpect(header().string(HttpHeaders.CONTENT_DISPOSITION, "attachment; filename=intake_compliance-2026-27.csv"))
                .andExpect(content().contentType("text/csv"));

        // Audit logs endpoint clamps negative page / zero size and restricts /logs to SUPER_ADMIN
        mockMvc.perform(get("/api/v1/audit/logs")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + collegeJwt))
                .andExpect(status().isForbidden());

        when(auditLogRepository.findAllByOrderBySequenceNumberDesc(any(Pageable.class)))
                .thenReturn(Page.empty());
        mockMvc.perform(get("/api/v1/audit/logs")
                        .param("page", "-1")
                        .param("size", "0")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + superJwt))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true));
    }
}
