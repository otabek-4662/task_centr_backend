# Android unumdorligi

| O‘lchov | Natija | Muhit |
|---|---:|---|
| Mahalliy veb resurslar | 1 764 966 B | Release bilan bir xil lokal statik paket. QA moslamalari alohida katalogda |
| Arcade resurslari olib tashlandi | 250 736 985 B | Upstream fayllarining umumiy hajmi |
| Home tugmasi ko‘ringuncha, yangi kontekst mediani | 391 ms | Chromium 148, 393 × 851, localhost, 9 ta urinish, reduced motion |
| Home tugmasi ko‘ringuncha, reload mediani | 272 ms | Yuqoridagi brauzer, yangi kontekst ichida qayta yuklash |
| 2 000 karta filtri | 14,22 → 0,62 ms | 15 ta Node.js sun’iy sinovi, DOM o‘rniga sodda ma’lumot obyektlari |

Brauzer o‘lchovlarini `npm run test:ui` va `node scripts/measure-web.mjs` orqali takrorlash mumkin. Ular APK cold start yoki Redmi FPS ko‘rsatkichi sifatida ishlatilmaydi.

Ilova faqat kerak bo‘lganda 3D sahna va drag-and-drop modulini yuklaydi. 4 GiB yoki undan kam xotirada Android moslamasi tasvir va animatsiya og‘irligini kamaytiradi. Tizim harakatni kamaytirish sozlamasi va ilova sozlamalari ishlaydi. Android fon holatiga o‘tganda WebSocket uziladi va fokus taymeri tick’i to‘xtaydi. Faollashganda jonli kanal va taymer server bilan tekshiriladi. Tarmoq uzilganda yozishlar navbatga qo‘yilmaydi.

Doska uchun GET so‘rovlari faqat bir vaqtning o‘zida bir xil manzil va sessiya bo‘yicha birlashtiriladi. Filtr kartalarni `Map` bilan topadi. Ko‘rinmayotgan kartalarning render xarajati `content-visibility` bilan kamayadi. Ko‘p kartali jonli workspace’da GPU, xotira, ANR va batareya sarfi alohida fizik sinovni talab qiladi.

Redmi Note 11’da tekshirish uchun bir xil workspace, WebView versiyasi, ekran yorqinligi va tarmoq sharoitida `adb shell am start -W`, `dumpsys meminfo`, `dumpsys gfxinfo` va `logcat` yoziladi. Har cold start uchun `force-stop` dan foydalaniladi. Ish maydoni va chatga qaytish alohida o‘lchanadi.
