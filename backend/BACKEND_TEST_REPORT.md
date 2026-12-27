# Backend Test Execution Report

**Branch:** `fix/jws-student-transfer`  
**Executed:** 2026-12-27 23:29:53 IST (`mvn test` & `mvn package -DskipTests`)  
**Java / Build:** Java 25.0.5.1 (targeting Java 21), Spring Boot 3.4.4, JUnit 5 + Mockito + Spring MockMvc  
**Result:** **39 / 39 tests passed** (`0` failures, `0` errors, `0` skipped)

---

## Test Suite Breakdown

| Test Class | Tests | Status | Covered Modules & Behaviors |
| --- | :---: | :---: | --- |
| `com.aicte.apaar.audit.AuditChainTest` *(existing)* | 1 | PASS | SHA-256 hash-chained audit ledger integrity and tamper detection |
| `com.aicte.apaar.validation.ValidationEngineTest` *(existing)* | 7 | PASS | All 6 validation rules (`RULE_1`–`RULE_6`: Luhn checksum, demographic match, quota cap, concurrent enrollment, fuzzy duplicate, age/domicile) |
| `com.aicte.apaar.verification.VerificationAndCryptoTest` *(existing)* | 2 | PASS | AES-256-GCM encryption/decryption, blind index normalization, RS256 JWS signing, consent-gated `< 500 ms` verification |
| `com.aicte.apaar.apaar.MockApaarVerificationServiceTest` *(new)* | 3 | PASS | 12-digit Luhn APAAR ID generation/validation, exact & Jaro-Winkler fuzzy demographic matching, inactive/unknown rejection |
| `com.aicte.apaar.auth.AuthAndJwtTest` *(new)* | 6 | PASS | JWT access/refresh token isolation & claims, registration validation & APAAR masking, student direct login vs. admin 6-digit MFA challenge, MFA OTP expiry/attempt limits, refresh token rotation/revocation, `TenantSecurityService` isolation |
| `com.aicte.apaar.institution.InstitutionServiceTest` *(new)* | 3 | PASS | Institution creation & duplicate AICTE Permanent ID conflict, program & quota allocation creation, cross-institution quota update guard |
| `com.aicte.apaar.student.StudentIngestionServiceTest` *(updated)* | 5 | PASS | Student self-service queueing, manual ingestion seat allocation & quarantine fallback, approval/rejection/transfer/dropout quota release & JWS revocation, transfer state guards & destination re-enrollment, CSV & XLSX bulk upload parsing, batch error CSV/XLSX & template generation, ERP webhook `X-Idempotency-Key` deduplication |
| `com.aicte.apaar.analytics.AnalyticsAndReportingTest` *(existing)* | 2 | PASS | 3-year rolling enrollment Z-score spike detection (`HIGH`/`CRITICAL`), rejection-rate alerts, `0–100` institution risk score & bands, PDF/XLSX/CSV regulatory report generation |
| `com.aicte.apaar.verification.ConsentAndVerificationExtrasTest` *(updated)* | 6 | PASS | `LocalDateAesGcmAttributeConverter` roundtrip, DPDP consent ownership/status checks & cache invalidation on grant/revoke, cross-transfer consent merging & tenant guards, RSA-2048 JWK persistence across restarts, ZXing QR PNG & OpenPDF certificate generation, mock AICTE portal pull/push sync |
| `com.aicte.apaar.verification.VerificationAndCryptoTest` *(updated)* | 3 | PASS | AES-256-GCM encryption/decryption, blind index normalization, RS256 JWS signing, consent-gated `< 500 ms` verification, revoked/transferred credential rejection & cache eviction |
| `com.aicte.apaar.web.BackendControllerSecurityTest` *(existing)* | 3 | PASS | `@WebMvcTest` + full `SecurityConfig` + `JwtAuthenticationFilter` + `GlobalExceptionHandler`: public `/api/v1/verify/{lookupKey}`, `/api/v1/auth/login` bean validation & auth, RBAC (`SUPER_ADMIN` vs. `COLLEGE_ADMINISTRATION`), tenant isolation across institutions, CSV regulatory export |
| **Total** | **39** | **PASS** | |

---

## Finding & Fix Discovered During Testing

- **CSV Bulk Upload `NoClassDefFoundError` (`backend/pom.xml`):**  
  Testing `StudentIngestionService.processBulkUpload` with a `.csv` file revealed that `org.apache.poi:poi-ooxml:5.3.0` transitively resolved `commons-io:2.16.1` ahead of `org.apache.commons:commons-csv:1.12.0`, which requires `commons-io:2.17.0` (`org.apache.commons.io.input.UnsynchronizedBufferedReader`).  
  - **Fix applied:** Explicitly declared `commons-io:2.17.0` in `backend/pom.xml`. No Java files under `backend/src/main/**` or `frontend/**` were modified.

---

## How to Re-Run

```bash
cd backend
mvn test
```

*(Note: In environments where `mvn` is not on `PATH`, run via IntelliJ's bundled Maven or the Maven wrapper.)*
