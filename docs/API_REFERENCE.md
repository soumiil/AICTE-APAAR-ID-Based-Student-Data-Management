# API Reference

All endpoints are served under `http://localhost:8080` in local development. Interactive OpenAPI 3.1 documentation is available at `/swagger-ui.html`.

Most endpoints return the standard `ApiResponse<T>` envelope. Protected endpoints require:

```http
Authorization: Bearer <access-token>
```

Roles defined in `Role.java`: `SUPER_ADMIN`, `COLLEGE_ADMINISTRATION`, `STUDENT`, `EXTERNAL_VERIFIER`.

---

## Auth (`/api/v1/auth`)

| Method | Path | Access | Description |
| --- | --- | --- | --- |
| `POST` | `/register` | Public | Register a new user account. |
| `POST` | `/login` | Public | Authenticate with email/password; returns tokens or an MFA challenge for admin roles. |
| `POST` | `/mfa/verify` | Public | Verify 6-digit simulated OTP challenge and issue tokens. |
| `POST` | `/refresh` | Public | Rotate refresh token and issue a new access token. |
| `POST` | `/logout` | Authenticated | Revoke the active refresh token. |
| `GET` | `/me` | Authenticated | Return the authenticated user's profile. |

## Audit Trail (`/api/v1/audit`)

| Method | Path | Access | Description |
| --- | --- | --- | --- |
| `GET` | `/logs` | `SUPER_ADMIN` | Paginated platform-wide audit logs. |
| `GET` | `/institution-logs` | `SUPER_ADMIN`, `COLLEGE_ADMINISTRATION` | Paginated audit logs scoped to an institution. |
| `GET` | `/verify-chain` | `SUPER_ADMIN` | Verify SHA-256 hash-chain integrity over a sequence range. |

## Institutions (`/api/v1/institutions`)

| Method | Path | Access | Description |
| --- | --- | --- | --- |
| `GET` | `/` | Authenticated | List AICTE institutions. |
| `GET` | `/{id}` | `SUPER_ADMIN`, `STUDENT`, `EXTERNAL_VERIFIER`, or tenant | Get institution details. |
| `POST` | `/` | `SUPER_ADMIN` | Create an institution. |
| `PUT` | `/{id}` | `SUPER_ADMIN` | Update an institution. |
| `GET` | `/{id}/programs` | Authenticated | List programs for an institution. |
| `POST` | `/{id}/programs` | Tenant (`canAccessInstitution`) | Create a program under an institution. |
| `PUT` | `/{id}/programs/{programId}/quotas` | Tenant (`canAccessInstitution`) | Update sanctioned quotas for a program. |

## Integrations (`/api/v1/integrations`)

| Method | Path | Access | Description |
| --- | --- | --- | --- |
| `POST` | `/aicte/pull` | `SUPER_ADMIN` | Pull mock institution/intake sync from AICTE portal. |
| `POST` | `/aicte/push/{institutionId}` | Tenant (`canAccessInstitution`) | Push institution data to mock AICTE portal. |
| `GET` | `/apaar/lookup/{apaarId}` | `SUPER_ADMIN`, `COLLEGE_ADMINISTRATION`, `STUDENT` | Lookup an APAAR registry record. |
| `GET` | `/apaar/verify-demographics` | `SUPER_ADMIN`, `COLLEGE_ADMINISTRATION`, `STUDENT` | Verify demographics against the APAAR registry. |
| `POST` | `/erp/students/batch` | `SUPER_ADMIN`, `COLLEGE_ADMINISTRATION` | Idempotent ERP/SIS batch webhook (supports `X-Idempotency-Key` header). |

## Students (`/api/v1/students`)

