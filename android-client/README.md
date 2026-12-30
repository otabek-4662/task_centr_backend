# CHOYLASHAMIZ Android · 2.0.0-rc.4


Piyola loading, lokal ish maydoni interfeysi, Kanban, vazifalar, chat va mavjud mavzular bilan Android ilova. Production serverga ulanish faqat amaldagi REST va STOMP kontraktlari orqali. Android 7.0 (API 24) va yangiroq, yangilangan Android System WebView tavsiya qilinadi. `applicationId` — `uz.choylashamiz.app`.

Manba shu repodagi `android-client/` katalogida. Build buyruqlarini shu katalogdan ishlating. Brauzer testlari uchun `CHOY_WEB_ROOT=../src/main/resources/static/app npm run test:ui` ishlatish mumkin. Ichki UI snapshot manbasi va xeshlari `upstream-v2.json`da saqlanadi.

## Yig‘ish

Node.js 24, JDK 21, SDK 36 va Android Build Tools 35.0.0 kerak.

```bash
npm ci
npm test
npm run sync
cd android
./gradlew :app:testDebugUnitTest :app:assembleDebug :app:bundleRelease :app:assembleRelease
```

Windows uchun `gradlew.bat`. Debug APK `android/app/build/outputs/apk/debug/app-debug.apk` da. Androidga yuklab, faylni oching va o‘rnatishni tasdiqlang. USB debugging ruxsatli bo‘lsa, `adb install -r android/app/build/outputs/apk/debug/app-debug.apk` dan foydalaning.

## Sinovlar

```bash
npx --no-install playwright install chromium --only-shell
npm run test:ui
```

UI sinovlarida alohida localhost va uydirma foydalanuvchi ishlatiladi. SHA mahkamlangan frontendni `scripts/snapshot.mjs` bilan yangilang. Audit, performance va bajarilgan sinovlar `docs/` ichida. Telegram patchi `backend-proposal/` ichida.

## Reliz

Release sozlamasida standart holatda unsigned APK va AAB yig‘iladi. Egasi ruxsat bergan release kaliti uchun `CHOY_KEYSTORE`, `CHOY_STORE_PASSWORD`, `CHOY_KEY_ALIAS`, `CHOY_KEY_PASSWORD` ni jarayon muhitidan uzating. Kalit va parollar arxiv va Git tarkibiga kirmaydi. Yangi versionCode uchun `android/app/build.gradle` ni yangilang. Telegram Android OIDC handoff faqat server patchi sinovdan o‘tgach yoqiladi.

Sinov ilovasini alohida o‘rnatish: `./gradlew -PchoyQaSideBySide :app:assembleDebug`. Paket `uz.choylashamiz.app.qa`, nomi `CHOYLASHAMIZ QA`; haqiqiy app links va Telegram custom scheme QA paketi uchun bevosita ro‘yxatdan o‘tmaydi. Bu real release emas.

## Oldingi relizlar

1.0.5-rc source-only client feedback hardening candidate: package unchanged uz.choylashamiz.app, versionCode 6. No rebuild or signing yet. Existing 1.0.4-rc remains the device test until backend gate is resolved and actual need for new client build established.


1.0.6-rc local safety update: task form metadata and draft guards, IME Enter guard. See RELEASE-1.0.6-LOCAL.md.

1.0.7-rc preserves the existing completed sprint during a task edit (see RELEASE-1.0.7-LOCAL.md).

1.0.8-rc follows the Dec 25 Kanban/profile and backend remediation plan. The upstream pin is unchanged; the verified reproducible post-build repairs are in scripts/kanban-stability-repair.mjs and scripts/profile-ui-repair.mjs. Backend candidate is tested locally but production deployment is pending owner approval. See RELEASE-1.0.8-LOCAL.md.

## Android 2.0.0-rc.1 (candidate, code 10)

Canonical web assets are pinned and individually SHA-256 checked in
`upstream-v2.json` at backend test commit
`985301c350a3621f1d99933f4aaba8c5f3bad690` (CI #111).
`npm run build` builds V2, not the experimental PixiJS or rejected glass concept.
The separate older snapshot and `npm run build:legacy` remain for source comparison.
Native auth, Telegram handoff, network/session, task/CSV/PDF SAF paths are retained;
V2 adapts the canonical server-rendered client and adds native chat file receipts,
signed-in profile links, startup link deduplication, Android Back, and four daily
tabs plus More. Low-RAM devices use a static seasonal tree.

```sh
npm ci
npm test
ANDROID_TELEGRAM_HANDOFF=1 npm run sync
cd android
./gradlew :app:testReleaseUnitTest :app:assembleRelease :app:lintRelease
```

For isolated local browser QA, run `node scripts/build-v2.mjs --qa`,
then `npm run test:ui` (requires installed Chromium or CHROME env variable).
The bundled fixture suites use `APK_PUBLIC=$PWD/www-qa` and
`SORTABLE_JS=$PWD/node_modules/sortablejs/Sortable.min.js`:
`node tests/v2-fixtures/chat.mjs`, `profile.mjs`, `sakura.mjs`.
The QA bridge uses disposable route fixtures and never calls production;
production builds have no fixture session or external scripts. Do not run
the QA asset directory in parallel with a second build that cleans it.

**Release gate**: Render currently serves the older backend e609433.
The candidate's new chat rooms/profile/XP APIs require the compatible deployed
backend. Do not install over a working production copy before deployment approval
and actual Redmi acceptance. Sign only with the established owner signing key.
No production credentials or keystore are in this source. The app's genuine
physical-device Telegram/Gmail flow, file transfer and process recovery, X/Y keyboard
behavior, GPU measurements, and background OS notifications require separate testing.
