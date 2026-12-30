# Android 1.0.2

Piyola yuklanish ekranida bir marta paydo bo‘lib, 1.0.1 da 360 ms dan keyin harakatsiz qolardi. Lokal Playwright testida profil javobi kechiktirilganda ikkita o‘lchov bir xil transform qiymatini qaytardi.

1.0.2 da tayyor piyola tasviri va yorug‘lik `transform` va `opacity` bilan harakatlanadi. Ekran tayyor bo‘lganda yuklanish oynasi mavjud fade-out bilan yopiladi. Animatsiya uchun alohida kutish yo‘q. Oyna yashirilganda harakat tugaydi. Ilova fonda yoki harakatni kamaytirish rejimida bo‘lganda harakat cheklanadi. Yuklanish oynasi WebGL canvas yaratmaydi.

| Tekshiruv | Natija |
|---|---|
| Playwright lokal mobil ssenariylari | 10/10. Kutishdagi harakat, reduced motion va doskaga o‘tish ham qamrab olindi |
| TypeScript | 7/7 |
| Android JVM testlari | 14 ta test hisoboti, 0 ta xato. Gradle avvalgi mos natijalarni qayta ishlatdi |
| APK | Gradle build, APK imzosi, oldingi sertifikatga moslik va paketdagi veb resurslar tekshirildi |
| Ajratilgan Chromium sinovi | 393 × 851, 4× CPU sekinlashtirish, 1,8 s, 109 ta rAF oralig‘i. p95 16,7 ms. 50 ms dan uzun oralig‘ 0 ta |
| Gradle bilan parallel Chromium sinovi | 75 ta rAF oralig‘i, p95 116,7 ms, 50 ms dan uzun oralig‘ 5 ta |

rAF natijalari bu bulut muhitidagi brauzerning asosiy oqimi uchun. Redmi Note 11’dagi FPS, ANR va batareya sarfi o‘lchanmagan. Test so‘rovlari localhost fixture’da ishladi.

`versionCode=3`, `applicationId=uz.choylashamiz.app`. Debug imzosi 1.0.1 bilan bir xil. Mahalliy loyiha yangilandi. Tarqatish va server sozlamalari o‘zgartirilmadi.
