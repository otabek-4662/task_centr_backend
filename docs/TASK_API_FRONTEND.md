# Kanban frontendini Task API bilan ulash

So‘rovlar backend domeniga `Authorization: Bearer <token>` bilan yuboriladi. Muvaffaqiyatli javobdagi natija `data` ichida keladi.

Swagger UI menyusida faol amallar uchun **App (Faol API lar)**, eskirgan yo‘llar uchun **Legacy (Eskirgan API lar)** guruhini tanlang. Login yoki registratsiya javobidagi `data.token`ni **Authorize** oynasiga kiriting va shu muhitdagi haqiqiy ID’larni ishlating. Vazifa bilan ishlash ketma-ketligi va so‘rov namunalari `/v3/api-docs/task-workflow` manzilida, to‘liq OpenAPI tavsifi `/v3/api-docs/0-all` manzilida JSON shaklida berilgan.

PATCH’da **Examples** orqali sarlavhani tahrirlash, muddatni `null` bilan tozalash yoki ijrochilar ro‘yxatini almashtirish misolini tanlang. `POST /assign` amali **App** guruhida, eski `PUT` amali **Legacy** guruhida ko‘rsatilgan.

| Amal | So‘rov | Frontendda ishlatilishi |
| --- | --- | --- |
| Doskani ochish | `GET /api/workspaces/{ws}/board/init` | `data[]` ichida ustunlar, har bir ustunda `cards[]`. Kartada `id`, `title`, `lexoRank`, `labels: string[]`, `members: string[]` bor. React ustunidagi `tasks`ga `column.cards`ni bering. Faol sprint bo‘lsa, shu sprint tanlanadi. Muayyan sprint uchun `sprintId` yuboring. |
| Vazifa tafsiloti | `GET /api/workspaces/{ws}/tasks/{id}` | Tahrirlash formasini to‘ldirish uchun to‘liq vazifa. |
| Yaratish | `POST /api/workspaces/{ws}/tasks` | Majburiy maydonlar `columnId` va `title`. Forma `onFinish` orqali yuboriladi. `priority` uchun `LOW`, `MEDIUM`, `HIGH` yoki `URGENT` ishlating. `assigneeIds` va `directionIds` tanlangan elementlarning ID ro‘yxatlari. |
| Tahrirlash | `PATCH /api/workspaces/{ws}/tasks/{id}` | Faqat o‘zgargan maydonlarni yuboring. `dueDate`, `parentId` yoki `estimatedHours` qiymatini tozalash uchun tegishli maydonni `null` qilib yuboring. |
| Kartani ko‘chirish | `PATCH /api/workspaces/{ws}/tasks/{id}/reorder` | Yangi `columnId` va qo‘shni kartalarning `prevRank`, `nextRank` qiymatlarini yuboring. Chetdagi mavjud bo‘lmagan qo‘shni uchun `null` ishlating. Saqlangach doskani yangilang. |
| Rasm biriktirish | `POST /api/tasks/{id}/attachments` | Yaratish javobidan `data.id`ni olib, `multipart/form-data`da `file` yuboring. |
| Arxiv | `GET /api/workspaces/{ws}/tasks?archivedOnly=true&page=0&size=20` | Kartalar `data.content` ichida. |

Ijrochi va yo‘nalish tanlovi uchun `GET /api/workspaces/{ws}/members` va `GET /api/workspaces/{ws}/directions`dan foydalaning. Validatsiya xatolarida `fieldErrors[]` ichidagi `field` va `message`ni tegishli forma maydonida ko‘rsating.

Shaxsiy ro‘yxat uchun `GET /api/users/me/tasks` ishlatiladi. Checklist amallari `/api/tasks/{taskId}/checklists` ostida joylashgan.
