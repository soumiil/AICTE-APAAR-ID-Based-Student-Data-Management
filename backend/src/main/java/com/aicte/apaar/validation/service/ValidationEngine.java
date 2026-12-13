package com.aicte.apaar.validation.service;

import com.aicte.apaar.apaar.dto.ApaarVerificationResult;
import com.aicte.apaar.apaar.service.ApaarVerificationService;
import com.aicte.apaar.common.crypto.BlindIndexService;
import com.aicte.apaar.institution.entity.Program;
import com.aicte.apaar.institution.entity.ProgramLevel;
import com.aicte.apaar.institution.entity.ProgramQuota;
import com.aicte.apaar.institution.entity.QuotaType;
import com.aicte.apaar.institution.repository.ProgramQuotaRepository;
import com.aicte.apaar.institution.repository.ProgramRepository;
import com.aicte.apaar.student.entity.EnrollmentStatus;
import com.aicte.apaar.student.entity.StudentRecord;
import com.aicte.apaar.student.repository.StudentRecordRepository;
import com.aicte.apaar.validation.dto.StudentValidationCandidate;
import com.aicte.apaar.validation.dto.ValidationResult;
import com.aicte.apaar.validation.dto.ValidationViolation;
import lombok.RequiredArgsConstructor;
import org.apache.commons.text.similarity.JaroWinklerSimilarity;
import org.apache.commons.text.similarity.LevenshteinDistance;
import org.springframework.stereotype.Service;

import java.time.LocalDate;
import java.time.Period;
import java.util.*;
import java.util.stream.Collectors;

/**
 * 6-Rule Deterministic & Fuzzy Student Enrollment Validation Engine:
 * 1. APAAR Authenticity (12-digit syntax, checksum, registry existence)
 * 2. Demographic Consistency (Name, DOB, Gender vs APAAR registry)
 * 3. Intake & Quota Cap Enforcement (filled_seats + 1 <= sanctioned_seats)
 * 4. Cross-Institution Concurrent Enrollment Deduplication
 * 5. Fuzzy Duplicate Detection (Jaro-Winkler & Levenshtein on Name + DOB + Program)
 * 6. Data Integrity & Business Rules (mandatory fields, contradictory quota/domicile, age outliers)
 */
@Service
@RequiredArgsConstructor
public class ValidationEngine {

    private static final double FUZZY_JARO_THRESHOLD = 0.90;
    private static final int FUZZY_LEVENSHTEIN_MAX = 2;

    private static final Set<String> FOREIGN_QUOTAS = Set.of("NRI", "OCI", "FN");
    private static final Set<String> NON_INDIAN_DOMICILE_MARKERS = Set.of(
            "FOREIGN", "OVERSEAS", "NRI", "UAE", "USA", "UK", "UNITED KINGDOM", "SINGAPORE", "NEPAL", "BANGLADESH"
    );

    private final ApaarVerificationService apaarVerificationService;
    private final ProgramRepository programRepository;
    private final ProgramQuotaRepository programQuotaRepository;
    private final StudentRecordRepository studentRecordRepository;
    private final BlindIndexService blindIndexService;

    private final JaroWinklerSimilarity jaroWinkler = new JaroWinklerSimilarity();
    private final LevenshteinDistance levenshtein = new LevenshteinDistance();

    public ValidationResult validate(StudentValidationCandidate candidate, boolean enforceQuotaCap) {
        List<ValidationViolation> violations = new ArrayList<>();

        // Rule 6a: Mandatory fields & Data Integrity
        validateDataIntegrity(candidate, violations);

        // Rule 1 & Rule 2: APAAR Authenticity & Demographic Consistency
        validateApaarAndDemographics(candidate, violations);

        // Rule 3: Intake & Quota Cap Enforcement
        if (enforceQuotaCap) {
            validateQuotaCap(candidate, violations);
        }

        // Rule 4: Cross-Institution Concurrent Enrollment Deduplication
        validateConcurrentEnrollment(candidate, violations);

        // Rule 5: Fuzzy Duplicate Detection (Jaro-Winkler + Levenshtein)
        validateFuzzyDuplicates(candidate, violations);

        boolean hasErrors = violations.stream().anyMatch(v -> "ERROR".equalsIgnoreCase(v.getSeverity()));
        boolean hasWarnings = violations.stream().anyMatch(v -> "WARNING".equalsIgnoreCase(v.getSeverity()));

        String summary = violations.isEmpty()
                ? "ALL_6_RULES_PASSED"
                : violations.stream()
                    .map(v -> v.getRuleCode() + ":" + v.getMessage())
                    .collect(Collectors.joining(" | "));

        return ValidationResult.builder()
                .valid(!hasErrors)
                .hasWarnings(hasWarnings)
                .violations(violations)
                .summary(summary)
                .build();
    }

