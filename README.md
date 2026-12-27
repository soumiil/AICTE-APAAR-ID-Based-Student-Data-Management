# AICTE APAAR ID-Based Student Data Management & Verification Platform (PS 26263)

A unified, tamper-evident **Modular Monolith** platform built with **Java 21**, **Spring Boot 3.4.4**, **PostgreSQL**, and **React (JavaScript + Vite + Tailwind CSS + Recharts)** for the All India Council for Technical Education (AICTE). It ingests, validates, deduplicates, audits, and verifies student enrollment records anchored to the **Automated Permanent Academic Account Registry (APAAR ID)**.

---

## Key Capabilities

1. **Multi-Mode Student Ingestion**
   - **Student Self-Service Portal (`STUDENT`):** Submit APAAR-linked demographic and enrollment details (`PENDING_INSTITUTION_APPROVAL` until verified by the institution).
   - **College Administration Portal (`COLLEGE_ADMINISTRATION`):** Manual single-student entry, student submission approval/rejection queue, lifecycle transitions (`TRANSFERRED` / `DROPPED_OUT`), and bulk **CSV / Excel (`.xlsx`)** upload with standardized downloadable templates and row-level CSV/XLSX error reports.
   - **Idempotent ERP / SIS Sync (`integration`):** Authenticated `POST /api/v1/integrations/erp/students/batch` webhook supporting `X-Idempotency-Key` headers.

2. **6-Rule Validation & Deduplication Engine (`ValidationEngine`)**
   - **`RULE_1_APAAR_AUTHENTICITY`:** Validates 12-digit numeric syntax, Luhn mod-10 checksum, and active status in `ApaarVerificationService`.
   - **`RULE_2_DEMOGRAPHIC_MISMATCH`:** Compares Name (Apache Commons Text Jaro-Winkler similarity `>= 0.85`), Date of Birth, and Gender against the APAAR/ABC registry.
   - **`RULE_3_QUOTA_CAP_EXCEEDED`:** Atomically enforces `filled_seats + 1 <= sanctioned_seats` across `GENERAL`, supernumerary (`TFW`, `EWS`, `PMSSS`), and foreign (`NRI`, `OCI`, `FN`) quotas.
   - **`RULE_4_CONCURRENT_ENROLLMENT`:** Prevents an APAAR ID from holding multiple `VERIFIED` full-time enrollments in the same academic year across or within AICTE institutions.
   - **`RULE_5_FUZZY_DUPLICATE`:** Runs Jaro-Winkler (`>= 0.90`) and Levenshtein (`<= 2`) similarity checks on `(normalized_name + DOB + program)` to catch near-duplicates even when APAAR IDs are mistyped.
   - **`RULE_6_DATA_INTEGRITY`:** Enforces mandatory fields, flags contradictory quota/domicile combinations (e.g., Indian domicile marked under `NRI`/`OCI`/`FN`), and checks program-level age bounds (`UG`/`DIPLOMA`: `15–35`, `PG`: `19–50`).

3. **Security, Cryptography & Immutable Audit Trail**
   - **RBAC + MFA:** Stateless JWT access + revocable refresh tokens, simulated 6-digit OTP MFA enforced on `SUPER_ADMIN` and `COLLEGE_ADMINISTRATION`, and `@PreAuthorize` guards with strict `institution_id` tenant isolation (`TenantSecurityService`).
   - **PII Encryption at Rest:** Transparent **AES-256-GCM** (`AesGcmAttributeConverter` & `LocalDateAesGcmAttributeConverter`) with fresh random 96-bit IVs and 128-bit authentication tags on sensitive columns (APAAR ID, DOB, email, phone, address, MFA secret), paired with deterministic 64-char **HMAC-SHA256 blind indexes** (`BlindIndexService`) for indexed lookups.
   - **Hash-Chained Audit Ledger (`audit_logs`):** Append-only records where `current_hash = SHA-256(previous_hash | canonical_fields)` and an admin verification endpoint (`GET /api/v1/audit/verify-chain`) detects any tampering or sequence gaps.

