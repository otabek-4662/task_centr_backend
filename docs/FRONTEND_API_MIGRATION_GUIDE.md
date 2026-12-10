# Frontend API migratsiyasi

API manzili va autentifikatsiya oqimi saqlangan. Himoyalangan so‘rovlarda amaldagi JWT yoki Telegram Mini App autentifikatsiyasidan foydalaning.

## Vazifalar

| Amal | Tavsiya etilgan so‘rov |
| --- | --- |
| Yaratish | `POST /api/workspaces/{workspaceId}/tasks` |
| O‘qish | `GET /api/workspaces/{workspaceId}/tasks/{id}` |
| Tahrirlash | `PATCH /api/workspaces/{workspaceId}/tasks/{id}` |
| Doskada ko‘chirish | `PATCH /api/workspaces/{workspaceId}/tasks/{id}/reorder` |

Yaratishda kamida `columnId` va `title` yuboring. Ijrochi, yo‘nalish va teglar uchun `assigneeIds`, `directionIds` va `labelIds`ni ishlating. Javobdagi `data.id` resurs manzillari uchun, `data.publicId` ko‘rsatish uchun, `data.lexoRank` tartib uchun ishlatiladi. Eski `key`, `code` va `rank` aliaslari saqlangan.

```json
{
  "columnId": "col-123",
  "title": "To‘lov holatini tekshirish",
  "priority": "HIGH",
  "assigneeIds": ["user-123"]
}
```

PATCH so‘rovida yuborilmagan maydon saqlanadi. `dueDate`, `parentId` yoki `estimatedHours`ni tozalash uchun `null` yuboring. `assigneeIds`, `directionIds` yoki `labelIds` ro‘yxatini tozalash uchun bo‘sh massiv yuboring va shu ro‘yxatning aliaslarini yubormang.

`issueType` va `storyPoints`ni yaratish va tahrirlash yuklamalaridan, qidiruv parametrlaridan hamda kartochka, doska va WebSocket javoblarini o‘qiydigan koddan olib tashlang. Tarixiy sprint va backlog yig‘indilari o‘z maydon nomlari bilan mavjud.

## Moslik yo‘llari

- `POST /api/v2/workspaces/{workspaceId}/tasks` eski mijozlar uchun mavjud. O‘tishda `users`dagi ijrochi ID’larini `assigneeIds`ga o‘tkazing. `direction` nomlarini saqlash yoki ularni `directionIds`ga almashtirish mumkin. Canonical javobda rolga boyitilgan V2 `users` o‘rnida `assignees` keladi. Rol kerak bo‘lsa, ish maydoni a’zolari API’sidan oling.
- `PUT /api/workspaces/{workspaceId}/tasks/{id}` mavjud. Yangi mijozlarda shu manzilga PATCH yuboring.
- `POST /api/workspaces/{workspaceId}/tasks/columns/{columnId}/rebalance` moslik uchun mavjud. Odatdagi yaratish, ko‘chirish va tartibga ta’sir qiladigan tahrirda server zarur bo‘lsa ranklarni qayta hisoblaydi. `COLUMN_REBALANCED` xabaridan keyin doskani qayta yuklang.
- Worklogs, Watch va Subtasks amallari saqlangan. Bitta ijrochini qo‘shish yoki olib tashlash uchun Assign, to‘liq ro‘yxatni almashtirish uchun PATCH ishlating.
- Autentifikatsiya uchun `/api/auth/**` manzillaridan foydalaning. `/api/v1/auth/**` moslik yo‘llari mavjud. Har ikkala `POST …/register` yo‘li hisob yaratilganda `201`, ro‘yxatdan o‘tish o‘chirilganda `503` qaytaradi. Telegram o‘chirilganda Telegram orqali kirish va taklifni saqlash ham `503` qaytaradi.

JSON so‘rovida `Content-Type: application/json` yuboring. Qo‘llab-quvvatlanmaydigan format `415` va `UNSUPPORTED_MEDIA_TYPE` kodini qaytaradi. Xatolar bo‘yicha foydalanuvchi matnini `message`, dastur qarorini `errorCode` va HTTP status orqali oling.

Swagger UI menyusida faol amallar **App (Faol API lar)**, eskirgan amallar **Legacy (Eskirgan API lar)** guruhida ko‘rsatiladi. To‘liq kontraktni serverdagi `/v3/api-docs/0-all` manzilidan yoki repodagi [OpenAPI faylidan](openapi.json) oling.