    private void validateApaarAndDemographics(
            StudentValidationCandidate candidate,
            List<ValidationViolation> violations
    ) {
        if (candidate.getApaarId() == null || candidate.getApaarId().isBlank()) {
            return; // Already flagged by mandatory field check
        }

        ApaarVerificationResult apaarRes = apaarVerificationService.verifyApaar(
                candidate.getApaarId(),
                candidate.getFullName(),
                candidate.getDateOfBirth(),
                candidate.getGender()
        );

        if (!apaarRes.isValidFormat() || !apaarRes.isValidChecksum() || !apaarRes.isExistsInRegistry()) {
            String reason = apaarRes.getMismatchReasons().isEmpty()
                    ? "APAAR verification failed"
                    : String.join("; ", apaarRes.getMismatchReasons());
            violations.add(ValidationViolation.builder()
                    .ruleCode("RULE_1_APAAR_AUTHENTICITY")
                    .severity("ERROR")
                    .fieldName("apaarId")
                    .message(reason)
                    .suggestedFix("Verify the 12-digit APAAR ID from DigiLocker/ABC portal and ensure valid checksum.")
                    .build());
            return;
        }

        if (!apaarRes.isDemographicMatched()) {
            violations.add(ValidationViolation.builder()
                    .ruleCode("RULE_2_DEMOGRAPHIC_MISMATCH")
                    .severity("ERROR")
                    .fieldName("fullName/dateOfBirth/gender")
                    .message(String.join("; ", apaarRes.getMismatchReasons()))
                    .suggestedFix("Align student Name, DOB, and Gender with official APAAR/ABC registry attributes.")
                    .build());
        }
    }

    private void validateQuotaCap(
            StudentValidationCandidate candidate,
            List<ValidationViolation> violations
    ) {
        if (candidate.getProgramId() == null || candidate.getQuotaType() == null || candidate.getInstitutionId() == null) {
            return;
        }

        Optional<Program> programOpt = programRepository.findById(candidate.getProgramId());
        if (programOpt.isEmpty() || !programOpt.get().getInstitutionId().equals(candidate.getInstitutionId())) {
            violations.add(ValidationViolation.builder()
                    .ruleCode("RULE_3_QUOTA_CAP_EXCEEDED")
                    .severity("ERROR")
                    .fieldName("programId")
                    .message("Target program does not exist under the specified institution.")
                    .suggestedFix("Select a valid AICTE-approved program for your institution.")
                    .build());
            return;
        }

        Optional<ProgramQuota> quotaOpt = programQuotaRepository.findByProgramIdAndQuotaType(
                candidate.getProgramId(), candidate.getQuotaType()
        );
        if (quotaOpt.isEmpty()) {
            violations.add(ValidationViolation.builder()
                    .ruleCode("RULE_3_QUOTA_CAP_EXCEEDED")
                    .severity("ERROR")
                    .fieldName("quotaType")
                    .message("Quota " + candidate.getQuotaType() + " is not sanctioned for this program.")
                    .suggestedFix("Configure sanctioned seats for " + candidate.getQuotaType() + " or choose an approved quota.")
                    .build());
            return;
        }

        ProgramQuota quota = quotaOpt.get();
        if (quota.getFilledSeats() + 1 > quota.getSanctionedSeats()) {
            violations.add(ValidationViolation.builder()
                    .ruleCode("RULE_3_QUOTA_CAP_EXCEEDED")
                    .severity("ERROR")
                    .fieldName("quotaType")
                    .message("Quota cap reached for " + candidate.getQuotaType()
                            + " (filled " + quota.getFilledSeats() + "/" + quota.getSanctionedSeats() + ").")
                    .suggestedFix("Cannot admit beyond AICTE sanctioned intake/supernumerary cap.")
                    .build());
        }
    }

