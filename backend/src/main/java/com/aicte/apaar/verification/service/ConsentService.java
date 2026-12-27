package com.aicte.apaar.verification.service;

import com.aicte.apaar.audit.service.AuditLogService;
import com.aicte.apaar.auth.entity.Role;
import com.aicte.apaar.auth.security.UserPrincipal;
import com.aicte.apaar.common.crypto.BlindIndexService;
import com.aicte.apaar.common.exception.BadRequestException;
import com.aicte.apaar.common.exception.ResourceNotFoundException;
import com.aicte.apaar.common.exception.UnauthorizedException;
import com.aicte.apaar.student.entity.EnrollmentStatus;
import com.aicte.apaar.student.entity.StudentRecord;
import com.aicte.apaar.student.repository.StudentRecordRepository;
import com.aicte.apaar.verification.dto.GrantConsentRequest;
import com.aicte.apaar.verification.entity.StudentConsent;
import com.aicte.apaar.verification.repository.StudentConsentRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

@Service
@RequiredArgsConstructor
public class ConsentService {

    private static final String DEFAULT_ALLOWED_FIELDS =
            "APAAR_ID,FULL_NAME,INSTITUTION,PROGRAM,ACADEMIC_YEAR,QUOTA_TYPE,ENROLLMENT_STATUS,ROLL_NUMBER";

    private final StudentConsentRepository consentRepository;
    private final StudentRecordRepository studentRecordRepository;
    private final BlindIndexService blindIndexService;
    private final VerificationCache verificationCache;
    private final AuditLogService auditLogService;

    @Transactional
    public StudentConsent grantConsent(GrantConsentRequest request, UserPrincipal actor) {
        StudentRecord record = studentRecordRepository.findById(request.getStudentRecordId())
                .orElseThrow(() -> new ResourceNotFoundException("Student record not found: " + request.getStudentRecordId()));

        if (record.getEnrollmentStatus() != EnrollmentStatus.VERIFIED) {
            throw new BadRequestException("DPDP consent can only be granted for VERIFIED student records");
        }

        if (actor != null && actor.getRole() == Role.STUDENT) {
            boolean ownsByUser = actor.getId().equals(record.getSubmittedByUserId());
            boolean ownsByApaar = actor.getApaarId() != null
                    && actor.getApaarId().trim().equals(record.getApaarId().trim());
            if (!ownsByUser && !ownsByApaar) {
                throw new UnauthorizedException("Students can only grant consent for their own verified record");
            }
        }

        String allowed = (request.getAllowedFields() == null || request.getAllowedFields().isEmpty())
                ? DEFAULT_ALLOWED_FIELDS
                : String.join(",", request.getAllowedFields());

        Instant now = Instant.now();
        Instant expiresAt = now.plus(request.getExpiresInDays(), ChronoUnit.DAYS);
        String token = "DPDP-" + UUID.randomUUID().toString().replace("-", "").substring(0, 16).toUpperCase();

        StudentConsent consent = consentRepository.save(StudentConsent.builder()
                .studentRecordId(record.getId())
                .studentUserId(actor != null ? actor.getId() : record.getSubmittedByUserId())
                .apaarIdBlindIndex(blindIndexService.computeApaarIndex(record.getApaarId()))
                .verifierScope(request.getVerifierScope().trim())
                .allowedFields(allowed)
                .consentToken(token)
                .grantedAt(now)
                .expiresAt(expiresAt)
                .active(true)
                .build());

        verificationCache.invalidateAll();

        auditLogService.record(
                actor != null ? actor.getId() : null,
                actor != null ? actor.getEmail() : "SYSTEM",
                actor != null ? actor.getRole().name() : "SYSTEM",
                record.getInstitutionId(),
                "DPDP_CONSENT_GRANTED",
                "STUDENT_CONSENT",
                consent.getId().toString(),
                "Granted DPDP consent scope=" + consent.getVerifierScope() + " expiresAt=" + expiresAt
        );

        return consent;
    }

    @Transactional
    public StudentConsent revokeConsent(UUID consentId, UserPrincipal actor) {
        StudentConsent consent = consentRepository.findById(consentId)
                .orElseThrow(() -> new ResourceNotFoundException("Consent record not found: " + consentId));

        if (actor != null && actor.getRole() == Role.STUDENT) {
            boolean ownsByUser = actor.getId().equals(consent.getStudentUserId());
            boolean ownsByApaar = actor.getApaarId() != null
                    && blindIndexService.computeApaarIndex(actor.getApaarId()).equals(consent.getApaarIdBlindIndex());
            if (!ownsByUser && !ownsByApaar) {
                throw new UnauthorizedException("You are not authorized to revoke this consent");
            }
        }

        consent.setActive(false);
        consent.setRevokedAt(Instant.now());
        StudentConsent saved = consentRepository.save(consent);

        verificationCache.invalidateAll();

        auditLogService.record(
                actor != null ? actor.getId() : null,
                actor != null ? actor.getEmail() : "SYSTEM",
                actor != null ? actor.getRole().name() : "SYSTEM",
                null,
                "DPDP_CONSENT_REVOKED",
                "STUDENT_CONSENT",
                saved.getId().toString(),
                "Revoked DPDP consent token=" + saved.getConsentToken()
        );

        return saved;
    }

    @Transactional(readOnly = true)
    public List<StudentConsent> listConsentsForUser(UserPrincipal actor) {
        Map<UUID, StudentConsent> merged = new LinkedHashMap<>();
        for (StudentConsent c : consentRepository.findByStudentUserIdOrderByGrantedAtDesc(actor.getId())) {
            merged.put(c.getId(), c);
        }
        if (actor.getApaarId() != null && !actor.getApaarId().isBlank()) {
            String blind = blindIndexService.computeApaarIndex(actor.getApaarId());
            for (StudentConsent c : consentRepository.findByApaarIdBlindIndexOrderByGrantedAtDesc(blind)) {
                merged.putIfAbsent(c.getId(), c);
            }
        }
        return merged.values().stream()
                .sorted(Comparator.comparing(StudentConsent::getGrantedAt).reversed())
                .toList();
    }

    @Transactional(readOnly = true)
    public List<StudentConsent> listConsentsForStudentRecord(UUID studentRecordId) {
        return listConsentsForStudentRecord(studentRecordId, null);
    }

    @Transactional(readOnly = true)
    public List<StudentConsent> listConsentsForStudentRecord(UUID studentRecordId, UserPrincipal actor) {
        if (actor != null && actor.getRole() != Role.SUPER_ADMIN) {
            StudentRecord record = studentRecordRepository.findById(studentRecordId)
                    .orElseThrow(() -> new ResourceNotFoundException("Student record not found: " + studentRecordId));
            if (actor.getRole() == Role.COLLEGE_ADMINISTRATION) {
                if (!record.getInstitutionId().equals(actor.getInstitutionId())) {
                    throw new UnauthorizedException("Cannot access consents for another institution's student");
                }
            } else if (actor.getRole() == Role.STUDENT) {
                boolean ownsByUser = actor.getId().equals(record.getSubmittedByUserId());
                boolean ownsByApaar = actor.getApaarId() != null
                        && actor.getApaarId().trim().equals(record.getApaarId().trim());
                if (!ownsByUser && !ownsByApaar) {
                    throw new UnauthorizedException("Students can only view consents for their own record");
                }
            } else {
                throw new UnauthorizedException("Role not permitted to view student consent records");
            }
        }
        return consentRepository.findByStudentRecordIdOrderByGrantedAtDesc(studentRecordId);
    }
}
