# Architecture Overview

The platform is structured as a **Modular Monolith** using Spring Boot 3.4.4 (`backend/`) and a single-page React 18 application (`frontend/`), backed by PostgreSQL.

## High-Level Component Flow

```mermaid
flowchart LR
    UI["React Frontend (Vite :5173)"] -->|/api/*| Sec["SecurityConfig + JwtAuthenticationFilter"]
    ERP["External ERP / SIS"] -->|X-Idempotency-Key| Sec
    Verifier["Public Verifier / QR Scan"] -->|/api/v1/verify| Sec

    Sec --> Auth["auth (JWT, MFA, RBAC, TenantSecurityService)"]
    Sec --> Inst["institution (Institutions, Programs, Quotas)"]
    Sec --> Stud["student (Self-Service, Manual, Bulk CSV/XLSX)"]
    Sec --> Integ["integration (AICTE Sync, ERP Webhook)"]
    Sec --> Analyt["analytics (Dashboards, Anomaly Detection, Reports)"]
    Sec --> Verif["verification (DPDP Consent, RS256 JWS, QR, PDF)"]
    Sec --> Audit["audit (SHA-256 Hash-Chained Ledger)"]

    Stud --> Val["validation (6-Rule ValidationEngine)"]
    Integ --> Val
    Val --> Apaar["apaar (ApaarVerificationService)"]
    Val --> Inst

    Auth & Inst & Stud & Analyt & Verif & Audit --> Crypto["common/crypto (AES-256-GCM + HMAC Blind Index)"]
    Crypto --> DB[("PostgreSQL (aicte_apaar)")]
```

## Backend Modules (`com.aicte.apaar`)

| Package | Responsibility |
| --- | --- |
| `common` | Shared config (`AsyncConfig`, `OpenApiConfig`), AES-256-GCM converters & HMAC blind index service, `ApiResponse` wrapper, `GlobalExceptionHandler`, and `DemoDataSeeder`. |
| `auth` | User registration, BCrypt login, simulated 6-digit OTP MFA (`SUPER_ADMIN` / `COLLEGE_ADMINISTRATION`), JWT access & refresh token lifecycle, and `TenantSecurityService`. |
| `audit` | Append-only hash-chained `audit_logs` serialized with a fair `ReentrantLock` plus `verifyChain` integrity verification. |
| `institution` | AICTE institutions, programs (`ProgramLevel`), and sanctioned quota tracking (`GENERAL`, `TFW`, `EWS`, `PMSSS`, `NRI`, `OCI`, `FN`). |
| `apaar` | `ApaarVerificationService` interface with `MockApaarVerificationService` (12-digit Luhn checksum and demographic matching). |
| `integration` | Mock AICTE portal pull/push sync, APAAR lookup endpoints, and idempotent ERP batch webhook. |
| `student` | Student self-service queue, manual entry, bulk CSV/XLSX upload jobs, approval/rejection, and lifecycle updates. |
| `validation` | 6-rule deterministic & fuzzy `ValidationEngine` plus CSV/XLSX batch error report export. |
| `analytics` | Institution & Bureau dashboards, 3-year Z-score anomaly detection, risk scoring, and PDF/XLSX/CSV report exports. |
| `verification` | Student DPDP consent management, RS256 JWS verifiable credentials, ZXing QR PNGs, OpenPDF certificates, in-memory `VerificationCache`, and `/api/v1/verify/{lookupKey}`. |

## Cross-Cutting Patterns

- **Stateless Auth:** Every protected route validates a Bearer JWT via `JwtAuthenticationFilter` (`SessionCreationPolicy.STATELESS`).
- **Tenant Isolation:** `TenantSecurityService` guards institution-scoped endpoints using `@PreAuthorize("@tenantSecurity.canAccessInstitution(#id)")`.
- **Transparent PII Encryption:** JPA `AttributeConverter` implementations (`AesGcmAttributeConverter`, `LocalDateAesGcmAttributeConverter`) encrypt sensitive fields before persistence while `BlindIndexService` enables indexed exact-match queries.
- **Tamper-Evident Auditing:** Mutating workflows append entries to `audit_logs` linked via SHA-256 hashes.