    private void validateConcurrentEnrollment(
            StudentValidationCandidate candidate,
            List<ValidationViolation> violations
    ) {
        if (candidate.getApaarId() == null || candidate.getApaarId().isBlank()
                || candidate.getAcademicYear() == null || candidate.getAcademicYear().isBlank()) {
            return;
        }

        String apaarBlind = blindIndexService.computeApaarIndex(candidate.getApaarId());
        List<StudentRecord> activeMatches = studentRecordRepository
                .findByApaarIdBlindIndexAndAcademicYearAndEnrollmentStatusIn(
                        apaarBlind,
                        candidate.getAcademicYear().trim(),
                        List.of(EnrollmentStatus.VERIFIED)
                );

        for (StudentRecord existing : activeMatches) {
            if (candidate.getExistingStudentId() != null && existing.getId().equals(candidate.getExistingStudentId())) {
                continue;
            }
            boolean sameInstitution = existing.getInstitutionId().equals(candidate.getInstitutionId());
            violations.add(ValidationViolation.builder()
                    .ruleCode("RULE_4_CONCURRENT_ENROLLMENT")
                    .severity("ERROR")
                    .fieldName("apaarId")
                    .message(sameInstitution
                            ? "Duplicate active enrollment for this APAAR ID already exists in the same institution for " + candidate.getAcademicYear()
                            : "Cross-institution concurrent full-time enrollment detected in AICTE institution " + existing.getInstitutionId() + " for " + candidate.getAcademicYear())
                    .suggestedFix("Complete transfer/dropout clearance at the prior institution before re-enrolling.")
                    .build());
            break;
        }
    }

    private void validateFuzzyDuplicates(
            StudentValidationCandidate candidate,
            List<ValidationViolation> violations
    ) {
        if (candidate.getInstitutionId() == null || candidate.getProgramId() == null
                || candidate.getFullName() == null || candidate.getDateOfBirth() == null) {
            return;
        }

        String normCandidate = normalizeName(candidate.getFullName());
        String candidateApaar = candidate.getApaarId() == null ? "" : candidate.getApaarId().trim();

        List<StudentRecord> peers = studentRecordRepository
                .findByInstitutionIdAndProgramIdAndEnrollmentStatusIn(
                        candidate.getInstitutionId(),
                        candidate.getProgramId(),
                        List.of(EnrollmentStatus.VERIFIED, EnrollmentStatus.PENDING_INSTITUTION_APPROVAL)
                );

        for (StudentRecord peer : peers) {
            if (candidate.getExistingStudentId() != null && peer.getId().equals(candidate.getExistingStudentId())) {
                continue;
            }
            if (!candidate.getDateOfBirth().equals(peer.getDateOfBirth())) {
                continue;
            }
            // Skip exact same APAAR already caught by Rule 4
            if (!candidateApaar.isEmpty() && candidateApaar.equals(peer.getApaarId())) {
                continue;
            }

            double jwScore = jaroWinkler.apply(normCandidate, peer.getNormalizedName());
            int levDist = levenshtein.apply(normCandidate, peer.getNormalizedName());

            if (jwScore >= FUZZY_JARO_THRESHOLD || levDist <= FUZZY_LEVENSHTEIN_MAX) {
                violations.add(ValidationViolation.builder()
                        .ruleCode("RULE_5_FUZZY_DUPLICATE")
                        .severity("ERROR")
                        .fieldName("fullName/dateOfBirth")
                        .message(String.format(Locale.ROOT,
                                "Near-duplicate student detected in same program ('%s', DOB %s; Jaro-Winkler=%.2f, Levenshtein=%d).",
                                peer.getFullName(), peer.getDateOfBirth(), jwScore, levDist))
                        .suggestedFix("Verify whether this student is already enrolled with a typo in Name or APAAR ID.")
                        .build());
                break;
            }
        }
    }

