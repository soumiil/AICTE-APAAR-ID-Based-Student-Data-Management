package com.aicte.apaar.validation.dto;

import com.aicte.apaar.institution.entity.QuotaType;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.LocalDate;
import java.util.UUID;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class StudentValidationCandidate {
    private UUID existingStudentId; // non-null when approving an existing pending record
    private UUID institutionId;
    private UUID programId;
    private String academicYear;
    private QuotaType quotaType;
    private String apaarId;
    private String fullName;
    private LocalDate dateOfBirth;
    private String gender;
    private String domicileState;
    private String nationality;
    private String rollNumber;
}
