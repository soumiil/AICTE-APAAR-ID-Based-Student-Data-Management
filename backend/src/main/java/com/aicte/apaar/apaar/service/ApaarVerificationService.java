package com.aicte.apaar.apaar.service;

import com.aicte.apaar.apaar.dto.ApaarRegistryRecord;
import com.aicte.apaar.apaar.dto.ApaarVerificationResult;

import java.time.LocalDate;
import java.util.Optional;

/**
 * Port interface for APAAR / Academic Bank of Credits (ABC) registry verification.
 * Swap MockApaarVerificationService with a live DigiLocker/ABC REST implementation via configuration.
 */
public interface ApaarVerificationService {

    boolean isValidApaarFormatAndChecksum(String apaarId);

    Optional<ApaarRegistryRecord> lookupRegistry(String apaarId);

    ApaarVerificationResult verifyApaar(
            String apaarId,
            String submittedName,
            LocalDate submittedDob,
            String submittedGender
    );
}
