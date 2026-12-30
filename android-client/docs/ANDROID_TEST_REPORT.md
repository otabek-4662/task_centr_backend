# CHOYLASHAMIZ Android sinov hisoboti

2026-yil 22-dekabr, Toshkent vaqti. Frontend reviziyasi `dd5c2641d18eaaa92296e392598df7fa68330839`.

| Sinov | Natija |
|---|---|
| TypeScript unit va API moslik | 7/7. Deep link, origin, GET birlashtirish, sessiya va saqlangan Swagger kontrakti |
| Gradle Android JVM | 14/14. Navigatsiya, auth cookie’lari, token aylantirish, logout, tarmoqqa chiqish qoidalari |
| Playwright mobil UI | 7/7, 360–412 px. Ro‘yxatdan o‘tish, login, Gmail kodi, Telegram qurilma kodi, workspace, ustun, WIP, vazifa CRUD, checklist, chat/STOMP, tarmoq uzilishi, mavzular, sessiya tiklash va chiqish |
| Telegram OIDC server patchi | 21/21. Spring/MockMvc/H2 bilan mahalliy sinov, Telegram javobi taqlid qilingan |
| Debug APK | Yig‘ildi, SHA-256 va APK imzo tekshiruvi bajarildi |
| Production GET | `/app/` 200, `/api/v1/config/public` 200, `/api/me` sessiyasiz 401. Asset links 401 |

Playwright ssenariylarida barcha server yozuvlari lokal fixture’da. Test haqiqiy Brevo xati, Telegram kodi yuborilishi yoki jonli akkaunt ma’lumotlarini o‘zgartirishni o‘z ichiga olmaydi. Build testidagi sariq Gradle ogohlantirishlari Cordova template’dagi `flatDir` va eskirgan API bilan bog‘liq.


## Paket va reliz

`CHOYLASHAMIZ-v1.0.0-debug.apk` 5 869 443 bayt. APK Signature Scheme v2, ZIP alignment va resurslarning build bilan baytma-bayt mosligi tekshirildi.

```
cd9416b0ebe28042cd96d28fd2a9ec8afe95d885a6cedb39ce654cf5cd837c61
```

Gradle `:app:assembleRelease` va `:app:bundleRelease` muvaffaqiyatli tugadi. Release APK 4 742 550 bayt va unsigned AAB 4 611 577 bayt. AAB’da manifest va ilova resurslari bor. Release kaliti ishlatilmadi.

Mahalliy Android CI workflow yozildi. GitHub’da workflow ishga tushirilmagan. Test ZIP’dagi brauzer prevyulari uydirma ma’lumotlardan olingan.

## Emulyator

Android 13 (API 33), x86_64 AOSP emulyatori. Hostda `/dev/kvm` bo‘lmagani uchun software CPU emulation ishlatildi. `adb install --no-streaming -r` yakunida `Success` qaytdi. `pm path` ilova yo‘lini ko‘rsatdi, PackageManager `installed=true` deb qayd etdi. Ishga tushirishda Android foydalanuvchisi hali `BOOTING` holatida edi. Shu sharoitda bosh sahifa, Android back, WebView va ilova ANR sinovi bo‘yicha to‘liq natija olinmadi.

Redmi Note 11 va production akkauntida smoke sinovi o‘tkazilmadi. `scripts/android-smoke.sh` to‘liq yuklangan emulator yoki ulangan sinov qurilmasida install va activity launch tekshiruvini takrorlaydi.
