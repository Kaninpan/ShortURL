# ShortURL

ระบบย่อ URL ที่ประกอบด้วย backend ด้วย Spring Boot, frontend ด้วย React และฐานข้อมูล PostgreSQL

**ภาษา:** ไทย | [English](README.en.md)

## ความสามารถ

- ย่อ URL ได้โดยไม่ต้องสมัครสมาชิก และกำหนดรหัสย่อหรือวันหมดอายุได้
- สมัครสมาชิก ยืนยันอีเมล เข้าสู่ระบบ และจัดการบัญชี
- สมาชิกดู แก้ไข และลบ URL ของตนเอง รวมถึงดูจำนวนคลิกของแต่ละลิงก์ได้
- มี CAPTCHA แบบ proof-of-work ที่โฮสต์ในแอปเอง ไม่ต้องใช้บริการ CAPTCHA ภายนอก

## สิ่งที่ต้องติดตั้ง

1. **Git** สำหรับดาวน์โหลดซอร์สโค้ด: [git-scm.com](https://git-scm.com/downloads)
2. **Docker Desktop** (รวม Docker Compose) สำหรับ PostgreSQL และ Mailpit: [docker.com/products/docker-desktop](https://www.docker.com/products/docker-desktop/)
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

แอปทำงานเป็น 3 ส่วน: PostgreSQL และ Mailpit ใน Docker, backend ที่ `localhost:8080` และ frontend ที่ `localhost:5173` แนะนำให้เปิด Terminal 3 หน้าต่าง โดยใช้โฟลเดอร์โปรเจกต์หลักเป็นจุดเริ่มต้น

### 1. เริ่มฐานข้อมูลและบริการอีเมล

ใน Terminal หน้าต่างแรก:

```bash
docker compose up -d
docker compose ps
```

คำสั่งนี้เริ่ม PostgreSQL บนพอร์ต `5432` และ Mailpit บนพอร์ต `1025` (SMTP) กับ `8025` (หน้าอ่านอีเมล) ตรวจสถานะให้บริการขึ้นเป็น `Up` หรือ `running` ก่อนทำขั้นตอนถัดไป เปิด [http://localhost:8025](http://localhost:8025) เพื่อดูอีเมลยืนยันบัญชีและรีเซ็ตรหัสผ่านระหว่างพัฒนา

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
| `docker compose up -d` | เริ่ม PostgreSQL และ Mailpit เบื้องหลัง |
| `docker compose ps` | ตรวจสถานะ containers |
| `docker compose logs -f postgres` | ดู log ฐานข้อมูล (กด `Ctrl+C` เพื่อหยุดดู log) |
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
- `GET /api/urls/{id}/stats` — ดูจำนวนคลิกทั้งหมดของ URL ของสมาชิก
- `GET /{shortCode}` — เปลี่ยนเส้นทางไปยัง URL ต้นทางและบันทึกคลิก; URL ที่หมดอายุจะตอบ `410 Gone`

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

ก่อนเปิดให้ใช้งานจริง ต้องใช้ HTTPS, เก็บ `JWT_SECRET` และรหัสฐานข้อมูลใน secret manager, เปลี่ยน credentials เริ่มต้น, ตั้งค่า SMTP และ `FRONTEND_URL` จริง และเพิ่มมาตรการ rate limiting/monitoring โปรเจกต์ส่ง refresh token ใน JSON และ CAPTCHA challenge เก็บในหน่วยความจำ; การ deploy หลาย instance ต้องออกแบบ shared storage หรือ sticky routing ให้เหมาะสม

## ปัญหาที่พบบ่อย

- **Docker สั่งงานไม่ได้:** เปิด Docker Desktop และรอให้สถานะพร้อม จากนั้นตรวจด้วย `docker compose ps`
- **พอร์ต 5432, 8025, 1025, 8080 หรือ 5173 ถูกใช้งาน:** ปิดโปรแกรมที่ใช้พอร์ตนั้น หรือปรับ port mapping/configuration ให้ไม่ชนกัน
- **backend แจ้งว่าไม่มี `JWT_SECRET`:** กำหนดตัวแปรใน Terminal เดียวกับที่ใช้รัน `./mvnw spring-boot:run`
- **backend ต่อฐานข้อมูลไม่ได้:** ตรวจให้ PostgreSQL container ทำงานและ `DATABASE_URL`, username/password ตรงกัน
- **schema validation ล้มเหลวเมื่อใช้ฐานข้อมูลเก่า:** หยุด backend สำรองฐานข้อมูล แล้วใช้ migration ที่ยังไม่เคย apply ใน `migrations/` กับฐานข้อมูลเดิมเท่านั้น; ห้าม apply ซ้ำโดยไม่ตรวจสอบ และอย่าลบ volume หากต้องการเก็บข้อมูล
- **หน้าเว็บเปิดได้แต่เรียก API ไม่ได้:** ตรวจว่า backend ยังทำงานและทดสอบ `curl -i http://localhost:8080/api/captcha/challenge`
- **npm แจ้งเวอร์ชัน Node ไม่รองรับ:** ตรวจ `node -v` และติดตั้ง Node.js 22.12 ขึ้นไป
