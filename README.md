<p align="center">
  <a href="https://task-centr-backend.onrender.com/app/">
    <picture>
      <source media="(max-width: 600px)" srcset="./docs/art/choy-mobile.svg">
      <img src="./docs/art/choy.svg" width="100%" alt="Choylashamiz — bir piyola choy ustida. Vazifalar, sprintlar va jamoa suhbati.">
    </picture>
  </a>
</p>

<p align="center">
  <strong><a href="https://task-centr-backend.onrender.com/app/">Ilovani ochish</a></strong> &nbsp; · &nbsp;
  <a href="#lokal-ishga-tushirish">Ishga tushirish</a> &nbsp; · &nbsp;
  <a href="./docs/openapi.json">OpenAPI</a> &nbsp; · &nbsp;
  <a href="./docs/PROJECT_MAP.md">Kod xaritasi</a>
</p>

**Choylashamiz** — jamoalar uchun o‘zbek tilidagi ish maydoni. Brauzerda vazifa oching, mas’ulni belgilang va muddat qo‘ying. Telegram Mini App’da o‘sha vazifani topib, izoh yoki fayl qo‘shing.

## Vazifa qanday bajariladi?

Masalan, jamoa Telegram orqali kirishni qo‘shmoqchi. Dasturchi vazifani **Reja**dan **Jarayonda** ustuniga olib o‘tadi. Sinovchi natijani izohda qoldiradi. Tekshiruvdan so‘ng vazifa **Tayyor** ustuniga o‘tadi.

![Kanban namunasi — Telegram orqali kirish vazifasi uch bosqichdan o‘tadi](./docs/art/kanban.svg)

| Jamoaga nima kerak? | Qayerdan boshlash mumkin? |
| --- | --- |
| Ishni taqsimlash | Ish maydoniga a’zolarni taklif qiling. Vazifani mas’ulga biriktirib, yorliq va ustuvorlikni tanlang. |
| Sprintni rejalash | Vazifalarni sprintga jamlang. Bog‘liqliklar va muddatlarni tekshiring. |
| Qarorni saqlash | Vazifaga oid muhokamani izohlarda, umumiy suhbatni jamoa chatida olib boring. |
| Hisobga qaytish | Gmail yoki Telegramni ulang. Yangi qurilmada tasdiqlashdan o‘ting va faol sessiyalarni boshqaring. |

## Lokal ishga tushirish

**Java 17**, Git va PostgreSQL kerak. Quyidagi Bash buyruqlari PostgreSQL 16 ni Docker Compose orqali ishga tushiradi. Mavjud mahalliy bazadan foydalansangiz, Compose qadamini o‘tkazib yuboring va ulanish parametrlarini [.env.example](./.env.example) asosida sozlang.

```bash
git clone https://github.com/otabek-4662/task_centr_backend.git
cd task_centr_backend
docker compose up -d --wait postgres

export JWT_SECRET="$(openssl rand -hex 48)"
export AUTH_GMAIL_SECRET="$(openssl rand -base64 32)"
export APP_SEED_ENABLED=false
export TELEGRAM_BOT_ENABLED=false
export TELEGRAM_DEADLINE_REMINDERS_ENABLED=false
sh mvnw spring-boot:run -Dspring-boot.run.profiles=dev
```

