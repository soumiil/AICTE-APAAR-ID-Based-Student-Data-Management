package com.aicte.apaar.student.dto;

import com.aicte.apaar.institution.entity.QuotaType;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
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
public class StudentIngestionRequest {

    @NotNull(message = "Institution ID is required")
    private UUID institutionId;

    private UUID programId;

    private String programCode;

    @NotBlank(message = "Academic year is required")
    private String academicYear;

    @NotNull(message = "Quota type is required")
    private QuotaType quotaType;

    private String rollNumber;

    @NotBlank(message = "12-digit APAAR ID is required")
    private String apaarId;

    @NotBlank(message = "Full name is required")
    private String fullName;

    @NotNull(message = "Date of birth is required")
    private LocalDate dateOfBirth;

    @NotBlank(message = "Gender is required")
    private String gender;

    private String email;
    private String phone;
    private String address;
    private String domicileState;
    private String nationality;
}
