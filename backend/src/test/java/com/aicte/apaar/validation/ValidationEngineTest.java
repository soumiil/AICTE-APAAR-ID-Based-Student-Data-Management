package com.aicte.apaar.validation;

import com.aicte.apaar.apaar.service.MockApaarVerificationService;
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
import com.aicte.apaar.validation.service.ValidationEngine;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.time.LocalDate;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class ValidationEngineTest {

    @Mock
    private ProgramRepository programRepository;
    @Mock
    private ProgramQuotaRepository programQuotaRepository;
    @Mock
    private StudentRecordRepository studentRecordRepository;

    private MockApaarVerificationService apaarService;
    private BlindIndexService blindIndexService;
    private ValidationEngine validationEngine;

    private UUID instId;
    private UUID programId;
    private String validAaravApaar;

    @BeforeEach
    void setUp() {
        apaarService = new MockApaarVerificationService();
        apaarService.initDefaultRegistry();
        blindIndexService = new BlindIndexService();
        validationEngine = new ValidationEngine(
                apaarService, programRepository, programQuotaRepository, studentRecordRepository, blindIndexService);

        instId = UUID.randomUUID();
        programId = UUID.randomUUID();
        validAaravApaar = MockApaarVerificationService.generateValidApaarId("10000000001");

        Program program = Program.builder()
                .id(programId)
                .institutionId(instId)
                .programCode("BTECH-CSE")
                .programName("B.Tech CSE")
                .level(ProgramLevel.UG)
                .academicYear("2026-27")
                .approvedIntake(60)
                .build();

        when(programRepository.findById(programId)).thenReturn(Optional.of(program));
    }

    private StudentValidationCandidate baseValidCandidate() {
        return StudentValidationCandidate.builder()
                .institutionId(instId)
                .programId(programId)
                .academicYear("2026-27")
                .quotaType(QuotaType.GENERAL)
                .apaarId(validAaravApaar)
                .fullName("Aarav Sharma")
                .dateOfBirth(LocalDate.of(2005, 4, 15))
                .gender("MALE")
                .domicileState("Maharashtra")
                .nationality("INDIAN")
                .build();
    }

    @Test
    void validCandidatePassesAllSixRules() {
        when(programQuotaRepository.findByProgramIdAndQuotaType(programId, QuotaType.GENERAL))
                .thenReturn(Optional.of(ProgramQuota.builder()
                        .programId(programId).quotaType(QuotaType.GENERAL).sanctionedSeats(60).filledSeats(10).build()));
        when(studentRecordRepository.findByApaarIdBlindIndexAndAcademicYearAndEnrollmentStatusIn(any(), any(), any()))
                .thenReturn(List.of());
        when(studentRecordRepository.findByInstitutionIdAndProgramIdAndEnrollmentStatusIn(any(), any(), any()))
                .thenReturn(List.of());

        ValidationResult result = validationEngine.validate(baseValidCandidate(), true);

        assertTrue(result.isValid());
        assertTrue(result.getViolations().isEmpty());
    }

    @Test
    void rule1_rejectsInvalidApaarChecksum() {
        when(programQuotaRepository.findByProgramIdAndQuotaType(programId, QuotaType.GENERAL))
                .thenReturn(Optional.of(ProgramQuota.builder()
                        .programId(programId).quotaType(QuotaType.GENERAL).sanctionedSeats(60).filledSeats(0).build()));

        StudentValidationCandidate candidate = baseValidCandidate();
        candidate.setApaarId("100000000019"); // bad Luhn check digit

        ValidationResult result = validationEngine.validate(candidate, true);

        assertFalse(result.isValid());
        assertTrue(result.getViolations().stream()
                .anyMatch(v -> "RULE_1_APAAR_AUTHENTICITY".equals(v.getRuleCode())));
    }

    @Test
    void rule2_rejectsDemographicMismatch() {
        when(programQuotaRepository.findByProgramIdAndQuotaType(programId, QuotaType.GENERAL))
                .thenReturn(Optional.of(ProgramQuota.builder()
                        .programId(programId).quotaType(QuotaType.GENERAL).sanctionedSeats(60).filledSeats(0).build()));

        StudentValidationCandidate candidate = baseValidCandidate();
        candidate.setFullName("Completely Different Name");

        ValidationResult result = validationEngine.validate(candidate, true);

        assertFalse(result.isValid());
        assertTrue(result.getViolations().stream()
                .anyMatch(v -> "RULE_2_DEMOGRAPHIC_MISMATCH".equals(v.getRuleCode())));
    }

    @Test
    void rule3_rejectsQuotaCapOverflow() {
        when(programQuotaRepository.findByProgramIdAndQuotaType(programId, QuotaType.GENERAL))
                .thenReturn(Optional.of(ProgramQuota.builder()
                        .programId(programId).quotaType(QuotaType.GENERAL).sanctionedSeats(10).filledSeats(10).build()));

        ValidationResult result = validationEngine.validate(baseValidCandidate(), true);

        assertFalse(result.isValid());
        assertTrue(result.getViolations().stream()
                .anyMatch(v -> "RULE_3_QUOTA_CAP_EXCEEDED".equals(v.getRuleCode())));
    }

    @Test
    void rule4_rejectsCrossInstitutionConcurrentEnrollment() {
        when(programQuotaRepository.findByProgramIdAndQuotaType(programId, QuotaType.GENERAL))
                .thenReturn(Optional.of(ProgramQuota.builder()
                        .programId(programId).quotaType(QuotaType.GENERAL).sanctionedSeats(60).filledSeats(1).build()));

        StudentRecord activeElsewhere = StudentRecord.builder()
                .id(UUID.randomUUID())
                .institutionId(UUID.randomUUID())
                .programId(UUID.randomUUID())
                .academicYear("2026-27")
                .enrollmentStatus(EnrollmentStatus.VERIFIED)
                .apaarId(validAaravApaar)
                .build();

        when(studentRecordRepository.findByApaarIdBlindIndexAndAcademicYearAndEnrollmentStatusIn(any(), any(), any()))
                .thenReturn(List.of(activeElsewhere));

        ValidationResult result = validationEngine.validate(baseValidCandidate(), true);

        assertFalse(result.isValid());
        assertTrue(result.getViolations().stream()
                .anyMatch(v -> "RULE_4_CONCURRENT_ENROLLMENT".equals(v.getRuleCode())));
    }

    @Test
    void rule5_detectsFuzzyDuplicateWithMistypedApaar() {
        when(programQuotaRepository.findByProgramIdAndQuotaType(programId, QuotaType.GENERAL))
                .thenReturn(Optional.of(ProgramQuota.builder()
                        .programId(programId).quotaType(QuotaType.GENERAL).sanctionedSeats(60).filledSeats(1).build()));
        when(studentRecordRepository.findByApaarIdBlindIndexAndAcademicYearAndEnrollmentStatusIn(any(), any(), any()))
                .thenReturn(List.of());

        StudentRecord existingPeer = StudentRecord.builder()
                .id(UUID.randomUUID())
                .institutionId(instId)
                .programId(programId)
                .apaarId(MockApaarVerificationService.generateValidApaarId("10000000099"))
                .fullName("Aarav Shrama")
                .normalizedName("aarav shrama")
                .dateOfBirth(LocalDate.of(2005, 4, 15))
                .enrollmentStatus(EnrollmentStatus.VERIFIED)
                .build();

        when(studentRecordRepository.findByInstitutionIdAndProgramIdAndEnrollmentStatusIn(any(), any(), any()))
                .thenReturn(List.of(existingPeer));

        ValidationResult result = validationEngine.validate(baseValidCandidate(), true);

        assertFalse(result.isValid());
        assertTrue(result.getViolations().stream()
                .anyMatch(v -> "RULE_5_FUZZY_DUPLICATE".equals(v.getRuleCode())));
    }

    @Test
    void rule6_rejectsContradictoryIndianDomicileUnderNriQuota() {
        when(programQuotaRepository.findByProgramIdAndQuotaType(programId, QuotaType.NRI))
                .thenReturn(Optional.of(ProgramQuota.builder()
                        .programId(programId).quotaType(QuotaType.NRI).sanctionedSeats(5).filledSeats(0).build()));

        StudentValidationCandidate candidate = baseValidCandidate();
        candidate.setQuotaType(QuotaType.NRI);
        candidate.setDomicileState("Maharashtra");
        candidate.setNationality("INDIAN");

        ValidationResult result = validationEngine.validate(candidate, true);

        assertFalse(result.isValid());
        assertTrue(result.getViolations().stream()
                .anyMatch(v -> "RULE_6_DATA_INTEGRITY".equals(v.getRuleCode())));
    }
}
