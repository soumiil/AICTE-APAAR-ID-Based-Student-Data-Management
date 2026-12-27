package com.aicte.apaar.verification.service;

import com.aicte.apaar.audit.service.AuditLogService;
import com.aicte.apaar.common.crypto.BlindIndexService;
import com.aicte.apaar.student.entity.EnrollmentStatus;
import com.aicte.apaar.student.entity.StudentRecord;
import com.aicte.apaar.student.repository.StudentRecordRepository;
import com.aicte.apaar.verification.dto.VerificationResultResponse;
import com.aicte.apaar.verification.entity.StudentConsent;
import com.aicte.apaar.verification.entity.VerifiableCredential;
import com.aicte.apaar.verification.repository.StudentConsentRepository;
import com.aicte.apaar.verification.repository.VerifiableCredentialRepository;
import com.nimbusds.jwt.JWTClaimsSet;
import com.nimbusds.jwt.SignedJWT;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.net.URLDecoder;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.*;

/**
 * Low-latency (< 500 ms) consent-gated credential verification service.
 * Resolves APAAR ID, credential hash, or QR payload, checks active DPDP consent,
 * cryptographically verifies the RS256 JWS signature, and caches verified payloads.
 */
@Service
@RequiredArgsConstructor
public class VerificationPortalService {

    private final VerifiableCredentialRepository credentialRepository;
    private final StudentConsentRepository consentRepository;
    private final StudentRecordRepository studentRecordRepository;
    private final BlindIndexService blindIndexService;
    private final RsaKeyProvider rsaKeyProvider;
    private final VerificationCache verificationCache;
    private final AuditLogService auditLogService;

