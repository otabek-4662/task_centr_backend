# CHOYLASHAMIZ Android auditi

Ikkala GitHub reposi va Render versiyalari o‘qish rejimida tekshirildi. Lokal build alohida `android-local` loyihasida tayyorlandi. Sayt manbasi o‘z SHA qiymatida qoldi.

| Manba | Tekshirilgan holat | Qaror |
|---|---|---|
| `otabek-4662/task_centr_backend` master | `dd5c2641d18eaaa92296e392598df7fa68330839` Render’da jonli edi | `static/app` dan kerakli fayllar tanlandi |
| `xusanyusupov05/task-manager-frontend` main | `bc6fb962be7ebe02204e98205f42d6b47359b113` Render’da jonli edi. React/Vite/TypeScript | Bu nusxada amaldagi kirish va brend oqimlari yetishmaydi |
| REST va Swagger | 168 ta yo‘l. Android qamrovi `tests/fixtures/api-contract.json` da | `/api/v2/auth` kirish oqimlari va `/api/auth/refresh` almashinuvi saqlandi |
| Gmail | Brevo orqali yuboriladigan tasdiq kodi yoki havola | Android kodni va tasdiq oynasiga havola kiritishni qo‘llaydi |
| Telegram | Mini App `initData` va brauzer OIDC oqimlari bor | Qurilma tasdig‘idagi kod oqimi saqlandi. OIDC handoff uchun alohida sinov patchi |
| WebSocket | `/ws` va STOMP CONNECT Bearer, a’zolik serverda | HTTPS dan mustaqil TLS socket, fon holatida yopish va qayta ulash |
| Auth qoidalari | 24 soatlik sinov va mavjud akkauntdagi `VERIFY_DEVICE` va `VERIFY_CHANNEL` | Server qarorini ishlatadi, qurilma tasdig‘i cookie’lari Android HTTP qatlamida |
| Tasvir va mavzular | Piyola, kosmik loader, Pixel 2000, Eclipse, Oy ufqi va qolgan mavzular | Resurslar APK ichida, kam xotira rejimida statik grafik va yengil animatsiya |

| Daraja | Topilma | Holat |
|---|---|---|
| P0 | Browser sessiya cookie’si origin bilan bog‘liq, WebView’da yozib olish va yangilash boshqacha | Android Keystore va cheklangan native HTTP |
| P0 | Brauzer OIDC callback sessiyasi ilovaga qaytmaydi | `backend-proposal` ichida patch va testlar. Paketda Telegram veb orqali |
| P1 | Workspace yaratilgach oxirgi kesh tanlovi qayta ochilar edi | Android buildida yangi workspace ustuvor |
| P1 | Qidiruv WIP limitni yashirar va har karta uchun takroriy chiziqli qidiruv qilardi | WIP saqlanadi, indeks va 105 ms debounce |
| P1 | APK ichiga o‘yinlar qo‘shilsa 239 MiB dan oshardi | Arcade va unga tegishli menyu chiqarildi |
| P2 | Tashqi shrift va Sortable CDN, qaytish tugmasida past kontrast | Lokal resurs va yuqori kontrastli tugma |

[Joriy web ilova](https://task-centr-backend.onrender.com/app/) · [Alohida frontend](https://task-center-frontend.onrender.com/)
