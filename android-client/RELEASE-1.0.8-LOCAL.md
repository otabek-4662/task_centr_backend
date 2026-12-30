# 1.0.8-rc owner test candidate
- Package uz.choylashamiz.app, versionCode 9, minimum 24, target 36.
- Preserve pinned upstream and existing native Telegram handoff, session/SAF streaming; apply separately tested Kanban/profile transforms after original repairs.
- Kanban: scoped mutations and event ordering, dirty PATCH and preserved absent relations, archive WIP count, sorted reorder guard, completed-sprint quick-create guard, lazy task details, coalesced realtime, bounded mounted cards (100/column), full local filtering and delayed parent picker.
- Profile: responsive grid, draft and request/sheet scope, single-flight minimal writes, accurate scoped KPI, guarded Telegram unlink, raw password and forced reauth, accessibility.
- Owner candidate requires paired backend fixes for server-side authorization/password invalidation. Backend base commit 1e949a9994e5b6167ec80d017a97562304b730b5; candidate patch separate, not deployed. Wait for CI/production authorization before relying on it.
- Rebuild: npm ci; ANDROID_TELEGRAM_HANDOFF=1 npm run sync; run release unit tests/assemble/lint with owner release signing variables absent. Sign separately using approved owner signer, verify APK and alignment.