    @Transactional(readOnly = true)
    public VerificationResultResponse verify(String rawLookupKey, String consentToken, String verifierActor) {
        long startNs = System.nanoTime();
        String normalizedKey = extractLookupKey(rawLookupKey);
        String cacheKey = normalizedKey + "|" + (consentToken == null ? "" : consentToken.trim());

        VerificationResultResponse cached = verificationCache.get(cacheKey);
        if (cached != null) {
            long elapsedMs = Math.max(1L, (System.nanoTime() - startNs) / 1_000_000L);
            auditLogService.record(
                    null, verifierActor != null ? verifierActor : "PUBLIC_VERIFIER", "EXTERNAL_VERIFIER",
                    null, "EXTERNAL_VERIFICATION_LOOKUP", "VERIFIABLE_CREDENTIAL", normalizedKey,
                    "Cache-hit verification status=" + cached.getStatus() + " in " + elapsedMs + "ms"
            );
            return VerificationResultResponse.builder()
                    .verified(cached.isVerified())
                    .jwsSignatureValid(cached.isJwsSignatureValid())
                    .consentValid(cached.isConsentValid())
                    .status(cached.getStatus())
                    .message(cached.getMessage())
                    .credentialHash(cached.getCredentialHash())
                    .verifierScope(cached.getVerifierScope())
                    .disclosedAttributes(cached.getDisclosedAttributes())
                    .issuedAt(cached.getIssuedAt())
                    .verifiedAt(Instant.now())
                    .responseTimeMs(elapsedMs)
                    .cacheHit(true)
                    .build();
        }

        Optional<VerifiableCredential> credOpt = resolveCredential(normalizedKey);
        if (credOpt.isEmpty()) {
            long elapsedMs = Math.max(1L, (System.nanoTime() - startNs) / 1_000_000L);
            auditLogService.record(
                    null, verifierActor != null ? verifierActor : "PUBLIC_VERIFIER", "EXTERNAL_VERIFIER",
                    null, "EXTERNAL_VERIFICATION_FAILED", "VERIFIABLE_CREDENTIAL", normalizedKey,
                    "Credential not found"
            );
            return VerificationResultResponse.builder()
                    .verified(false)
                    .jwsSignatureValid(false)
                    .consentValid(false)
                    .status("CREDENTIAL_NOT_FOUND")
                    .message("No active verifiable credential found for lookup key.")
                    .verifiedAt(Instant.now())
                    .responseTimeMs(elapsedMs)
                    .cacheHit(false)
                    .build();
        }

        VerifiableCredential cred = credOpt.get();
        if (cred.isRevoked()) {
            long elapsedMs = Math.max(1L, (System.nanoTime() - startNs) / 1_000_000L);
            auditLogService.record(
                    null, verifierActor != null ? verifierActor : "PUBLIC_VERIFIER", "EXTERNAL_VERIFIER",
                    null, "EXTERNAL_VERIFICATION_FAILED", "VERIFIABLE_CREDENTIAL", cred.getCredentialHash(),
                    "Credential is revoked"
            );
            return VerificationResultResponse.builder()
                    .verified(false)
                    .jwsSignatureValid(false)
                    .consentValid(false)
                    .status("CREDENTIAL_REVOKED")
                    .message("Verifiable credential has been revoked due to enrollment transfer, dropout, or administrative action.")
                    .credentialHash(cred.getCredentialHash())
                    .verifiedAt(Instant.now())
                    .responseTimeMs(elapsedMs)
                    .cacheHit(false)
                    .build();
        }

        if (cred.getExpiresAt().isBefore(Instant.now())) {
            long elapsedMs = Math.max(1L, (System.nanoTime() - startNs) / 1_000_000L);
            auditLogService.record(
                    null, verifierActor != null ? verifierActor : "PUBLIC_VERIFIER", "EXTERNAL_VERIFIER",
                    null, "EXTERNAL_VERIFICATION_FAILED", "VERIFIABLE_CREDENTIAL", cred.getCredentialHash(),
                    "Credential is expired"
            );
            return VerificationResultResponse.builder()
                    .verified(false)
                    .jwsSignatureValid(false)
                    .consentValid(false)
                    .status("CREDENTIAL_EXPIRED")
                    .message("Verifiable credential has expired.")
                    .credentialHash(cred.getCredentialHash())
                    .verifiedAt(Instant.now())
                    .responseTimeMs(elapsedMs)
                    .cacheHit(false)
                    .build();
        }

        Optional<StudentRecord> studentOpt = studentRecordRepository.findById(cred.getStudentRecordId());
        if (studentOpt.isPresent() && studentOpt.get().getEnrollmentStatus() != EnrollmentStatus.VERIFIED) {
            EnrollmentStatus currentStatus = studentOpt.get().getEnrollmentStatus();
            long elapsedMs = Math.max(1L, (System.nanoTime() - startNs) / 1_000_000L);
            auditLogService.record(
                    null, verifierActor != null ? verifierActor : "PUBLIC_VERIFIER", "EXTERNAL_VERIFIER",
                    studentOpt.get().getInstitutionId(), "EXTERNAL_VERIFICATION_FAILED", "VERIFIABLE_CREDENTIAL",
                    cred.getCredentialHash(), "Blocked verification for non-VERIFIED enrollment status=" + currentStatus
            );
            return VerificationResultResponse.builder()
                    .verified(false)
                    .jwsSignatureValid(false)
                    .consentValid(false)
                    .status("CREDENTIAL_REVOKED")
                    .message("Associated student enrollment status is " + currentStatus + " (must be VERIFIED).")
                    .credentialHash(cred.getCredentialHash())
                    .verifiedAt(Instant.now())
                    .responseTimeMs(elapsedMs)
                    .cacheHit(false)
                    .build();
        }

        // Check DPDP Consent
        Optional<StudentConsent> activeConsentOpt = resolveActiveConsent(cred, consentToken);
        if (activeConsentOpt.isEmpty()) {
            long elapsedMs = Math.max(1L, (System.nanoTime() - startNs) / 1_000_000L);
            auditLogService.record(
                    null, verifierActor != null ? verifierActor : "PUBLIC_VERIFIER", "EXTERNAL_VERIFIER",
                    null, "EXTERNAL_VERIFICATION_DENIED_NO_CONSENT", "STUDENT_CONSENT", cred.getCredentialHash(),
                    "Blocked verification lookup due to missing or revoked DPDP consent"
            );
            return VerificationResultResponse.builder()
                    .verified(false)
                    .jwsSignatureValid(false)
                    .consentValid(false)
                    .status("CONSENT_REVOKED_OR_MISSING")
                    .message("DPDP consent is missing, expired, or revoked by the student.")
                    .credentialHash(cred.getCredentialHash())
                    .verifiedAt(Instant.now())
                    .responseTimeMs(elapsedMs)
                    .cacheHit(false)
                    .build();
        }

        StudentConsent consent = activeConsentOpt.get();

        // Verify RS256 JWS signature
        try {
            SignedJWT signedJWT = SignedJWT.parse(cred.getJwsToken());
            boolean sigValid = signedJWT.verify(rsaKeyProvider.getVerifier());
            if (!sigValid) {
                long elapsedMs = Math.max(1L, (System.nanoTime() - startNs) / 1_000_000L);
                return VerificationResultResponse.builder()
                        .verified(false)
                        .jwsSignatureValid(false)
                        .consentValid(true)
                        .status("INVALID_SIGNATURE")
                        .message("RS256 JWS cryptographic signature verification failed.")
                        .credentialHash(cred.getCredentialHash())
                        .verifiedAt(Instant.now())
                        .responseTimeMs(elapsedMs)
                        .cacheHit(false)
                        .build();
            }

            JWTClaimsSet claims = signedJWT.getJWTClaimsSet();
            Map<String, Object> disclosed = filterAttributesByConsent(claims, consent.getAllowedFields());

            long elapsedMs = Math.max(1L, (System.nanoTime() - startNs) / 1_000_000L);
            VerificationResultResponse result = VerificationResultResponse.builder()
                    .verified(true)
                    .jwsSignatureValid(true)
                    .consentValid(true)
                    .status("VERIFIED")
                    .message("Credential RS256 JWS signature and DPDP student consent verified.")
                    .credentialHash(cred.getCredentialHash())
                    .verifierScope(consent.getVerifierScope())
                    .disclosedAttributes(disclosed)
                    .issuedAt(cred.getIssuedAt())
                    .verifiedAt(Instant.now())
                    .responseTimeMs(elapsedMs)
                    .cacheHit(false)
                    .build();

            verificationCache.put(cacheKey, result, consent.getExpiresAt());

            auditLogService.record(
                    null, verifierActor != null ? verifierActor : "PUBLIC_VERIFIER", "EXTERNAL_VERIFIER",
                    null, "EXTERNAL_VERIFICATION_LOOKUP", "VERIFIABLE_CREDENTIAL", cred.getCredentialHash(),
                    "Verified RS256 JWS + DPDP consent scope=" + consent.getVerifierScope() + " in " + elapsedMs + "ms"
            );

            return result;
        } catch (Exception ex) {
            long elapsedMs = Math.max(1L, (System.nanoTime() - startNs) / 1_000_000L);
            return VerificationResultResponse.builder()
                    .verified(false)
                    .jwsSignatureValid(false)
                    .consentValid(true)
                    .status("INVALID_SIGNATURE")
                    .message("Malformed JWS payload: " + ex.getMessage())
                    .verifiedAt(Instant.now())
                    .responseTimeMs(elapsedMs)
                    .cacheHit(false)
                    .build();
        }
    }

