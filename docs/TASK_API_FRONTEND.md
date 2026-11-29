# Kanban frontendini Task API bilan ulash

So‘rovlar backend domeniga `Authorization: Bearer <token>` bilan yuboriladi. Muvaffaqiyatli javobdagi natija `data` ichida keladi.

| Amal | So‘rov | Frontendda ishlatilishi |
| --- | --- | --- |
| Doskani ochish | `GET /api/workspaces/{ws}/board/init` | `data[]` ichida ustunlar, har bir ustunda `cards[]`. Kartada `id`, `title`, `lexoRank`, `labels: string[]`, `members: string[]` bor. React ustunidagi `tasks`ga `column.cards`ni bering. Faol sprint bo‘lsa, shu sprint tanlanadi. Muayyan sprint uchun `sprintId` yuboring. |
| Vazifa tafsiloti | `GET /api/workspaces/{ws}/tasks/{id}` | Tahrirlash formasini to‘ldirish uchun to‘liq vazifa. |
| Yaratish | `POST /api/workspaces/{ws}/tasks` | Majburiy maydonlar `columnId` va `title`. Forma `onFinish` orqali yuboriladi. `priority` uchun `LOW`, `MEDIUM`, `HIGH` yoki `URGENT` ishlating. `assigneeIds` va `directionIds` tanlangan elementlarning ID ro‘yxatlari. |
| Tahrirlash | `PATCH /api/workspaces/{ws}/tasks/{id}` | Faqat o‘zgargan maydonlarni yuboring. `dueDate`, `storyPoints`, `estimatedHours`, `parentId` qiymatini bo‘shatish uchun aniq `null` yuboring. |
| Kartani ko‘chirish | `PATCH /api/workspaces/{ws}/tasks/{id}/reorder` | Yangi `columnId` va qo‘shni kartalarning `prevRank`, `nextRank` qiymatlarini yuboring. Chetdagi mavjud bo‘lmagan qo‘shni uchun `null` ishlating. Saqlangach doskani yangilang. |
| Rasm biriktirish | `POST /api/tasks/{id}/attachments` | Yaratish javobidan `data.id`ni olib, `multipart/form-data`da `file` yuboring. |
| Arxiv | `GET /api/workspaces/{ws}/tasks?archivedOnly=true&page=0&size=20` | Kartalar `data.content` ichida. |

Ijrochi va yo‘nalish tanlovi uchun `GET /api/workspaces/{ws}/members` va `GET /api/workspaces/{ws}/directions`dan foydalaning. Validatsiya xatolarida `fieldErrors[]` ichidagi `field` va `message`ni tegishli forma maydonida ko‘rsating.

Shaxsiy ro‘yxat uchun `GET /api/users/me/tasks` ishlatiladi. Checklist amallari `/api/tasks/{taskId}/checklists` ostida joylashgan.
