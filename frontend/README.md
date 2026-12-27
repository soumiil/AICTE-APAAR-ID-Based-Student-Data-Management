# Frontend (`aicte-apaar-frontend`)

React 18 (JavaScript), Vite, Tailwind CSS, React Router, Axios, and Recharts client for the AICTE APAAR ID-Based Student Data Management & Verification Platform.

## Prerequisites

- **Node.js 20+** and **npm 10+**
- Backend API running on `http://localhost:8080` (or configured via `VITE_API_URL`)

## Commands

```bash
npm install      # Install dependencies
npm run dev      # Start Vite dev server at http://localhost:5173
npm run build    # Build production bundle into dist/
npm run preview  # Preview the built bundle locally
```

## API Proxy Configuration

`vite.config.js` proxies all `/api/*` requests to:

```text
process.env.VITE_API_URL || http://localhost:8080
```

To point the dev server at a different backend URL:

```bash
VITE_API_URL=http://localhost:8081 npm run dev
```

## Directory Structure

```text
src/
|-- App.jsx          # Route definitions and role-based access wiring
|-- main.jsx         # React entry point
|-- index.css        # Tailwind directives and global styles
|-- api/             # Axios client and module API helpers
|   |-- axiosClient.js
|   |-- authApi.js
|   |-- auditApi.js
|   |-- institutionApi.js
|   |-- studentApi.js
|   |-- analyticsApi.js
|   `-- verificationApi.js
|-- components/      # Shared layout and ProtectedRoute guard
|-- context/         # AuthContext (session, login/MFA, logout)
|-- utils/           # downloadBlob helper for PDF/XLSX/CSV downloads
`-- pages/           # Role dashboards, ingestion, verification, and audit views
```

## Conventions

- Use JavaScript (`.jsx` / `.js`) with Tailwind utility classes matching existing pages.
- Route API requests through the helpers in `src/api/` instead of calling `axios` directly inside pages.
- Use `src/utils/downloadBlob.js` for exporting generated files (CSV/XLSX/PDF/QR PNG).
- Run `npm run build` before opening a Pull Request.
