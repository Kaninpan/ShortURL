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

ระบบย่อ URL ที่ประกอบด้วย backend ด้วย Spring Boot, frontend ด้วย React และ TypeScript, PostgreSQL, Redis และ RabbitMQ

**ภาษา:** ไทย | [English](README.en.md)

## ความสามารถ

- ย่อ URL ได้โดยไม่ต้องสมัครสมาชิก และกำหนดรหัสย่อหรือวันหมดอายุได้
- สมัครสมาชิก ยืนยันอีเมล เข้าสู่ระบบ และจัดการบัญชี
- สมาชิกดู แก้ไข และลบ URL ของตนเอง รวมถึงดูจำนวนคลิกและสถิติรายวันได้
- ส่ง click event และงานอีเมลผ่าน RabbitMQ เพื่อประมวลผลแบบ asynchronous; มี retry และ dead-letter queue
- ใช้ Redis สำหรับ cache URL และ rate limiting
- มี CAPTCHA แบบ proof-of-work ที่โฮสต์ในแอปเอง ไม่ต้องใช้บริการ CAPTCHA ภายนอก

## สิ่งที่ต้องติดตั้ง

1. **Git** สำหรับดาวน์โหลดซอร์สโค้ด: [git-scm.com](https://git-scm.com/downloads)
2. **Docker Desktop** (รวม Docker Compose) สำหรับ PostgreSQL, Mailpit, Redis และ RabbitMQ: [docker.com/products/docker-desktop](https://www.docker.com/products/docker-desktop/)
   - macOS และ Windows: ติดตั้ง Docker Desktop แล้วเปิดโปรแกรมให้ทำงานก่อนใช้คำสั่ง Docker
   - Linux: ติดตั้ง Docker Engine และ Docker Compose plugin ตามคู่มือของ [Docker](https://docs.docker.com/engine/install/)
3. **Java JDK 21** สำหรับ backend: [ดาวน์โหลดจาก Adoptium](https://adoptium.net/temurin/releases/?version=21)
4. **Node.js 22 LTS (22.12 ขึ้นไป)** สำหรับ frontend: [nodejs.org](https://nodejs.org/en/download)
   - ติดตั้ง Node.js แล้วจะมี `npm` มาด้วย ไม่ต้องติดตั้ง React แยกต่างหาก

เปิด Terminal ใหม่หลังติดตั้ง แล้วตรวจสอบเครื่องมือ:

```bash
git --version
docker --version
docker compose version
java -version
node -v
npm -v
```

ตรวจให้แน่ใจว่า Java เป็นเวอร์ชัน 21 และ Node.js เป็น 22.12 ขึ้นไป ส่วน Docker Desktop ต้องเปิดทำงานอยู่

## ดาวน์โหลดโปรเจกต์

หากยังไม่มีโค้ดในเครื่อง ให้ clone repository แล้วเข้าโฟลเดอร์:

```bash
git clone https://github.com/Kaninpan/ShortURL.git
cd ShortURL
```

หากมีโฟลเดอร์โปรเจกต์อยู่แล้ว ให้เปิด Terminal ที่โฟลเดอร์หลักซึ่งมี `docker-compose.yml`, `pom.xml` และ `mvnw`

## เริ่มใช้งานแบบ Local

แอปประกอบด้วย PostgreSQL, Mailpit, Redis และ RabbitMQ ใน Docker, backend ที่ `localhost:8080` และ frontend ที่ `localhost:5173` แนะนำให้เปิด Terminal 3 หน้าต่าง โดยใช้โฟลเดอร์โปรเจกต์หลักเป็นจุดเริ่มต้น

### 1. เริ่มฐานข้อมูลและบริการอีเมล

ใน Terminal หน้าต่างแรก:

```bash
docker compose up -d
docker compose ps
```

คำสั่งนี้เริ่ม PostgreSQL บนพอร์ต `5432`, Mailpit บนพอร์ต `1025` (SMTP) กับ `8025` (หน้าอ่านอีเมล), Redis บนพอร์ต `6379` และ RabbitMQ บนพอร์ต `5672` (AMQP) กับ `15672` (หน้า management) ตรวจสถานะให้บริการขึ้นเป็น `Up` หรือ `running` ก่อนทำขั้นตอนถัดไป เปิด [http://localhost:8025](http://localhost:8025) เพื่อดูอีเมลระหว่างพัฒนา และ [http://localhost:15672](http://localhost:15672) เพื่อจัดการ RabbitMQ โดยใช้ชื่อผู้ใช้ `shorturl` และรหัสผ่าน `shorturl123` (สำหรับ local development เท่านั้น)

RabbitMQ ประกาศ durable queues `shorturl.clicks` และ `shorturl.emails` ผ่าน exchange `shorturl.events`; หากประมวลผลไม่สำเร็จหลัง retry ข้อความจะถูกส่งไป `shorturl.dead-letter.queue` ผ่าน dead-letter exchange `shorturl.dead-letter`

ฐานข้อมูลใหม่จะสร้างตารางจาก `init.sql` โดยอัตโนมัติเมื่อเริ่ม PostgreSQL ครั้งแรก โปรเจกต์ใช้ `ddl-auto=validate` จึงตรวจสอบ schema แต่ไม่สร้างหรือแก้ไขตารางให้เอง

### 2. เริ่ม backend

ใช้ Terminal หน้าต่างที่สอง ที่โฟลเดอร์หลักของโปรเจกต์ สร้าง secret สำหรับ JWT แล้วเริ่ม Spring Boot:

**macOS / Linux (Bash หรือ Zsh):**

```bash
export JWT_SECRET="$(openssl rand -base64 32)"
./mvnw spring-boot:run
```

**Windows (PowerShell):**

```powershell
$env:JWT_SECRET = (openssl rand -base64 32).Trim()
.\mvnw.cmd spring-boot:run
```

คำสั่งสร้าง secret ต้องใช้ OpenSSL หากเครื่องไม่มี ให้ติดตั้ง OpenSSL หรือสร้าง Base64 secret ที่ปลอดภัยยาวอย่างน้อย 32 bytes แล้วกำหนดเป็น `JWT_SECRET` แทน เก็บค่าเดิมไว้และใช้ค่าเดิมทุกครั้งที่เริ่ม backend ใหม่ใน development; หากเปลี่ยนค่า token ที่ออกไปแล้วจะใช้ไม่ได้

ครั้งแรก Maven Wrapper จะดาวน์โหลด Maven และ dependencies อาจใช้เวลาสักครู่ รอจน log แจ้งว่าแอปเริ่มทำงานแล้ว และอย่าปิด Terminal นี้ระหว่างใช้งาน

### 3. ติดตั้ง dependencies และเริ่ม frontend

เปิด Terminal หน้าต่างที่สาม แล้วเข้าโฟลเดอร์ frontend:

```bash
cd ShortURL
npm ci
npm run dev
```

`npm ci` ติดตั้ง React, React DOM, Vite, TypeScript และ dependencies ตาม `package-lock.json` ให้ได้เวอร์ชันที่โปรเจกต์กำหนด ไม่ต้องใช้ `npm install react` หรือสร้างโปรเจกต์ React ใหม่ จากนั้นเปิด URL ที่ Vite แสดง โดยปกติคือ [http://localhost:5173](http://localhost:5173)

Vite ส่งต่อ request ที่ขึ้นต้นด้วย `/api` ไปยัง backend ที่ `http://localhost:8080` ดังนั้นต้องเปิด backend ค้างไว้ด้วย

## ทดลองใช้โปรแกรม

1. เข้าเว็บที่ `http://localhost:5173` แล้วใส่ URL เพื่อสร้างลิงก์สั้นแบบผู้เยี่ยมชมได้ทันที
2. เปิดลิงก์สั้นเพื่อทดสอบการ redirect ไปยัง URL ปลายทาง
3. หากต้องการใช้ dashboard ให้สมัครสมาชิกด้วยอีเมลและรหัสผ่านที่มีตัวพิมพ์เล็ก ตัวพิมพ์ใหญ่ ตัวเลข และอักขระพิเศษ (อย่างน้อย 8 ตัว)
4. เปิด [http://localhost:8025](http://localhost:8025) แล้วกดลิงก์ยืนยันอีเมลที่ Mailpit ได้รับ จากนั้นเข้าสู่ระบบ
5. ใน dashboard ของสมาชิกสามารถดู จัดการ URL และตรวจสอบจำนวนคลิกทั้งหมดของแต่ละ URL ได้

Mailpit เป็นกล่องอีเมลสำหรับ development ภายในเครื่อง ไม่ได้ส่งอีเมลไปยังกล่องจดหมายจริง

## คำสั่งที่ใช้บ่อย

รันคำสั่ง Docker จากโฟลเดอร์หลัก และคำสั่ง npm จาก `ShortURL/`:

| คำสั่ง | ใช้ทำอะไร |
| --- | --- |
| `docker compose up -d` | เริ่ม PostgreSQL, Mailpit และ Redis เบื้องหลัง |
| `docker compose ps` | ตรวจสถานะ containers |
| `docker compose logs -f postgres` | ดู log ฐานข้อมูล (กด `Ctrl+C` เพื่อหยุดดู log) |
| `docker compose logs -f redis` | ดู log Redis |
| `docker compose logs -f rabbitmq` | ดู log RabbitMQ |
| `docker compose down` | หยุดและนำ containers ออก โดยเก็บข้อมูลใน volume ไว้ |
| `docker compose down -v` | ลบ containers และข้อมูลฐานข้อมูลทั้งหมด **ใช้เฉพาะเมื่อต้องการล้างข้อมูลจริง ๆ** |
| `./mvnw test` | รันทดสอบ backend (Windows ใช้ `.\mvnw.cmd test`) |
| `npm run dev` | เริ่ม frontend development server |
| `npm run lint` | ตรวจ lint ของ frontend |
| `npm run build` | ตรวจ TypeScript และสร้าง production bundle ใน `ShortURL/dist` |
| `npm run preview` | ทดลองเปิด production bundle ในเครื่อง หลังจาก build แล้ว |

หยุด backend และ frontend โดยกด `Ctrl+C` ใน Terminal ของแต่ละโปรแกรม ส่วน `docker compose down` ใช้หยุด Docker โดยไม่ลบข้อมูลฐานข้อมูล

## API ที่มีให้

- `GET /api/captcha/challenge` — ขอ CAPTCHA challenge; ใช้ `id` และ proof ตอนสมัครสมาชิกหรือขอรีเซ็ตรหัสผ่าน
- `POST /api/users/register` — สมัครบัญชีด้วย `email`, `password`, `captchaId`, `captchaProof`
- `GET /api/users/verify-email?token=...` — ยืนยันอีเมล; ลิงก์จะถูกส่งไปยัง Mailpit
- `POST /api/users/resend-verification` — ขอส่งอีเมลยืนยันอีกครั้ง
- `POST /api/auth/login`, `POST /api/auth/refresh`, `POST /api/auth/logout` — เข้าสู่ระบบ ต่ออายุ และออกจากระบบ
- `POST /api/auth/forgot-password`, `POST /api/auth/reset-password` — ขอและใช้ลิงก์ตั้งรหัสผ่านใหม่
- `POST /api/urls` — สร้าง URL สั้น ใช้ได้ทั้ง Guest และสมาชิก
- `GET /api/urls`, `GET /api/urls/{id}`, `PUT /api/urls/{id}`, `DELETE /api/urls/{id}` — จัดการ URL ของสมาชิก (ต้องส่ง `Authorization: Bearer <accessToken>`)
- `GET /api/urls/{id}/stats` — ดูจำนวนคลิกทั้งหมดและข้อมูลคลิกรายวัน 30 วันล่าสุดของ URL ของสมาชิก
- `GET /api/urls/analytics?days=30` — ดูยอดคลิกรวม รายการ URL และจำนวนคลิกต่อวันของสมาชิก (ต้องเข้าสู่ระบบ; `days` กำหนดได้ตั้งแต่ 1–90)
- `GET /{shortCode}` — เปลี่ยนเส้นทางไปยัง URL ต้นทางและส่ง click event เข้า RabbitMQ; URL ที่หมดอายุจะตอบ `410 Gone`

การบันทึก click เป็นแบบ asynchronous: redirect ไม่รอ consumer บันทึกข้อมูลลง PostgreSQL ดังนั้นยอดคลิกและ analytics อาจใช้เวลาสั้น ๆ ก่อนอัปเดต หาก RabbitMQ ใช้งานไม่ได้ redirect ยังทำงานต่อ แต่ event นั้นจะไม่ถูกบันทึก ส่วนงานอีเมลจะเข้าคิวหลัง transaction สำเร็จ และ consumer จะส่งอีเมลผ่าน Mailpit

Rate limit เริ่มต้น: Guest สร้างลิงก์ได้ 20 ครั้งต่อ IP ต่อชั่วโมง, Login 10 ครั้งต่อ IP และอีเมลต่อ 15 นาที และคำขอที่ส่งอีเมล (สมัครสมาชิก, ส่งยืนยันซ้ำ, เปลี่ยนอีเมล, ลืมรหัสผ่าน) รวมกัน 5 ครั้งต่อ IP และอีเมลต่อชั่วโมง เกินกำหนดจะได้รับ `429 Too Many Requests`; ปรับค่าได้ด้วย environment variables ด้านล่าง

Redirect ใช้ Cache-Aside โดยเก็บ `url:{shortCode}` ใน Redis และกำหนด TTL ไม่ให้เกินวันหมดอายุของลิงก์ การแก้ไขหรือลบ URL จะล้าง cache หลัง transaction สำเร็จ ทุก redirect ยังคงบันทึก click ลง PostgreSQL หาก Redis ใช้งานไม่ได้ ระบบจะอ่าน URL จากฐานข้อมูลและทำงานต่อได้ โดย rate limiter จะอนุญาตคำขอในช่วงที่ Redis ล่ม

`GET /api/captcha/challenge` ควรตอบ `200` พร้อมข้อมูล challenge เมื่อตรวจสอบการเชื่อมต่อ backend หากตอบ `401` ให้หยุด backend เดิมแล้วเริ่มใหม่ เพื่อให้โหลด security configuration ปัจจุบัน

## การตั้งค่าสำหรับ deployment

ตั้งค่า environment variables ตามความเหมาะสมของระบบ:

| ตัวแปร | ค่าเริ่มต้น / ความหมาย |
| --- | --- |
| `JWT_SECRET` | จำเป็น ต้องเป็น Base64 secret ที่มี entropy อย่างน้อย 256 bits |
| `DATABASE_URL` | `jdbc:postgresql://localhost:5432/shorturl` |
| `DATABASE_USERNAME` / `DATABASE_PASSWORD` | `postgres` / `postgres123` สำหรับ local Compose |
| `SHORTURL_BASE_URL` | `http://localhost:8080`; กำหนด public origin ของ shortener เมื่อ deploy |
| `FRONTEND_URL` | `http://localhost:5173`; ใช้สร้างลิงก์ในอีเมล |
| `MAIL_HOST` / `MAIL_PORT` | `localhost` / `1025` สำหรับ Mailpit |
| `MAIL_FROM` | `noreply@shorturl.local` |
| `REDIS_HOST` / `REDIS_PORT` | `localhost` / `6379` |
| `RABBITMQ_HOST` / `RABBITMQ_PORT` | `localhost` / `5672` |
| `RABBITMQ_USERNAME` / `RABBITMQ_PASSWORD` | `shorturl` / `shorturl123` สำหรับ local Compose; เปลี่ยนก่อน deploy |
| `SHORTURL_CACHE_TTL` | TTL สูงสุดของ short URL cache เช่น `PT1H`; TTL จริงจะสั้นลงหากลิงก์หมดอายุก่อน |
| `GUEST_URL_RATE_LIMIT` / `GUEST_URL_RATE_WINDOW` | `20` ครั้ง / `PT1H` ต่อ IP |
| `LOGIN_RATE_LIMIT` / `LOGIN_RATE_WINDOW` | `10` ครั้ง / `PT15M` ต่อ IP และอีเมล |
| `EMAIL_RATE_LIMIT` / `EMAIL_RATE_WINDOW` | `5` ครั้ง / `PT1H` ต่อ IP และอีเมล สำหรับ endpoint ที่ส่งอีเมล |

ก่อนเปิดให้ใช้งานจริง ต้องใช้ HTTPS, เก็บ `JWT_SECRET` และรหัสฐานข้อมูลใน secret manager, เปลี่ยน credentials เริ่มต้น, ตั้งค่า SMTP และ `FRONTEND_URL` จริง และเพิ่ม monitoring โปรเจกต์ส่ง refresh token ใน JSON และ CAPTCHA challenge เก็บในหน่วยความจำ; การ deploy หลาย instance ต้องเชื่อม Redis/ฐานข้อมูลที่ใช้ร่วมกัน และหากอยู่หลัง reverse proxy ต้องตั้งค่าการส่งต่อ client IP จาก proxy ที่เชื่อถือได้ เพื่อให้ rate limit ตาม IP ถูกต้อง

## ปัญหาที่พบบ่อย

- **Docker สั่งงานไม่ได้:** เปิด Docker Desktop และรอให้สถานะพร้อม จากนั้นตรวจด้วย `docker compose ps`
- **พอร์ต 5432, 8025, 1025, 8080 หรือ 5173 ถูกใช้งาน:** ปิดโปรแกรมที่ใช้พอร์ตนั้น หรือปรับ port mapping/configuration ให้ไม่ชนกัน
- **backend แจ้งว่าไม่มี `JWT_SECRET`:** กำหนดตัวแปรใน Terminal เดียวกับที่ใช้รัน `./mvnw spring-boot:run`
- **backend ต่อฐานข้อมูลไม่ได้:** ตรวจให้ PostgreSQL container ทำงานและ `DATABASE_URL`, username/password ตรงกัน
- **backend ต่อ RabbitMQ ไม่ได้:** ตรวจสถานะ `docker compose ps`, ดู `docker compose logs rabbitmq` และตรวจค่า `RABBITMQ_HOST`, `RABBITMQ_PORT`, username/password
- **schema validation ล้มเหลวเมื่อใช้ฐานข้อมูลเก่า:** หยุด backend สำรองฐานข้อมูล แล้วใช้ migration ที่ยังไม่เคย apply ใน `migrations/` กับฐานข้อมูลเดิมเท่านั้น; ห้าม apply ซ้ำโดยไม่ตรวจสอบ และอย่าลบ volume หากต้องการเก็บข้อมูล
- **หน้าเว็บเปิดได้แต่เรียก API ไม่ได้:** ตรวจว่า backend ยังทำงานและทดสอบ `curl -i http://localhost:8080/api/captcha/challenge`
- **npm แจ้งเวอร์ชัน Node ไม่รองรับ:** ตรวจ `node -v` และติดตั้ง Node.js 22.12 ขึ้นไป
