package com.aicte.apaar.apaar.dto;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.util.List;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class ApaarVerificationResult {
    private String apaarId;
    private boolean validFormat;
    private boolean validChecksum;
    private boolean existsInRegistry;
    private boolean registryActive;
    private double nameSimilarity;
    private boolean dobMatched;
    private boolean genderMatched;
    private boolean demographicMatched;
    private List<String> mismatchReasons;
    private ApaarRegistryRecord registryRecord;
}
