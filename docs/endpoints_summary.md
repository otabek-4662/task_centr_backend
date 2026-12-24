# OpenAPI Hujjati — Barcha Endpointlar va OperationId lar Ro'yxati

| # | Tag | HTTP Metod | Endpoint URL | OperationId | Tavsif | Holati |
|---|---|---|---|---|---|---|
| 1 | Admin Panel | `GET` | `/api/admin/audit` | `getAuditLogs` | Platforma audit jurnali | ✅ Faol |
| 2 | Admin Panel | `POST` | `/api/admin/cache/evict` | `evictAllCaches` | Barcha keshlarni tozalash | ✅ Faol |
| 3 | Admin Panel | `GET` | `/api/admin/dashboard` | `getDashboardStats` | Tizim ko'rsatkichlari (Dashboard) | ✅ Faol |
| 4 | Admin Panel | `GET` | `/api/admin/email-delivery` | `emailDelivery` | Navbatdagi barcha xatlar soni, holatlari va xavfsiz xato kodlari | ✅ Faol |
| 5 | Admin Panel | `GET` | `/api/admin/jobs` | `getSystemJobs` | Fon xizmatlari (Background Jobs) | ✅ Faol |
| 6 | Admin Panel | `POST` | `/api/admin/jobs/{jobKey}/trigger` | `triggerSystemJob` | Fon xizmatini qo'lda ishga tushirish | ✅ Faol |
| 7 | Admin Panel | `POST` | `/api/admin/notifications/broadcast` | `broadcastAppNotification` | Barcha faol akkauntlarga ilova ichida xabarnoma yuborish | ✅ Faol |
| 8 | Admin Panel | `POST` | `/api/admin/telegram/broadcast` | `broadcastTelegramMessage` | Telegram orqali ommaviy xabarnoma (Broadcast) | ✅ Faol |
| 9 | Admin Panel | `GET` | `/api/admin/users` | `getUsers` | Foydalanuvchilar ro'yxati | ✅ Faol |
| 10 | Admin Panel | `DELETE` | `/api/admin/users/{userId}` | `deleteUser` | Foydalanuvchini o'chirish | ✅ Faol |
| 11 | Admin Panel | `POST` | `/api/admin/users/{userId}/delete-with-transfer` | `transferAndDelete` | Akkauntni o‘chirish va ish maydonlarini yangi egalarga topshirish | ✅ Faol |
| 12 | Admin Panel | `POST` | `/api/admin/users/{userId}/restore` | `restore` | O‘chirilgan akkauntni 7 kun ichida tiklash | ✅ Faol |
| 13 | Admin Panel | `PUT` | `/api/admin/users/{userId}/role` | `updateUserRole` | Foydalanuvchi rolini yangilash | ✅ Faol |
| 14 | Admin Panel | `GET` | `/api/admin/workspaces` | `getWorkspaces` | Ish maydonlari ro'yxati | ✅ Faol |
| 15 | Admin Panel | `DELETE` | `/api/admin/workspaces/{workspaceId}` | `deleteWorkspace_1` | Ish maydonini o'chirish | ✅ Faol |
| 16 | Attachments | `DELETE` | `/api/attachments/{attachmentId}` | `deleteTaskAttachment` | Biriktirilgan faylni o'chirish | ✅ Faol |
| 17 | Attachments | `GET` | `/api/attachments/{attachmentId}/download` | `downloadTaskAttachment` | Faylni yuklab olish yoki ko'rish | ✅ Faol |
| 18 | Attachments | `GET` | `/api/tasks/{taskId}/attachments` | `getTaskAttachments` | Taskka biriktirilgan barcha fayllar ro'yxatini olish | ✅ Faol |
| 19 | Attachments | `POST` | `/api/tasks/{taskId}/attachments` | `uploadTaskAttachment` | Taskka fayl yoki rasm yuklash | ✅ Faol |
| 20 | Auth | `POST` | `/api/auth/forgot-password` | `forgotPassword` | Parolni tiklash havolasini so'rash | ✅ Faol |
| 21 | Auth | `POST` | `/api/auth/login` | `loginUser` | Tizimga kirish | ✅ Faol |
| 22 | Auth | `POST` | `/api/auth/logout` | `logoutUser` | Sessiyani yakunlash | ✅ Faol |
| 23 | Auth | `POST` | `/api/auth/refresh` | `refreshToken` | Kirish tokenini yangilash | ✅ Faol |
| 24 | Auth | `POST` | `/api/auth/register` | `registerUser` | Ro'yxatdan o'tish | ✅ Faol |
| 25 | Auth | `POST` | `/api/auth/reset-password` | `resetPassword` | Yangi parol o'rnatish | ✅ Faol |
| 26 | Auth | `POST` | `/api/v1/auth/forgot-password` | `v1ForgotPassword` | Eski yo'l orqali parolni tiklash havolasini so'rash | ⚠️ Deprecated |
| 27 | Auth | `POST` | `/api/v1/auth/login` | `v1LoginUser` | Eski yo'l orqali tizimga kirish | ⚠️ Deprecated |
| 28 | Auth | `POST` | `/api/v1/auth/logout` | `v1LogoutUser` | Eski yo'l orqali sessiyani yakunlash | ⚠️ Deprecated |
| 29 | Auth | `POST` | `/api/v1/auth/refresh` | `v1RefreshToken` | Eski yo'l orqali kirish tokenini yangilash | ⚠️ Deprecated |
| 30 | Auth | `POST` | `/api/v1/auth/register` | `v1RegisterUser` | Eski yo'l orqali ro'yxatdan o'tish | ⚠️ Deprecated |
| 31 | Auth | `POST` | `/api/v1/auth/reset-password` | `v1ResetPassword` | Eski yo'l orqali yangi parol o'rnatish | ⚠️ Deprecated |
| 32 | Auth | `GET` | `/api/v2/auth/2fa` | `twoFactor` | Ikki bosqichli tasdiqlash holati va bog‘langan kanallar | ✅ Faol |
| 33 | Auth | `PUT` | `/api/v2/auth/2fa` | `configureTwoFactor` | Ikki bosqichli tasdiqlashni yoqish yoki o‘chirish | ✅ Faol |
| 34 | Auth | `POST` | `/api/v2/auth/channel/gmail` | `startGmailLink` | - | ✅ Faol |
| 35 | Auth | `POST` | `/api/v2/auth/channel/gmail/{flowId}/verify` | `verifyGmailLink` | - | ✅ Faol |
| 36 | Auth | `POST` | `/api/v2/auth/channel/telegram/bot` | `startTelegramBotLink` | - | ✅ Faol |
| 37 | Auth | `POST` | `/api/v2/auth/channel/telegram/mini-app` | `linkTelegramMiniApp` | - | ✅ Faol |
| 38 | Auth | `POST` | `/api/v2/auth/gmail/change` | `startGmailChange` | Joriy parolni tekshirish va yangi Gmailga tasdiq yuborish | ✅ Faol |
| 39 | Auth | `POST` | `/api/v2/auth/gmail/change/{flowId}/verify` | `verifyGmailChange` | Yangi Gmailni tasdiqlash va akkaunt sessiyalarini tugatish | ✅ Faol |
| 40 | Auth | `POST` | `/api/v2/auth/gmail/login` | `startGmailLogin` | Gmail bilan kirishni boshlash | ✅ Faol |
| 41 | Auth | `POST` | `/api/v2/auth/gmail/login/{flowId}/complete` | `completeGmailLogin` | Akkauntni tanlash va sessiya yoki VERIFY_DEVICE qadamini olish | ✅ Faol |
| 42 | Auth | `POST` | `/api/v2/auth/gmail/login/{flowId}/verify` | `verifyGmailLogin` | Kirish uchun Gmailni tasdiqlash va akkauntlarni olish | ✅ Faol |
| 43 | Auth | `POST` | `/api/v2/auth/gmail/reset` | `startGmailReset` | Gmail orqali parolni tiklashni boshlash | ✅ Faol |
| 44 | Auth | `POST` | `/api/v2/auth/gmail/reset/{flowId}/complete` | `completeGmailReset` | Faqat tanlangan akkaunt parolini tiklash va uning sessiyalarini tugatish | ✅ Faol |
| 45 | Auth | `POST` | `/api/v2/auth/gmail/reset/{flowId}/verify` | `verifyGmailReset` | Parolni tiklash uchun Gmailni tasdiqlash va akkauntlarni olish | ✅ Faol |
| 46 | Auth | `POST` | `/api/v2/auth/login` | `login` | Parol bilan kirish va zarur tasdiqlash qadamini olish | ✅ Faol |
| 47 | Auth | `POST` | `/api/v2/auth/login/{flowId}/send` | `send` | Kirishni tasdiqlash uchun Gmail kodi, havola yoki Telegram kodini yuborish | ✅ Faol |
| 48 | Auth | `POST` | `/api/v2/auth/login/{flowId}/verify` | `verify` | Kirish boshlangan qurilmada kod yoki havolani bir marta tasdiqlash | ✅ Faol |
| 49 | Auth | `POST` | `/api/v2/auth/password/setup` | `startPasswordSetup` | Parolsiz akkauntning bog‘langan Gmail yoki Telegram kanaliga tasdiq yuborish | ✅ Faol |
| 50 | Auth | `POST` | `/api/v2/auth/password/setup/{flowId}/verify` | `verifyPasswordSetup` | Bog‘langan kanalni tasdiqlab dastlabki parolni o‘rnatish | ✅ Faol |
| 51 | Auth | `POST` | `/api/v2/auth/register` | `register` | - | ✅ Faol |
| 52 | Auth | `POST` | `/api/v2/auth/register/gmail` | `startGmailRegistration` | - | ✅ Faol |
| 53 | Auth | `POST` | `/api/v2/auth/register/gmail/{flowId}/verify` | `verifyGmailRegistration` | - | ✅ Faol |
| 54 | Auth | `GET` | `/api/v2/auth/sessions` | `sessions` | Faol sessiyalar, joriy qurilma va oxirgi faollik (UTC) | ✅ Faol |
| 55 | Auth | `DELETE` | `/api/v2/auth/sessions/others` | `endOtherSessions` | Joriy sessiyadan boshqa barcha sessiyalarni tugatish | ✅ Faol |
| 56 | Auth | `DELETE` | `/api/v2/auth/sessions/{id}` | `endSession` | Tanlangan sessiyani tugatish | ✅ Faol |
| 57 | Board | `GET` | `/api/workspaces/{workspaceId}/board` | `getKanbanBoard` | Workspace doskasini barcha ustunlar va ularning vazifalari bilan olish | ✅ Faol |
| 58 | Board | `GET` | `/api/workspaces/{workspaceId}/board/init` | `getKanbanBoardInit` | Workspace doskasini yangi formatda olish | ✅ Faol |
| 59 | Calendar | `GET` | `/api/calendar/feed/{token}` | `getCalendarFeed` | Ommaviy iCal (.ics) kalendar oqimi (Google Calendar / Apple Calendar ulanishi) | ✅ Faol |
| 60 | Calendar | `GET` | `/api/calendar/feed/{token}.ics` | `getCalendarFeed_1` | Ommaviy iCal (.ics) kalendar oqimi (Google Calendar / Apple Calendar ulanishi) | ✅ Faol |
| 61 | Calendar | `GET` | `/api/users/me/calendar-link` | `getCalendarLink` | Foydalanuvchining shaxsiy iCal va Google Calendar havolasini olish | ✅ Faol |
| 62 | Chat | `GET` | `/api/chat/conversations` | `getDirectChatConversations` | DM suhbatlar ro'yxati (oxirgi xabar + unread count) | ✅ Faol |
| 63 | Chat | `POST` | `/api/chat/direct` | `sendDirectChatMessage` | Shaxsiy (DM) xabar yuborish | ✅ Faol |
| 64 | Chat | `GET` | `/api/chat/direct/{otherUserId}` | `getDirectChatMessages` | Foydalanuvchi bilan shaxsiy yozishmalar tarixini olish | ✅ Faol |
| 65 | Chat | `POST` | `/api/chat/direct/{otherUserId}/read-all` | `markAllDirectChatMessagesAsRead` | Suhbatdagi barcha xabarlarni o'qilgan deb belgilash | ✅ Faol |
| 66 | Chat | `GET` | `/api/chat/direct/{otherUserId}/search` | `searchDirectChatMessages` | DM suhbatdan xabar qidirish | ✅ Faol |
| 67 | Chat | `PUT` | `/api/chat/messages/{messageId}` | `editChatMessage` | Xabarni tahrirlash | ✅ Faol |
| 68 | Chat | `DELETE` | `/api/chat/messages/{messageId}` | `deleteChatMessage` | Xabarni o'chirish (hammadan) | ✅ Faol |
| 69 | Chat | `POST` | `/api/chat/messages/{messageId}/read` | `markChatMessageAsRead` | Xabarni o'qilgan deb belgilash | ✅ Faol |
| 70 | Chat | `GET` | `/api/chat/online` | `getOnlineChatUsers` | Hozir online foydalanuvchilar ro'yxati | ✅ Faol |
| 71 | Chat | `GET` | `/api/chat/public` | `getPublicChatMessages` | Umumiy chat xabarlarini sahifalab olish | ✅ Faol |
| 72 | Chat | `POST` | `/api/chat/public` | `sendPublicChatMessage` | Umumiy chatga xabar yuborish | ✅ Faol |
| 73 | Chat | `GET` | `/api/chat/public/search` | `searchPublicChatMessages` | Umumiy chatdan xabar qidirish | ✅ Faol |
| 74 | Chat | `GET` | `/api/chat/search` | `searchAllChatMessages` | Barcha ko'rinadigan xabarlar orasidan qidirish (Public + DM) | ✅ Faol |
| 75 | Chat | `GET` | `/api/chat/users` | `getChatUsers` | Chat uchun foydalanuvchilar ro'yxati (online holati bilan) | ✅ Faol |
| 76 | Chat | `POST` | `/api/chat/{messageId}/reactions` | `toggleChatMessageReaction` | Xabarga reaksiya qo'shish yoki olib tashlash (toggle) | ✅ Faol |
| 77 | Checklists | `GET` | `/api/tasks/{taskId}/checklists` | `getTaskChecklists` | Taskning barcha checklistlarini olish | ✅ Faol |
| 78 | Checklists | `POST` | `/api/tasks/{taskId}/checklists` | `createTaskChecklistItem` | Yangi checklist bandi qo'shish | ✅ Faol |
| 79 | Checklists | `PUT` | `/api/tasks/{taskId}/checklists/{itemId}` | `updateTaskChecklistItem` | Checklist bandini yangilash (sarlavha yoki bajarilganlik) | ✅ Faol |
| 80 | Checklists | `DELETE` | `/api/tasks/{taskId}/checklists/{itemId}` | `deleteTaskChecklistItem` | Checklist bandini o'chirish | ✅ Faol |
| 81 | Columns | `GET` | `/api/workspaces/{workspaceId}/columns` | `getWorkspaceColumns` | Workspace ga tegishli ustunlar ro'yxatini olish | ✅ Faol |
| 82 | Columns | `POST` | `/api/workspaces/{workspaceId}/columns` | `createWorkspaceColumn` | Yangi ustun yaratish | ✅ Faol |
| 83 | Columns | `PATCH` | `/api/workspaces/{workspaceId}/columns` | `reorderWorkspaceColumnsLegacy` | Ustunlar tartibini o'zgartirish (eski variant) | ⚠️ Deprecated |
| 84 | Columns | `PATCH` | `/api/workspaces/{workspaceId}/columns/reorder` | `reorderWorkspaceColumns` | Ustunlar tartibini ID lar ro'yxati orqali yangilash (oddiy massiv: ['col1', 'col2']) | ✅ Faol |
| 85 | Columns | `PUT` | `/api/workspaces/{workspaceId}/columns/{id}` | `updateWorkspaceColumn` | Ustunni to'liq yangilash | ✅ Faol |
| 86 | Columns | `DELETE` | `/api/workspaces/{workspaceId}/columns/{id}` | `deleteWorkspaceColumn` | Ustunni o'chirish | ✅ Faol |
| 87 | Columns | `PATCH` | `/api/workspaces/{workspaceId}/columns/{id}` | `patchWorkspaceColumn` | Ustunni qisman yangilash | ✅ Faol |
| 88 | Comments | `GET` | `/api/tasks/{taskId}/comments` | `getTaskComments` | Task izohlari ro'yxatini sahifalab olish | ✅ Faol |
| 89 | Comments | `POST` | `/api/tasks/{taskId}/comments` | `createTaskComment` | Taskka yangi izoh qo'shish | ✅ Faol |
| 90 | Comments | `PUT` | `/api/tasks/{taskId}/comments/{commentId}` | `updateTaskComment` | Izohni tahrirlash | ✅ Faol |
| 91 | Comments | `DELETE` | `/api/tasks/{taskId}/comments/{commentId}` | `deleteTaskComment` | Izohni o'chirish | ✅ Faol |
| 92 | Config | `GET` | `/api/v1/config/public` | `getPublicSystemConfig` | Get public config | ✅ Faol |
| 93 | Contacts | `GET` | `/api/contacts` | `getMyContacts` | Shaxsiy kontaktlar ro'yxatini olish | ✅ Faol |
| 94 | Contacts | `POST` | `/api/contacts` | `addContact` | Shaxsiy kontakt qo'shish | ✅ Faol |
| 95 | Contacts | `DELETE` | `/api/contacts/{contactUserId}` | `deleteContact` | Shaxsiy kontaktni o'chirish | ✅ Faol |
| 96 | Directions | `GET` | `/api/workspaces/{workspaceId}/directions` | `getWorkspaceDirections` | Workspace ga tegishli barcha yo'nalishlarni olish | ✅ Faol |
| 97 | Directions | `POST` | `/api/workspaces/{workspaceId}/directions` | `createWorkspaceDirection` | Yangi yo'nalish qo'shish | ✅ Faol |
| 98 | Directions | `PUT` | `/api/workspaces/{workspaceId}/directions/{id}` | `updateWorkspaceDirection` | Yo'nalishni tahrirlash (nomi, rangi) | ✅ Faol |
| 99 | Directions | `DELETE` | `/api/workspaces/{workspaceId}/directions/{id}` | `deleteWorkspaceDirection` | Yo'nalishni o'chirish (Faqat OWNER/ADMIN) | ✅ Faol |
| 100 | Export | `GET` | `/api/workspaces/{workspaceId}/export/csv` | `exportWorkspaceTasksToCsv` | Workspace dagi barcha vazifalarni CSV formatida yuklash | ✅ Faol |
| 101 | Export | `GET` | `/api/workspaces/{workspaceId}/export/daily-report.pdf` | `exportWorkspaceDailyReportPdf` | Workspace ning kunlik hisobotini PDF formatida yuklash | ✅ Faol |
| 102 | Files | `GET` | `/api/files/chat-attachments/{fileName}` | `downloadChatAttachmentFile` | Chat biriktirmasini yuklab olish yoki ko'rish | ✅ Faol |
| 103 | Files | `POST` | `/api/files/upload` | `uploadGeneralFile` | Fayl yuklash (xabar biriktirmasi uchun) | ✅ Faol |
| 104 | Files | `GET` | `/api/files/{fileName}` | `downloadGeneralFile` | Faylni yuklab olish yoki ko'rish | ✅ Faol |
| 105 | Focus Timers | `GET` | `/api/timers/active` | `getActiveTimer` | Joriy foydalanuvchining faol taymerini olish | ✅ Faol |
| 106 | Focus Timers | `POST` | `/api/timers/start` | `startTimer` | Pomodoro taymerini boshlash | ✅ Faol |
| 107 | Focus Timers | `POST` | `/api/timers/stop` | `stopTimer` | Faol Pomodoro taymerini to'xtatish va ishlangan vaqtni yozish | ✅ Faol |
| 108 | Labels | `GET` | `/api/workspaces/{workspaceId}/labels` | `getWorkspaceLabels` | Workspace ga tegishli barcha labellarni olish | ✅ Faol |
| 109 | Labels | `POST` | `/api/workspaces/{workspaceId}/labels` | `createWorkspaceLabel` | Yangi label yaratish | ✅ Faol |
| 110 | Labels | `PUT` | `/api/workspaces/{workspaceId}/labels/{id}` | `updateWorkspaceLabel` | Label ni yangilash | ✅ Faol |
| 111 | Labels | `DELETE` | `/api/workspaces/{workspaceId}/labels/{id}` | `deleteWorkspaceLabel` | Label ni o'chirish | ✅ Faol |
| 112 | Notifications | `GET` | `/api/notifications` | `getMyNotifications` | Mening bildirishnomalarim ro'yxatini olish (Pageable) | ✅ Faol |
| 113 | Notifications | `PUT` | `/api/notifications/read-all` | `markAllNotificationsAsRead` | Barcha o'qilmaganlarni o'qilgan deb belgilash | ✅ Faol |
| 114 | Notifications | `PUT` | `/api/notifications/{id}/read` | `markNotificationAsRead` | Bildirishnomani o'qilgan deb belgilash | ✅ Faol |
| 115 | Reports | `GET` | `/api/workspaces/{workspaceId}/reports/sprints/{sprintId}` | `getSprintSummaryReport` | Muayyan Sprint bo'yicha ishlash tezligi (Burn-down) hisobotini olish | ✅ Faol |
| 116 | Reports | `GET` | `/api/workspaces/{workspaceId}/reports/summary` | `getWorkspaceSummaryReport` | Loyiha bo'yicha umumiy hisobot va xodimlar ish yukini olish | ✅ Faol |
| 117 | Sprints | `GET` | `/api/workspaces/{workspaceId}/backlog` | `getWorkspaceBacklog` | Workspace Backlog vazifalari ro'yxatini olish (sprintsiz tasklar) | ✅ Faol |
| 118 | Sprints | `GET` | `/api/workspaces/{workspaceId}/sprints` | `listWorkspaceSprints` | Workspacedagi sprintlar ro'yxatini olish (status bo'yicha filter qilish mumkin) | ✅ Faol |
| 119 | Sprints | `POST` | `/api/workspaces/{workspaceId}/sprints` | `createWorkspaceSprint` | Yangi sprint yaratish | ✅ Faol |
| 120 | Sprints | `GET` | `/api/workspaces/{workspaceId}/sprints/{id}` | `getWorkspaceSprintById` | Sprint ma'lumotlarini id bo'yicha olish | ✅ Faol |
| 121 | Sprints | `PUT` | `/api/workspaces/{workspaceId}/sprints/{id}` | `updateWorkspaceSprint` | Sprintni tahrirlash | ✅ Faol |
| 122 | Sprints | `DELETE` | `/api/workspaces/{workspaceId}/sprints/{id}` | `deleteWorkspaceSprint` | Sprintni o'chirish (vazifalar backlogga qaytariladi) | ✅ Faol |
| 123 | Sprints | `POST` | `/api/workspaces/{workspaceId}/sprints/{id}/complete` | `completeWorkspaceSprint` | Sprintni yakunlash (COMPLETED holatiga o'tkazish) | ✅ Faol |
| 124 | Sprints | `POST` | `/api/workspaces/{workspaceId}/sprints/{id}/start` | `startWorkspaceSprint` | Sprintni boshlash (ACTIVE holatiga o'tkazish) | ✅ Faol |
| 125 | Sprints | `GET` | `/api/workspaces/{workspaceId}/sprints/{id}/tasks` | `getSprintTasks` | Sprintdagi barcha vazifalarni olish | ✅ Faol |
| 126 | Sprints | `POST` | `/api/workspaces/{workspaceId}/sprints/{id}/tasks` | `addTasksToSprint` | Vazifalarni sprintga biriktirish | ✅ Faol |
| 127 | Sprints | `DELETE` | `/api/workspaces/{workspaceId}/sprints/{id}/tasks/{taskId}` | `removeTaskFromSprint` | Vazifani sprintdan chiqarib backlogga qaytarish | ✅ Faol |
| 128 | Task Activities | `GET` | `/api/tasks/{taskId}/activities` | `getTaskActivities` | Task o'zgarishlar tarixini sahifalab olish (History) | ✅ Faol |
| 129 | Task Activities | `GET` | `/api/workspaces/{workspaceId}/activities` | `getWorkspaceActivities` | Workspace bo'yicha barcha vazifalar o'zgarishlar tarixini (Activity Feed) sahifalab olish | ✅ Faol |
| 130 | Task Dependencies | `GET` | `/api/tasks/{taskId}/dependencies` | `getDependencies` | Vazifaning bog'liqliklarini olish | ✅ Faol |
| 131 | Task Dependencies | `POST` | `/api/tasks/{taskId}/dependencies` | `addDependency` | Vazifaga yangi to'siq (Blocker) bog'liqlik qo'shish | ✅ Faol |
| 132 | Task Dependencies | `DELETE` | `/api/tasks/{taskId}/dependencies/{dependencyId}` | `removeDependency` | Bog'liqlikni o'chirish | ✅ Faol |
| 133 | Tasks | `POST` | `/api/v2/workspaces/{workspaceId}/tasks` | `createTaskV2` | Vazifa yaratish (v2 moslik yo‘li) | ⚠️ Deprecated |
| 134 | Tasks | `GET` | `/api/workspaces/{workspaceId}/tasks` | `listWorkspaceTasks` | Workspace ga tegishli vazifalar ro'yxatini olish (qidiruv, filter va pagination bilan) | ✅ Faol |
| 135 | Tasks | `POST` | `/api/workspaces/{workspaceId}/tasks` | `createWorkspaceTask` | Yangi vazifa yaratish | ✅ Faol |
| 136 | Tasks | `POST` | `/api/workspaces/{workspaceId}/tasks/columns/{columnId}/rebalance` | `rebalanceColumnLexoRanks` | Ustundagi barcha vazifalar LexoRank tartibini qayta muvozanatlash (Rebalance) | ⚠️ Deprecated |
| 137 | Tasks | `GET` | `/api/workspaces/{workspaceId}/tasks/{id}` | `getWorkspaceTaskById` | Bitta vazifani ID orqali olish (batafsil ma'lumotlari bilan) | ✅ Faol |
| 138 | Tasks | `PUT` | `/api/workspaces/{workspaceId}/tasks/{id}` | `updateWorkspaceTask` | Vazifani yangilash (PUT moslik yo'li) | ⚠️ Deprecated |
| 139 | Tasks | `DELETE` | `/api/workspaces/{workspaceId}/tasks/{id}` | `deleteWorkspaceTask` | Vazifani o'chirish | ✅ Faol |
| 140 | Tasks | `PATCH` | `/api/workspaces/{workspaceId}/tasks/{id}` | `patchWorkspaceTask` | Vazifani qisman yangilash | ✅ Faol |
| 141 | Tasks | `POST` | `/api/workspaces/{workspaceId}/tasks/{id}/archive` | `archiveWorkspaceTask` | Vazifani arxivga olish | ✅ Faol |
| 142 | Tasks | `POST` | `/api/workspaces/{workspaceId}/tasks/{id}/assign` | `toggleTaskAssignee` | Vazifaga foydalanuvchini biriktirish / olib tashlash | ✅ Faol |
| 143 | Tasks | `PATCH` | `/api/workspaces/{workspaceId}/tasks/{id}/reorder` | `reorderWorkspaceTask` | Vazifaning o'rnini (rank) va ustunini yangilash (Lexorank) | ✅ Faol |
| 144 | Tasks | `GET` | `/api/workspaces/{workspaceId}/tasks/{id}/subtasks` | `getTaskSubtasks` | Ota vazifaga biriktirilgan ostki vazifalar (Subtasks) ro'yxatini olish | ✅ Faol |
| 145 | Tasks | `POST` | `/api/workspaces/{workspaceId}/tasks/{id}/unarchive` | `unarchiveWorkspaceTask` | Vazifani arxivdan chiqarish | ✅ Faol |
| 146 | Tasks | `POST` | `/api/workspaces/{workspaceId}/tasks/{id}/watch` | `toggleTaskWatch` | Vazifani kuzatish / kuzatishni to'xtatish (Watch) | ✅ Faol |
| 147 | Tasks | `GET` | `/api/workspaces/{workspaceId}/tasks/{id}/worklogs` | `getTaskWorklogs` | Vazifa bo'yicha sarflangan ish vaqti (Worklogs) tarixini olish | ✅ Faol |
| 148 | Tasks | `POST` | `/api/workspaces/{workspaceId}/tasks/{id}/worklogs` | `addTaskWorklog` | Vazifaga sarflangan ish vaqtini (Worklog) qo'shish | ✅ Faol |
| 149 | Tasks Direct | `GET` | `/api/tasks/{id}` | `getTaskDirectById` | Vazifani bevosita ID orqali olish (eski/dublikat endpoint) | ⚠️ Deprecated |
| 150 | Tasks Direct | `GET` | `/api/tasks/{id}/details` | `getTaskDetails` | Vazifa to'liq ma'lumotlarini olish | ✅ Faol |
| 151 | Telegram Auth | `POST` | `/api/auth/telegram` | `loginWithTelegram` | Telegram Mini App orqali tizimga kirish | ✅ Faol |
| 152 | Telegram Auth | `POST` | `/api/auth/telegram/pending-invite` | `createPendingTelegramInvite_1` | Telegram uchun taklifni vaqtincha saqlash | ✅ Faol |
| 153 | Telegram Auth | `POST` | `/api/v1/auth/telegram` | `loginWithTelegram_1` | Eski yo'l orqali Telegram Mini App tizimiga kirish | ⚠️ Deprecated |
| 154 | Telegram Auth | `POST` | `/api/v1/auth/telegram/pending-invite` | `createPendingTelegramInvite` | Eski yo'l orqali Telegram taklifini saqlash | ⚠️ Deprecated |
| 155 | Telegram Auth | `POST` | `/api/v2/auth/telegram/accounts` | `add` | - | ✅ Faol |
| 156 | Telegram Auth | `POST` | `/api/v2/auth/telegram/android/exchange` | `androidExchange` | Android bir martalik kodini Telegram akkaunt tanloviga almashtirish | ✅ Faol |
| 157 | Telegram Auth | `GET` | `/api/v2/auth/telegram/authorize` | `authorize` | - | ✅ Faol |
| 158 | Telegram Auth | `GET` | `/api/v2/auth/telegram/callback` | `callback` | - | ✅ Faol |
| 159 | Telegram Auth | `POST` | `/api/v2/auth/telegram/mini-app` | `miniApp` | - | ✅ Faol |
| 160 | Telegram Auth | `GET` | `/api/v2/auth/telegram/options` | `options` | - | ✅ Faol |
| 161 | Telegram Auth | `POST` | `/api/v2/auth/telegram/select` | `select` | - | ✅ Faol |
| 162 | Telegram Auth | `POST` | `/api/v2/auth/telegram/select-login` | `selectLogin` | Telegram akkauntini tanlash va kerak bo‘lsa qurilmani tasdiqlash | ✅ Faol |
| 163 | Users | `GET` | `/api/auth/me` | `getCurrentUserLegacy` | Eski yo'l orqali joriy profilni olish | ⚠️ Deprecated |
| 164 | Users | `GET` | `/api/me` | `getCurrentUser` | Joriy foydalanuvchi profilini olish | ✅ Faol |
| 165 | Users | `GET` | `/api/users` | `getWorkspaceUsers` | Ishchi maydon foydalanuvchilarini olish | ✅ Faol |
| 166 | Users | `PATCH` | `/api/users/me` | `updateCurrentUserProfile` | Profil ma'lumotlarini tahrirlash | ✅ Faol |
| 167 | Users | `POST` | `/api/users/me/change-password` | `changePassword` | Parolni o'zgartirish | ✅ Faol |
| 168 | Users | `GET` | `/api/users/me/tasks` | `getMyAssignedTasks` | Menga biriktirilgan vazifalarni olish | ✅ Faol |
| 169 | Users | `POST` | `/api/users/me/telegram` | `linkTelegram` | Mini App orqali Telegram akkauntni ulash | ✅ Faol |
| 170 | Users | `DELETE` | `/api/users/me/telegram` | `unlinkTelegram` | Telegram hisobini uzish | ✅ Faol |
| 171 | Users | `GET` | `/api/users/me/telegram-link-token` | `getTelegramLinkToken` | Telegram hisobini ulash havolasini olish | ✅ Faol |
| 172 | Workspace | `GET` | `/api/workspaces` | `getMyWorkspaces` | Foydalanuvchining workspace lari ro'yxatini olish | ✅ Faol |
| 173 | Workspace | `POST` | `/api/workspaces` | `createWorkspace` | Yangi workspace yaratish | ✅ Faol |
| 174 | Workspace | `GET` | `/api/workspaces/{id}` | `getWorkspaceById` | Bitta workspace ma'lumotlarini ID orqali olish | ✅ Faol |
| 175 | Workspace | `PUT` | `/api/workspaces/{id}` | `updateWorkspace` | Mavjud workspace ni tahrirlash | ✅ Faol |
| 176 | Workspace | `DELETE` | `/api/workspaces/{id}` | `deleteWorkspace` | Workspace ni o'chirish | ✅ Faol |
| 177 | Workspace Invitations | `POST` | `/api/invitations/by-id/{id}/accept` | `acceptWorkspaceInvitationById` | Taklifni ID bo'yicha qabul qilish (/me ro'yxatidan) | ✅ Faol |
| 178 | Workspace Invitations | `POST` | `/api/invitations/by-id/{id}/reject` | `rejectWorkspaceInvitationById` | Taklifni ID bo'yicha rad etish (/me ro'yxatidan) | ✅ Faol |
| 179 | Workspace Invitations | `GET` | `/api/invitations/me` | `getMyPendingInvitations` | Menga kelgan faol takliflarni ko'rish | ✅ Faol |
| 180 | Workspace Invitations | `PATCH` | `/api/invitations/{id}/accept` | `acceptWorkspaceInvitationLegacy` | Taklifni qabul qilish (Legacy PATCH) | ✅ Faol |
| 181 | Workspace Invitations | `GET` | `/api/invitations/{id}/details` | `getInvitationDetails` | Taklifnoma to'liq ma'lumotlarini olish (Ichki/Batafsil) | ✅ Faol |
| 182 | Workspace Invitations | `PATCH` | `/api/invitations/{id}/reject` | `rejectWorkspaceInvitationLegacy` | Taklifni rad etish (Legacy PATCH) | ✅ Faol |
| 183 | Workspace Invitations | `GET` | `/api/invitations/{token}` | `getPublicInvitationPreview` | Ommaviy taklifnoma ma'lumotlarini olish (Minimal/Xavfsiz) | ✅ Faol |
| 184 | Workspace Invitations | `POST` | `/api/invitations/{token}/accept` | `acceptWorkspaceInvitationByToken` | Taklifni qabul qilish | ✅ Faol |
| 185 | Workspace Invitations | `POST` | `/api/invitations/{token}/reject` | `rejectWorkspaceInvitationByToken` | Taklifni rad etish | ✅ Faol |
| 186 | Workspace Invitations | `GET` | `/api/workspaces/{workspaceId}/invites` | `getWorkspaceInvitations` | Workspace takliflarini ko'rish (Admin/Owner) | ✅ Faol |
| 187 | Workspace Invitations | `POST` | `/api/workspaces/{workspaceId}/invites` | `createWorkspaceEmailInvitation` | Email orqali taklif yuborish (Admin/Owner) | ✅ Faol |
| 188 | Workspace Invitations | `POST` | `/api/workspaces/{workspaceId}/invites/link` | `createWorkspaceLinkInvitation` | Havola orqali taklif yaratish (Admin/Owner) | ✅ Faol |
| 189 | Workspace Invitations | `POST` | `/api/workspaces/{workspaceId}/invites/link/regenerate` | `regenerateWorkspaceLinkInvitation` | Taklif havolasini yangilash (Admin/Owner) | ✅ Faol |
| 190 | Workspace Invitations | `POST` | `/api/workspaces/{workspaceId}/invites/telegram-link` | `createTelegramInviteLink` | Telegram taklif havolasini yaratish (Admin/Owner) | ✅ Faol |
| 191 | Workspace Invitations | `POST` | `/api/workspaces/{workspaceId}/invites/test-email` | `testBrevoEmailSending` | Brevo email yuborilishini tekshirish (Admin/Owner) | ✅ Faol |
| 192 | Workspace Invitations | `DELETE` | `/api/workspaces/{workspaceId}/invites/{id}` | `cancelWorkspaceInvitation` | Taklifni bekor qilish (Admin/Owner) | ✅ Faol |
| 193 | Workspace Invitations | `POST` | `/api/workspaces/{workspaceId}/invites/{id}/resend` | `resendWorkspaceEmailInvitation` | Email taklifnomani qayta yuborish (Admin/Owner) | ✅ Faol |
| 194 | Workspace Members | `GET` | `/api/workspaces/{workspaceId}/members` | `getWorkspaceMembers` | Workspace a'zolari ro'yxatini rollari bilan olish | ✅ Faol |
| 195 | Workspace Members | `POST` | `/api/workspaces/{workspaceId}/members` | `inviteWorkspaceMember` | Workspace ga yangi a'zo taklif qilish / qo'shish | ✅ Faol |
| 196 | Workspace Members | `DELETE` | `/api/workspaces/{workspaceId}/members/{userId}` | `removeWorkspaceMember` | Workspace a'zosini chiqarib yuborish yoki jamoani tark etish | ✅ Faol |
| 197 | Workspace Members | `PATCH` | `/api/workspaces/{workspaceId}/members/{userId}` | `updateWorkspaceMemberRole` | Workspace a'zosining rolini o'zgartirish | ✅ Faol |
| 198 | platform-control-controller | `GET` | `/api/admin/control/audit` | `audit` | - | ✅ Faol |
| 199 | platform-control-controller | `GET` | `/api/admin/control/flags` | `flags` | - | ✅ Faol |
| 200 | platform-control-controller | `PUT` | `/api/admin/control/flags/{key}` | `flag` | - | ✅ Faol |
| 201 | platform-control-controller | `GET` | `/api/admin/control/health` | `health` | - | ✅ Faol |
| 202 | platform-control-controller | `PUT` | `/api/admin/control/users/{id}/blocked` | `block` | - | ✅ Faol |
| 203 | platform-control-controller | `POST` | `/api/admin/control/workspaces/{id}/remove` | `removeWorkspace` | - | ✅ Faol |
