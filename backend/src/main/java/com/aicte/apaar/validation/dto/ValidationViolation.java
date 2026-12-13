package com.aicte.apaar.validation.dto;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class ValidationViolation {
    private String ruleCode;
    private String severity; // ERROR or WARNING
    private String fieldName;
    private String message;
    private String suggestedFix;
}
