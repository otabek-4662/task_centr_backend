# Mobil xavfsizlik tekshiruvi

OWASP MASVS STORAGE, AUTH, NETWORK va PLATFORM yo‘nalishlari asosida kod va paket tekshirildi. Ruxsatli backendda yozish amallari bajarilmadi.

| Nazorat | Amaldagi himoya |
|---|---|
| Refresh va qurilma tasdig‘i | Android Keystore AES-GCM, shaxsiy no-backup katalog. Refresh WebView’ga chiqmaydi. So‘rov serverga yetgan bo‘lishi mumkin bo‘lsa, shu refresh token takroran yuborilmaydi |
| Access token | JS xotirasi. Mahalliy storage va URLga yozilmaydi. Chiqish, avlod nazorati va kesh tozalash |
| HTTPS va WSS | Android cleartext va mixed content bloklangan. Native transport backend hostiga va API yo‘llariga cheklangan, redirect va avtomatik so‘rov takrori o‘chirilgan |
| WebView | Lokal ruxsatli yo‘llar, tashqi navigatsiya filtri, yopiq CSP, inline script ishlamaydi, file/content o‘qish bloklangan |
| Deep link | Sxema, host, yo‘l va parametrlar tekshiriladi. Vazifa uchun UUID. Telegram handoff bir martalik va verifier bilan bog‘langan |
| Ilova ma’lumotlari | Backup va transfer o‘chirilgan. Egasi qaroriga ko‘ra barcha faol ekranlarda skrinshot va ekran yozuvi ruxsat etilgan. Android 13 va yangiroqda Recents eskizi bloklangan. Loglarda so‘rov tanasi va token berilmaydi |
| Fayl va ruxsatlar | Native hujjat tanlash va saqlash, ajratilgan fayl doirasi. Keng xotira, kontakt, SMS yoki kamera ruxsati so‘ralmaydi |
| Workspace ruxsatlari | Workspace va STOMP ruxsatlari serverda tekshiriladi. UI rol tekshiruvi xavfsizlik chegarasi hisoblanmaydi |

Chiqish vaqtida internet yo‘q bo‘lsa lokal ma’lumot tozalanadi. Serverdagi sessiya bekor qilingani tasdiqlanmagani ko‘rsatiladi. Release’da global `FLAG_SECURE` ishlatilmaydi; login va 2FA ekranlari ham foydalanuvchi oladigan skrinshotga ochiq. Maxfiy ma’lumotni ulashishda ehtiyot bo‘ling.

Biometriya hozirgi yig‘ilmada yo‘q. Kelajakda AndroidX BiometricPrompt mahalliy sessiya qulfini ochishi mumkin. Serverning muddati, 2FA va workspace ruxsatlari kuchda qoladi. Play tarqatishdan oldin qurilmada Keystore, xavfsiz sessiya almashuvi, fayllar va yangilanish sinovi kerak.

[OWASP MASVS](https://mas.owasp.org/MASVS/) · [Android Keystore](https://developer.android.com/privacy-and-security/keystore)

### Yig‘ish kutubxonalari

`npm audit` build zanjirida Capacitor CLI orqali keladigan `plist` va `esbuild` dev serveriga oid ogohlantirishlarni chiqardi. Bu modullar APK’ga qo‘shilmaydi. Yig‘ish bundler API’ni ishlatadi. Yangilashda Capacitor ekotizimidagi mos versiyalarni qayta sinash kerak.

[plist ogohlantirishi](https://github.com/advisories/GHSA-rwwr-mcmf-whxp) · [esbuild ogohlantirishi](https://github.com/advisories/GHSA-g7r4-m6w7-qqqr)
