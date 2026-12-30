# Android release upgrade and provenance gate

## Existing 1.0.4-rc signed installation

The production package is `uz.choylashamiz.app`. The prior owner certificate SHA-256 (public fingerprint) is `24:CB:48:CD:E1:31:9C:40:1A:13:65:B4:00:76:64:9E:DB:9D:76:53:4C:22:63:90:F3:60:1E:69:91:EF:89:40`. A new APK must use that same certificate and a higher versionCode than the installed version (1.0.4-rc = 5). Do not delete the existing signed app for an in-place update. Before installing, verify user-visible workspaces and tasks are synchronized, retain local files/exported drafts, and confirm access to the account. Open the verified signed APK and select **Update**. Test version and account/workspace continuity; login, Telegram/Gmail callbacks, files and notification behavior before deleting the older installer. If Android reports signature mismatch or downgrade, stop; never create another release key to force it.

## Old 1.0.2 debug installation

1.0.2 uses the production package ID but a different debug certificate. Android cannot accept the owner-signed APK as an in-place update. First verify server-synced tasks via the trusted site, export/copy important local-only files and save drafts manually. Confirm working credentials and Telegram/Gmail access. Uninstall **only** the old debug CHOYLASHAMIZ when data is secured; this removes the app's private data, including unsynced drafts, settings and session. Then install the verified owner-signed APK and sign in again. Do not uninstall the separate side-by-side QA package. If data is not verifiably synchronized or exported, pause rather than uninstall. Public distribution should contain only owner-signed APKs, and parallel QA uses the `.qa` package suffix.

## Provenance deliverable

After source archive and APK are finalized, generate a sidecar JSON with `node scripts/release-manifest.mjs APK SOURCE_ZIP ANDROID_BUILD_TOOLS_DIR BACKEND_CONTRACT_SHA`. The script uses `apksigner verify --print-certs`, `aapt dump badging`, `zipalign -c -P 16 4`, SHA-256 of the exact source archive & APK, pinned web revision, and the embedded build-profile manifest. No private key, password, bearer token or user account data is inspected or written. `BACKEND_CONTRACT_SHA` must come from the backend revision actually used for the contract tests; the script cannot independently establish that. It refuses QA, debug builds, wrong signer, incorrect package, invalid signing, or wrong embedded web pin. Record the local JS/JVM/browser evidence separately and re-check app links/real-device upgrade/authentication. A signed file alone is not proof of these gates.

Do not publish or deploy. Device-only acceptance remains pending until it is actually performed.
