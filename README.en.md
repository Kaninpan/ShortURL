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

A URL shortener. Create links without an account, or sign up to manage links and view click statistics.

**Language:** [ภาษาไทย](README.md) | English

## Get started

### Install the requirements

Install [Git](https://git-scm.com/downloads), [Docker Desktop](https://www.docker.com/products/docker-desktop/), [Java 21](https://adoptium.net/temurin/releases/?version=21), and [Node.js 22.12 or later](https://nodejs.org/en/download). Start Docker Desktop before continuing.

### Clone the project

Open a terminal and run:

```bash
git clone https://github.com/Kaninpan/ShortURL.git
cd ShortURL
```

### Run the app

Open three terminal windows. Start each command from the project root (the folder containing `docker-compose.yml`).

**Terminal 1 — Database and supporting services**

```bash
docker compose up -d
docker compose ps
```

Wait until the services show `Up` or `running`.

**Terminal 2 — Backend**

On Windows, use PowerShell:

```powershell
$env:JWT_SECRET = node -e "process.stdout.write(require('crypto').randomBytes(32).toString('base64'))"
.\mvnw.cmd spring-boot:run
```

On macOS, use Terminal:

```bash
export JWT_SECRET="$(node -e "process.stdout.write(require('crypto').randomBytes(32).toString('base64'))")"
./mvnw spring-boot:run
```

The command generates a secret using Node.js. It is set in that terminal; generating a new one on restart may require users to sign in again. Maven downloads the required files on the first run, so it may take a little while.

**Terminal 3 — Frontend**

```bash
cd ShortURL
npm ci
npm run dev
```

Open [http://localhost:5173](http://localhost:5173). Leave all three terminals running while using the app.

## Try it

- Enter a URL to create a short link right away.
- To use the dashboard, sign up and open [http://localhost:8025](http://localhost:8025) to click the email verification link.
- Mailpit at port `8025` is for viewing test emails locally; it does not send real email.
- RabbitMQ is available at [http://localhost:15672](http://localhost:15672), using `shorturl` / `shorturl123` (local development only).
- Redis runs in the background to cache links and limit requests. No setup or manual operation is needed.

## Inspect Redis

From the project root, open the Redis CLI:

```bash
docker compose exec redis redis-cli
```

Try these commands:

```text
PING
SCAN 0 MATCH "url:*" COUNT 100
GET "url:{short-code}"
TTL "url:{short-code}"
```

`PING` should return `PONG`. `SCAN` lists cached keys, which look like `url:{short-code}`. A key is added after its short link is opened for the first time. `GET` returns the app's internal encoded value, not a readable URL. Type `exit` to leave the CLI.

## Stop or restart

Press `Ctrl+C` in the backend and frontend terminals to stop them. Stop Docker services without deleting data:

```bash
docker compose down
```

Next time, run `docker compose up -d`, then start the backend and frontend again. Do not use `docker compose down -v` if you want to keep your data; it deletes the database volume.

## Quick troubleshooting

- Docker commands fail: start Docker Desktop and run `docker compose ps`.
- Backend says `JWT_SECRET` is missing: set it in the same terminal where you start the backend.
- The page loads but does not work: make sure the backend and Docker services are still running.
- A port is already in use: check ports `5432`, `8025`, `8080`, and `5173`.
- Node.js is unsupported: install version 22.12 or later.

Before deploying publicly, configure HTTPS, replace default passwords, and set secure secrets and email settings.
