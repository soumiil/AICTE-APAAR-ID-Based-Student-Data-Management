# 6-Rule Validation Engine Reference

All student enrollment candidates pass through `ValidationEngine` (`backend/src/main/java/com/aicte/apaar/validation/service/ValidationEngine.java`), which evaluates six rules and returns a `ValidationResult` containing `valid`, `hasWarnings`, `violations`, and a concatenated `summary`.

When all rules pass, `summary` is `ALL_6_RULES_PASSED`.

## Rules Summary

| Rule Code | Name | Severity | Key Checks & Thresholds |
| --- | --- | --- | --- |
| `RULE_1_APAAR_AUTHENTICITY` | APAAR Authenticity | `ERROR` | Verifies 12-digit format, Luhn mod-10 checksum, and presence in `ApaarVerificationService` registry. |
| `RULE_2_DEMOGRAPHIC_MISMATCH` | Demographic Consistency | `ERROR` | Compares `fullName`, `dateOfBirth`, and `gender` against the APAAR/ABC registry (evaluated only if Rule 1 passes). |
| `RULE_3_QUOTA_CAP_EXCEEDED` | Intake & Quota Cap | `ERROR` | Skipped when `enforceQuotaCap` is `false`. Verifies program belongs to the institution, quota is sanctioned, and `filledSeats + 1 <= sanctionedSeats`. |
| `RULE_4_CONCURRENT_ENROLLMENT` | Concurrent Enrollment | `ERROR` | Computes the APAAR blind index and rejects duplicates if another `VERIFIED` record exists in the same `academicYear` (same or different AICTE institution). |
| `RULE_5_FUZZY_DUPLICATE` | Fuzzy Duplicate Detection | `ERROR` | Compares normalized `(fullName)` against peers in the same institution & program (`VERIFIED` or `PENDING_INSTITUTION_APPROVAL`) with the same `dateOfBirth` and a different APAAR ID. Flags if **Jaro-Winkler `>= 0.90`** or **Levenshtein distance `<= 2`**. |
| `RULE_6_DATA_INTEGRITY` | Data Integrity & Business Rules | `ERROR` | Mandatory fields (`fullName`, `apaarId`, `dateOfBirth`, `gender`, `quotaType`, `academicYear`), quota/nationality/domicile consistency, and program-level age bounds. |

## Rule 6 Details

### Contradictory Quota / Nationality / Domicile
- **Foreign quotas (`NRI`, `OCI`, `FN`):** Flagged if `nationality` is `INDIAN` and `domicileState` is non-empty without any non-Indian domicile marker (`FOREIGN`, `OVERSEAS`, `NRI`, `UAE`, `USA`, `UK`, `UNITED KINGDOM`, `SINGAPORE`, `NEPAL`, `BANGLADESH`).
- **Domestic quotas (`GENERAL`, `TFW`, `EWS`, `PMSSS`):** Flagged if `nationality` is neither `INDIAN` nor `INDIA`.

### Age Bounds by `ProgramLevel`
- **`PG`:** `19–50` years
- **`UG` / `DIPLOMA` (default):** `15–35` years

## Name Normalization

Fuzzy matching normalizes names by trimming whitespace, lowercasing with `Locale.ROOT`, and collapsing internal whitespace to a single space (`ValidationEngine.normalizeName`).

## Violation Format

Each `ValidationViolation` includes:
- `ruleCode` — e.g. `RULE_5_FUZZY_DUPLICATE`
- `severity` — `ERROR` (or `WARNING`)
- `fieldName` — offending field(s), e.g. `fullName/dateOfBirth`
- `message` — human-readable failure reason
- `suggestedFix` — actionable remediation guidance for operators/bulk error exports

## Related Files

- `backend/src/main/java/com/aicte/apaar/validation/service/ValidationEngine.java`
- `backend/src/main/java/com/aicte/apaar/validation/service/BatchErrorReportService.java`
- `backend/src/test/java/com/aicte/apaar/validation/ValidationEngineTest.java`
