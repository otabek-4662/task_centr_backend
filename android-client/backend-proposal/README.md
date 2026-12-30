# Android uchun Telegram orqali kirish

[telegram-android.patch](telegram-android.patch) fayli `otabek-4662/task_centr_backend` loyihasining `dd5c2641d18eaaa92296e392598df7fa68330839` nusxasiga tayyorlandi. Bu taklif serverga o‘rnatilmagan. Backend va Android loyihalari alohida yangilanadi.

## Kirish tartibi

1. Android ilovasi 32 tasodifiy baytdan `verifier` yaratadi. `android_challenge` qiymati `verifier` ASCII satrining SHA-256 xeshidan olinadi. Ikkalasi ham to‘ldiruvchi `=` belgisiz, 43 belgili Base64URL satridir.
2. Tizim brauzeri `GET /api/v2/auth/telegram/authorize?android_challenge=…` manzilini ochadi. Server bu qiymatni o‘zining Telegram PKCE verifikatori bilan birga mavjud shifrlangan `telegram_auth_flows` jadvalida saqlaydi. Oddiy brauzer so‘rovida parametr berilmasa, avvalgi kirish tartibi saqlanadi.
3. Server Telegram javobini amaldagi HTTPS callback manzilida tekshiradi. Androidga faqat `choylashamiz://telegram?code=…` orqali 60 soniya amal qiladigan bir martalik kod qaytadi. URLda JWT, profil, `flowId` yoki `verifier` bo‘lmaydi.
4. Ilova `POST /api/v2/auth/telegram/android/exchange` so‘rovining JSON tanasida `code` va `verifier` yuboradi. Server saqlangan profilni kod va tasdiqlash xeshi orqali izlaydi. Faqat muddati tugamagan yozuvni o‘chira olgan tranzaksiya profilni oladi. Noto‘g‘ri verifikator to‘g‘ri kodni sarflamaydi.
5. Javobdagi `data.flowId` va `data.accounts` bilan birga `__Secure-tg_choice` cookie beriladi. Ilova ayni HTTPS mijozida shu cookie bilan `POST /api/v2/auth/telegram/select-login` ga `flowId` va `userId` yuboradi. Qurilma yoki qo‘shimcha tasdiqlash talab qilinsa, amaldagi jarayon davom etadi.

Shakli noto‘g‘ri parametrlar uchun HTTP 400 qaytadi. Eskirgan, ishlatilgan yoki mos kelmagan kod va verifikator juftligi uchun HTTP 401 qaytadi. Ilova xotirasidagi verifikator yo‘qolsa yoki kod muddati o‘tsa, kirishni boshidan boshlash kerak.

## Sinov muhitiga qo‘llash

Backend loyihasi ildizidan quyidagi buyruqlarni bajaring. Fayl yo‘lini Android loyihasining joylashuviga moslang.

```sh
patch=../choylashamiz-android/backend-proposal/telegram-android.patch
git apply --check --whitespace=error-all "$patch"
git apply "$patch"
git diff --check
sh mvnw -B test -Dtest=TelegramAndroidHandoffTest,TelegramOidcTest,TelegramOidcDiagnosticsTest,OpenApiDocumentationTest
oasdiff breaking swagger-v1.json docs/openapi.json --severity-levels .oasdiff-severity.txt --fail-on ERR
```

Yangi migratsiya va qo‘shimcha kutubxona kerak emas. V73 migratsiyasi va Telegram OIDC sozlamalari mavjud bo‘lishi kerak. Mavjud IP cheklovi va Telegram funksiyasi nazorati yangi endpointga ham tatbiq etiladi. CORS va boshqa endpointlarning ruxsatlari o‘zgarmaydi. OpenAPI testi `docs/openapi.json` va `docs/endpoints_summary.md` fayllarini qayta yaratadi. Ushbu generatsiya natijalari patchga kiritilmagan.

Patch alohida sinov domeniga o‘rnatilib, API ishlashi tekshirilgach, shu domenga sozlangan Android loyihasi ildizida quyidagicha yig‘ing.

```sh
ANDROID_TELEGRAM_HANDOFF=1 npm run sync
```

Haqiqiy qurilmada tizim brauzeridan ilovaga qaytish, hisob tanlash, kirishni bekor qilish va qo‘shimcha tasdiqlashni sinang. Mos backend tayyor bo‘lmaguncha bu parametrni yoqmang. Mobil yig‘ilma sukut bo‘yicha Telegram kirishini brauzerda davom ettiradi.

## Mahalliy tekshiruvlar

Maven 3.9.16, JDK 21 (`--release 17`), Spring Boot 3.2.5 va H2 ishlatildi. Mockito uchun Byte Buddy 1.14.13 test JVM jarayoniga `-javaagent` orqali ulandi.

- Patch toza nusxaga `git apply --check --whitespace=error-all` bilan tekshirilib, qo‘llandi. Natija Maven sinagan manba kodiga aynan mos keldi. `git apply -R` asl nusxani tikladi.
- `TelegramAndroidHandoffTest` ichidagi 4 ta test o‘tdi. Ular kod va verifikatorni, cookie bilan hisob tanlashni, 60 soniyalik muddatni, takroriy va parallel so‘rovlarni, parametr shaklini va Spring Security ruxsatlarini qamrab oladi.
- `TelegramOidcTest` va `TelegramOidcDiagnosticsTest` ichidagi 17 ta test o‘tdi. Ular brauzer sessiyasi, PKCE, Telegram javobi imzosi va xatolarni tekshiradi.

Telegram javoblari mahalliy sinovda taqlid qilindi. Haqiqiy Telegram hisobi, Android qurilmasi va PostgreSQL bilan ushbu patch bo‘yicha sinov o‘tkazilmadi. Serverga o‘zgarish yuborilmadi.

Staging buildida `src/policy.ts`, `TransportPolicy.java`, `AppPolicy.java` va Android manifestidagi domenni birgalikda staging domeniga moslang. OIDC HTTPS callback manzili ham shu serverniki bo‘lsin. Android va backenddagi ruxsatli domenlarni aniq saqlang.
