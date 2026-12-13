package com.aicte.apaar.student.dto;

import com.aicte.apaar.institution.entity.QuotaType;
import com.aicte.apaar.student.entity.EnrollmentStatus;
import com.aicte.apaar.student.entity.IngestionSource;
import com.aicte.apaar.validation.dto.ValidationViolation;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class StudentRecordResponse {
    private UUID id;
    private UUID institutionId;
    private String institutionName;
    private UUID programId;
    private String programCode;
    private String programName;
    private String academicYear;
    private QuotaType quotaType;
    private String rollNumber;
    private String apaarIdMasked;
    private String fullName;
    private LocalDate dateOfBirth;
    private String gender;
    private String email;
    private String phone;
    private String domicileState;
    private String nationality;
    private EnrollmentStatus enrollmentStatus;
    private IngestionSource ingestionSource;
    private String validationSummary;
    private List<ValidationViolation> violations;
    private Instant verifiedAt;
    private Instant createdAt;
}
