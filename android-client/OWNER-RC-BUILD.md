# CHOYLASHAMIZ 1.0.4-rc owner-only release candidate
VersionCode 5 / versionName 1.0.4-rc; release package uz.choylashamiz.app. Prior source and QA APK preserved. Base web assets pinned dd5c2641; shared UI/statistics/attachment/Telegram validation overlays maintained. Backend 45643ee reported live; CI #99/#100 and malformed exchange HTTP 400 separately verified by parent. This version intentionally enables native Telegram handoff for **owner device validation only**, not public release. No real login tested or external messages sent.
Build profile:
```
npm ci --ignore-scripts
npm test
ANDROID_TELEGRAM_HANDOFF=1 npm run sync
cd android
env -u CHOY_KEYSTORE -u CHOY_STORE_PASSWORD -u CHOY_KEY_ALIAS -u CHOY_KEY_PASSWORD ./gradlew :app:testReleaseUnitTest :app:assembleRelease
```
Expected output app-release-unsigned.apk; do not install unsigned and do not publish. Owner key approval and actual device testing separate. Default builds without the environment flag still disable native handoff. JS 20/20, TypeScript/web build and sync passed; emitted RC mobile bundle has native exchange route and no QA fixture marker. Native Gradle build ongoing. Signing key and passwords never included in archive.
