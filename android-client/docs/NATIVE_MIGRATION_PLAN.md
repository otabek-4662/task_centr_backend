# Kotlin va Jetpack Compose migratsiyasi

`applicationId = uz.choylashamiz.app` taklif qilindi. Production ilk relizidan oldin egasi Play Console’dagi nom va imzo rejimini tasdiqlaydi. So‘ng ID, production imzolash sertifikati va ortib boradigan `versionCode` joyida yangilanishni ta’minlaydi. Debug kalit bilan o‘rnatilgan sinov ilovasidan release’ga o‘tishda dastur qayta o‘rnatiladi.

| Qadam | Ish | Tugallanish mezoni |
|---|---|---|
| 1 | Kotlin HTTP mijoziga Android transport nazoratlarini ko‘chirish | Mavjud Swagger va refresh regressiya testlari o‘tadi |
| 2 | `Keystore` aliasi, AES-GCM fayl formati, AAD va fayl yo‘llari bilan mos Kotlin vault | Bir xil imzoli yangi APK eski sessiyani tiklaydi va aylantiradi |
| 3 | Profil va sozlamalardan boshlab Compose ekranlarini ulash | Compose Navigation task va auth havolalarini asl auth tekshiruvlari bilan ochadi |
| 4 | Workspace, doska va chatni Compose’ga o‘tkazish | Bir xil workspace va STOMP shartnomasi. Bir paytda bitta faol soket |
| 5 | Final UI almashuvi va keyingi migratsiyalar | Test AAB, upgrade, login, OS lifecycle va offline testlari o‘tadi |

FCM qo‘shilgach tokenni Firebase installation bilan bog‘lash, serverda user va device ro‘yxatini yangilash va eski tokenni bekor qilish. Workspace va xabar ma’lumotlari serverda saqlanadi. Lokal sozlamalarni Compose DataStore’ga bir marta o‘tkazish uchun schema version va aniq rollback yo‘li bo‘ladi.

App signing key va upload key vazifalarini alohida yuriting. Kelajak Native release yangi va yuqoriroq versionCode bilan imzolanadi. Birinchi test update’ni stage muhitida ikki APK bilan o‘tkazing.

[Android imzolash qo‘llanmasi](https://developer.android.com/studio/publish/app-signing)
