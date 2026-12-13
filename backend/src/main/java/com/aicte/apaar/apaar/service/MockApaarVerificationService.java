package com.aicte.apaar.apaar.service;

import com.aicte.apaar.apaar.dto.ApaarRegistryRecord;
import com.aicte.apaar.apaar.dto.ApaarVerificationResult;
import jakarta.annotation.PostConstruct;
import org.apache.commons.text.similarity.JaroWinklerSimilarity;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Service;

import java.time.LocalDate;
import java.util.*;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Synthetic/Mock APAAR & Academic Bank of Credits (ABC) registry adapter.
 * Implements 12-digit numeric + Luhn mod-10 checksum validation and demographic matching.
 */
@Service
@ConditionalOnProperty(name = "app.integrations.apaar.mode", havingValue = "mock", matchIfMissing = true)
public class MockApaarVerificationService implements ApaarVerificationService {

    private static final double NAME_SIMILARITY_THRESHOLD = 0.85;
    private final JaroWinklerSimilarity jaroWinkler = new JaroWinklerSimilarity();
    private final Map<String, ApaarRegistryRecord> registry = new ConcurrentHashMap<>();

    @PostConstruct
    public void initDefaultRegistry() {
        register("10000000001", "Aarav Sharma", LocalDate.of(2005, 4, 15), "MALE", "Maharashtra", "ACTIVE");
        register("10000000002", "Priya Nair", LocalDate.of(2005, 8, 22), "FEMALE", "Karnataka", "ACTIVE");
        register("10000000003", "Rohan Kulkarni", LocalDate.of(2004, 11, 9), "MALE", "Maharashtra", "ACTIVE");
        register("10000000004", "Sneha Iyer", LocalDate.of(2005, 1, 30), "FEMALE", "Tamil Nadu", "ACTIVE");
        register("10000000005", "Vikramaditya Singh", LocalDate.of(2004, 6, 18), "MALE", "Delhi", "ACTIVE");
        register("10000000006", "Meera Deshmukh", LocalDate.of(2005, 9, 5), "FEMALE", "Maharashtra", "ACTIVE");
        register("10000000007", "Arjun Reddy", LocalDate.of(2003, 3, 12), "MALE", "Telangana", "ACTIVE");
        register("10000000008", "Kavya Menon", LocalDate.of(2005, 12, 3), "FEMALE", "Kerala", "ACTIVE");
        register("10000000009", "Aditya Verma", LocalDate.of(2002, 7, 25), "MALE", "Uttar Pradesh", "ACTIVE");
        register("10000000010", "Ananya Banerjee", LocalDate.of(2005, 2, 14), "FEMALE", "West Bengal", "ACTIVE");
        register("10000000011", "Siddharth Joshi", LocalDate.of(2004, 5, 19), "MALE", "Gujarat", "ACTIVE");
        register("10000000012", "Neha Gupta", LocalDate.of(2001, 10, 8), "FEMALE", "Delhi", "ACTIVE");
        register("10000000013", "Tariq Lone", LocalDate.of(2005, 7, 11), "MALE", "Jammu & Kashmir", "ACTIVE");
        register("10000000014", "Emily Watson", LocalDate.of(2004, 9, 28), "FEMALE", "United Kingdom", "ACTIVE");
        register("10000000015", "Karan Malhotra", LocalDate.of(2005, 3, 7), "MALE", "Punjab", "ACTIVE");
    }

    private void register(String elevenPrefix, String name, LocalDate dob, String gender, String domicile, String status) {
        String apaarId = generateValidApaarId(elevenPrefix);
        registerSyntheticRecord(ApaarRegistryRecord.builder()
                .apaarId(apaarId)
                .fullName(name)
                .dateOfBirth(dob)
                .gender(gender)
                .domicileState(domicile)
                .status(status)
                .build());
    }

    public void registerSyntheticRecord(ApaarRegistryRecord record) {
        if (record != null && record.getApaarId() != null) {
            registry.put(record.getApaarId().trim(), record);
        }
    }

    @Override
    public boolean isValidApaarFormatAndChecksum(String apaarId) {
        if (apaarId == null) {
            return false;
        }
        String trimmed = apaarId.trim();
        return trimmed.matches("^\\d{12}$") && passesLuhnChecksum(trimmed);
    }

    @Override
    public Optional<ApaarRegistryRecord> lookupRegistry(String apaarId) {
        if (apaarId == null) {
            return Optional.empty();
        }
        return Optional.ofNullable(registry.get(apaarId.trim()));
    }

