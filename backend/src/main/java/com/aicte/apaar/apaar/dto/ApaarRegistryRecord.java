package com.aicte.apaar.apaar.dto;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.LocalDate;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class ApaarRegistryRecord {
    private String apaarId;
    private String fullName;
    private LocalDate dateOfBirth;
    private String gender;
    private String domicileState;
    private String status; // ACTIVE, SUSPENDED
}
