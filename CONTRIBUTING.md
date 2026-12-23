# Contributing to AICTE APAAR ID-Based Student Data Management

Thank you for contributing! This guide covers the workflow, conventions, and verification steps for making clean, focused contributions to the repository.

## Project Overview

This repository is a modular monolith platform built with:

- **Backend (`/backend`):** Java 21, Spring Boot 3.4.4, Spring Data JPA, Spring Security, PostgreSQL 15+
- **Frontend (`/frontend`):** React 18 (JavaScript), Vite, Tailwind CSS, Recharts

For full architecture details, API modules, and seeded demo accounts, see [README.md](README.md).

## Getting Started

1. Ensure you have the prerequisites installed:
   - Java 21+ and Apache Maven 3.9+
   - PostgreSQL 15+ running on port `5432`
   - Node.js 20+ and npm 10+
2. Create the local database:
   ```sql
   CREATE DATABASE aicte_apaar;
   ```
3. Configure your local PostgreSQL credentials in `backend/src/main/resources/application.properties` (do **not** commit real passwords or production secrets).
4. Start the backend:
   ```bash
   cd backend
   mvn spring-boot:run
   ```
   API docs (Swagger UI) will be available at `http://localhost:8080/swagger-ui.html`.
5. Start the frontend:
   ```bash
   cd frontend
   npm install
   npm run dev
   ```
   The app will run at `http://localhost:5173` and proxy `/api/*` requests to `http://localhost:8080`.

## Branching & Pull Request Workflow

The `main` branch is protected, so all changes should be submitted via a feature branch and Pull Request:

1. Sync with the latest `main`:
   ```bash
   git checkout main
   git pull origin main
   ```
2. Create a descriptive branch:
   - Documentation: `docs/<short-topic>`
   - Bug fixes: `fix/<short-topic>`
   - Features: `feat/<short-topic>`
   - UI / styling: `ui/<short-topic>`
   - Tests / chores: `test/<short-topic>` or `chore/<short-topic>`
3. Keep each commit small, focused, and easy to review.
4. Push your branch and open a Pull Request targeting `main`.
5. Include a clear summary of what changed and how you verified it.

## Commit Message Convention

This repository follows the [Conventional Commits](https://www.conventionalcommits.org/) style:

```text
<type>(<optional-scope>): <short imperative summary>
```

Common types:

- `feat:` New feature or user-facing capability
- `fix:` Bug fix
- `docs:` Documentation additions or updates
- `style:` Formatting or UI polish without logic changes
- `refactor:` Code restructuring without changing behavior
- `test:` Adding or updating tests
- `chore:` Config, tooling, or maintenance tasks

Examples:

- `docs: add CONTRIBUTING.md with workflow and setup guide`
- `fix(frontend): trim auth form inputs before submit`
- `fix(audit): clamp pagination bounds in AuditLogController`

## Verification Before Opening a PR

Run the relevant checks for the area you modified:

- **Backend tests:**
  ```bash
  cd backend
  mvn test
  ```
  See [backend/BACKEND_TEST_REPORT.md](backend/BACKEND_TEST_REPORT.md) for the current test suite overview.
- **Frontend build check:**
  ```bash
  cd frontend
  npm run build
  ```
- **Documentation-only changes:** Check that relative links, file paths, and code snippets match the current codebase.

## Repository Hygiene

- Do not commit real database passwords, JWT secrets, AES keys, or HMAC peppers.
- Avoid committing generated build artifacts (`backend/target/`, `frontend/dist/`, `frontend/node_modules/`).
- Avoid unrelated changes to `.idea/` or `.vscode/` configuration files unless intentionally updating shared settings.
- Prefer one logical change per commit so reviews and rollbacks stay straightforward.
