# Security & DPDP Privacy Overview

This document summarizes the security controls and privacy safeguards implemented in the backend (`com.aicte.apaar`).

## 1. Authentication & Authorization

- **Stateless Sessions:** `SecurityConfig` configures `SessionCreationPolicy.STATELESS`, disables CSRF for token-based APIs, and registers `JwtAuthenticationFilter` before `UsernamePasswordAuthenticationFilter`.
- **Password Hashing:** `BCryptPasswordEncoder(12)` is used for user passwords.
- **Public Routes:** Only auth entry points (`/api/v1/auth/login`, `/mfa/verify`, `/refresh`, `/register`), `/api/v1/verify/**`, OpenAPI/Swagger routes, and `OPTIONS` preflight requests are permitted without authentication.
- **Role-Based Access Control (RBAC):** `@EnableMethodSecurity` enforces `@PreAuthorize` checks for `SUPER_ADMIN`, `COLLEGE_ADMINISTRATION`, `STUDENT`, and `EXTERNAL_VERIFIER`.
- **Simulated MFA:** Enforced on `SUPER_ADMIN` and `COLLEGE_ADMINISTRATION` logins with configurable OTP TTL (`300s`), max attempts (`5`), constant-time OTP hash comparison (`MessageDigest.isEqual`), and automatic eviction of expired brute-force lockout entries.
- **Tenant Isolation:** `TenantSecurityService.canAccessInstitution(...)` restricts college admins to their own `institution_id`. Student batch listing, error listing, and error export endpoints also enforce tenant access checks and validate the requested export format.
- **CORS Allowed Headers:** `Authorization`, `Content-Type`, `X-Idempotency-Key`, and `X-Requested-With`; exposes `Content-Disposition` for file downloads.

## 2. PII Encryption at Rest & Blind Indexing

- **AES-256-GCM (`AesGcmAttributeConverter`):**
  - Encrypts sensitive string columns transparently via JPA `AttributeConverter`.
  - Uses `AES/GCM/NoPadding` with a fresh random **96-bit (12-byte) IV** per encryption and a **128-bit GCM authentication tag**.
  - Stores values with the versioned prefix `ENC:v1:` followed by Base64(`IV || ciphertext`).
  - `LocalDateAesGcmAttributeConverter` provides equivalent protection for date fields (such as `dateOfBirth`).
- **Deterministic Blind Indexes (`BlindIndexService`):**
  - Generates 64-character lowercase hex **HMAC-SHA256** digests prefixed by namespace (`email:`, `apaar:`, `phone:`, or custom namespace).
  - Normalizes email (trim + lowercase), APAAR ID (strips spaces/hyphens), and phone (keeps digits and `+`).
  - Enables indexed exact-match lookups (e.g. `findByEmailBlindIndex`, `findByApaarIdBlindIndex...`) without decrypting rows.

## 3. Tamper-Evident Audit Ledger

- `AuditLogService.record(...)` serializes appends with a fair `ReentrantLock(true)` and records actor identity, role, institution ID, client IP, action type, entity metadata, and summary.
- Each entry chains to the previous entry's hash starting from `AuditLogPersistenceHelper.GENESIS_HASH`.
- `GET /api/v1/audit/verify-chain` (`SUPER_ADMIN`) validates continuity and detects tampering or sequence gaps across any requested `[fromSeq, toSeq]` range.

## 4. Verifiable Credentials & DPDP Consent

- Credentials are signed as **RS256 JWS** tokens; public keys are published at `GET /api/v1/credentials/jwks.json`.
- Signing keypairs persist across restarts in PostgreSQL (`platform_signing_keys`, AES-256-GCM encrypted at rest) or via the optional `JWS_RSA_JWK_JSON` environment variable (`app.security.jws.rsa-jwk-json`).
- Students control disclosure through time-bound, field-scoped consents (`POST /api/v1/credentials/consents`), and consent queries enforce ownership and institution tenant checks.
- Revoking a consent (`POST /api/v1/credentials/consents/{consentId}/revoke`) or transitioning an enrolled student to `TRANSFERRED`, `DROPPED_OUT`, or `REJECTED` revokes active JWS credentials and consents, clears `VerificationCache`, and causes subsequent verifications to return `CREDENTIAL_REVOKED`.

## 5. Reporting Security Issues

Do not open public issues with real secrets, PII, or exploitable details. Contact the repository maintainers privately and rotate any exposed keys (`JWT_SECRET`, `AES_KEY_HEX`, `BLIND_INDEX_SECRET`) immediately.
