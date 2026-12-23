# Configuration & Environment Variables

Backend configuration lives in `backend/src/main/resources/application.properties` and supports environment variable overrides for secrets and deployment targets.

## Backend (`application.properties`)

| Property | Env Variable | Default | Notes |
| --- | --- | --- | --- |
| `server.port` | — | `8080` | HTTP server port. |
| `spring.datasource.url` | — | `jdbc:postgresql://localhost:5432/aicte_apaar` | Local PostgreSQL JDBC URL. |
| `spring.datasource.username` | — | `postgres` | Database user. |
| `spring.datasource.password` | `DB_PASSWORD` | *(empty)* | Set via the `DB_PASSWORD` environment variable; do **not** commit real credentials. |
| `spring.jpa.hibernate.ddl-auto` | — | `update` | Auto-creates/updates schema on startup. |
| `spring.servlet.multipart.max-file-size` | — | `25MB` | Max size for bulk CSV/XLSX upload files. |
| `spring.servlet.multipart.max-request-size` | — | `30MB` | Max multipart HTTP request size. |
| `app.cors.allowed-origins` | `CORS_ALLOWED_ORIGINS` | `http://localhost:5173,http://127.0.0.1:5173` | Comma-separated origins allowed by `SecurityConfig`. |
| `app.security.jwt.secret` | `JWT_SECRET` | *(local dev placeholder)* | HMAC signing secret for JWT access/refresh tokens. Override in production. |
| `app.security.jwt.access-token-expiration-ms` | — | `3600000` (1 hr) | Access token lifetime in milliseconds. |
| `app.security.jwt.refresh-token-expiration-ms` | — | `604800000` (7 days) | Refresh token lifetime in milliseconds. |
| `app.security.crypto.aes-key-hex` | `AES_KEY_HEX` | *(local dev placeholder)* | 64-character hex string (32 bytes = 256-bit AES-GCM key). |
| `app.security.crypto.blind-index-secret` | `BLIND_INDEX_SECRET` | *(local dev placeholder)* | Secret pepper for deterministic HMAC-SHA256 blind indexes. |
| `app.security.mfa.otp-ttl-seconds` | — | `300` | Simulated OTP expiration time in seconds. |
| `app.security.mfa.max-attempts` | — | `5` | Max OTP verification attempts per challenge. |
| `app.security.mfa.expose-simulated-otp` | — | `true` | Returns the simulated 6-digit OTP for local dev/demo. Set to `false` in production. |
| `app.integrations.aicte.mode` | — | `mock` | Uses `MockAictePortalSyncService` in local mode. |
| `app.integrations.apaar.mode` | — | `mock` | Uses `MockApaarVerificationService` in local mode. |

Example local run with a PostgreSQL password:

```bash
cd backend
DB_PASSWORD=<your-postgres-password> mvn spring-boot:run
```

## OpenAPI / Swagger UI

- OpenAPI JSON: `http://localhost:8080/v3/api-docs` (`springdoc.api-docs.path`)
- Swagger UI: `http://localhost:8080/swagger-ui.html` (`springdoc.swagger-ui.path`)

## Frontend (`frontend/vite.config.js`)

| Env Variable | Default | Notes |
| --- | --- | --- |
| `VITE_API_URL` | `http://localhost:8080` | Proxy target for `/api/*` requests during Vite development (`npm run dev`). |

## Production Checklist

- Provide strong, unique values for `JWT_SECRET`, `AES_KEY_HEX` (64 hex chars), and `BLIND_INDEX_SECRET`.
- Set `app.security.mfa.expose-simulated-otp=false`.
- Restrict `CORS_ALLOWED_ORIGINS` to your deployed frontend origin(s).
- Rotate database credentials out of `application.properties` via environment variables or secret manager.
