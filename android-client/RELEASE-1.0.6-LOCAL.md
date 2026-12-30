# CHOYLASHAMIZ 1.0.6-rc — bounded local stability fixes

2026-12-25. Starting exact source: 1.0.5-rc P0/P1 archive version 1 (SHA256 f767a8aca4db01c3557c322b38957bbbfd88a21ca5a24740f154bebd86594a8f). No repeated audit, no paid services, no push/deploy. Package uz.choylashamiz.app, versionCode 7, versionName 1.0.6-rc. Embedded web pin dd5c2641d18eaaa92296e392598df7fa68330839 unchanged.

## Failures reproduced and fixed

1. Task create/edit could open during pending or failed metadata in the progressive board, then serialize empty assignment/direction/label/sprint selections. Scope readiness by session epoch, board version and workspace. Only successful array metadata enables full task forms; early tap shows explicit status and a failed load is retried. Existing initialized forms survive same-workspace background refresh without resetting selected metadata or column/sprint/parent controls; stale form saves are refused. Quick title-only add remains available. On workspace switch close even a create form with no task ID.
2. A composing IME Enter (including legacy Android key code 229) could send chat or add a checklist before input was committed. Suppress composing key events from delegated shortcuts and inline Kanban quick-add; normal Enter remains intact.

## Evidence

- Red browser test: exact generated 1.0.5 QA app opens edit before held member metadata (assertion true != false).
- Green browser test mobile-task-metadata-browser.mjs: board visible while /members held, edit refused, stale save no PATCH; member retained when data ready, draft title/column/sprint/label/assignee remains on refresh; 503 blocks edit and retry works.
- Red keyboard listener tests: 3 real behavior failures (unintended send/add plus preventDefault), regular Enter passed; green 4/4.
- Full npm test: 44/44; TypeScript + native-handoff ON web build passed.
- 10/10 integrated mobile Chromium tests, shared chat history/viewport/contacts error, startup theme/critical style, progressive analytics, Kanban keyed reconciliation, partial/empty statistics all passed. Local authenticated fixture, not production.
- Physical Redmi login, SAF, update, Gboard and device metrics remain unverified. Native release Gradle/build/signature separately verified by release owner; do not claim signed or production deployed from this source note.
