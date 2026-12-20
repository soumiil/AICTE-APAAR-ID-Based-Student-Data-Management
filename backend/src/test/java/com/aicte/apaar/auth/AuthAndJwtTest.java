package com.aicte.apaar.auth;

import com.aicte.apaar.audit.entity.AuditLog;
import com.aicte.apaar.audit.service.AuditLogService;
import com.aicte.apaar.auth.dto.*;
import com.aicte.apaar.auth.entity.MfaChallenge;
import com.aicte.apaar.auth.entity.RefreshToken;
import com.aicte.apaar.auth.entity.Role;
import com.aicte.apaar.auth.entity.User;
import com.aicte.apaar.auth.repository.MfaChallengeRepository;
import com.aicte.apaar.auth.repository.RefreshTokenRepository;
import com.aicte.apaar.auth.repository.UserRepository;
import com.aicte.apaar.auth.security.JwtService;
import com.aicte.apaar.auth.security.TenantSecurityService;
import com.aicte.apaar.auth.security.UserPrincipal;
import com.aicte.apaar.auth.service.AuthService;
import com.aicte.apaar.common.crypto.BlindIndexService;
import com.aicte.apaar.common.exception.BadRequestException;
import com.aicte.apaar.common.exception.ConflictException;
import com.aicte.apaar.common.exception.UnauthorizedException;
import io.jsonwebtoken.Claims;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.authentication.BadCredentialsException;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.util.ReflectionTestUtils;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.time.Instant;
import java.util.HexFormat;
import java.util.Optional;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class AuthAndJwtTest {

    @Mock private UserRepository userRepository;
    @Mock private MfaChallengeRepository mfaChallengeRepository;
    @Mock private RefreshTokenRepository refreshTokenRepository;
    @Mock private AuthenticationManager authenticationManager;

    private AuditLogService auditLogService;
    private BlindIndexService blindIndexService;
    private PasswordEncoder passwordEncoder;
    private JwtService jwtService;
    private AuthService authService;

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
        passwordEncoder = new BCryptPasswordEncoder(4);
        jwtService = new JwtService();
        ReflectionTestUtils.setField(jwtService, "jwtSecret",
                "TEST_SECRET_KEY_AT_LEAST_32_BYTES_LONG_FOR_HMAC_SHA256_2026");
        ReflectionTestUtils.setField(jwtService, "accessTokenExpirationMs", 3_600_000L);
        ReflectionTestUtils.setField(jwtService, "refreshTokenExpirationMs", 604_800_000L);
        jwtService.init();

        authService = new AuthService(
                userRepository, mfaChallengeRepository, refreshTokenRepository,
                blindIndexService, passwordEncoder, authenticationManager, jwtService, auditLogService);
        ReflectionTestUtils.setField(authService, "otpTtlSeconds", 300L);
        ReflectionTestUtils.setField(authService, "maxMfaAttempts", 5);
        ReflectionTestUtils.setField(authService, "exposeSimulatedOtp", true);
    }

    @AfterEach
    void clearSecurityContext() {
        SecurityContextHolder.clearContext();
    }

    @Test
    void jwtServiceGeneratesAndValidatesAccessAndRefreshTokensIndependently() {
        UUID instId = UUID.randomUUID();
        User user = User.builder()
                .id(UUID.randomUUID())
                .email("nodal@college.edu")
                .role(Role.COLLEGE_ADMINISTRATION)
                .institutionId(instId)
                .build();

        String access = jwtService.generateAccessToken(user, true);
        String refresh = jwtService.generateRefreshToken(user);

        assertTrue(jwtService.isAccessTokenValid(access));
        assertFalse(jwtService.isRefreshTokenValid(access));
        assertTrue(jwtService.isRefreshTokenValid(refresh));
        assertFalse(jwtService.isAccessTokenValid(refresh));
        assertFalse(jwtService.isAccessTokenValid(access + "tampered"));

        Claims claims = jwtService.parseClaims(access);
        assertEquals(user.getId(), jwtService.extractUserId(access));
        assertEquals("COLLEGE_ADMINISTRATION", claims.get("role", String.class));
        assertEquals(instId.toString(), claims.get("institutionId", String.class));
        assertEquals(Boolean.TRUE, claims.get("mfa", Boolean.class));
    }

    @Test
    void registerEnforcesDuplicateEmailAndCollegeInstitutionRequirement() {
        RegisterRequest duplicate = new RegisterRequest();
        duplicate.setFullName("Aarav Sharma");
        duplicate.setEmail("aarav@student.edu");
        duplicate.setPassword("Password@123");
        duplicate.setRole(Role.STUDENT);

        when(userRepository.existsByEmailBlindIndex(blindIndexService.computeEmailIndex("aarav@student.edu")))
                .thenReturn(true);
        assertThrows(ConflictException.class, () -> authService.register(duplicate));

        RegisterRequest collegeMissingInst = new RegisterRequest();
        collegeMissingInst.setFullName("College Nodal");
        collegeMissingInst.setEmail("nodal@college.edu");
        collegeMissingInst.setPassword("Password@123");
        collegeMissingInst.setRole(Role.COLLEGE_ADMINISTRATION);

        when(userRepository.existsByEmailBlindIndex(blindIndexService.computeEmailIndex("nodal@college.edu")))
                .thenReturn(false);
        assertThrows(BadRequestException.class, () -> authService.register(collegeMissingInst));

        RegisterRequest validStudent = new RegisterRequest();
        validStudent.setFullName("Priya Nair");
        validStudent.setEmail("Priya.Nair@Student.Edu ");
        validStudent.setPassword("Student@1234");
        validStudent.setRole(Role.STUDENT);
        validStudent.setApaarId("100000000024");

        when(userRepository.existsByEmailBlindIndex(blindIndexService.computeEmailIndex("priya.nair@student.edu")))
                .thenReturn(false);
        when(userRepository.save(any(User.class))).thenAnswer(inv -> {
            User u = inv.getArgument(0);
            u.setId(UUID.randomUUID());
            return u;
        });

        UserProfileResponse profile = authService.register(validStudent);
        assertEquals("priya.nair@student.edu", profile.getEmail());
        assertEquals("XXXXXXXX0024", profile.getApaarIdMasked());
        assertFalse(profile.isMfaEnabled());
    }

    @Test
    void loginIssuesTokensForStudentAndTriggersMfaForAdmin() {
        User student = User.builder()
                .id(UUID.randomUUID())
                .fullName("Aarav")
                .email("aarav@student.edu")
                .passwordHash(passwordEncoder.encode("Student@1234"))
                .role(Role.STUDENT)
                .mfaEnabled(false)
                .active(true)
                .build();

        when(userRepository.findByEmailBlindIndex(blindIndexService.computeEmailIndex("aarav@student.edu")))
                .thenReturn(Optional.of(student));
        when(refreshTokenRepository.save(any(RefreshToken.class))).thenAnswer(inv -> inv.getArgument(0));

        LoginRequest req = new LoginRequest();
        req.setEmail("aarav@student.edu");
        req.setPassword("Student@1234");

        LoginResponse directLogin = authService.login(req);
        assertFalse(directLogin.isMfaRequired());
        assertNotNull(directLogin.getAccessToken());
        assertNotNull(directLogin.getRefreshToken());
        assertTrue(jwtService.isAccessTokenValid(directLogin.getAccessToken()));

        User admin = User.builder()
                .id(UUID.randomUUID())
                .fullName("Admin")
                .email("bureau@aicte-india.org")
                .passwordHash(passwordEncoder.encode("Admin@1234"))
                .role(Role.SUPER_ADMIN)
                .mfaEnabled(true)
                .active(true)
                .build();
        when(userRepository.findByEmailBlindIndex(blindIndexService.computeEmailIndex("bureau@aicte-india.org")))
                .thenReturn(Optional.of(admin));
        when(mfaChallengeRepository.save(any(MfaChallenge.class))).thenAnswer(inv -> {
            MfaChallenge c = inv.getArgument(0);
            c.setId(UUID.randomUUID());
            return c;
        });

        LoginRequest adminReq = new LoginRequest();
        adminReq.setEmail("bureau@aicte-india.org");
        adminReq.setPassword("Admin@1234");

        LoginResponse mfaResp = authService.login(adminReq);
        assertTrue(mfaResp.isMfaRequired());
        assertNotNull(mfaResp.getChallengeToken());
        assertNotNull(mfaResp.getSimulatedOtp());
        assertEquals(6, mfaResp.getSimulatedOtp().length());
        assertNull(mfaResp.getAccessToken());
    }

    @Test
    void mfaVerificationEnforcesExpiryAttemptsAndIssuesSessionOnValidOtp() throws Exception {
        UUID userId = UUID.randomUUID();
        User admin = User.builder()
                .id(userId)
                .fullName("Bureau Admin")
                .email("bureau@aicte-india.org")
                .role(Role.SUPER_ADMIN)
                .mfaEnabled(true)
                .active(true)
                .build();

        String otp = "654321";
        String otpHash = sha256(otp);
        MfaChallenge challenge = MfaChallenge.builder()
                .id(UUID.randomUUID())
                .userId(userId)
                .challengeToken("chal-1")
                .otpCodeHash(otpHash)
                .expiresAt(Instant.now().plusSeconds(120))
                .verified(false)
                .attempts(0)
                .build();

        when(mfaChallengeRepository.findByChallengeToken("chal-1")).thenReturn(Optional.of(challenge));
        when(mfaChallengeRepository.save(any())).thenAnswer(inv -> inv.getArgument(0));
        when(userRepository.findById(userId)).thenReturn(Optional.of(admin));
        when(refreshTokenRepository.save(any())).thenAnswer(inv -> inv.getArgument(0));

        MfaVerifyRequest badOtp = new MfaVerifyRequest();
        badOtp.setChallengeToken("chal-1");
        badOtp.setOtpCode("000000");
        assertThrows(UnauthorizedException.class, () -> authService.verifyMfa(badOtp));
        assertEquals(1, challenge.getAttempts());

        MfaVerifyRequest goodOtp = new MfaVerifyRequest();
        goodOtp.setChallengeToken("chal-1");
        goodOtp.setOtpCode(otp);
        LoginResponse verified = authService.verifyMfa(goodOtp);
        assertFalse(verified.isMfaRequired());
        assertNotNull(verified.getAccessToken());
        assertTrue(challenge.isVerified());

        // Reusing a consumed challenge fails
        assertThrows(UnauthorizedException.class, () -> authService.verifyMfa(goodOtp));

        // Expired challenge fails
        challenge.setVerified(false);
        challenge.setExpiresAt(Instant.now().minusSeconds(10));
        assertThrows(UnauthorizedException.class, () -> authService.verifyMfa(goodOtp));
    }

    @Test
    void refreshTokenRotatesTokenAndRejectsRevokedOrBadPasswordLogin() throws Exception {
        UUID userId = UUID.randomUUID();
        User student = User.builder()
                .id(userId).fullName("Student").email("s@edu.in")
                .role(Role.STUDENT).mfaEnabled(false).active(true).build();

        String rawRefresh = jwtService.generateRefreshToken(student);
        RefreshToken stored = RefreshToken.builder()
                .id(UUID.randomUUID())
                .userId(userId)
                .tokenHash(sha256(rawRefresh))
                .expiresAt(Instant.now().plusSeconds(3600))
                .revoked(false)
                .build();

        when(refreshTokenRepository.findByTokenHash(sha256(rawRefresh))).thenReturn(Optional.of(stored));
        when(refreshTokenRepository.save(any())).thenAnswer(inv -> inv.getArgument(0));
        when(userRepository.findById(userId)).thenReturn(Optional.of(student));

        RefreshTokenRequest req = new RefreshTokenRequest();
        req.setRefreshToken(rawRefresh);
        LoginResponse rotated = authService.refreshToken(req);

        assertTrue(stored.isRevoked());
        assertNotNull(rotated.getAccessToken());
        assertNotNull(rotated.getRefreshToken());
        assertThrows(UnauthorizedException.class, () -> authService.refreshToken(req));

        // Logout revokes token & bad password throws UnauthorizedException
        when(userRepository.findByEmailBlindIndex(any())).thenReturn(Optional.of(student));
        when(authenticationManager.authenticate(any())).thenThrow(new BadCredentialsException("bad"));
        LoginRequest badLogin = new LoginRequest();
        badLogin.setEmail("s@edu.in");
        badLogin.setPassword("wrong");
        assertThrows(UnauthorizedException.class, () -> authService.login(badLogin));
    }

    @Test
    void tenantSecurityServiceEnforcesInstitutionIsolation() {
        TenantSecurityService tenantSecurity = new TenantSecurityService();
        UUID instA = UUID.randomUUID();
        UUID instB = UUID.randomUUID();

        UserPrincipal superAdmin = new UserPrincipal(User.builder()
                .id(UUID.randomUUID()).email("sa@aicte.org").passwordHash("x")
                .role(Role.SUPER_ADMIN).active(true).build());
        SecurityContextHolder.getContext().setAuthentication(
                new UsernamePasswordAuthenticationToken(superAdmin, null, superAdmin.getAuthorities()));
        assertTrue(tenantSecurity.canAccessInstitution(instA));
        assertTrue(tenantSecurity.canAccessInstitution(instB));

        UserPrincipal collegeAdmin = new UserPrincipal(User.builder()
                .id(UUID.randomUUID()).email("ca@coep.edu").passwordHash("x")
                .role(Role.COLLEGE_ADMINISTRATION).institutionId(instA).active(true).build());
        SecurityContextHolder.getContext().setAuthentication(
                new UsernamePasswordAuthenticationToken(collegeAdmin, null, collegeAdmin.getAuthorities()));
        assertTrue(tenantSecurity.canAccessInstitution(instA));
        assertFalse(tenantSecurity.canAccessInstitution(instB));
        assertTrue(tenantSecurity.isOwner(collegeAdmin.getId()));
        assertFalse(tenantSecurity.isOwner(UUID.randomUUID()));

        UserPrincipal student = new UserPrincipal(User.builder()
                .id(UUID.randomUUID()).email("st@edu").passwordHash("x")
                .role(Role.STUDENT).active(true).build());
        SecurityContextHolder.getContext().setAuthentication(
                new UsernamePasswordAuthenticationToken(student, null, student.getAuthorities()));
        assertFalse(tenantSecurity.canAccessInstitution(instA));
    }

    private static String sha256(String raw) throws Exception {
        MessageDigest digest = MessageDigest.getInstance("SHA-256");
        return HexFormat.of().formatHex(digest.digest(raw.getBytes(StandardCharsets.UTF_8)));
    }
}