    private void validateDataIntegrity(
            StudentValidationCandidate candidate,
            List<ValidationViolation> violations
    ) {
        if (isBlank(candidate.getFullName())) {
            violations.add(integrityError("fullName", "Student full name is mandatory.", "Provide full legal name."));
        }
        if (isBlank(candidate.getApaarId())) {
            violations.add(integrityError("apaarId", "12-digit APAAR ID is mandatory.", "Enter valid 12-digit APAAR ID."));
        }
        if (candidate.getDateOfBirth() == null) {
            violations.add(integrityError("dateOfBirth", "Date of birth is mandatory.", "Provide DOB in YYYY-MM-DD format."));
        }
        if (isBlank(candidate.getGender())) {
            violations.add(integrityError("gender", "Gender is mandatory.", "Specify MALE, FEMALE, or OTHER."));
        }
        if (candidate.getQuotaType() == null) {
            violations.add(integrityError("quotaType", "Quota type is mandatory.", "Specify GENERAL, TFW, EWS, PMSSS, NRI, OCI, or FN."));
        }
        if (isBlank(candidate.getAcademicYear())) {
            violations.add(integrityError("academicYear", "Academic year is mandatory.", "Specify academic year e.g. 2026-27."));
        }

        // Contradictory quota / domicile / nationality flags
        if (candidate.getQuotaType() != null) {
            String quotaName = candidate.getQuotaType().name();
            String nationality = candidate.getNationality() == null ? "INDIAN" : candidate.getNationality().trim().toUpperCase(Locale.ROOT);
            String domicile = candidate.getDomicileState() == null ? "" : candidate.getDomicileState().trim().toUpperCase(Locale.ROOT);

            boolean isForeignDomicile = NON_INDIAN_DOMICILE_MARKERS.stream().anyMatch(domicile::contains);
            if (FOREIGN_QUOTAS.contains(quotaName)) {
                if ("INDIAN".equals(nationality) && !domicile.isEmpty() && !isForeignDomicile) {
                    violations.add(integrityError(
                            "quotaType/domicileState",
                            "Contradictory quota flag: Indian nationality and Indian state domicile ('"
                                    + candidate.getDomicileState() + "') cannot be enrolled under " + quotaName + " quota.",
                            "Reassign to GENERAL/EWS/TFW quota or verify NRI/OCI/FN foreign domicile documentation."
                    ));
                }
            } else {
                if (!"INDIAN".equals(nationality) && !"INDIA".equals(nationality)) {
                    violations.add(integrityError(
                            "quotaType/nationality",
                            "Non-Indian nationality ('" + candidate.getNationality() + "') is ineligible for domestic quota " + quotaName + ".",
                            "Assign to NRI, OCI, or FN supernumerary quota."
                    ));
                }
            }
        }

        // Age outlier bounds check based on Program Level
        if (candidate.getDateOfBirth() != null && candidate.getProgramId() != null) {
            int age = Period.between(candidate.getDateOfBirth(), LocalDate.now()).getYears();
            ProgramLevel level = programRepository.findById(candidate.getProgramId())
                    .map(Program::getLevel)
                    .orElse(ProgramLevel.UG);

            int minAge = (level == ProgramLevel.PG) ? 19 : 15;
            int maxAge = (level == ProgramLevel.PG) ? 50 : 35;

            if (age < minAge || age > maxAge) {
                violations.add(integrityError(
                        "dateOfBirth",
                        "Age outlier (" + age + " years) for " + level + " program (allowed range: " + minAge + "-" + maxAge + " years).",
                        "Verify student Date of Birth."
                ));
            }
        }
    }

    private ValidationViolation integrityError(String field, String message, String fix) {
        return ValidationViolation.builder()
                .ruleCode("RULE_6_DATA_INTEGRITY")
                .severity("ERROR")
                .fieldName(field)
                .message(message)
                .suggestedFix(fix)
                .build();
    }

    public static String normalizeName(String raw) {
        if (raw == null) {
            return "";
        }
        return raw.trim().toLowerCase(Locale.ROOT).replaceAll("\\s+", " ");
    }

    private boolean isBlank(String val) {
        return val == null || val.isBlank();
    }
}
