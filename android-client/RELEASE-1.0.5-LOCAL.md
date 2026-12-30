# CHOYLASHAMIZ 1.0.5-rc · local integrated release candidate
Package uz.choylashamiz.app; versionCode 6; API 24–36; embedded web dd5c2641; runtime contract checked from backend 1a21e17cbfd18dee6046e1ead142af546cac4e2f. The Android-only overlays do not change server, browser or Telegram Mini App sources.
 
- Native file transfer uses bounded 32 KiB streaming and a temporary private stage. The file bridge transports metadata/progress, not Base64 payloads. One safe GET retry after coordinated 401 refresh; uploads are not blindly retried. SAF save failures attempt incomplete output cleanup, but some document providers may refuse.
- Statistics render independently, provide scoped retry and ignore previous workspace responses. Kanban reconciles keyed nodes; initial rendering still creates all cards.
- Startup defers inactive optional theme resources and uses larger touch targets, retaining theme switching and the shared login path.
- Existing RC5 Telegram handoff feedback and one-time exchange retained. Process death requires an explicit retry; no persistent verifier was introduced.
- No push, deploy or paid tools. Backend OpenAPI documentation candidate is delivered separately; production unchanged. Native Android/Compose migration can reuse the transport boundaries.
 
Build (free local tooling, JDK 21, pinned Gradle, Android SDK 36):
```sh
npm ci
npm test
ANDROID_TELEGRAM_HANDOFF=1 npm run sync
cd android
./gradlew :app:testReleaseUnitTest :app:lintRelease :app:assembleRelease
```
Sign only using the existing owner release key, never a new key. Never include secrets in the source archive.
 
Browser fixtures verify local mocked flows, not real Android WebView/Telegram/Gmail. Owner Redmi device gates: update from signed 1.0.4, Telegram browser callback + account selection and expiry/restart, file SHA256/cancel/provider/process death, accessibility and actual performance. Debug-signed prior app cannot be upgraded in-place by a differently signed release; preserve unsynced data before uninstall.
