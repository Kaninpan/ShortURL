# ShortURL

Spring Boot URL shortener backed by the PostgreSQL database in `docker-compose.yml`.

## Run

Start PostgreSQL with `docker compose up -d`, generate a development key once
with `export JWT_SECRET="$(openssl rand -base64 32)"`, then run
`./mvnw spring-boot:run`. `JWT_SECRET` must be a Base64-encoded key with at least
256 bits; it is deliberately not stored in the repository. The database connection defaults to
`jdbc:postgresql://localhost:5432/shorturl` and can be overridden with
`DATABASE_URL`, `DATABASE_USERNAME`, and `DATABASE_PASSWORD`. Hibernate validates
the schema created by `init.sql`; it does not create or modify tables.
For an existing database volume, apply the SQL files under `migrations/` once
in filename order; they allow guest-created URLs, index refresh-token hashes,
and add account-management tables and columns. Set
`SHORTURL_BASE_URL` to the public origin when deploying so URLs back to the
shortener itself are rejected.

## Frontend

The React + TypeScript frontend already exists in `ShortURL/` and uses Vite 8.
Install Node.js 22 LTS (or newer) with the official macOS installer from
[nodejs.org](https://nodejs.org/en/download), then open a new Terminal window.
Node.js is required before npm can run; npm is included with Node.js. Vite 8
requires Node.js `20.19+` or `22.12+`. Check the installed versions:

```bash
node -v
npm -v
```

React, React DOM, TypeScript, and Vite are already listed in the existing
frontend `package.json`; do not install them globally or create another Vite
project. In Terminal, change to the existing frontend folder and install its
dependencies:

```bash
cd ~/Desktop/ShortURL/ShortURL
npm install
```

`npm install` reads the existing `package.json` and installs React, React DOM,
Vite, TypeScript, and the other frontend packages into this project.

To run the application locally, keep the backend and frontend running in
separate Terminal windows. Start Docker and the backend in the first window:

```bash
cd ~/Desktop/ShortURL
docker compose up -d
export JWT_SECRET="$(openssl rand -base64 32)"
./mvnw spring-boot:run
```

Generate `JWT_SECRET` once for local development and reuse the same value when
restarting the backend; changing it invalidates issued access tokens. In a
second Terminal window, start Vite:

```bash
cd ~/Desktop/ShortURL/ShortURL
npm run dev
```

Open the URL Vite prints (by default `http://localhost:5173`). Vite proxies
`/api` requests to the backend at `http://localhost:8080`, so the backend must
be running. Verify that the CAPTCHA challenge endpoint is public and available:

```bash
curl -i http://localhost:8080/api/captcha/challenge
```

It should return `200 OK` with challenge data. If it returns `401`, stop the old
backend process and start it again so it loads the current security
configuration. Stop Vite and the backend with `Ctrl+C` in their respective
Terminal windows; `docker compose down` stops Docker services without deleting
the database volume.

Run `npm run build` to create the production frontend bundle and `npm run lint`
to check the frontend. Set `FRONTEND_URL` to the deployed frontend origin so
verification and password-reset emails link to the correct pages. The app
includes public URL shortening, registration and email verification, login,
password recovery, account management, a protected URL dashboard, and per-link
total-click analytics. Access and refresh tokens are kept in `sessionStorage`
for the current browser session; use an HttpOnly cookie-based session before
exposing the app publicly. Daily analytics are not exposed by the current
backend API yet. The interface supports Thai and English, field-level
validation, password confirmation, and reduced-motion-aware transitions.
Registration and password recovery use a self-hosted proof-of-work CAPTCHA;
no Cloudflare account or third-party CAPTCHA service is required.

## API

- `GET /api/captcha/challenge` — issue a short-lived CAPTCHA challenge. Include its `id` and solved `proof` in registration and password-recovery requests.
- `POST /api/users/register` — create a `PENDING_VERIFICATION` account and email a verification link. JSON: `{"email":"you@example.com","password":"StrongPass1!","captchaId":"...","captchaProof":"..."}`.
- `GET /api/users/verify-email?token=...` verifies the email; `POST /api/users/resend-verification` accepts `{"email":"you@example.com"}` and responds generically with a one-minute send cooldown.
- `POST /api/auth/login` — exchange email/password for a 15-minute JWT access token and a 30-day opaque refresh token.
- `POST /api/auth/refresh` — rotate a refresh token and issue a new access/refresh pair; `POST /api/auth/logout` revokes the submitted refresh token.
- `POST /api/auth/forgot-password` accepts `{"email":"you@example.com","captchaId":"...","captchaProof":"..."}` with the same response whether the account exists; submit the emailed token and a new password to `POST /api/auth/reset-password`.
- With `Authorization: Bearer <accessToken>`: `GET /api/users/me` returns the profile; `PUT /api/users/me/email` accepts `{"newEmail":"new@example.com"}` and changes it only after verification; `POST /api/users/me/change-password` accepts `{"currentPassword":"...","newPassword":"..."}`.
- With the same Bearer token: `POST /api/users/me/deactivate` accepts `{"password":"..."}`; `POST /api/users/reactivate` accepts `{"email":"you@example.com","password":"..."}`; `DELETE /api/users/me` accepts `{"password":"...","confirmEmail":"you@example.com"}` and permanently removes the account and its links.
- `POST /api/urls` creates a link as Guest or as the Bearer-authenticated Member. JSON: `{"originalUrl":"https://example.com","shortCode":"optional-code","expiresAt":"optional-ISO-8601-instant"}`.
- With `Authorization: Bearer <accessToken>`: `GET /api/urls` lists the caller's links; `GET /api/urls/{id}`, `PUT /api/urls/{id}`, `GET /api/urls/{id}/stats`, and `DELETE /api/urls/{id}` are restricted to the owner or ADMIN.
- `GET /{shortCode}` redirects to the destination with `302` and records a click. Expired links return `410 Gone`.

Passwords are stored as BCrypt hashes and must contain upper/lowercase letters,
a number, and a special character. Email-verification links expire after 24 hours;
password-reset links expire after 30 minutes. Verification and reset tokens, like
refresh tokens, are stored only as SHA-256 hashes. Email uses the local Mailpit
service (`localhost:8025` web UI, SMTP on port `1025`) when running the Compose stack;
configure `MAIL_HOST`, `MAIL_PORT`, `MAIL_FROM`, and `FRONTEND_URL` for deployment.
New accounts receive the USER role after verification. Promote a trusted account
to ADMIN explicitly in PostgreSQL; ADMIN can manage any URL. Guest links have no
owner and cannot be managed through the owner-only endpoints. Use HTTPS in production
and keep `JWT_SECRET` stable in a secret manager; changing it invalidates issued
access tokens.

The API returns refresh tokens in JSON; frontend clients should keep access tokens
short-lived and avoid persistent browser storage for refresh tokens. Login rate
limiting is not included yet and should be added before public deployment.
CAPTCHA challenges are stored in application memory, so a multi-instance
deployment needs shared challenge storage or sticky routing. Proof-of-work raises
the cost of automated submissions but is not a visual human-verification test;
add rate limiting and monitoring before public deployment.