    private Optional<VerifiableCredential> resolveCredential(String key) {
        if (key.matches("^[0-9a-fA-F]{64}$")) {
            return credentialRepository.findByCredentialHash(key.toLowerCase(Locale.ROOT));
        }
        if (key.matches("^\\d{12}$")) {
            String blind = blindIndexService.computeApaarIndex(key);
            return credentialRepository.findFirstByApaarIdBlindIndexAndRevokedFalseOrderByIssuedAtDesc(blind);
        }
        return credentialRepository.findByCredentialHash(key);
    }

    private Optional<StudentConsent> resolveActiveConsent(VerifiableCredential cred, String consentToken) {
        Instant now = Instant.now();
        if (consentToken != null && !consentToken.isBlank()) {
            return consentRepository.findByConsentTokenAndActiveTrue(consentToken.trim())
                    .filter(c -> c.getStudentRecordId().equals(cred.getStudentRecordId()))
                    .filter(c -> c.getRevokedAt() == null && c.getExpiresAt().isAfter(now));
        }
        return consentRepository.findByApaarIdBlindIndexAndActiveTrueOrderByGrantedAtDesc(cred.getApaarIdBlindIndex())
                .stream()
                .filter(c -> c.getStudentRecordId().equals(cred.getStudentRecordId()))
                .filter(c -> c.getRevokedAt() == null && c.getExpiresAt().isAfter(now))
                .findFirst();
    }

    private Map<String, Object> filterAttributesByConsent(JWTClaimsSet claims, String allowedFieldsCsv) {
        Set<String> allowed = new HashSet<>();
        if (allowedFieldsCsv != null) {
            for (String f : allowedFieldsCsv.split(",")) {
                allowed.add(f.trim().toUpperCase(Locale.ROOT));
            }
        }
        Map<String, Object> map = new LinkedHashMap<>();
        if (allowed.contains("APAAR_ID")) map.put("apaarId", claims.getClaim("apaarId"));
        if (allowed.contains("ROLL_NUMBER")) map.put("rollNumber", claims.getClaim("rollNumber"));
        if (allowed.contains("FULL_NAME")) map.put("fullName", claims.getClaim("fullName"));
        if (allowed.contains("INSTITUTION")) {
            map.put("institutionName", claims.getClaim("institutionName"));
            map.put("aictePermanentId", claims.getClaim("aictePermanentId"));
        }
        if (allowed.contains("PROGRAM")) {
            map.put("programCode", claims.getClaim("programCode"));
            map.put("programName", claims.getClaim("programName"));
        }
        if (allowed.contains("ACADEMIC_YEAR")) map.put("academicYear", claims.getClaim("academicYear"));
        if (allowed.contains("QUOTA_TYPE")) map.put("quotaType", claims.getClaim("quotaType"));
        if (allowed.contains("ENROLLMENT_STATUS")) map.put("enrollmentStatus", claims.getClaim("enrollmentStatus"));
        return map;
    }

    private String extractLookupKey(String raw) {
        if (raw == null) {
            return "";
        }
        String decoded;
        try {
            decoded = URLDecoder.decode(raw, StandardCharsets.UTF_8).trim();
        } catch (IllegalArgumentException ex) {
            decoded = raw.trim();
        }
        if (decoded.startsWith("AICTE-APAAR|HASH:")) {
            return decoded.substring("AICTE-APAAR|HASH:".length()).trim();
        }
        String compactDigits = decoded.replaceAll("[\\s-]+", "");
        if (compactDigits.matches("^\\d{12}$")) {
            return compactDigits;
        }
        return decoded;
    }
}
