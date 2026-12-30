# 1.0.5-rc Android Telegram client hardening – isolated source only
Current shipped APK: owner-signed 1.0.4-rc, production package uz.choylashamiz.app, versionCode 5. User reported APK login problems. Parent observed real backend Render PROFILE_ID_TEXT Telegram OIDC rejection twice, the **primary server-side gate** before callback/exchange; backend fix is separate. No claim that these client changes resolve that server rejection, no real-account request or production write performed.

## Verified independent client defects in exact signed-RC source
1. Memory-only verifier expires or is lost if low-RAM Android process/WebView restarts while browser open. The valid incoming custom callback silently returns with no message. Added explicit actionable retry feedback while keeping verifier ephemeral. No secret storage or localStorage used. Duplicate completed code suppressed only in memory; no replay request.
2. Browser launch generic wrapper caught/reported the native ACTION_VIEW failure but returned a fulfilled Promise, leaving handoff pending. Strict native Telegram launch now validates fixed allowed authorize HTTPS URL and propagates failure; controller clears pending state. User can retry without false restart prompt.
3. Shell select() discarded asynchronous authFlow.accept result, producing unhandled rejection when account rendering failed. Now returns the Promise for controller error handling.
4. Login feedback used body toast behind HTML modal top layer, potentially invisible when choosing login method or displaying auth dialog. Dedicated Telegram error handler routes feedback to active auth dialog notice, or opens login screen and shows persistent login-error text.
5. Android manifest and actual JS route both match production custom URI; Capacitor BridgeActivity calls onNewIntent(getIntent()) and AppPlugin notifyListeners(appUrlOpen,...,true) retains initial event. No gratuitous launch-URL duplication or manifest route change.

## Evidence
- Actual RC baseline RED tests: cold callback missing feedback, expiry missing feedback, async shell selection failure unhandled, method modal and auth dialog feedback routing missing. All GREEN after narrow patch. Native launch rejection/retry regression also passes. 11/11 focused Telegram flow and shell tests (5 previous + 6 new).
- Full 26/26 JavaScript tests passed, no failures/skips. TypeScript/web asset build passed twice; default build handoff OFF, owner-specific ANDROID_TELEGRAM_HANDOFF=1 build exchange path ON; QA fixture not included in either.
- Prior release native JVM 15/15 and release lint/assemble for shipped 1.0.4-rc; no new native Java change or new Gradle APK build in this source-only candidate. Real provider/Android browser callback still needs device test.
- Future build candidate versionCode 6 / versionName 1.0.5-rc; production application ID unchanged. Existing signed APK unchanged. No private key touched.

Recommended next: verify backend PROFILE_ID_TEXT fix/CI/deploy and owner retries current APK first. If browser callback still never opens app or account selection fails, capture exact stage/error (do not send codes/verifier/tokens). If browser redirect blocked, backend user-gesture landing with fixed native URI can be investigated separately. Rebuild/sign this narrowly tested client patch only if needed.
