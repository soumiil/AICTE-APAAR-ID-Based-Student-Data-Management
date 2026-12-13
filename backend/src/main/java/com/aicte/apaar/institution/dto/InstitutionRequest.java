package com.aicte.apaar.institution.dto;

import jakarta.validation.constraints.NotBlank;
import lombok.Data;

@Data
public class InstitutionRequest {
    @NotBlank(message = "AICTE Permanent ID is required")
    private String aictePermanentId;

    @NotBlank(message = "Institution name is required")
    private String name;

    @NotBlank(message = "State is required")
    private String state;

    @NotBlank(message = "District is required")
    private String district;

    @NotBlank(message = "University name is required")
    private String universityName;

    @NotBlank(message = "Institution type is required")
    private String institutionType;

    private String status;
}