4. **Analytics, Anomaly Detection & Regulatory Reporting**
   - **Institution & Regulation Bureau Dashboards:** Seat-fill ratios, state-wise intake vs. admission heatmaps, quota utilization charts, and validation error breakdowns.
   - **Statistical Anomaly Engine (`AnomalyDetectionService`):** Computes 3-year rolling historical Z-scores (`Z >= 2.0` spike alerts), high batch rejection-rate alerts (`>= 25%`), and a weighted **Institution Risk Score (`0–100`)** across `LOW`, `MEDIUM`, `HIGH`, and `CRITICAL` bands.
   - **Regulatory Exports:** Parameterized **PDF** (OpenPDF), **XLSX** (Apache POI), and **CSV** (Commons CSV) reports for Intake Compliance, Quota Utilization, and Anomaly Audits.

5. **DPDP Consent, Verifiable Credentials & `< 500 ms` Verification**
   - **DPDP Consent Control:** Students grant time-bound, field-scoped consent (`PUBLIC_QR` or verifier-specific) and can immediately revoke consent (evicting the verification cache).
   - **Tamper-Proof Credentials & Certificates:** Nimbus JOSE+JWT **RS256 JWS** credentials, **ZXing** QR code PNGs, and **OpenPDF** enrollment certificates embedding both the **APAAR ID** and institutional **Roll Number**.
   - **Low-Latency Verification (`GET /api/v1/verify/{lookupKey}`):** Verifies APAAR ID, credential hash, or QR payload with in-memory caching, DPDP consent checks, and RS256 signature verification.

---

## Tech Stack

| Layer | Technology |
| --- | --- |
| **Backend** | Java 21, Spring Boot 3.4.4 (Web, Data JPA, Validation, Security), Apache Maven |
| **Database** | Local PostgreSQL 15+ (`spring.jpa.hibernate.ddl-auto=update`, no Flyway/Docker) |
| **Security & Crypto** | JJWT `0.12.6`, Nimbus JOSE+JWT `9.47` (`RS256`), AES-256-GCM, HMAC-SHA256, BCrypt |
| **Files & Matching** | Apache POI `5.3.0`, Apache Commons CSV `1.12.0`, Apache Commons Text `1.12.0` |
| **QR, PDF & Docs** | ZXing `3.5.3`, OpenPDF `2.0.3`, Springdoc OpenAPI `2.8.5` (Swagger UI) |
| **Frontend** | React 18 (JavaScript `.jsx`/`.js` only), Vite, Tailwind CSS, React Router, Axios, Recharts, Lucide React |
| **Testing** | JUnit 5, Mockito, Spring Security Test |

---

## Project Directory Tree

```text
AICTE-APAAR-ID-Based-Student-Data-Management/
|-- CONTRIBUTING.md
|-- README.md
|-- backend/
|   |-- BACKEND_TEST_REPORT.md
|   |-- pom.xml
|   `-- src/
|       |-- main/
|       |   |-- java/com/aicte/apaar/
|       |   |   |-- AicteApaarApplication.java
|       |   |   |-- common/
|       |   |   |   |-- config/        (AsyncConfig, OpenApiConfig)
|       |   |   |   |-- crypto/        (CryptoKeyProvider, AesGcmAttributeConverter, LocalDateAesGcmAttributeConverter, BlindIndexService)
|       |   |   |   |-- dto/           (ApiResponse)
|       |   |   |   |-- exception/     (GlobalExceptionHandler & typed exceptions)
|       |   |   |   `-- seed/          (DemoDataSeeder)
|       |   |   |-- auth/              (JWT + simulated 6-digit MFA, RBAC, TenantSecurityService)
|       |   |   |-- audit/             (Append-only SHA-256 hash-chained audit_logs & chain verifier)
|       |   |   |-- institution/       (Institution, Program, ProgramQuota GENERAL/TFW/EWS/PMSSS/NRI/OCI/FN)
|       |   |   |-- apaar/             (ApaarVerificationService + MockApaarVerificationService 12-digit Luhn registry)
|       |   |   |-- integration/       (AictePortalSyncService mock + ERP batch webhook with X-Idempotency-Key)
|       |   |   |-- student/           (Self-service, manual, bulk CSV/XLSX ingestion & approval queue)
|       |   |   |-- validation/        (6-rule ValidationEngine + CSV/XLSX error reports & templates)
|       |   |   |-- analytics/         (Institution & Bureau dashboards, Z-score anomaly detector, Risk Score, PDF/XLSX/CSV reports)
|       |   |   `-- verification/      (DPDP consent manager, RS256 JWS credentials, ZXing QR, OpenPDF certificates, <500ms /verify)
|       |   `-- resources/
|       |       `-- application.properties
|       `-- test/java/com/aicte/apaar/
|           |-- analytics/AnalyticsAndReportingTest.java
|           |-- apaar/MockApaarVerificationServiceTest.java
|           |-- audit/AuditChainTest.java
|           |-- auth/AuthAndJwtTest.java
|           |-- institution/InstitutionServiceTest.java
|           |-- student/StudentIngestionServiceTest.java
|           |-- validation/ValidationEngineTest.java
|           |-- verification/ConsentAndVerificationExtrasTest.java
|           |-- verification/VerificationAndCryptoTest.java
|           `-- web/BackendControllerSecurityTest.java
`-- frontend/
    |-- .gitignore
    |-- index.html
    |-- package.json
    |-- postcss.config.js
    |-- tailwind.config.js
    |-- vite.config.js
    `-- src/
        |-- App.jsx
        |-- main.jsx
        |-- index.css
        |-- api/               (axiosClient, authApi, auditApi, institutionApi, studentApi, analyticsApi, verificationApi)
        |-- components/        (Layout, ProtectedRoute)
        |-- context/           (AuthContext)
        |-- utils/             (downloadBlob)
        `-- pages/             (LoginPage, RoleWorkspacePage, InstitutionsPage, StudentIngestionPage, StudentPortalPage, InstitutionAnalyticsPage, BureauAnalyticsPage, VerificationPortalPage, AuditTrailPage, SecurityProfilePage)
```

