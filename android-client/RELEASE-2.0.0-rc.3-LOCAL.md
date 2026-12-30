# CHOYLASHAMIZ Android 2.0.0-rc.3

Application ID `uz.choylashamiz.app`, versionCode `12`. The V2 build uses the independent Telegram attempt flow by default. The embedded web snapshot remains pinned in `upstream-v2.json`. The RC.3 backend adds V83 plus the attempt creation, redemption, cancellation, and code-free browser return endpoints. Deploy and verify the exact compatible backend revision before the signed-device test.

## Build and verify

Set `CHOY_RC3_BACKEND_REVISION` to the full compatible backend commit, then use the existing Android SDK and JDK 21.

```sh
npm ci
npm test
npm run test:ui
npm run sync
cd android
./gradlew :app:testReleaseUnitTest :app:lintRelease :app:assembleRelease
```

For the owner-signed build, provide the existing key through `CHOY_KEYSTORE`, `CHOY_STORE_PASSWORD`, `CHOY_KEY_ALIAS` and `CHOY_KEY_PASSWORD` in the build environment. Run `scripts/release-manifest.mjs` from the Android source root with the APK, source ZIP, Android build-tools directory, full backend commit and full Android source commit. It checks the approved certificate, v2/v3 signatures, APK alignment, version and pinned revisions.

Physical gate on the signed build includes provider approval through Chrome and Yandex, manual launcher return, verified App Link return, process recreation, cancel/timeout, one- and multi-account selection, device verification and signed-to-signed update.
