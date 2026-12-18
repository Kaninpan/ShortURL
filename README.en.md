# ShortURL

![Java 21](https://img.shields.io/badge/Java-21-ED8B00?logo=openjdk&logoColor=white)
![Spring Boot 4.2.1](https://img.shields.io/badge/Spring_Boot-4.2.1-6DB33F?logo=springboot&logoColor=white)
![Maven Wrapper](https://img.shields.io/badge/Maven-Wrapper-C71A36?logo=apachemaven&logoColor=white)
![React 19](https://img.shields.io/badge/React-19-61DAFB?logo=react&logoColor=black)
![TypeScript 7](https://img.shields.io/badge/TypeScript-7-3178C6?logo=typescript&logoColor=white)
![Vite 8](https://img.shields.io/badge/Vite-8-646CFF?logo=vite&logoColor=white)
![Node.js 22](https://img.shields.io/badge/Node.js-22-339933?logo=nodedotjs&logoColor=white)
![PostgreSQL 16](https://img.shields.io/badge/PostgreSQL-16-4169E1?logo=postgresql&logoColor=white)
![Redis 7](https://img.shields.io/badge/Redis-7-DC382D?logo=redis&logoColor=white)
![RabbitMQ 4](https://img.shields.io/badge/RabbitMQ-4-FF6600?logo=rabbitmq&logoColor=white)
![Docker Compose](https://img.shields.io/badge/Docker-Compose-2496ED?logo=docker&logoColor=white)
![Mailpit](https://img.shields.io/badge/Mailpit-Local_Email-00B3A4)

A URL shortener with a Spring Boot backend, a React and TypeScript frontend, PostgreSQL, Redis, and RabbitMQ.

**Language:** [ภาษาไทย](README.md) | English

## Features

- Shorten URLs without an account; optionally choose a short code and expiration time.
- Register, verify email, sign in, and manage an account.
- Members can view, edit, and delete their URLs, and see total and daily click analytics.
- Click events and email jobs are processed asynchronously through RabbitMQ, with retries and a dead-letter queue.
- Redis provides URL caching and rate limiting.
- Includes a self-hosted proof-of-work CAPTCHA; no external CAPTCHA service is required.

## Prerequisites

1. **Git** to download the source: [git-scm.com](https://git-scm.com/downloads)
2. **Docker Desktop** (includes Docker Compose) for PostgreSQL, Mailpit, Redis, and RabbitMQ: [docker.com/products/docker-desktop](https://www.docker.com/products/docker-desktop/)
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

The app runs PostgreSQL, Mailpit, Redis, and RabbitMQ in Docker, the backend at `localhost:8080`, and the frontend at `localhost:5173`. Open three Terminal windows, starting from the project root.

### 1. Start the database and email service

In the first Terminal:

```bash
docker compose up -d
docker compose ps
```

This starts PostgreSQL on port `5432`, Mailpit on ports `1025` (SMTP) and `8025` (web inbox), Redis on port `6379`, and RabbitMQ on ports `5672` (AMQP) and `15672` (management UI). Make sure the containers show as `Up` or `running` before continuing. Open [http://localhost:8025](http://localhost:8025) to view emails during development. Open [http://localhost:15672](http://localhost:15672) to manage RabbitMQ; use `shorturl` / `shorturl123` (local development only).

RabbitMQ declares the durable `shorturl.clicks` and `shorturl.emails` queues on the `shorturl.events` exchange. Messages that fail after retries are routed to `shorturl.dead-letter.queue` through the `shorturl.dead-letter` exchange.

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
| `docker compose up -d` | Start PostgreSQL, Mailpit, and Redis in the background |
| `docker compose ps` | Check container status |
| `docker compose logs -f postgres` | Follow database logs (press `Ctrl+C` to stop following) |
| `docker compose logs -f redis` | Follow Redis logs |
| `docker compose logs -f rabbitmq` | Follow RabbitMQ logs |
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
- `GET /api/urls/{id}/stats` — retrieve the total clicks and the last 30 days of daily clicks for a member's URL.
- `GET /api/urls/analytics?days=30` — retrieve total clicks, URL totals, and daily clicks for the signed-in member (`days` can be 1–90).
- `GET /{shortCode}` — redirect to the original URL and publish a click event to RabbitMQ; expired links return `410 Gone`.

Click recording is asynchronous: the redirect does not wait for the consumer to write to PostgreSQL, so click totals and analytics may take a short time to update. If RabbitMQ is unavailable, the redirect still succeeds, but that event is not recorded. Email jobs are queued after the database transaction commits and are delivered through Mailpit by the consumer.

Default rate limits: guests can create 20 links per IP per hour; login allows 10 attempts per IP and email per 15 minutes; email-sending requests (registration, verification resend, email change, and password recovery) share a limit of 5 per IP and email per hour. Exceeding a limit returns `429 Too Many Requests`. Configure these values with the environment variables below.

Redirects use cache-aside with Redis keys `url:{shortCode}`. Cache TTL never exceeds a link's expiration time, and URL edits/deletions invalidate the cache after the database transaction commits. Every redirect still records its click in PostgreSQL. If Redis is unavailable, the app reads URL data from PostgreSQL and continues; rate limiting allows requests while Redis is down.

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
| `REDIS_HOST` / `REDIS_PORT` | `localhost` / `6379` |
| `RABBITMQ_HOST` / `RABBITMQ_PORT` | `localhost` / `5672` |
| `RABBITMQ_USERNAME` / `RABBITMQ_PASSWORD` | `shorturl` / `shorturl123` for local Compose; change before deployment |
| `SHORTURL_CACHE_TTL` | Maximum short URL cache TTL, e.g. `PT1H`; actual TTL is shorter when a link expires sooner |
| `GUEST_URL_RATE_LIMIT` / `GUEST_URL_RATE_WINDOW` | `20` attempts / `PT1H` per IP |
| `LOGIN_RATE_LIMIT` / `LOGIN_RATE_WINDOW` | `10` attempts / `PT15M` per IP and email |
| `EMAIL_RATE_LIMIT` / `EMAIL_RATE_WINDOW` | `5` attempts / `PT1H` per IP and email for email-sending endpoints |

Before deploying publicly, use HTTPS, store `JWT_SECRET` and database credentials in a secret manager, change the default credentials, configure a real SMTP service and `FRONTEND_URL`, and add monitoring. The app returns refresh tokens in JSON and stores CAPTCHA challenges in application memory; a multi-instance deployment must share Redis and the database. Behind a reverse proxy, configure trusted client-IP forwarding so IP-based rate limits use the actual client address.

## Troubleshooting

- **Docker commands fail:** open Docker Desktop and wait for it to be ready, then check `docker compose ps`.
- **Port 5432, 8025, 1025, 8080, or 5173 is already in use:** stop the process using that port or change the port mapping/configuration.
- **Backend reports a missing `JWT_SECRET`:** set the variable in the same Terminal where you run `./mvnw spring-boot:run`.
- **Backend cannot connect to the database:** check that the PostgreSQL container is running and that `DATABASE_URL`, username, and password match.
- **Backend cannot connect to RabbitMQ:** check `docker compose ps`, inspect `docker compose logs rabbitmq`, and verify `RABBITMQ_HOST`, `RABBITMQ_PORT`, username, and password.
- **Schema validation fails with an existing database:** stop the backend, back up the database, and apply only migrations from `migrations/` that have not already been applied; do not apply them blindly or delete the volume if you need its data.
- **The web page loads but API calls fail:** check that the backend is still running and try `curl -i http://localhost:8080/api/captcha/challenge`.
- **npm reports an unsupported Node.js version:** check `node -v` and install Node.js 22.12 or later.