    @Override
    public ApaarVerificationResult verifyApaar(
            String apaarId,
            String submittedName,
            LocalDate submittedDob,
            String submittedGender
    ) {
        String cleanId = apaarId == null ? "" : apaarId.trim();
        boolean validFormat = cleanId.matches("^\\d{12}$");
        boolean validChecksum = validFormat && passesLuhnChecksum(cleanId);

        Optional<ApaarRegistryRecord> recordOpt = validChecksum ? lookupRegistry(cleanId) : Optional.empty();
        if (recordOpt.isEmpty()) {
            List<String> reasons = new ArrayList<>();
            if (!validFormat) {
                reasons.add("APAAR ID must be exactly 12 numeric digits");
            } else if (!validChecksum) {
                reasons.add("APAAR ID failed 12-digit Luhn checksum verification");
            } else {
                reasons.add("APAAR ID not found in APAAR/ABC registry");
            }
            return ApaarVerificationResult.builder()
                    .apaarId(cleanId)
                    .validFormat(validFormat)
                    .validChecksum(validChecksum)
                    .existsInRegistry(false)
                    .registryActive(false)
                    .nameSimilarity(0.0)
                    .dobMatched(false)
                    .genderMatched(false)
                    .demographicMatched(false)
                    .mismatchReasons(reasons)
                    .build();
        }

        ApaarRegistryRecord reg = recordOpt.get();
        boolean registryActive = "ACTIVE".equalsIgnoreCase(reg.getStatus());

        String normSubmitted = normalizeName(submittedName);
        String normRegistry = normalizeName(reg.getFullName());
        double nameSimilarity = (normSubmitted.isEmpty() || normRegistry.isEmpty())
                ? 0.0
                : jaroWinkler.apply(normSubmitted, normRegistry);

        boolean dobMatched = submittedDob != null && submittedDob.equals(reg.getDateOfBirth());
        boolean genderMatched = submittedGender != null
                && reg.getGender() != null
                && submittedGender.trim().equalsIgnoreCase(reg.getGender().trim());

        List<String> mismatches = new ArrayList<>();
        if (!registryActive) {
            mismatches.add("APAAR record status is " + reg.getStatus() + " (must be ACTIVE)");
        }
        if (nameSimilarity < NAME_SIMILARITY_THRESHOLD) {
            mismatches.add(String.format(Locale.ROOT,
                    "Name mismatch with APAAR registry (similarity %.2f < %.2f; expected '%s')",
                    nameSimilarity, NAME_SIMILARITY_THRESHOLD, reg.getFullName()));
        }
        if (!dobMatched) {
            mismatches.add("Date of birth does not match APAAR registry");
        }
        if (!genderMatched) {
            mismatches.add("Gender does not match APAAR registry (expected " + reg.getGender() + ")");
        }

        boolean demographicMatched = registryActive
                && nameSimilarity >= NAME_SIMILARITY_THRESHOLD
                && dobMatched
                && genderMatched;

        return ApaarVerificationResult.builder()
                .apaarId(cleanId)
                .validFormat(validFormat)
                .validChecksum(validChecksum)
                .existsInRegistry(true)
                .registryActive(registryActive)
                .nameSimilarity(nameSimilarity)
                .dobMatched(dobMatched)
                .genderMatched(genderMatched)
                .demographicMatched(demographicMatched)
                .mismatchReasons(mismatches)
                .registryRecord(reg)
                .build();
    }

    public static boolean passesLuhnChecksum(String digits) {
        int sum = 0;
        boolean alternate = false;
        for (int i = digits.length() - 1; i >= 0; i--) {
            int n = digits.charAt(i) - '0';
            if (alternate) {
                n *= 2;
                if (n > 9) {
                    n = (n % 10) + 1;
                }
            }
            sum += n;
            alternate = !alternate;
        }
        return sum % 10 == 0;
    }

    public static String generateValidApaarId(String elevenDigitPrefix) {
        if (elevenDigitPrefix == null || !elevenDigitPrefix.matches("^\\d{11}$")) {
            throw new IllegalArgumentException("Prefix must be exactly 11 digits");
        }
        for (int checkDigit = 0; checkDigit <= 9; checkDigit++) {
            String candidate = elevenDigitPrefix + checkDigit;
            if (passesLuhnChecksum(candidate)) {
                return candidate;
            }
        }
        throw new IllegalStateException("Could not compute Luhn check digit");
    }

    private String normalizeName(String raw) {
        if (raw == null) {
            return "";
        }
        return raw.trim().toLowerCase(Locale.ROOT).replaceAll("\\s+", " ");
    }
}
