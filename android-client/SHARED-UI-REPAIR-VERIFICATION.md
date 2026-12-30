# CHOYLASHAMIZ shared UI repair batch (candidate, not signed/released)
Pinned v1.0.2 source ZIP SHA-256 dd8cd9eed962f20c0826c030a38dbe6d873760a9d2270d87a39b6aa6099bb289; embedded revision dd5c2641. Upstream assets remain hash-pinned. Source overlay scripts/shared-ui-repair.mjs is applied at build time; canonical patch includes embedded app.js and style.css only. No remote changes, deployment, signing, production user data, or live authenticated requests.

## Changes
- Scope destructive task/column confirmation by task/workspace/session (and task sheet revision); protect late sheet, task panel and task mutation results. Scope file attachment responses and prevent duplicate upload; reject files above 10 MiB.
- In-memory chat drafts keyed by session/user/conversation, preserve newer draft on asynchronous send completion and restore when returning to a conversation. Scope direct realtime events and subscribe to private chat events; retry transient token refresh while token remains available.
- Preserve loaded older messages on newest-page reload, retain scroll anchor, clear on actual scope change; handle explicit visible message deletion.
- Combine direct conversations with contacts, expose explicit retry on failed contacts API instead of false-empty state.
- Bound chat viewport and retain composer at normal and compact simulated viewport.

## Evidence after exact source recovered following cloud restart
- npm ci --ignore-scripts --no-audit --no-fund --fetch-retries=0: success
- npm test: original 7/7 pass; node --test tests/shared-chat-repair.test.mjs: 3/3 pass (stale delete, async newer draft, event scoping).
- npm run build: TypeScript/noEmit and web asset build succeeded for dd5c2641.
- CHROME=/tmp/chromium npm run test:ui: 10/10 pass (loading-motion, slow-metadata, workspace-retry, registration, Gmail, Telegram-device fixture, columns, workspace-tasks, chat-offline, themes-logout).
- CHROME=/tmp/chromium node tests/shared-chat-browser.mjs: pass. Unrelated private event retains 80/80 bubbles and 2 requests; 393x851 composer y722–787, message pane 471.8px; 393x520 composer y391–456, message pane 210.7px; document width 393 both. Contacts 503 renders explicit error/retry. No unexpected mock failures.
- Earlier isolated task-only regression 5/5 passed prior to cloud restart; original harness was lost. Reconstructed 3 focused regressions retained here. Do not count as fresh 5/5.

## Remaining limits
All browser tests use authenticated local mocked APIs, NOT real Android WebView, Telegram app or production backend. Actual Android SDK/Gradle build and signing are NOT completed. This batch does not resolve statistics workspace empty bug, chat attachment Unicode path, full service-side contract compatibility, actual keyboard IME, older edit/reaction reconciliation, or real device network/lifecycle. Canonical backend patch requires review and integration separately. Release should not be published until broader backend/Android tests and actual sign key policy are complete.
