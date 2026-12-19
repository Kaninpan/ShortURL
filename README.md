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

เว็บย่อ URL ที่สร้างลิงก์ได้โดยไม่ต้องสมัครสมาชิก หรือสมัครเพื่อจัดการลิงก์และดูสถิติการคลิก

**ภาษา:** ไทย | [English](README.en.md)

## เริ่มใช้งาน

### ติดตั้งโปรแกรมที่ต้องใช้

ติดตั้ง [Git](https://git-scm.com/downloads), [Docker Desktop](https://www.docker.com/products/docker-desktop/), [Java 21](https://adoptium.net/temurin/releases/?version=21) และ [Node.js 22.12 ขึ้นไป](https://nodejs.org/en/download) ก่อนเริ่มใช้งาน เปิด Docker Desktop ค้างไว้

### ดาวน์โหลดโปรเจกต์

เปิด Terminal แล้วรัน:

```bash
git clone https://github.com/Kaninpan/ShortURL.git
cd ShortURL
```

### เปิดระบบ

เปิด Terminal 3 หน้าต่าง โดยเริ่มจากโฟลเดอร์หลักของโปรเจกต์ (โฟลเดอร์ที่มี `docker-compose.yml`)

**หน้าต่างที่ 1 — ฐานข้อมูลและบริการที่จำเป็น**

```bash
docker compose up -d
docker compose ps
```

รอให้บริการแสดงสถานะ `Up` หรือ `running`

**หน้าต่างที่ 2 — Backend**

Windows ใช้ PowerShell:

```powershell
$env:JWT_SECRET = node -e "process.stdout.write(require('crypto').randomBytes(32).toString('base64'))"
.\mvnw.cmd spring-boot:run
```

macOS ใช้ Terminal:

```bash
export JWT_SECRET="$(node -e "process.stdout.write(require('crypto').randomBytes(32).toString('base64'))")"
./mvnw spring-boot:run
```

คำสั่งจะสร้าง secret ให้โดยใช้ Node.js ค่า secret ใช้ใน Terminal นี้ หากสร้างค่าใหม่เมื่อเริ่ม backend อีกครั้ง ผู้ใช้อาจต้องเข้าสู่ระบบใหม่ ครั้งแรก Maven จะดาวน์โหลดไฟล์ที่จำเป็น อาจใช้เวลาสักครู่

**หน้าต่างที่ 3 — Frontend**

```bash
cd ShortURL
npm ci
npm run dev
```

เปิด [http://localhost:5173](http://localhost:5173) โดยเปิด Terminal ของทั้งสามหน้าต่างค้างไว้

## ทดลองใช้

- ใส่ URL เพื่อสร้างลิงก์สั้นได้ทันที
- หากต้องการใช้ dashboard ให้สมัครสมาชิก แล้วเปิด [http://localhost:8025](http://localhost:8025) เพื่อกดลิงก์ยืนยันอีเมล
- Mailpit ที่พอร์ต `8025` ใช้ดูอีเมลทดสอบในเครื่อง ไม่ได้ส่งอีเมลจริง
- RabbitMQ เปิดดูได้ที่ [http://localhost:15672](http://localhost:15672) ใช้ `shorturl` / `shorturl123` (สำหรับ local เท่านั้น)
- Redis ทำงานเบื้องหลัง ช่วย cache ลิงก์และจำกัดจำนวนคำขอ ไม่ต้องตั้งค่าหรือเปิดใช้งานเอง

## เข้าไปดู Redis

เปิด Terminal ที่โฟลเดอร์หลักของโปรเจกต์ แล้วเข้า Redis CLI:

```bash
docker compose exec redis redis-cli
```

ลองใช้คำสั่งเหล่านี้:

```text
PING
SCAN 0 MATCH "url:*" COUNT 100
GET "url:{รหัสย่อ}"
TTL "url:{รหัสย่อ}"
```

`PING` ควรได้คำตอบ `PONG` ส่วน `SCAN` ใช้ดู key ที่ cache ไว้ key จะมีรูปแบบ `url:{รหัสย่อ}` โดยข้อมูลจะเข้า Redis หลังจากเปิดลิงก์สั้นครั้งแรก ค่า `GET` ถูกเก็บในรูปแบบภายในของแอป ไม่ใช่ URL ที่อ่านได้ตรง ๆ พิมพ์ `exit` เพื่อออก

## หยุดหรือเริ่มใหม่

กด `Ctrl+C` ใน Terminal ของ backend และ frontend เพื่อหยุดโปรแกรม ส่วน Docker หยุดโดยไม่ลบข้อมูลได้ด้วย:

```bash
docker compose down
```

ครั้งต่อไปเริ่ม Docker ใหม่ด้วย `docker compose up -d` แล้วเปิด backend และ frontend ตามขั้นตอนเดิม อย่าใช้ `docker compose down -v` หากต้องการเก็บข้อมูล เพราะคำสั่งนี้ลบฐานข้อมูลด้วย

## แก้ปัญหาเบื้องต้น

- Docker ใช้งานไม่ได้: เปิด Docker Desktop แล้วลอง `docker compose ps`
- backend แจ้งว่าไม่มี `JWT_SECRET`: ตั้งค่าตัวแปรใน Terminal เดียวกับที่ใช้เปิด backend
- เว็บเปิดได้แต่ใช้งานไม่ได้: ตรวจว่า backend และ Docker ยังทำงานอยู่
- พอร์ตชนกัน: ตรวจพอร์ต `5432`, `8025`, `8080` และ `5173`
- Node.js ใช้งานไม่ได้: ต้องเป็นเวอร์ชัน 22.12 ขึ้นไป

ก่อนนำขึ้นใช้งานจริง ควรตั้ง HTTPS เปลี่ยนรหัสผ่านเริ่มต้น และกำหนด secret กับอีเมลให้เหมาะกับระบบ
