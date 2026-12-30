# Android arxitekturasi

`uz.choylashamiz.app` Capacitor 8.7.1 va Android SDK 36 asosida yig‘iladi. `upstream.json` auditdan o‘tgan veb manbani SHA va fayl yig‘indilari bilan mahkamlaydi. `scripts/build.mjs` asl fayllarga tegmasdan mobilga mos resurslarni hosil qiladi. Yangi manba versiyasida build o‘zgargan joyni qayta ko‘rib chiqishni talab qiladi.

| Qatlam | Fayl yoki katalog | Mas’uliyat |
|---|---|---|
| UI | `upstream/`, `src/mobile.css`, `src/hooks.js` | Ilova ekranlari, Pixel 2000, mahalliy resurslar, profil va doska |
| Tarmoq | `src/transport.ts`, `android/app/src/main/java/uz/choylashamiz/app/net/` | REST, STOMP, fayl oqimi va qayta ulanish |
| Sessiya | `src/policy.ts`, `SessionHttp`, `SecretFiles` | Token aylanishi, Keystore, chiqish va qurilma cookie’lari |
| Android | `MainActivity`, `DevicePlugin`, `src/mobile.ts` | Android intents, back, safe area, lifecycle, fayl saqlash va vibratsiya |
| Yetkazish | `.github/workflows/android.yml`, `android/` | Debug, ixtiyoriy release imzosi, AAB va regressiya testlari |

WebView mahalliy HTTPS `localhost` ostida ishlaydi. Native REST va WSS amaldagi backendga ulanadi. JSON, CSV, PDF va multipart yuklash UI dan alohida. Oflayn holatda ochiq ekranning ma’lumotlari xotirada qoladi. Tarmoq qaytgach doska yangilanadi. Qurilmaga workspace, vazifa yoki chat nusxasi doimiy yozilmaydi.

Bildirishnomalarning task va chat kanallari yaratilgan. Ilova ichidagi STOMP hodisalari mavjud. FCM tokenini ro‘yxatga olish va fondagi bildirishnoma uchun alohida Firebase konfiguratsiyasi va backend endpointi kerak.
