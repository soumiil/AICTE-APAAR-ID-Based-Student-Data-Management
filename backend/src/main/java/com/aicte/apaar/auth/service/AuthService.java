package com.aicte.apaar.auth.service;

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
import com.aicte.apaar.auth.security.UserPrincipal;
import com.aicte.apaar.common.crypto.BlindIndexService;
import com.aicte.apaar.common.exception.BadRequestException;
import com.aicte.apaar.common.exception.ConflictException;
import com.aicte.apaar.common.exception.ResourceNotFoundException;
import com.aicte.apaar.common.exception.UnauthorizedException;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.SecureRandom;
import java.time.Instant;
import java.util.HexFormat;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

@Slf4j
@Service
@RequiredArgsConstructor
public class AuthService {

    private static final SecureRandom SECURE_RANDOM = new SecureRandom();
    private static final int MAX_LOGIN_ATTEMPTS = 5;
    private static final long LOCKOUT_SECONDS = 60;

    private final Map<String, FailedLoginState> failedLoginAttempts = new ConcurrentHashMap<>();

    private final UserRepository userRepository;
    private final MfaChallengeRepository mfaChallengeRepository;
    private final RefreshTokenRepository refreshTokenRepository;
    private final BlindIndexService blindIndexService;
    private final PasswordEncoder passwordEncoder;
    private final AuthenticationManager authenticationManager;
    private final JwtService jwtService;
    private final AuditLogService auditLogService;

    @Value("${app.security.mfa.otp-ttl-seconds:300}")
    private long otpTtlSeconds;

    @Value("${app.security.mfa.max-attempts:5}")
    private int maxMfaAttempts;

    @Value("${app.security.mfa.expose-simulated-otp:true}")
    private boolean exposeSimulatedOtp;

    @Transactional
    public UserProfileResponse register(RegisterRequest request) {
        String normalizedEmail = request.getEmail().trim().toLowerCase(Locale.ROOT);
        String emailBlindIdx = blindIndexService.computeEmailIndex(normalizedEmail);

        if (userRepository.existsByEmailBlindIndex(emailBlindIdx)) {
            throw new ConflictException("An account with this email already exists");
        }

        if (request.getRole() == Role.COLLEGE_ADMINISTRATION && request.getInstitutionId() == null) {
            throw new BadRequestException("institutionId is required for COLLEGE_ADMINISTRATION accounts");
        }

        boolean requireMfa = request.getRole() == Role.SUPER_ADMIN
                || request.getRole() == Role.COLLEGE_ADMINISTRATION
                || Boolean.TRUE.equals(request.getEnableMfa());

        String normalizedApaar = (request.getApaarId() != null && !request.getApaarId().isBlank())
                ? request.getApaarId().trim()
                : null;
        String normalizedPhone = (request.getPhone() != null && !request.getPhone().isBlank())
                ? request.getPhone().trim()
                : null;

        User user = User.builder()
                .fullName(request.getFullName().trim())
                .email(normalizedEmail)
                .emailBlindIndex(emailBlindIdx)
                .passwordHash(passwordEncoder.encode(request.getPassword()))
                .phone(normalizedPhone)
                .phoneBlindIndex(blindIndexService.computePhoneIndex(normalizedPhone))
                .role(request.getRole())
                .institutionId(request.getInstitutionId())
                .apaarId(normalizedApaar)
                .apaarIdBlindIndex(blindIndexService.computeApaarIndex(normalizedApaar))
                .organizationName(request.getOrganizationName())
                .mfaEnabled(requireMfa)
                .mfaSecret(requireMfa ? UUID.randomUUID().toString() : null)
                .active(true)
                .build();

        User saved = userRepository.save(user);

        auditLogService.record(
                saved.getId(),
                saved.getEmail(),
                saved.getRole().name(),
                saved.getInstitutionId(),
                "USER_REGISTERED",
                "USER",
                saved.getId().toString(),
                "Registered user with role=" + saved.getRole() + ", mfaEnabled=" + saved.isMfaEnabled()
        );

        return toProfile(saved);
    }

