# Demo Walkthrough Guide

This guide walks you through trying out the platform's main features using the sample data created automatically on first startup by `DemoDataSeeder` (when the `institutions` table is empty).

## 1. Start the App Locally

1. Ensure PostgreSQL is running and the `aicte_apaar` database exists.
2. Start the backend from `backend/`:
   ```bash
   DB_PASSWORD=<your-postgres-password> mvn spring-boot:run
   ```
3. Start the frontend from `frontend/`:
   ```bash
   npm install
   npm run dev
   ```
4. Open `http://localhost:5173` in your browser. (API docs are at `http://localhost:8080/swagger-ui.html`.)

## 2. What `DemoDataSeeder` Creates

- **4 AICTE Institutions:** COEP Tech (Pune), RVCE (Bengaluru), PSG Tech (Coimbatore), and DTU (Delhi) with 5 programs and quota allocations (`GENERAL`, `TFW`, `EWS`, `PMSSS`, `NRI`, `OCI`, `FN`).
- **Demo Batch with Anomalies:** `rvce_2026_intake_demo_with_anomalies.csv` showing duplicate APAAR ID, demographic mismatch, quota overflow, and contradictory NRI/Indian domicile rules.
- **3-Year Historical Baselines:** Includes an intentional enrollment spike at DTU so the Z-score anomaly detector triggers right away.
- **Pre-Issued Credential & Consent:** APAAR ID `100000000016` (`Aarav Sharma`) with an active RS256 JWS credential and DPDP consent.

## 3. Suggested Walkthrough Steps

### A. Check the DTU Anomaly Spike (`SUPER_ADMIN`)
1. Sign in at `/login` with `bureau@aicte-india.org` / `Admin@1234`.
2. Enter the simulated 6-digit OTP displayed on screen (dev mode).
3. Open **Bureau Analytics & Reports** (`/bureau-analytics`) to inspect enrollment dashboards, the DTU anomaly alert, and risk scores.
4. Open **Immutable Audit Trail** (`/audit-trail`) to inspect logged actions and verify hash-chain integrity.

### B. Review the Sample Upload Batch (`COLLEGE_ADMINISTRATION`)
1. Sign out and sign in with `nodal.rvce@aicte-india.org` / `College@1234` (complete the simulated OTP prompt).
2. Open **Student Ingestion & Rules** (`/students-ingestion`).
3. Inspect the seeded batch `rvce_2026_intake_demo_with_anomalies.csv` and download its row-level validation error report (CSV/XLSX).

### C. Inspect Student Credentials & DPDP Consent (`STUDENT`)
1. Sign out and sign in with `aarav.sharma@student.edu` / `Student@1234` (no MFA required for students).
2. Open **Student Portal & DPDP** (`/student-portal`) to view the student record, QR code / certificate options, and active consent grants.

### D. Verify a Credential Publicly (`/verify`)
1. Open `http://localhost:5173/verify` (works signed in or signed out).
2. Enter APAAR ID **`100000000016`** and run verification to see the consent-gated JWS verification result.
3. Optionally sign in as `verifier@infosys-bgv.com` / `Verifier@1234` to test the `EXTERNAL_VERIFIER` view.
