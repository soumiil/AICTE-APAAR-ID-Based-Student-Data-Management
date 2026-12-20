package com.aicte.apaar.apaar;

import com.aicte.apaar.apaar.dto.ApaarRegistryRecord;
import com.aicte.apaar.apaar.dto.ApaarVerificationResult;
import com.aicte.apaar.apaar.service.MockApaarVerificationService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.time.LocalDate;

import static org.junit.jupiter.api.Assertions.*;

class MockApaarVerificationServiceTest {

    private MockApaarVerificationService service;

    @BeforeEach
    void setUp() {
        service = new MockApaarVerificationService();
        service.initDefaultRegistry();
    }

    @Test
    void generatesValid12DigitLuhnApaarIdsAndRejectsMalformedInputs() {
        String generated = MockApaarVerificationService.generateValidApaarId("10000000001");
        assertEquals(12, generated.length());
        assertTrue(service.isValidApaarFormatAndChecksum(generated));

        assertFalse(service.isValidApaarFormatAndChecksum(null));
        assertFalse(service.isValidApaarFormatAndChecksum("12345"));
        assertFalse(service.isValidApaarFormatAndChecksum("10000000001A"));
        // Corrupt the check digit
        char last = generated.charAt(11);
        char badLast = (last == '9') ? '0' : (char) (last + 1);
        assertFalse(service.isValidApaarFormatAndChecksum(generated.substring(0, 11) + badLast));
    }

    @Test
    void verifiesExactAndNearFuzzyDemographicMatchesInRegistry() {
        String aaravApaar = MockApaarVerificationService.generateValidApaarId("10000000001");

        ApaarVerificationResult exact = service.verifyApaar(
                aaravApaar, "Aarav Sharma", LocalDate.of(2005, 4, 15), "MALE");
        assertTrue(exact.isValidFormat());
        assertTrue(exact.isValidChecksum());
        assertTrue(exact.isExistsInRegistry());
        assertTrue(exact.isRegistryActive());
        assertTrue(exact.isDemographicMatched());
        assertTrue(exact.getMismatchReasons().isEmpty());

        // Minor spelling variation should still pass >= 0.85 Jaro-Winkler
        ApaarVerificationResult fuzzy = service.verifyApaar(
                aaravApaar, "Aarav Shrama", LocalDate.of(2005, 4, 15), "male");
        assertTrue(fuzzy.getNameSimilarity() >= 0.85);
        assertTrue(fuzzy.isDemographicMatched());
    }

    @Test
    void flagsMismatchedDemographicsInactiveStatusAndUnknownId() {
        String aaravApaar = MockApaarVerificationService.generateValidApaarId("10000000001");

        ApaarVerificationResult mismatch = service.verifyApaar(
                aaravApaar, "Vikramaditya", LocalDate.of(2000, 1, 1), "FEMALE");
        assertFalse(mismatch.isDemographicMatched());
        assertFalse(mismatch.isDobMatched());
        assertFalse(mismatch.isGenderMatched());
        assertEquals(3, mismatch.getMismatchReasons().size());

        String suspendedId = MockApaarVerificationService.generateValidApaarId("99900000001");
        service.registerSyntheticRecord(ApaarRegistryRecord.builder()
                .apaarId(suspendedId)
                .fullName("Suspended Student")
                .dateOfBirth(LocalDate.of(2005, 5, 5))
                .gender("MALE")
                .domicileState("Delhi")
                .status("SUSPENDED")
                .build());

        ApaarVerificationResult suspended = service.verifyApaar(
                suspendedId, "Suspended Student", LocalDate.of(2005, 5, 5), "MALE");
        assertTrue(suspended.isExistsInRegistry());
        assertFalse(suspended.isRegistryActive());
        assertFalse(suspended.isDemographicMatched());

        String unknownId = MockApaarVerificationService.generateValidApaarId("88800000001");
        ApaarVerificationResult unknown = service.verifyApaar(
                unknownId, "Nobody", LocalDate.of(2005, 1, 1), "MALE");
        assertTrue(unknown.isValidChecksum());
        assertFalse(unknown.isExistsInRegistry());
        assertFalse(unknown.isDemographicMatched());
    }
}