---

## Local Setup & Execution

### Prerequisites
- **Java 21+** (JDK 21 or newer)
- **Apache Maven 3.9+**
- **PostgreSQL 15+** running locally on port `5432`
- **Node.js 20+** and **npm 10+**

### 1. Local PostgreSQL Setup
Create the database in PostgreSQL using `psql` or pgAdmin 4:

```sql
CREATE DATABASE aicte_apaar;
```

Provide your local PostgreSQL password via the `DB_PASSWORD` environment variable (do **not** commit real passwords into `backend/src/main/resources/application.properties`):

```properties
spring.datasource.url=jdbc:postgresql://localhost:5432/aicte_apaar
spring.datasource.username=postgres
spring.datasource.password=${DB_PASSWORD:}
```

> **Note:** Hibernate (`spring.jpa.hibernate.ddl-auto=update`) automatically creates and updates all tables on startup—no Flyway or Docker setup is needed.

### 2. Run Backend Tests & Server (`backend/`)

```bash
cd backend
mvn test
DB_PASSWORD=<your-postgres-password> mvn spring-boot:run
```

- **Backend API:** `http://localhost:8080`
- **Swagger UI (OpenAPI 3.1):** `http://localhost:8080/swagger-ui.html`

### 3. Run Frontend (`frontend/`)

```bash
cd frontend
npm install
npm run dev
```

- **Frontend UI:** `http://localhost:5173` (Vite proxies `/api/*` requests to `http://localhost:8080`).
- **Production Build Check:** `npm run build`

---

## Seeded Demo Data (`DemoDataSeeder`)

On initial startup (when `institutions` is empty), `DemoDataSeeder` automatically populates:
- **4 AICTE Institutions** across Maharashtra (COEP Tech), Karnataka (RVCE), Tamil Nadu (PSG Tech), and Delhi (DTU), with 5 programs and sanctioned quota allocations (`GENERAL`, `TFW`, `EWS`, `PMSSS`, `NRI`, `OCI`, `FN`).
- **Verified, Pending & Quarantined Records** plus a demo batch (`rvce_2026_intake_demo_with_anomalies.csv`) demonstrating duplicate APAAR detection, demographic mismatch, quota overflow, and contradictory NRI/Indian domicile rules.
- **3-Year Historical Baselines** with a deliberate enrollment spike at DTU so the Z-score anomaly detector triggers immediately.
- **Pre-issued RS256 JWS Credential & DPDP Consent** for APAAR ID `100000000016` (`Aarav Sharma`), verifiable immediately at `/verify`.

### Demo User Accounts