    @Transactional
    public LoginResponse login(LoginRequest request) {
        String normalizedEmail = request.getEmail().trim().toLowerCase(Locale.ROOT);
        checkLoginLockout(normalizedEmail);
        String emailBlindIdx = blindIndexService.computeEmailIndex(normalizedEmail);

        User user = userRepository.findByEmailBlindIndex(emailBlindIdx)
                .orElseThrow(() -> {
                    auditLogService.record(
                            null,
                            normalizedEmail,
                            "ANONYMOUS",
                            null,
                            "LOGIN_FAILED",
                            "USER",
                            "UNKNOWN",
                            "Failed login attempt for unregistered email"
                    );
                    return new UnauthorizedException("Invalid email or password");
                });

        if (!user.isActive()) {
            throw new UnauthorizedException("Account is deactivated");
        }

        try {
            authenticationManager.authenticate(
                    new UsernamePasswordAuthenticationToken(normalizedEmail, request.getPassword())
            );
            failedLoginAttempts.remove(normalizedEmail);
        } catch (Exception ex) {
            recordFailedLoginAttempt(normalizedEmail);
            auditLogService.record(
                    user.getId(),
                    user.getEmail(),
                    user.getRole().name(),
                    user.getInstitutionId(),
                    "LOGIN_FAILED",
                    "USER",
                    user.getId().toString(),
                    "Invalid password attempt"
            );
            throw new UnauthorizedException("Invalid email or password");
        }

        if (user.isMfaEnabled()) {
            String otp = String.format("%06d", SECURE_RANDOM.nextInt(1_000_000));
            String challengeToken = UUID.randomUUID().toString();

            MfaChallenge challenge = MfaChallenge.builder()
                    .userId(user.getId())
                    .challengeToken(challengeToken)
                    .otpCodeHash(sha256Hex(otp))
                    .expiresAt(Instant.now().plusSeconds(otpTtlSeconds))
                    .verified(false)
                    .attempts(0)
                    .build();
            mfaChallengeRepository.save(challenge);

            log.info("[SIMULATED MFA OTP] user={} role={} otp={}", user.getEmail(), user.getRole(), otp);

            auditLogService.record(
                    user.getId(),
                    user.getEmail(),
                    user.getRole().name(),
                    user.getInstitutionId(),
                    "MFA_CHALLENGE_ISSUED",
                    "MFA_CHALLENGE",
                    challenge.getId().toString(),
                    "Issued 6-digit MFA OTP challenge"
            );

            return LoginResponse.builder()
                    .mfaRequired(true)
                    .challengeToken(challengeToken)
                    .simulatedOtp(exposeSimulatedOtp ? otp : null)
                    .mfaExpiresInSeconds(otpTtlSeconds)
                    .build();
        }

        return issueSessionTokens(user, false, "USER_LOGIN");
    }

    @Transactional
    public LoginResponse verifyMfa(MfaVerifyRequest request) {
        MfaChallenge challenge = mfaChallengeRepository.findByChallengeToken(request.getChallengeToken())
                .orElseThrow(() -> new UnauthorizedException("Invalid or unknown MFA challenge"));

        if (challenge.isVerified()) {
            throw new UnauthorizedException("MFA challenge has already been consumed");
        }
        if (challenge.getExpiresAt().isBefore(Instant.now())) {
            throw new UnauthorizedException("MFA challenge has expired; please log in again");
        }
        if (challenge.getAttempts() >= maxMfaAttempts) {
            throw new UnauthorizedException("Maximum MFA verification attempts exceeded");
        }

        String submittedHash = sha256Hex(request.getOtpCode().trim());
        boolean otpMatches = MessageDigest.isEqual(
                submittedHash.getBytes(StandardCharsets.UTF_8),
                challenge.getOtpCodeHash().getBytes(StandardCharsets.UTF_8)
        );
        if (!otpMatches) {
            challenge.setAttempts(challenge.getAttempts() + 1);
            mfaChallengeRepository.save(challenge);
            throw new UnauthorizedException("Invalid OTP code");
        }

        challenge.setVerified(true);
        mfaChallengeRepository.save(challenge);

        User user = userRepository.findById(challenge.getUserId())
                .orElseThrow(() -> new ResourceNotFoundException("User account not found"));

        return issueSessionTokens(user, true, "MFA_VERIFIED_LOGIN");
    }

    @Transactional
    public LoginResponse refreshToken(RefreshTokenRequest request) {
        String rawRefreshToken = request.getRefreshToken().trim();
        if (!jwtService.isRefreshTokenValid(rawRefreshToken)) {
            throw new UnauthorizedException("Invalid or expired refresh token");
        }

        String tokenHash = sha256Hex(rawRefreshToken);
        RefreshToken stored = refreshTokenRepository.findByTokenHash(tokenHash)
                .orElseThrow(() -> new UnauthorizedException("Refresh token not recognized"));

        if (stored.isRevoked() || stored.getExpiresAt().isBefore(Instant.now())) {
            throw new UnauthorizedException("Refresh token has been revoked or expired");
        }

        stored.setRevoked(true);
        refreshTokenRepository.save(stored);

        User user = userRepository.findById(stored.getUserId())
                .orElseThrow(() -> new ResourceNotFoundException("User not found"));

        if (!user.isActive()) {
            throw new UnauthorizedException("Account is deactivated");
        }

        return issueSessionTokens(user, user.isMfaEnabled(), "TOKEN_REFRESHED");
    }

