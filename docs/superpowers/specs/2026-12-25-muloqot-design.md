# CHOYLASHAMIZ Muloqot — tasdiqlangan qoidalar
2026-12-25. Owner approved starting local implementation; no push/deploy, preserve current chat fixes and clients.
## Product
- Global PUBLIC: registered users may write subject to existing account authorization; super admin moderates.
- DIRECT: any registered peer may send, two-way blocking prevents DMs and invitations; blocked author in shared room collapsed.
- WORKSPACE: automatic room per workspace, membership derived live from owner/roster; only owner manages. Removed membership revokes history/files/realtime.
- GROUP: public discovery or private invite-only. Public join auto or approval selectable by owner. Owner chooses full history or since join. Owner, admin, member; per-admin scoped rights; ordinary members use group-wide settings. No channels.
- Text, emoji, attachments, replies, mentions, code blocks, reactions, search, message pin. No voice/polls/preview features in first release. Edit own within 48h; delete own anytime; DM hide for self or own delete for all.
- Personal per-room notifications ALL/MENTIONS/MUTED; DM and groups reader lists on demand. Moderation: private report, scoped group owner/admin, workspace owner and platform admin; platform admin sees reported DM only, not DM history, audit record.
- Unified chat list, all/direct/workspace/group filters, pins, archive, unread filter, newest activity ordering. Profile via avatar.
## Architecture
Add room scope to existing chat transport/message model, not a second message pipeline. Keep old PUBLIC and DIRECT contract unchanged. Authorize all room reads/writes/files/events centrally. Use membership lookups, bounded pages, keyset/history cutoff, batch DTO assembly; no per-message read fanout. Workspace rooms use workspace identifier and dynamic owner/roster. Group membership lifecycle and configurable rights are persisted. Explicit membership removal and account invalidation checked at use, including after reconnect. New UI only after preview approval. API/documentation additive.
## Sequencing
Local server foundations, messages and permissions, list/realtime/notifications/moderation, preview then actual UI, compatibility and load checks; profile only afterward. No production side effects. No paid services.
