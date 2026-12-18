# ShortURL

A URL shortener with a Spring Boot backend, a React frontend, and a PostgreSQL database.

**Language:** [ภาษาไทย](README.md) | English

## Features

- Shorten URLs without an account; optionally choose a short code and expiration time.
- Register, verify email, sign in, and manage an account.
- Members can view, edit, and delete their URLs, and see total clicks for each link.
- Includes a self-hosted proof-of-work CAPTCHA; no external CAPTCHA service is required.

## Prerequisites

1. **Git** to download the source: [git-scm.com](https://git-scm.com/downloads)
2. **Docker Desktop** (includes Docker Compose) for PostgreSQL and Mailpit: [docker.com/products/docker-desktop](https://www.docker.com/products/docker-desktop/)
   - macOS and Windows: install Docker Desktop and open it before running Docker commands.
   - Linux: install Docker Engine and the Docker Compose plugin using the [Docker guide](https://docs.docker.com/engine/install/).
3. **Java JDK 21** for the backend: [download from Adoptium](https://adoptium.net/temurin/releases/?version=21)
4. **Node.js 22 LTS (22.12 or later)** for the frontend: [nodejs.org](https://nodejs.org/en/download)
   - Installing Node.js also installs `npm`. React does not need to be installed separately.

Open a new Terminal after installing these tools and check that they are available:

```bash
git --version
docker --version
docker compose version
java -version
node -v
npm -v
```

Confirm that Java is version 21, Node.js is 22.12 or later, and Docker Desktop is running.

## Get the project

If you do not already have the source code, clone the repository and enter its folder:

```bash
git clone https://github.com/Kaninpan/ShortURL.git
cd ShortURL
```

If you already have the project, open a Terminal in its root folder—the one containing `docker-compose.yml`, `pom.xml`, and `mvnw`.

## Run locally

The app has three parts: PostgreSQL and Mailpit in Docker, the backend at `localhost:8080`, and the frontend at `localhost:5173`. Open three Terminal windows, starting from the project root.

### 1. Start the database and email service

In the first Terminal:

```bash
docker compose up -d
docker compose ps
```

This starts PostgreSQL on port `5432` and Mailpit on port `1025` (SMTP) and `8025` (web inbox). Make sure the containers show as `Up` or `running` before continuing. Open [http://localhost:8025](http://localhost:8025) to view verification and password-reset emails during development.

On its first start, a new database is initialized automatically from `init.sql`. The app uses `ddl-auto=validate`: it checks the schema but does not create or alter tables.

### 2. Start the backend

In the second Terminal, from the project root, generate a JWT secret and start Spring Boot:

**macOS / Linux (Bash or Zsh):**

```bash
export JWT_SECRET="$(openssl rand -base64 32)"
./mvnw spring-boot:run
```

**Windows (PowerShell):**

```powershell
$env:JWT_SECRET = (openssl rand -base64 32).Trim()
.\mvnw.cmd spring-boot:run
```

The command requires OpenSSL. If it is unavailable, install it or provide another securely generated Base64 secret with at least 32 bytes of entropy as `JWT_SECRET`. Keep and reuse the same value when restarting the backend during development; changing it invalidates issued tokens.

On its first run, Maven Wrapper downloads Maven and dependencies, which may take a little while. Wait until the startup message appears, and leave this Terminal running.

### 3. Install dependencies and start the frontend

Open the third Terminal and enter the frontend folder:

```bash
cd ShortURL
npm ci
npm run dev
```

`npm ci` installs React, React DOM, Vite, TypeScript, and the dependencies at the versions pinned in `package-lock.json`. Do not run `npm install react` or create a separate React project. Open the URL printed by Vite, normally [http://localhost:5173](http://localhost:5173).

Vite proxies requests starting with `/api` to the backend at `http://localhost:8080`, so keep the backend running too.

## Try the app

1. Visit `http://localhost:5173` and enter a URL to create a short link as a guest.
2. Open the short link to confirm that it redirects to the destination.
3. To use the dashboard, register with an email and a password containing lowercase and uppercase letters, a number, and a special character (at least 8 characters).
4. Open [http://localhost:8025](http://localhost:8025), click the verification link in Mailpit, and then sign in.
5. In the member dashboard, view and manage URLs and check each URL's total click count.

Mailpit is a local development inbox; it does not deliver messages to real email accounts.

## Common commands

Run Docker commands from the project root and npm commands from `ShortURL/`:

| Command | Purpose |
| --- | --- |
| `docker compose up -d` | Start PostgreSQL and Mailpit in the background |
| `docker compose ps` | Check container status |
| `docker compose logs -f postgres` | Follow database logs (press `Ctrl+C` to stop following) |
| `docker compose down` | Stop and remove containers while preserving the database volume |
| `docker compose down -v` | Remove containers and all database data; **only use this when you intend to erase the data** |
| `./mvnw test` | Run backend tests (Windows: `.\mvnw.cmd test`) |
| `npm run dev` | Start the frontend development server |
| `npm run lint` | Lint the frontend |
| `npm run build` | Type-check and create the production bundle in `ShortURL/dist` |
| `npm run preview` | Preview the production bundle locally after building |

Stop the backend and frontend with `Ctrl+C` in their respective Terminals. Use `docker compose down` to stop Docker services without deleting database data.

## Available API

- `GET /api/captcha/challenge` — request a CAPTCHA challenge; use its `id` and proof when registering or requesting a password reset.
- `POST /api/users/register` — register with `email`, `password`, `captchaId`, and `captchaProof`.
- `GET /api/users/verify-email?token=...` — verify an email address; the link is sent to Mailpit.
- `POST /api/users/resend-verification` — request another verification email.
- `POST /api/auth/login`, `POST /api/auth/refresh`, `POST /api/auth/logout` — sign in, refresh, and sign out.
- `POST /api/auth/forgot-password`, `POST /api/auth/reset-password` — request and use a password-reset link.
- `POST /api/urls` — create a short URL as a guest or member.
- `GET /api/urls`, `GET /api/urls/{id}`, `PUT /api/urls/{id}`, `DELETE /api/urls/{id}` — manage a member's URLs (requires `Authorization: Bearer <accessToken>`).
- `GET /api/urls/{id}/stats` — retrieve the total click count for a member's URL.
- `GET /{shortCode}` — redirect to the original URL and record a click; expired links return `410 Gone`.

To check the backend, `GET /api/captcha/challenge` should return `200` and challenge data. If it returns `401`, stop the old backend process and restart it so it loads the current security configuration.

## Deployment configuration

Set environment variables as appropriate for your environment:

| Variable | Default / purpose |
| --- | --- |
| `JWT_SECRET` | Required; a Base64 secret with at least 256 bits of entropy |
| `DATABASE_URL` | `jdbc:postgresql://localhost:5432/shorturl` |
| `DATABASE_USERNAME` / `DATABASE_PASSWORD` | `postgres` / `postgres123` for local Compose |
| `SHORTURL_BASE_URL` | `http://localhost:8080`; set the public origin of the shortener when deployed |
| `FRONTEND_URL` | `http://localhost:5173`; used to create links in email |
| `MAIL_HOST` / `MAIL_PORT` | `localhost` / `1025` for Mailpit |
| `MAIL_FROM` | `noreply@shorturl.local` |

Before deploying publicly, use HTTPS, store `JWT_SECRET` and database credentials in a secret manager, change the default credentials, configure a real SMTP service and `FRONTEND_URL`, and add rate limiting and monitoring. The app returns refresh tokens in JSON and stores CAPTCHA challenges in application memory; a multi-instance deployment needs suitable shared storage or sticky routing.

## Troubleshooting

- **Docker commands fail:** open Docker Desktop and wait for it to be ready, then check `docker compose ps`.
- **Port 5432, 8025, 1025, 8080, or 5173 is already in use:** stop the process using that port or change the port mapping/configuration.
- **Backend reports a missing `JWT_SECRET`:** set the variable in the same Terminal where you run `./mvnw spring-boot:run`.
- **Backend cannot connect to the database:** check that the PostgreSQL container is running and that `DATABASE_URL`, username, and password match.
- **Schema validation fails with an existing database:** stop the backend, back up the database, and apply only migrations from `migrations/` that have not already been applied; do not apply them blindly or delete the volume if you need its data.
- **The web page loads but API calls fail:** check that the backend is still running and try `curl -i http://localhost:8080/api/captcha/challenge`.
- **npm reports an unsupported Node.js version:** check `node -v` and install Node.js 22.12 or later.