    @Transactional
    public void logout(UserPrincipal principal, String rawRefreshToken) {
        if (rawRefreshToken != null && !rawRefreshToken.isBlank()) {
            refreshTokenRepository.findByTokenHash(sha256Hex(rawRefreshToken.trim()))
                    .ifPresent(rt -> {
                        rt.setRevoked(true);
                        refreshTokenRepository.save(rt);
                    });
        }
        if (principal != null) {
            auditLogService.record(
                    principal.getId(),
                    principal.getEmail(),
                    principal.getRole().name(),
                    principal.getInstitutionId(),
                    "USER_LOGOUT",
                    "USER",
                    principal.getId().toString(),
                    "User logged out"
            );
        }
    }

    @Transactional(readOnly = true)
    public UserProfileResponse getCurrentUserProfile(UUID userId) {
        User user = userRepository.findById(userId)
                .orElseThrow(() -> new ResourceNotFoundException("User not found"));
        return toProfile(user);
    }

    private LoginResponse issueSessionTokens(User user, boolean mfaVerified, String auditAction) {
        String accessToken = jwtService.generateAccessToken(user, mfaVerified);
        String refreshToken = jwtService.generateRefreshToken(user);

        RefreshToken refreshEntity = RefreshToken.builder()
                .userId(user.getId())
                .tokenHash(sha256Hex(refreshToken))
                .expiresAt(Instant.now().plusMillis(jwtService.getRefreshTokenExpirationMs()))
                .revoked(false)
                .build();
        refreshTokenRepository.save(refreshEntity);

        auditLogService.record(
                user.getId(),
                user.getEmail(),
                user.getRole().name(),
                user.getInstitutionId(),
                auditAction,
                "USER",
                user.getId().toString(),
                "Issued JWT session (mfaVerified=" + mfaVerified + ")"
        );

        return LoginResponse.builder()
                .mfaRequired(false)
                .accessToken(accessToken)
                .refreshToken(refreshToken)
                .accessTokenExpiresInMs(jwtService.getAccessTokenExpirationMs())
                .user(toProfile(user))
                .build();
    }

    public UserProfileResponse toProfile(User user) {
        return UserProfileResponse.builder()
                .id(user.getId())
                .fullName(user.getFullName())
                .email(user.getEmail())
                .phone(user.getPhone())
                .role(user.getRole())
                .institutionId(user.getInstitutionId())
                .apaarIdMasked(maskApaar(user.getApaarId()))
                .organizationName(user.getOrganizationName())
                .mfaEnabled(user.isMfaEnabled())
                .active(user.isActive())
                .createdAt(user.getCreatedAt())
                .build();
    }

    private String maskApaar(String apaarId) {
        if (apaarId == null || apaarId.length() < 4) {
            return null;
        }
        return "XXXXXXXX" + apaarId.substring(apaarId.length() - 4);
    }

    private void checkLoginLockout(String normalizedEmail) {
        FailedLoginState state = failedLoginAttempts.get(normalizedEmail);
        if (state == null || state.lockedUntil == null) {
            return;
        }
        Instant now = Instant.now();
        if (now.isBefore(state.lockedUntil)) {
            long remainingSeconds = Math.max(1, state.lockedUntil.getEpochSecond() - now.getEpochSecond());
            auditLogService.record(
                    null,
                    normalizedEmail,
                    "ANONYMOUS",
                    null,
                    "LOGIN_LOCKED",
                    "USER",
                    "LOCKED",
                    "Blocked login attempt during brute-force lockout (" + remainingSeconds + "s remaining)"
            );
            throw new UnauthorizedException(
                    "Too many failed login attempts. Please try again in " + remainingSeconds + " seconds."
            );
        }
        failedLoginAttempts.remove(normalizedEmail);
    }

    private void recordFailedLoginAttempt(String normalizedEmail) {
        Instant now = Instant.now();
        if (failedLoginAttempts.size() > 1000) {
            failedLoginAttempts.entrySet().removeIf(
                    entry -> entry.getValue().lockedUntil != null && now.isAfter(entry.getValue().lockedUntil)
            );
        }
        failedLoginAttempts.compute(normalizedEmail, (key, existing) -> {
            int nextAttempts = (existing == null ? 0 : existing.attempts) + 1;
            Instant lockedUntil = nextAttempts >= MAX_LOGIN_ATTEMPTS
                    ? now.plusSeconds(LOCKOUT_SECONDS)
                    : null;
            return new FailedLoginState(nextAttempts, lockedUntil);
        });
    }

    private record FailedLoginState(int attempts, Instant lockedUntil) {
    }

    private static String sha256Hex(String raw) {
        try {
            MessageDigest digest = MessageDigest.getInstance("SHA-256");
            return HexFormat.of().formatHex(digest.digest(raw.getBytes(StandardCharsets.UTF_8)));
        } catch (Exception ex) {
            throw new IllegalStateException("Failed to hash value", ex);
        }
    }
}
