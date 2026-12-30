# CHOYLASHAMIZ Android 2.0.0-rc.1
2026-12-25, Toshkent. Sinov nomzodi; production reliz emas.

## Qilingan o‘zgarishlar
- 1.0.8-rc source archive SHA-256 tekshirildi. Yangi veb manba 985301c350a3621f1d99933f4aaba8c5f3bad690, exact file SHA-256 pin bilan; CI #111 avval tasdiqlangan. Avvalgi v1 source alohida saqlangan. Paket uz.choylashamiz.app, versionCode 10, versionName 2.0.0-rc.1, min 24 / target 36.
- Muloqot: umumiy, shaxsiy, jamoa, guruh, draft, xabarlar tarixini saqlash, o‘qilganlar, filtrlar, moderatsiya; web snapshotdagi amaldagi qoidalar. Android Back avval roomdan ro‘yxatga, keyin doskaga.
- Profil: mavjud shaxsiy profil va xavfsizlik sozlamalari, bio va status, maxfiylik, real server XP/yutuqlar/do‘kon. Profile deep link cold-start/repeated callback deduplication; arbitrary profile HTTPS links copy fallback, existing safe browser-launch allowlist unchanged.
- 4 kundalik tab (Doska, Vazifalarim, Muloqot, Profil) + Ko‘proq (Analitika, Sprintlar, Jamoa, huquq bo‘lsa Admin). Menyu Android Back bilan yopiladi, secondary active indication saqlanadi; 360pxda har tab >=48px.
- Native session, Telegram/Gmail handoff, existing SAF task attachments, PDF/CSV, and new chat attachments: 32 KiB streaming, 10 MiB limit, native server receipt validation, scoped cancellation, no automatic duplicate upload. Unicode and space filenames safely encoded for authenticated chat-download paths. Network and app-state reconnect guard.
- Low-memory mode without Sakura GPU scene (static poster) and cinematic scene on high-capacity device at user motion preference. PixiJS and Liquid Glass not integrated. Optional bot configuration no longer delays native board startup.

## Verification (mock/evidence scope)
- Node tests: 57, 0 failed (44 existing + new v2 tests); TypeScript compile.
- Actual QA WebView asset bundle in Chromium, disposable API/STOMP fixtures, no production writes: Muloqot 18, profile 13 + More 1 + profile link 1, Sakura 5, mobile login/Gmail/Telegram device verification/board/retry/tasks/chat-offline/themes 10; total 48 browser scenarios. Profile layouts: 15 viewport/theme combinations. Browser fixture mock routes distinguish from real native WebView or phone.
- QA fixture mobile bridge script replacement was removed in V2 dedicated fixtures: actual QA bridge executes. Added canonical V2 mock endpoints in native journey.
- Verified red→green: navigation active state, profile link copy and startup optional config. Added direct checks for precise chat receipt/paths, native Back, transfer scope and cold app links.
- Native Java test XML: 19 tests, 0 failures or errors, includes Unicode/encoded path exclusions and transport policy; real SAF provider not available.
- Render read-only check: production LIVE e609433 (PR #10); required test backend 985301c PR #11 CI #111 green, not deployed. No push/deploy.
- Old baseline remote source unchanged. Source contains test fixtures only, no live accounts, keys, or credential files.

## Strict release gates
Do not install candidate over a working production APK until required backend is approved and compatible; finish privacy/rollback and maintenance decision from PR #11. Validate physical Redmi signed->signed upgrade, Telegram single/multi/cancel/expiry/process death, native SAF (1/5/10 MiB and interruption), Gboard/IME, realtime two clients, startup/actual GPU performance, offline recovery and OS background notifications. Background push is not claimed implemented/verified; current notifications use existing server/app mechanisms. Task XP remains intentionally disabled until unified transactional backend completion event is implemented; admin XP rules/catalog require configuration.