| Method | Path | Access | Description |
| --- | --- | --- | --- |
| `POST` | `/self-service` | `STUDENT` | Submit a self-service enrollment record for approval. |
| `GET` | `/my-submissions` | `STUDENT` | List the current student's submissions. |
| `POST` | `/manual` | `SUPER_ADMIN`, `COLLEGE_ADMINISTRATION` | Manually ingest a single student record. |
| `GET` | `/` | `SUPER_ADMIN`, `COLLEGE_ADMINISTRATION` | List student records. |
| `POST` | `/{studentId}/approve` | `SUPER_ADMIN`, `COLLEGE_ADMINISTRATION` | Approve a pending student record. |
| `POST` | `/{studentId}/reject` | `SUPER_ADMIN`, `COLLEGE_ADMINISTRATION` | Reject a pending student record. |
| `POST` | `/{studentId}/lifecycle` | `SUPER_ADMIN`, `COLLEGE_ADMINISTRATION` | Transition `VERIFIED` student to `TRANSFERRED` / `DROPPED_OUT` (releases quota seat & revokes JWS credential; optional `reason`, `targetInstitutionId`). |
| `POST` | `/bulk-upload` | `SUPER_ADMIN`, `COLLEGE_ADMINISTRATION` | Upload CSV/XLSX bulk student file (`multipart/form-data`). |
| `GET` | `/batches` | `SUPER_ADMIN`, `COLLEGE_ADMINISTRATION` | List upload batch jobs. |
| `GET` | `/batches/{batchId}` | `SUPER_ADMIN`, `COLLEGE_ADMINISTRATION` | Get a specific upload batch job. |
| `GET` | `/batches/{batchId}/errors` | `SUPER_ADMIN`, `COLLEGE_ADMINISTRATION` | List row-level validation errors for a batch. |
| `GET` | `/batches/{batchId}/errors/export` | `SUPER_ADMIN`, `COLLEGE_ADMINISTRATION` | Download batch validation errors as CSV/XLSX. |
| `GET` | `/template` | Authenticated | Download standardized CSV/XLSX template (`?format=csv` or `xlsx`). |

## Analytics & Reports (`/api/v1/analytics`, `/api/v1/reports`)

| Method | Path | Access | Description |
| --- | --- | --- | --- |
| `GET` | `/api/v1/analytics/institution/{institutionId}` | Tenant (`canAccessInstitution`) | Institution dashboard metrics. |
| `GET` | `/api/v1/analytics/bureau` | `SUPER_ADMIN` | National regulation bureau dashboard. |
| `POST` | `/api/v1/analytics/anomaly-scan` | `SUPER_ADMIN` | Run 3-year rolling Z-score anomaly scan. |
| `POST` | `/api/v1/analytics/anomalies/{alertId}/resolve` | `SUPER_ADMIN` | Mark an anomaly alert as resolved. |
| `GET` | `/api/v1/reports/export` | `SUPER_ADMIN`, `COLLEGE_ADMINISTRATION` | Export regulatory report (PDF/XLSX/CSV). |

## Credentials & Consent (`/api/v1/credentials`)

| Method | Path | Access | Description |
| --- | --- | --- | --- |
| `POST` | `/issue/{studentRecordId}` | `SUPER_ADMIN`, `COLLEGE_ADMINISTRATION`, `STUDENT` | Issue an RS256 JWS verifiable credential. |
| `GET` | `/{studentRecordId}/qr` | `SUPER_ADMIN`, `COLLEGE_ADMINISTRATION`, `STUDENT` | Download ZXing QR code (`image/png`). |
| `GET` | `/{studentRecordId}/certificate.pdf` | `SUPER_ADMIN`, `COLLEGE_ADMINISTRATION`, `STUDENT` | Download OpenPDF enrollment certificate (`application/pdf`). |
| `POST` | `/consents` | `STUDENT`, `SUPER_ADMIN` | Grant a time-bound, field-scoped DPDP consent. |
| `POST` | `/consents/{consentId}/revoke` | `STUDENT`, `SUPER_ADMIN` | Revoke an active consent and evict verification cache. |
| `GET` | `/consents/my` | `STUDENT` | List consents belonging to the current student. |
| `GET` | `/consents/student/{studentRecordId}` | `SUPER_ADMIN`, `COLLEGE_ADMINISTRATION`, `STUDENT` | List consents for a student record. |
| `GET` | `/jwks.json` | Authenticated | Public RSA JWK set for independent JWS verification. |

## Public Verification (`/api/v1/verify`)

| Method | Path | Access | Description |
| --- | --- | --- | --- |
| `GET` | `/{lookupKey}` | Public | Consent-gated credential verification by APAAR ID, credential hash, or QR payload (`?consentToken=...`). |
