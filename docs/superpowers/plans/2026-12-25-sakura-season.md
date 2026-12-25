# Sakura Season Implementation Plan

Goal: Keep the public cup intact; replace only the existing authenticated board showcase cup with the approved Sakura Dusk seasonal scene. On click, display authenticated current-user rank and assigned count, personal workspace stats and the existing focus flow.

Constraints:
- Season 2026-12-25 to 2027-01-07 inclusive in Asia/Tashkent, then original cup; no auth/DB/API changes.
- Existing UserDto.taskCount and statusNickname are not spendable XP; display exact authoritative values, do not create points or award them from UI.
- Use current workspace scoped board snapshot, exclude archived/foreign tasks. When unavailable show unavailable, not zero.
- Existing task sheet and /api/timers/** are the only timer workflow; no auto-start when opening summary.
- Approved Sakura Dusk colors with mobile compact hero, fallback local image, lazy 3D, pause hidden/offscreen/background/reduced motion. Preserve theme-specific visibility and default collapsed behavior.
- Seasonal notification animation only for actual incoming unread app notification, quiet and non-blocking; no new external dispatch; not falsely categorize deadlines or create artificial reminder.
- Other profiles and pinned achievements are preview-only. No commit/push/deploy.

Tasks:
- [x] Add isolated browser regression fixture based on existing profile fixture; fail before implementation.
- [x] Create season action using actual current-user and workspace values, wire existing sheet and focus buttons.
- [x] Integrate approved scene + poster in existing board showcase, no public changes, cache version bumps, full visibility/motion guards.
- [x] Run isolated mobile/desktop fixture, existing frontend regression scripts and check diff.
- [x] Design separate owner/visitor profile preview using synthetic data, no real profile info.
