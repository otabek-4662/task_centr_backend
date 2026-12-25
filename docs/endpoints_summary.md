# OpenAPI Hujjati — Barcha Endpointlar va OperationId lar Ro'yxati

| # | Tag | HTTP Metod | Endpoint URL | OperationId | Tavsif | Holati |
|---|---|---|---|---|---|---|
| 1 | Admin | `GET` | `/api/admin/chat/reports` | `listPlatformChatReports` | - | ✅ Faol |
| 2 | Admin | `PUT` | `/api/admin/chat/reports/{id}` | `resolvePlatformChatReport` | - | ✅ Faol |
| 3 | Admin Panel | `GET` | `/api/admin/audit` | `getAuditLogs` | Platforma audit jurnali | ✅ Faol |
| 4 | Admin Panel | `POST` | `/api/admin/cache/evict` | `evictAllCaches` | Barcha keshlarni tozalash | ✅ Faol |
| 5 | Admin Panel | `GET` | `/api/admin/dashboard` | `getDashboardStats` | Tizim ko'rsatkichlari (Dashboard) | ✅ Faol |
| 6 | Admin Panel | `GET` | `/api/admin/email-delivery` | `emailDelivery` | Navbatdagi barcha xatlar soni, holatlari va xavfsiz xato kodlari | ✅ Faol |
| 7 | Admin Panel | `GET` | `/api/admin/jobs` | `getSystemJobs` | Fon xizmatlari (Background Jobs) | ✅ Faol |
| 8 | Admin Panel | `POST` | `/api/admin/jobs/{jobKey}/trigger` | `triggerSystemJob` | Fon xizmatini qo'lda ishga tushirish | ✅ Faol |
| 9 | Admin Panel | `POST` | `/api/admin/notifications/broadcast` | `broadcastAppNotification` | Barcha faol akkauntlarga ilova ichida xabarnoma yuborish | ✅ Faol |
| 10 | Admin Panel | `POST` | `/api/admin/telegram/broadcast` | `broadcastTelegramMessage` | Telegram orqali ommaviy xabarnoma (Broadcast) | ✅ Faol |
| 11 | Admin Panel | `GET` | `/api/admin/users` | `getUsers` | Foydalanuvchilar ro'yxati | ✅ Faol |
| 12 | Admin Panel | `DELETE` | `/api/admin/users/{userId}` | `deleteUser` | Foydalanuvchini o'chirish | ✅ Faol |
| 13 | Admin Panel | `POST` | `/api/admin/users/{userId}/delete-with-transfer` | `transferAndDelete` | Akkauntni o‘chirish va ish maydonlarini yangi egalarga topshirish | ✅ Faol |
| 14 | Admin Panel | `POST` | `/api/admin/users/{userId}/restore` | `restore` | O‘chirilgan akkauntni 7 kun ichida tiklash | ✅ Faol |
| 15 | Admin Panel | `PUT` | `/api/admin/users/{userId}/role` | `updateUserRole` | Foydalanuvchi rolini yangilash | ✅ Faol |
| 16 | Admin Panel | `GET` | `/api/admin/workspaces` | `getWorkspaces` | Ish maydonlari ro'yxati | ✅ Faol |
| 17 | Admin Panel | `DELETE` | `/api/admin/workspaces/{workspaceId}` | `deleteWorkspace_1` | Ish maydonini o'chirish | ✅ Faol |
| 18 | Attachments | `DELETE` | `/api/attachments/{attachmentId}` | `deleteTaskAttachment` | Biriktirilgan faylni o'chirish | ✅ Faol |
| 19 | Attachments | `GET` | `/api/attachments/{attachmentId}/download` | `downloadTaskAttachment` | Faylni yuklab olish yoki ko'rish | ✅ Faol |
| 20 | Attachments | `GET` | `/api/tasks/{taskId}/attachments` | `getTaskAttachments` | Taskka biriktirilgan barcha fayllar ro'yxatini olish | ✅ Faol |
| 21 | Attachments | `POST` | `/api/tasks/{taskId}/attachments` | `uploadTaskAttachment` | Taskka fayl yoki rasm yuklash | ✅ Faol |
| 22 | Auth | `POST` | `/api/auth/forgot-password` | `forgotPassword` | Parolni tiklash havolasini so'rash | ✅ Faol |
| 23 | Auth | `POST` | `/api/auth/login` | `loginUser` | Tizimga kirish | ✅ Faol |
| 24 | Auth | `POST` | `/api/auth/logout` | `logoutUser` | Sessiyani yakunlash | ✅ Faol |
| 25 | Auth | `POST` | `/api/auth/refresh` | `refreshToken` | Kirish tokenini yangilash | ✅ Faol |
| 26 | Auth | `POST` | `/api/auth/register` | `registerUser` | Ro'yxatdan o'tish | ✅ Faol |
| 27 | Auth | `POST` | `/api/auth/reset-password` | `resetPassword` | Yangi parol o'rnatish | ✅ Faol |
| 28 | Auth | `POST` | `/api/v1/auth/forgot-password` | `v1ForgotPassword` | Eski yo'l orqali parolni tiklash havolasini so'rash | ⚠️ Deprecated |
| 29 | Auth | `POST` | `/api/v1/auth/login` | `v1LoginUser` | Eski yo'l orqali tizimga kirish | ⚠️ Deprecated |
| 30 | Auth | `POST` | `/api/v1/auth/logout` | `v1LogoutUser` | Eski yo'l orqali sessiyani yakunlash | ⚠️ Deprecated |
| 31 | Auth | `POST` | `/api/v1/auth/refresh` | `v1RefreshToken` | Eski yo'l orqali kirish tokenini yangilash | ⚠️ Deprecated |
| 32 | Auth | `POST` | `/api/v1/auth/register` | `v1RegisterUser` | Eski yo'l orqali ro'yxatdan o'tish | ⚠️ Deprecated |
| 33 | Auth | `POST` | `/api/v1/auth/reset-password` | `v1ResetPassword` | Eski yo'l orqali yangi parol o'rnatish | ⚠️ Deprecated |
| 34 | Auth | `GET` | `/api/v2/auth/2fa` | `twoFactor` | Ikki bosqichli tasdiqlash holati va bog‘langan kanallar | ✅ Faol |
| 35 | Auth | `PUT` | `/api/v2/auth/2fa` | `configureTwoFactor` | Ikki bosqichli tasdiqlashni yoqish yoki o‘chirish | ✅ Faol |
| 36 | Auth | `POST` | `/api/v2/auth/channel/gmail` | `startGmailLink` | - | ✅ Faol |
| 37 | Auth | `POST` | `/api/v2/auth/channel/gmail/{flowId}/verify` | `verifyGmailLink` | - | ✅ Faol |
| 38 | Auth | `POST` | `/api/v2/auth/channel/telegram/bot` | `startTelegramBotLink` | - | ✅ Faol |
| 39 | Auth | `POST` | `/api/v2/auth/channel/telegram/mini-app` | `linkTelegramMiniApp` | - | ✅ Faol |
| 40 | Auth | `POST` | `/api/v2/auth/gmail/change` | `startGmailChange` | Joriy parolni tekshirish va yangi Gmailga tasdiq yuborish | ✅ Faol |
| 41 | Auth | `POST` | `/api/v2/auth/gmail/change/{flowId}/verify` | `verifyGmailChange` | Yangi Gmailni tasdiqlash va akkaunt sessiyalarini tugatish | ✅ Faol |
| 42 | Auth | `POST` | `/api/v2/auth/gmail/login` | `startGmailLogin` | Gmail bilan kirishni boshlash | ✅ Faol |
| 43 | Auth | `POST` | `/api/v2/auth/gmail/login/{flowId}/complete` | `completeGmailLogin` | Akkauntni tanlash va sessiya yoki VERIFY_DEVICE qadamini olish | ✅ Faol |
| 44 | Auth | `POST` | `/api/v2/auth/gmail/login/{flowId}/verify` | `verifyGmailLogin` | Kirish uchun Gmailni tasdiqlash va akkauntlarni olish | ✅ Faol |
| 45 | Auth | `POST` | `/api/v2/auth/gmail/reset` | `startGmailReset` | Gmail orqali parolni tiklashni boshlash | ✅ Faol |
| 46 | Auth | `POST` | `/api/v2/auth/gmail/reset/{flowId}/complete` | `completeGmailReset` | Faqat tanlangan akkaunt parolini tiklash va uning sessiyalarini tugatish | ✅ Faol |
| 47 | Auth | `POST` | `/api/v2/auth/gmail/reset/{flowId}/verify` | `verifyGmailReset` | Parolni tiklash uchun Gmailni tasdiqlash va akkauntlarni olish | ✅ Faol |
| 48 | Auth | `POST` | `/api/v2/auth/login` | `login` | Parol bilan kirish va zarur tasdiqlash qadamini olish | ✅ Faol |
| 49 | Auth | `POST` | `/api/v2/auth/login/{flowId}/send` | `send` | Kirishni tasdiqlash uchun Gmail kodi, havola yoki Telegram kodini yuborish | ✅ Faol |
| 50 | Auth | `POST` | `/api/v2/auth/login/{flowId}/verify` | `verify` | Kirish boshlangan qurilmada kod yoki havolani bir marta tasdiqlash | ✅ Faol |
| 51 | Auth | `POST` | `/api/v2/auth/password/setup` | `startPasswordSetup` | Parolsiz akkauntning bog‘langan Gmail yoki Telegram kanaliga tasdiq yuborish | ✅ Faol |
| 52 | Auth | `POST` | `/api/v2/auth/password/setup/{flowId}/verify` | `verifyPasswordSetup` | Bog‘langan kanalni tasdiqlab dastlabki parolni o‘rnatish | ✅ Faol |
| 53 | Auth | `POST` | `/api/v2/auth/register` | `register` | - | ✅ Faol |
| 54 | Auth | `POST` | `/api/v2/auth/register/gmail` | `startGmailRegistration` | - | ✅ Faol |
| 55 | Auth | `POST` | `/api/v2/auth/register/gmail/{flowId}/verify` | `verifyGmailRegistration` | - | ✅ Faol |
| 56 | Auth | `GET` | `/api/v2/auth/sessions` | `sessions` | Faol sessiyalar, joriy qurilma va oxirgi faollik (UTC) | ✅ Faol |
| 57 | Auth | `DELETE` | `/api/v2/auth/sessions/others` | `endOtherSessions` | Joriy sessiyadan boshqa barcha sessiyalarni tugatish | ✅ Faol |
| 58 | Auth | `DELETE` | `/api/v2/auth/sessions/{id}` | `endSession` | Tanlangan sessiyani tugatish | ✅ Faol |
| 59 | Board | `GET` | `/api/workspaces/{workspaceId}/board` | `getKanbanBoard` | Workspace doskasini barcha ustunlar va ularning vazifalari bilan olish | ✅ Faol |
| 60 | Board | `GET` | `/api/workspaces/{workspaceId}/board/init` | `getKanbanBoardInit` | Workspace doskasini yangi formatda olish | ✅ Faol |
| 61 | Calendar | `GET` | `/api/calendar/feed/{token}` | `getCalendarFeed` | Ommaviy iCal (.ics) kalendar oqimi (Google Calendar / Apple Calendar ulanishi) | ✅ Faol |
| 62 | Calendar | `GET` | `/api/calendar/feed/{token}.ics` | `getCalendarFeed_1` | Ommaviy iCal (.ics) kalendar oqimi (Google Calendar / Apple Calendar ulanishi) | ✅ Faol |
| 63 | Calendar | `GET` | `/api/users/me/calendar-link` | `getCalendarLink` | Foydalanuvchining shaxsiy iCal va Google Calendar havolasini olish | ✅ Faol |
| 64 | Chat | `GET` | `/api/admin/chat/moderation` | `publicModeration` | - | ✅ Faol |
| 65 | Chat | `DELETE` | `/api/admin/chat/public/{id}` | `deleteModeratedPublicMessage` | - | ✅ Faol |
| 66 | Chat | `GET` | `/api/chat/blocks` | `listBlockedChatUsers` | - | ✅ Faol |
| 67 | Chat | `PUT` | `/api/chat/blocks/{target}` | `blockChatUser` | - | ✅ Faol |
| 68 | Chat | `DELETE` | `/api/chat/blocks/{target}` | `unblockChatUser` | - | ✅ Faol |
| 69 | Chat | `GET` | `/api/chat/capabilities` | `chatCapabilities` | - | ✅ Faol |
| 70 | Chat | `GET` | `/api/chat/conversations` | `getDirectChatConversations` | DM suhbatlar ro'yxati (oxirgi xabar + unread count) | ✅ Faol |
| 71 | Chat | `GET` | `/api/chat/conversations/unified` | `unifiedChatList` | - | ✅ Faol |
| 72 | Chat | `POST` | `/api/chat/direct` | `sendDirectChatMessage` | Shaxsiy (DM) xabar yuborish | ✅ Faol |
| 73 | Chat | `GET` | `/api/chat/direct/{otherUserId}` | `getDirectChatMessages` | Foydalanuvchi bilan shaxsiy yozishmalar tarixini olish | ✅ Faol |
| 74 | Chat | `POST` | `/api/chat/direct/{otherUserId}/read-all` | `markAllDirectChatMessagesAsRead` | Suhbatdagi barcha xabarlarni o'qilgan deb belgilash | ✅ Faol |
| 75 | Chat | `GET` | `/api/chat/direct/{otherUserId}/search` | `searchDirectChatMessages` | DM suhbatdan xabar qidirish | ✅ Faol |
| 76 | Chat | `DELETE` | `/api/chat/messages/{id}/self` | `hideDirectMessage` | - | ✅ Faol |
| 77 | Chat | `PUT` | `/api/chat/messages/{messageId}` | `editChatMessage` | Xabarni tahrirlash | ✅ Faol |
| 78 | Chat | `DELETE` | `/api/chat/messages/{messageId}` | `deleteChatMessage` | Xabarni o'chirish (hammadan) | ✅ Faol |
| 79 | Chat | `POST` | `/api/chat/messages/{messageId}/read` | `markChatMessageAsRead` | Xabarni o'qilgan deb belgilash | ✅ Faol |
| 80 | Chat | `GET` | `/api/chat/online` | `getOnlineChatUsers` | Hozir online foydalanuvchilar ro'yxati | ✅ Faol |
| 81 | Chat | `GET` | `/api/chat/public` | `getPublicChatMessages` | Umumiy chat xabarlarini sahifalab olish | ✅ Faol |
| 82 | Chat | `POST` | `/api/chat/public` | `sendPublicChatMessage` | Umumiy chatga xabar yuborish | ✅ Faol |
| 83 | Chat | `GET` | `/api/chat/public/search` | `searchPublicChatMessages` | Umumiy chatdan xabar qidirish | ✅ Faol |
| 84 | Chat | `GET` | `/api/chat/rooms/groups` | `mine` | - | ✅ Faol |
| 85 | Chat | `POST` | `/api/chat/rooms/groups` | `create` | - | ✅ Faol |
| 86 | Chat | `GET` | `/api/chat/rooms/groups/discover` | `discover` | - | ✅ Faol |
| 87 | Chat | `GET` | `/api/chat/rooms/groups/invitations` | `invitations` | - | ✅ Faol |
| 88 | Chat | `GET` | `/api/chat/rooms/groups/{id}` | `groupDetails` | - | ✅ Faol |
| 89 | Chat | `PUT` | `/api/chat/rooms/groups/{id}` | `configure` | - | ✅ Faol |
| 90 | Chat | `POST` | `/api/chat/rooms/groups/{id}/accept` | `accept` | - | ✅ Faol |
| 91 | Chat | `PUT` | `/api/chat/rooms/groups/{id}/admins/{target}` | `admin` | - | ✅ Faol |
| 92 | Chat | `POST` | `/api/chat/rooms/groups/{id}/invitations` | `invite` | - | ✅ Faol |
| 93 | Chat | `POST` | `/api/chat/rooms/groups/{id}/join` | `join` | - | ✅ Faol |
| 94 | Chat | `POST` | `/api/chat/rooms/groups/{id}/leave` | `leave` | - | ✅ Faol |
| 95 | Chat | `GET` | `/api/chat/rooms/groups/{id}/members` | `roster` | - | ✅ Faol |
| 96 | Chat | `DELETE` | `/api/chat/rooms/groups/{id}/members/{target}` | `remove` | - | ✅ Faol |
| 97 | Chat | `PUT` | `/api/chat/rooms/groups/{id}/owner` | `transferGroupOwner` | - | ✅ Faol |
| 98 | Chat | `GET` | `/api/chat/rooms/groups/{id}/requests` | `pending` | - | ✅ Faol |
| 99 | Chat | `POST` | `/api/chat/rooms/groups/{id}/requests/{target}/approve` | `approve` | - | ✅ Faol |
| 100 | Chat | `GET` | `/api/chat/rooms/workspaces` | `workspaceRooms` | - | ✅ Faol |
| 101 | Chat | `GET` | `/api/chat/rooms/{kind}/{roomId}/messages` | `roomHistory` | - | ✅ Faol |
| 102 | Chat | `POST` | `/api/chat/rooms/{kind}/{roomId}/messages` | `sendRoomMessage` | - | ✅ Faol |
| 103 | Chat | `GET` | `/api/chat/rooms/{kind}/{roomId}/messages/{id}` | `getRoomMessage` | - | ✅ Faol |
| 104 | Chat | `PUT` | `/api/chat/rooms/{kind}/{roomId}/messages/{id}` | `editRoomMessage` | - | ✅ Faol |
| 105 | Chat | `DELETE` | `/api/chat/rooms/{kind}/{roomId}/messages/{id}` | `deleteRoomMessage` | - | ✅ Faol |
| 106 | Chat | `POST` | `/api/chat/rooms/{kind}/{roomId}/messages/{id}/reactions` | `reactRoomMessage` | - | ✅ Faol |
| 107 | Chat | `GET` | `/api/chat/rooms/{kind}/{roomId}/moderation` | `scopedModeration` | - | ✅ Faol |
| 108 | Chat | `GET` | `/api/chat/search` | `searchAllChatMessages` | Barcha ko'rinadigan xabarlar orasidan qidirish (Public + DM) | ✅ Faol |
| 109 | Chat | `GET` | `/api/chat/state/{kind}/{key}` | `getChatState` | - | ✅ Faol |
| 110 | Chat | `PUT` | `/api/chat/state/{kind}/{key}/preferences` | `setChatPreferences` | - | ✅ Faol |
| 111 | Chat | `PUT` | `/api/chat/state/{kind}/{key}/read` | `markChatPositionRead` | - | ✅ Faol |
| 112 | Chat | `GET` | `/api/chat/state/{kind}/{key}/readers/{messageId}` | `getChatMessageReaders` | - | ✅ Faol |
| 113 | Chat | `GET` | `/api/chat/tools/{kind}/{key}/pin` | `getPinnedChatMessage` | - | ✅ Faol |
| 114 | Chat | `PUT` | `/api/chat/tools/{kind}/{key}/pin` | `pinChatMessage` | - | ✅ Faol |
| 115 | Chat | `DELETE` | `/api/chat/tools/{kind}/{key}/pin` | `unpinChatMessage` | - | ✅ Faol |
| 116 | Chat | `GET` | `/api/chat/tools/{kind}/{key}/reports` | `listScopedChatReports` | - | ✅ Faol |
| 117 | Chat | `POST` | `/api/chat/tools/{kind}/{key}/reports` | `reportChatMessage` | - | ✅ Faol |
| 118 | Chat | `PUT` | `/api/chat/tools/{kind}/{key}/reports/{id}` | `resolveScopedChatReport` | - | ✅ Faol |
| 119 | Chat | `GET` | `/api/chat/users` | `getChatUsers` | Chat uchun foydalanuvchilar ro'yxati (online holati bilan) | ✅ Faol |
| 120 | Chat | `GET` | `/api/chat/users/search` | `searchChatUsers` | - | ✅ Faol |
| 121 | Chat | `POST` | `/api/chat/{messageId}/reactions` | `toggleChatMessageReaction` | Xabarga reaksiya qo'shish yoki olib tashlash (toggle) | ✅ Faol |
| 122 | Checklists | `GET` | `/api/tasks/{taskId}/checklists` | `getTaskChecklists` | Taskning barcha checklistlarini olish | ✅ Faol |
| 123 | Checklists | `POST` | `/api/tasks/{taskId}/checklists` | `createTaskChecklistItem` | Yangi checklist bandi qo'shish | ✅ Faol |
| 124 | Checklists | `PUT` | `/api/tasks/{taskId}/checklists/{itemId}` | `updateTaskChecklistItem` | Checklist bandini yangilash (sarlavha yoki bajarilganlik) | ✅ Faol |
| 125 | Checklists | `DELETE` | `/api/tasks/{taskId}/checklists/{itemId}` | `deleteTaskChecklistItem` | Checklist bandini o'chirish | ✅ Faol |
| 126 | Columns | `GET` | `/api/workspaces/{workspaceId}/columns` | `getWorkspaceColumns` | Workspace ga tegishli ustunlar ro'yxatini olish | ✅ Faol |
| 127 | Columns | `POST` | `/api/workspaces/{workspaceId}/columns` | `createWorkspaceColumn` | Yangi ustun yaratish | ✅ Faol |
| 128 | Columns | `PATCH` | `/api/workspaces/{workspaceId}/columns` | `reorderWorkspaceColumnsLegacy` | Ustunlar tartibini o'zgartirish (eski variant) | ⚠️ Deprecated |
| 129 | Columns | `PATCH` | `/api/workspaces/{workspaceId}/columns/reorder` | `reorderWorkspaceColumns` | Ustunlar tartibini ID lar ro'yxati orqali yangilash (oddiy massiv: ['col1', 'col2']) | ✅ Faol |
| 130 | Columns | `PUT` | `/api/workspaces/{workspaceId}/columns/{id}` | `updateWorkspaceColumn` | Ustunni to'liq yangilash | ✅ Faol |
| 131 | Columns | `DELETE` | `/api/workspaces/{workspaceId}/columns/{id}` | `deleteWorkspaceColumn` | Ustunni o'chirish | ✅ Faol |
| 132 | Columns | `PATCH` | `/api/workspaces/{workspaceId}/columns/{id}` | `patchWorkspaceColumn` | Ustunni qisman yangilash | ✅ Faol |
| 133 | Comments | `GET` | `/api/tasks/{taskId}/comments` | `getTaskComments` | Task izohlari ro'yxatini sahifalab olish | ✅ Faol |
| 134 | Comments | `POST` | `/api/tasks/{taskId}/comments` | `createTaskComment` | Taskka yangi izoh qo'shish | ✅ Faol |
| 135 | Comments | `PUT` | `/api/tasks/{taskId}/comments/{commentId}` | `updateTaskComment` | Izohni tahrirlash | ✅ Faol |
| 136 | Comments | `DELETE` | `/api/tasks/{taskId}/comments/{commentId}` | `deleteTaskComment` | Izohni o'chirish | ✅ Faol |
| 137 | Config | `GET` | `/api/v1/config/public` | `getPublicSystemConfig` | Get public config | ✅ Faol |
| 138 | Contacts | `GET` | `/api/contacts` | `getMyContacts` | Shaxsiy kontaktlar ro'yxatini olish | ✅ Faol |
| 139 | Contacts | `POST` | `/api/contacts` | `addContact` | Shaxsiy kontakt qo'shish | ✅ Faol |
| 140 | Contacts | `DELETE` | `/api/contacts/{contactUserId}` | `deleteContact` | Shaxsiy kontaktni o'chirish | ✅ Faol |
| 141 | Directions | `GET` | `/api/workspaces/{workspaceId}/directions` | `getWorkspaceDirections` | Workspace ga tegishli barcha yo'nalishlarni olish | ✅ Faol |
| 142 | Directions | `POST` | `/api/workspaces/{workspaceId}/directions` | `createWorkspaceDirection` | Yangi yo'nalish qo'shish | ✅ Faol |
| 143 | Directions | `PUT` | `/api/workspaces/{workspaceId}/directions/{id}` | `updateWorkspaceDirection` | Yo'nalishni tahrirlash (nomi, rangi) | ✅ Faol |
| 144 | Directions | `DELETE` | `/api/workspaces/{workspaceId}/directions/{id}` | `deleteWorkspaceDirection` | Yo'nalishni o'chirish (Faqat OWNER/ADMIN) | ✅ Faol |
| 145 | Export | `GET` | `/api/workspaces/{workspaceId}/export/csv` | `exportWorkspaceTasksToCsv` | Workspace dagi barcha vazifalarni CSV formatida yuklash | ✅ Faol |
| 146 | Export | `GET` | `/api/workspaces/{workspaceId}/export/daily-report.pdf` | `exportWorkspaceDailyReportPdf` | Workspace ning kunlik hisobotini PDF formatida yuklash | ✅ Faol |
| 147 | Files | `GET` | `/api/files/chat-attachments/{fileName}` | `downloadChatAttachmentFile` | Chat biriktirmasini yuklab olish yoki ko'rish | ✅ Faol |
| 148 | Files | `POST` | `/api/files/upload` | `uploadGeneralFile` | Fayl yuklash (xabar biriktirmasi uchun) | ✅ Faol |
| 149 | Files | `GET` | `/api/files/{fileName}` | `downloadGeneralFile` | Faylni yuklab olish yoki ko'rish | ✅ Faol |
| 150 | Focus Timers | `GET` | `/api/timers/active` | `getActiveTimer` | Joriy foydalanuvchining faol taymerini olish | ✅ Faol |
| 151 | Focus Timers | `POST` | `/api/timers/start` | `startTimer` | Pomodoro taymerini boshlash | ✅ Faol |
| 152 | Focus Timers | `POST` | `/api/timers/stop` | `stopTimer` | Faol Pomodoro taymerini to'xtatish va ishlangan vaqtni yozish | ✅ Faol |
| 153 | Labels | `GET` | `/api/workspaces/{workspaceId}/labels` | `getWorkspaceLabels` | Workspace ga tegishli barcha labellarni olish | ✅ Faol |
| 154 | Labels | `POST` | `/api/workspaces/{workspaceId}/labels` | `createWorkspaceLabel` | Yangi label yaratish | ✅ Faol |
| 155 | Labels | `PUT` | `/api/workspaces/{workspaceId}/labels/{id}` | `updateWorkspaceLabel` | Label ni yangilash | ✅ Faol |
| 156 | Labels | `DELETE` | `/api/workspaces/{workspaceId}/labels/{id}` | `deleteWorkspaceLabel` | Label ni o'chirish | ✅ Faol |
| 157 | Notifications | `GET` | `/api/notifications` | `getMyNotifications` | Mening bildirishnomalarim ro'yxatini olish (Pageable) | ✅ Faol |
| 158 | Notifications | `PUT` | `/api/notifications/read-all` | `markAllNotificationsAsRead` | Barcha o'qilmaganlarni o'qilgan deb belgilash | ✅ Faol |
| 159 | Notifications | `PUT` | `/api/notifications/{id}/read` | `markNotificationAsRead` | Bildirishnomani o'qilgan deb belgilash | ✅ Faol |
| 160 | Reports | `GET` | `/api/workspaces/{workspaceId}/reports/sprints/{sprintId}` | `getSprintSummaryReport` | Muayyan Sprint bo'yicha ishlash tezligi (Burn-down) hisobotini olish | ✅ Faol |
| 161 | Reports | `GET` | `/api/workspaces/{workspaceId}/reports/summary` | `getWorkspaceSummaryReport` | Loyiha bo'yicha umumiy hisobot va xodimlar ish yukini olish | ✅ Faol |
| 162 | Sprints | `GET` | `/api/workspaces/{workspaceId}/backlog` | `getWorkspaceBacklog` | Workspace Backlog vazifalari ro'yxatini olish (sprintsiz tasklar) | ✅ Faol |
| 163 | Sprints | `GET` | `/api/workspaces/{workspaceId}/sprints` | `listWorkspaceSprints` | Workspacedagi sprintlar ro'yxatini olish (status bo'yicha filter qilish mumkin) | ✅ Faol |
| 164 | Sprints | `POST` | `/api/workspaces/{workspaceId}/sprints` | `createWorkspaceSprint` | Yangi sprint yaratish | ✅ Faol |
| 165 | Sprints | `GET` | `/api/workspaces/{workspaceId}/sprints/{id}` | `getWorkspaceSprintById` | Sprint ma'lumotlarini id bo'yicha olish | ✅ Faol |
| 166 | Sprints | `PUT` | `/api/workspaces/{workspaceId}/sprints/{id}` | `updateWorkspaceSprint` | Sprintni tahrirlash | ✅ Faol |
| 167 | Sprints | `DELETE` | `/api/workspaces/{workspaceId}/sprints/{id}` | `deleteWorkspaceSprint` | Sprintni o'chirish (vazifalar backlogga qaytariladi) | ✅ Faol |
| 168 | Sprints | `POST` | `/api/workspaces/{workspaceId}/sprints/{id}/complete` | `completeWorkspaceSprint` | Sprintni yakunlash (COMPLETED holatiga o'tkazish) | ✅ Faol |
| 169 | Sprints | `POST` | `/api/workspaces/{workspaceId}/sprints/{id}/start` | `startWorkspaceSprint` | Sprintni boshlash (ACTIVE holatiga o'tkazish) | ✅ Faol |
| 170 | Sprints | `GET` | `/api/workspaces/{workspaceId}/sprints/{id}/tasks` | `getSprintTasks` | Sprintdagi barcha vazifalarni olish | ✅ Faol |
| 171 | Sprints | `POST` | `/api/workspaces/{workspaceId}/sprints/{id}/tasks` | `addTasksToSprint` | Vazifalarni sprintga biriktirish | ✅ Faol |
| 172 | Sprints | `DELETE` | `/api/workspaces/{workspaceId}/sprints/{id}/tasks/{taskId}` | `removeTaskFromSprint` | Vazifani sprintdan chiqarib backlogga qaytarish | ✅ Faol |
| 173 | Task Activities | `GET` | `/api/tasks/{taskId}/activities` | `getTaskActivities` | Task o'zgarishlar tarixini sahifalab olish (History) | ✅ Faol |
| 174 | Task Activities | `GET` | `/api/workspaces/{workspaceId}/activities` | `getWorkspaceActivities` | Workspace bo'yicha barcha vazifalar o'zgarishlar tarixini (Activity Feed) sahifalab olish | ✅ Faol |
| 175 | Task Dependencies | `GET` | `/api/tasks/{taskId}/dependencies` | `getDependencies` | Vazifaning bog'liqliklarini olish | ✅ Faol |
| 176 | Task Dependencies | `POST` | `/api/tasks/{taskId}/dependencies` | `addDependency` | Vazifaga yangi to'siq (Blocker) bog'liqlik qo'shish | ✅ Faol |
| 177 | Task Dependencies | `DELETE` | `/api/tasks/{taskId}/dependencies/{dependencyId}` | `removeDependency` | Bog'liqlikni o'chirish | ✅ Faol |
| 178 | Tasks | `POST` | `/api/v2/workspaces/{workspaceId}/tasks` | `createTaskV2` | Vazifa yaratish (v2 moslik yo‘li) | ⚠️ Deprecated |
| 179 | Tasks | `GET` | `/api/workspaces/{workspaceId}/tasks` | `listWorkspaceTasks` | Workspace ga tegishli vazifalar ro'yxatini olish (qidiruv, filter va pagination bilan) | ✅ Faol |
| 180 | Tasks | `POST` | `/api/workspaces/{workspaceId}/tasks` | `createWorkspaceTask` | Yangi vazifa yaratish | ✅ Faol |
| 181 | Tasks | `POST` | `/api/workspaces/{workspaceId}/tasks/columns/{columnId}/rebalance` | `rebalanceColumnLexoRanks` | Ustundagi barcha vazifalar LexoRank tartibini qayta muvozanatlash (Rebalance) | ⚠️ Deprecated |
| 182 | Tasks | `GET` | `/api/workspaces/{workspaceId}/tasks/{id}` | `getWorkspaceTaskById` | Bitta vazifani ID orqali olish (batafsil ma'lumotlari bilan) | ✅ Faol |
| 183 | Tasks | `PUT` | `/api/workspaces/{workspaceId}/tasks/{id}` | `updateWorkspaceTask` | Vazifani yangilash (PUT moslik yo'li) | ⚠️ Deprecated |
| 184 | Tasks | `DELETE` | `/api/workspaces/{workspaceId}/tasks/{id}` | `deleteWorkspaceTask` | Vazifani o'chirish | ✅ Faol |
| 185 | Tasks | `PATCH` | `/api/workspaces/{workspaceId}/tasks/{id}` | `patchWorkspaceTask` | Vazifani qisman yangilash | ✅ Faol |
| 186 | Tasks | `POST` | `/api/workspaces/{workspaceId}/tasks/{id}/archive` | `archiveWorkspaceTask` | Vazifani arxivga olish | ✅ Faol |
| 187 | Tasks | `POST` | `/api/workspaces/{workspaceId}/tasks/{id}/assign` | `toggleTaskAssignee` | Vazifaga foydalanuvchini biriktirish / olib tashlash | ✅ Faol |
| 188 | Tasks | `PATCH` | `/api/workspaces/{workspaceId}/tasks/{id}/reorder` | `reorderWorkspaceTask` | Vazifaning o'rnini (rank) va ustunini yangilash (Lexorank) | ✅ Faol |
| 189 | Tasks | `GET` | `/api/workspaces/{workspaceId}/tasks/{id}/subtasks` | `getTaskSubtasks` | Ota vazifaga biriktirilgan ostki vazifalar (Subtasks) ro'yxatini olish | ✅ Faol |
| 190 | Tasks | `POST` | `/api/workspaces/{workspaceId}/tasks/{id}/unarchive` | `unarchiveWorkspaceTask` | Vazifani arxivdan chiqarish | ✅ Faol |
| 191 | Tasks | `POST` | `/api/workspaces/{workspaceId}/tasks/{id}/watch` | `toggleTaskWatch` | Vazifani kuzatish / kuzatishni to'xtatish (Watch) | ✅ Faol |
| 192 | Tasks | `GET` | `/api/workspaces/{workspaceId}/tasks/{id}/worklogs` | `getTaskWorklogs` | Vazifa bo'yicha sarflangan ish vaqti (Worklogs) tarixini olish | ✅ Faol |
| 193 | Tasks | `POST` | `/api/workspaces/{workspaceId}/tasks/{id}/worklogs` | `addTaskWorklog` | Vazifaga sarflangan ish vaqtini (Worklog) qo'shish | ✅ Faol |
| 194 | Tasks Direct | `GET` | `/api/tasks/{id}` | `getTaskDirectById` | Vazifani bevosita ID orqali olish (eski/dublikat endpoint) | ⚠️ Deprecated |
| 195 | Tasks Direct | `GET` | `/api/tasks/{id}/details` | `getTaskDetails` | Vazifa to'liq ma'lumotlarini olish | ✅ Faol |
| 196 | Telegram Auth | `POST` | `/api/auth/telegram` | `loginWithTelegram` | Telegram Mini App orqali tizimga kirish | ✅ Faol |
| 197 | Telegram Auth | `POST` | `/api/auth/telegram/pending-invite` | `createPendingTelegramInvite_1` | Telegram uchun taklifni vaqtincha saqlash | ✅ Faol |
| 198 | Telegram Auth | `POST` | `/api/v1/auth/telegram` | `loginWithTelegram_1` | Eski yo'l orqali Telegram Mini App tizimiga kirish | ⚠️ Deprecated |
| 199 | Telegram Auth | `POST` | `/api/v1/auth/telegram/pending-invite` | `createPendingTelegramInvite` | Eski yo'l orqali Telegram taklifini saqlash | ⚠️ Deprecated |
| 200 | Telegram Auth | `POST` | `/api/v2/auth/telegram/accounts` | `add` | - | ✅ Faol |
| 201 | Telegram Auth | `POST` | `/api/v2/auth/telegram/android/exchange` | `androidExchange` | Android bir martalik kodini Telegram akkaunt tanloviga almashtirish | ✅ Faol |
| 202 | Telegram Auth | `GET` | `/api/v2/auth/telegram/authorize` | `authorize` | - | ✅ Faol |
| 203 | Telegram Auth | `GET` | `/api/v2/auth/telegram/callback` | `callback` | - | ✅ Faol |
| 204 | Telegram Auth | `POST` | `/api/v2/auth/telegram/mini-app` | `miniApp` | - | ✅ Faol |
| 205 | Telegram Auth | `GET` | `/api/v2/auth/telegram/options` | `options` | - | ✅ Faol |
| 206 | Telegram Auth | `POST` | `/api/v2/auth/telegram/select` | `select` | - | ✅ Faol |
| 207 | Telegram Auth | `POST` | `/api/v2/auth/telegram/select-login` | `selectLogin` | Telegram akkauntini tanlash va kerak bo‘lsa qurilmani tasdiqlash | ✅ Faol |
| 208 | Users | `GET` | `/api/auth/me` | `getCurrentUserLegacy` | Eski yo'l orqali joriy profilni olish | ⚠️ Deprecated |
| 209 | Users | `GET` | `/api/me` | `getCurrentUser` | Joriy foydalanuvchi profilini olish | ✅ Faol |
| 210 | Users | `GET` | `/api/users` | `getWorkspaceUsers` | Ishchi maydon foydalanuvchilarini olish | ✅ Faol |
| 211 | Users | `PATCH` | `/api/users/me` | `updateCurrentUserProfile` | Profil ma'lumotlarini tahrirlash | ✅ Faol |
| 212 | Users | `POST` | `/api/users/me/change-password` | `changePassword` | Parolni o'zgartirish | ✅ Faol |
| 213 | Users | `GET` | `/api/users/me/tasks` | `getMyAssignedTasks` | Menga biriktirilgan vazifalarni olish | ✅ Faol |
| 214 | Users | `POST` | `/api/users/me/telegram` | `linkTelegram` | Mini App orqali Telegram akkauntni ulash | ✅ Faol |
| 215 | Users | `DELETE` | `/api/users/me/telegram` | `unlinkTelegram` | Telegram hisobini uzish | ✅ Faol |
| 216 | Users | `GET` | `/api/users/me/telegram-link-token` | `getTelegramLinkToken` | Telegram hisobini ulash havolasini olish | ✅ Faol |
| 217 | Workspace | `GET` | `/api/workspaces` | `getMyWorkspaces` | Foydalanuvchining workspace lari ro'yxatini olish | ✅ Faol |
| 218 | Workspace | `POST` | `/api/workspaces` | `createWorkspace` | Yangi workspace yaratish | ✅ Faol |
| 219 | Workspace | `GET` | `/api/workspaces/{id}` | `getWorkspaceById` | Bitta workspace ma'lumotlarini ID orqali olish | ✅ Faol |
| 220 | Workspace | `PUT` | `/api/workspaces/{id}` | `updateWorkspace` | Mavjud workspace ni tahrirlash | ✅ Faol |
| 221 | Workspace | `DELETE` | `/api/workspaces/{id}` | `deleteWorkspace` | Workspace ni o'chirish | ✅ Faol |
| 222 | Workspace Invitations | `POST` | `/api/invitations/by-id/{id}/accept` | `acceptWorkspaceInvitationById` | Taklifni ID bo'yicha qabul qilish (/me ro'yxatidan) | ✅ Faol |
| 223 | Workspace Invitations | `POST` | `/api/invitations/by-id/{id}/reject` | `rejectWorkspaceInvitationById` | Taklifni ID bo'yicha rad etish (/me ro'yxatidan) | ✅ Faol |
| 224 | Workspace Invitations | `GET` | `/api/invitations/me` | `getMyPendingInvitations` | Menga kelgan faol takliflarni ko'rish | ✅ Faol |
| 225 | Workspace Invitations | `PATCH` | `/api/invitations/{id}/accept` | `acceptWorkspaceInvitationLegacy` | Taklifni qabul qilish (Legacy PATCH) | ✅ Faol |
| 226 | Workspace Invitations | `GET` | `/api/invitations/{id}/details` | `getInvitationDetails` | Taklifnoma to'liq ma'lumotlarini olish (Ichki/Batafsil) | ✅ Faol |
| 227 | Workspace Invitations | `PATCH` | `/api/invitations/{id}/reject` | `rejectWorkspaceInvitationLegacy` | Taklifni rad etish (Legacy PATCH) | ✅ Faol |
| 228 | Workspace Invitations | `GET` | `/api/invitations/{token}` | `getPublicInvitationPreview` | Ommaviy taklifnoma ma'lumotlarini olish (Minimal/Xavfsiz) | ✅ Faol |
| 229 | Workspace Invitations | `POST` | `/api/invitations/{token}/accept` | `acceptWorkspaceInvitationByToken` | Taklifni qabul qilish | ✅ Faol |
| 230 | Workspace Invitations | `POST` | `/api/invitations/{token}/reject` | `rejectWorkspaceInvitationByToken` | Taklifni rad etish | ✅ Faol |
| 231 | Workspace Invitations | `GET` | `/api/workspaces/{workspaceId}/invites` | `getWorkspaceInvitations` | Workspace takliflarini ko'rish (Admin/Owner) | ✅ Faol |
| 232 | Workspace Invitations | `POST` | `/api/workspaces/{workspaceId}/invites` | `createWorkspaceEmailInvitation` | Email orqali taklif yuborish (Admin/Owner) | ✅ Faol |
| 233 | Workspace Invitations | `POST` | `/api/workspaces/{workspaceId}/invites/link` | `createWorkspaceLinkInvitation` | Havola orqali taklif yaratish (Admin/Owner) | ✅ Faol |
| 234 | Workspace Invitations | `POST` | `/api/workspaces/{workspaceId}/invites/link/regenerate` | `regenerateWorkspaceLinkInvitation` | Taklif havolasini yangilash (Admin/Owner) | ✅ Faol |
| 235 | Workspace Invitations | `POST` | `/api/workspaces/{workspaceId}/invites/telegram-link` | `createTelegramInviteLink` | Telegram taklif havolasini yaratish (Admin/Owner) | ✅ Faol |
| 236 | Workspace Invitations | `POST` | `/api/workspaces/{workspaceId}/invites/test-email` | `testBrevoEmailSending` | Brevo email yuborilishini tekshirish (Admin/Owner) | ✅ Faol |
| 237 | Workspace Invitations | `DELETE` | `/api/workspaces/{workspaceId}/invites/{id}` | `cancelWorkspaceInvitation` | Taklifni bekor qilish (Admin/Owner) | ✅ Faol |
| 238 | Workspace Invitations | `POST` | `/api/workspaces/{workspaceId}/invites/{id}/resend` | `resendWorkspaceEmailInvitation` | Email taklifnomani qayta yuborish (Admin/Owner) | ✅ Faol |
| 239 | Workspace Members | `GET` | `/api/workspaces/{workspaceId}/members` | `getWorkspaceMembers` | Workspace a'zolari ro'yxatini rollari bilan olish | ✅ Faol |
| 240 | Workspace Members | `POST` | `/api/workspaces/{workspaceId}/members` | `inviteWorkspaceMember` | Workspace ga yangi a'zo taklif qilish / qo'shish | ✅ Faol |
| 241 | Workspace Members | `DELETE` | `/api/workspaces/{workspaceId}/members/{userId}` | `removeWorkspaceMember` | Workspace a'zosini chiqarib yuborish yoki jamoani tark etish | ✅ Faol |
| 242 | Workspace Members | `PATCH` | `/api/workspaces/{workspaceId}/members/{userId}` | `updateWorkspaceMemberRole` | Workspace a'zosining rolini o'zgartirish | ✅ Faol |
| 243 | platform-control-controller | `GET` | `/api/admin/control/audit` | `audit` | - | ✅ Faol |
| 244 | platform-control-controller | `GET` | `/api/admin/control/flags` | `flags` | - | ✅ Faol |
| 245 | platform-control-controller | `PUT` | `/api/admin/control/flags/{key}` | `flag` | - | ✅ Faol |
| 246 | platform-control-controller | `GET` | `/api/admin/control/health` | `health` | - | ✅ Faol |
| 247 | platform-control-controller | `PUT` | `/api/admin/control/users/{id}/blocked` | `block` | - | ✅ Faol |
| 248 | platform-control-controller | `POST` | `/api/admin/control/workspaces/{id}/remove` | `removeWorkspace` | - | ✅ Faol |