| Role | Email | Password | Notes |
| --- | --- | --- | --- |
| `SUPER_ADMIN` | `bureau@aicte-india.org` | `Admin@1234` | MFA enforced (simulated 6-digit OTP displayed in dev mode) |
| `COLLEGE_ADMINISTRATION` (COEP) | `nodal.coep@aicte-india.org` | `College@1234` | MFA enforced, tenant-scoped to COEP Tech Pune |
| `COLLEGE_ADMINISTRATION` (RVCE) | `nodal.rvce@aicte-india.org` | `College@1234` | MFA enforced, tenant-scoped to RVCE Bengaluru |
| `STUDENT` (Verified) | `aarav.sharma@student.edu` | `Student@1234` | APAAR ID `100000000016`, active JWS credential & DPDP consent |
| `STUDENT` (Verified) | `priya.nair@student.edu` | `Student@1234` | APAAR ID `100000000024`, verified at RVCE Bengaluru |
| `EXTERNAL_VERIFIER` | `verifier@infosys-bgv.com` | `Verifier@1234` | Consent-gated verification portal (`/verify`) |

---

## Primary API Endpoints

| Module | Base Path | Key Endpoints |
| --- | --- | --- |
| **Auth & RBAC** | `/api/v1/auth` | `POST /register`, `POST /login`, `POST /mfa/verify`, `POST /refresh`, `POST /logout`, `GET /me` |
| **Audit Trail** | `/api/v1/audit` | `GET /logs`, `GET /institution-logs`, `GET /verify-chain` |
| **Institutions** | `/api/v1/institutions` | `GET /`, `POST /`, `GET /{id}/programs`, `POST /{id}/programs`, `PUT /{id}/programs/{programId}/quotas` |
| **Integrations** | `/api/v1/integrations` | `POST /aicte/pull`, `POST /aicte/push/{institutionId}`, `GET /apaar/lookup/{apaarId}`, `POST /erp/students/batch` |
| **Students** | `/api/v1/students` | `POST /self-service`, `GET /my-submissions`, `POST /manual`, `POST /bulk-upload`, `POST /{id}/approve`, `POST /{id}/reject`, `GET /template`, `GET /batches/{batchId}/errors/export` |
| **Analytics & Reports** | `/api/v1/analytics`, `/api/v1/reports` | `GET /institution/{id}`, `GET /bureau`, `POST /anomaly-scan`, `GET /export` |
| **Credentials & Consent** | `/api/v1/credentials` | `POST /issue/{studentRecordId}`, `GET /{id}/qr`, `GET /{id}/certificate.pdf`, `POST /consents`, `POST /consents/{id}/revoke` |
| **Public Verification** | `/api/v1/verify` | `GET /{lookupKey}?consentToken=...` (`< 500 ms` consent-gated JWS verification) |

---

## Running Unit Tests

The JUnit 5 + Mockito + Spring MockMvc test suite (**35 tests across 10 test classes**) covers all 6 validation rules, JWT/MFA auth and RBAC/tenant isolation, bulk CSV/XLSX ingestion, anomaly detection & reporting, AES-256-GCM + blind index roundtrips, Nimbus RS256 JWS signing, DPDP consent revocation, and SHA-256 audit hash-chain tamper detection. See [backend/BACKEND_TEST_REPORT.md](backend/BACKEND_TEST_REPORT.md) for the full breakdown.

```bash
cd backend
mvn test
```

---

## Documentation

- [Contributing Guide](CONTRIBUTING.md) — branch/PR workflow, commit conventions, and checks
- [Configuration & Environment Variables](docs/CONFIGURATION.md) — backend/frontend env vars including `DB_PASSWORD`
- [Architecture Overview](docs/ARCHITECTURE.md) — modular monolith diagram and module breakdown
- [6-Rule Validation Reference](docs/VALIDATION_RULES.md) — deterministic and fuzzy validation thresholds
- [API Reference](docs/API_REFERENCE.md) — endpoint list by module and role
- [Security & DPDP Privacy Overview](docs/SECURITY_AND_PRIVACY.md) — RBAC, MFA, encryption, audit chain, and consent
- [Demo Walkthrough Guide](docs/DEMO_GUIDE.md) — step-by-step tour of seeded demo accounts and flows
- [Frontend Setup Guide](frontend/README.md) — Vite dev server, API proxy, and `src/` layout
- [Backend Test Report](backend/BACKEND_TEST_REPORT.md) — test suite breakdown (35 tests across 10 classes)