Dastlabki ishga tushishda Flyway bazani tayyorlaydi. [Ilovani](http://localhost:8080/app/) yoki [lokal Swagger UI](http://localhost:8080/swagger) sahifasini oching. Server tayyorligini [readiness](http://localhost:8080/actuator/health/readiness) orqali tekshiring.

<details>
<summary><strong>Windows PowerShell va IntelliJ IDEA</strong></summary>

JDK 17 va Docker Desktop o‘rnatilgan bo‘lsa, repo ildizida bajaring.

```powershell
docker compose up -d --wait postgres
function New-ChoylashamizKey([int]$Size) {
    $bytes = New-Object byte[] $Size
    $rng = [System.Security.Cryptography.RandomNumberGenerator]::Create()
    try { $rng.GetBytes($bytes) } finally { $rng.Dispose() }
    [Convert]::ToBase64String($bytes)
}
$env:JWT_SECRET = New-ChoylashamizKey 48
$env:AUTH_GMAIL_SECRET = New-ChoylashamizKey 32
$env:APP_SEED_ENABLED = "false"
$env:TELEGRAM_BOT_ENABLED = "false"
$env:TELEGRAM_DEADLINE_REMINDERS_ENABLED = "false"
.\mvnw.cmd spring-boot:run "-Dspring-boot.run.profiles=dev"
```

IntelliJ IDEA’da `pom.xml`ni Maven loyihasi sifatida oching. `BackendApplication` uchun JDK 17 va `dev` profilini tanlang. Muhit qiymatlarini Run Configuration’da yoki mahalliy `.env` faylida belgilang.

</details>

<details>
<summary><strong>Baza, kalitlar va tashqi xizmatlar</strong></summary>

- Standart lokal ulanish manzili `jdbc:postgresql://localhost:5432/taskcenter`. Boshqa baza uchun `SPRING_DATASOURCE_URL`, `SPRING_DATASOURCE_USERNAME` va `SPRING_DATASOURCE_PASSWORD`ni sozlang.
- Yuqoridagi kalitlar vaqtinchalik. Qayta ishga tushirish orasida sessiya va tasdiqlash so‘rovlarini saqlash uchun bir xil kalitlardan foydalaning. `AUTH_GMAIL_SECRET` Base64 shaklidagi 32 tasodifiy baytdan iborat. Maxfiy qiymatlarni Git’ga qo‘shmang.
- Oddiy login va parolni mahalliy sinash uchun bot va email xizmati shart emas. Gmail orqali haqiqiy xat yuborish uchun email provayderini, Telegram uchun bot va tegishli qaytish manzillarini sozlang. [Muhit o‘zgaruvchilari](./.env.example) va [xavfsizlik siyosati](./SECURITY.md) bilan tanishing.
- Docker orqali ikkala servisni ham ishga tushirish uchun lokal ilovani to‘xtatib, `docker compose up -d --build` buyrug‘ini bajaring. Konteynerga uzatiladigan qiymatlar [docker-compose.yml](./docker-compose.yml)da ko‘rsatilgan. Lokal Compose sozlamalari faqat ishlab chiqish uchun.

</details>

## API bilan ishlash

Backend **Java 17** va **Spring Boot** asosida qurilgan. Spring Security kirishni boshqaradi. PostgreSQL ma’lumotlarni saqlaydi, Flyway sxema o‘zgarishlarini qo‘llaydi. WebSocket va STOMP orqali jamoaga yangilanishlar yetkaziladi.

| Amal | So‘rov | Mijoz nima qiladi? |
| --- | --- | --- |
| Hisob ochish | `POST /api/v2/auth/register` | `name`, `password` va kerak bo‘lsa `inviteToken` yuboradi. Sessiya `data` ichida keladi. |
| Kirish | `POST /api/v2/auth/login` | `data.session` yoki `data.nextAction`ni tekshiradi. |
| Telegram Mini App | `POST /api/v2/auth/telegram/mini-app` | Telegram bergan asl `initData`ni yuboradi. |
| Profilni olish | `GET /api/me` | `Authorization: Bearer <token>` sarlavhasini qo‘shadi. |
| Ish maydonlari | `GET /api/workspaces` | Sahifalangan natijani `data.content`dan o‘qiydi. |

Login va parol bilan ochilgan yangi hisobda 24 soatlik sinov bor. Davom etish uchun Gmail yoki Telegramni tasdiqlash kerak. Kirishda `VERIFY_DEVICE` yoki `VERIFY_CHANNEL` kelsa, mijoz avval tasdiqlash bosqichini yakunlaydi.

<details>
<summary><strong>Mahalliy API’ga birinchi so‘rov</strong></summary>

Quyidagi misol lokal bazada sinov hisobi yaratadi. Har takrorlashda yangi login tanlang. Javobdagi tokenlarni ulashmang.

```bash
curl -i http://localhost:8080/api/v2/auth/register \
  -H 'Content-Type: application/json' \
  -d '{"name":"sinovchi01","password":"Mahalliy7Sinov"}'
```

Kirishni tekshirish uchun shu JSON’ni `POST /api/v2/auth/login` manziliga yuboring. Amaldagi so‘rov va javob sxemalari [OpenAPI faylida](./docs/openapi.json) berilgan.

</details>

## Kod va sinovlar

[Mahsulot](./PRODUCT.md) · [Dizayn](./DESIGN.md) · [Controller va servislar](./src/main/java/com/taskcenter) · [Mini App](./src/main/resources/static/app) · [Migratsiyalar](./src/main/resources/db/migration) · [Testlar](./src/test/java/com/taskcenter)

```bash
# /app/ sahifasi va statik resurslar
sh mvnw test -Dtest=AppWebAccessTest

# To‘liq tekshiruv uchun Docker ishlayotgan bo‘lishi kerak
sh mvnw -B clean verify

# Lokal JAR yig‘ish
sh mvnw package -DskipTests
```

[GitHub Actions](https://github.com/otabek-4662/task_centr_backend/actions/workflows/ci.yml) testlarni bajaradi va OpenAPI mosligini tekshiradi. Docker API versiyasi bo‘yicha xato chiqsa, [CI sozlamalarini](./.github/workflows/ci.yml) solishtiring. Port band bo‘lsa, `PORT` qiymatini o‘zgartiring. Baza tayyor bo‘lmasa, `docker compose ps` va `docker compose logs postgres` orqali holatni tekshiring.

---

[Otabek Sotimov](https://github.com/otabek-4662) · [Loyiha xaritasi](./docs/PROJECT_MAP.md) · [Avvalgi API va o‘rnatish qo‘llanmasi](https://github.com/otabek-4662/task_centr_backend/blob/ad7458da76cb5a06535167dc348d95415de23693/README.md)
