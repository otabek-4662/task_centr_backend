# Android 1.0.1

1.0.0 da kirishdan keyin to‘liq ekranli loader profil, ish maydonlari va doska bilan birga a’zo, teg, yo‘nalish va sprint so‘rovlarini ham kutardi. Mahalliy sinovda a’zolar so‘rovi ushlab turilganda bu holat takrorlandi.

- Tasdiqlangan sessiya uchun mahalliy ish maydoni oynasi darhol ko‘rsatiladi. Doska ustunlari kelgach vazifalar chiziladi. Qo‘shimcha ro‘yxatlar fon rejimida olinadi.
- Ish maydonlari yoki ustunlar so‘rovi muvaffaqiyatsiz bo‘lsa, shu ekranda qayta urinish mumkin. Muhim GET so‘rovlarida native 16 soniyalik limit bor.
- Android loader kosmik fon va tayyor piyola tasviridan foydalanadi. Tasvir kirish animatsiyasi `transform` va `opacity` bilan bajariladi. Loader WebGL va har kadrda tasvir maskasini yangilashni ishga tushirmaydi. Tizimdagi reduced motion sozlamasi saqlanadi.
- `applicationId` va debug imzo 1.0.0 bilan mos. `versionCode` 2, `versionName` 1.0.1. Yangilash uchun avvalgi ilovani o‘chirish kerak emas.

Playwright 9/9, Gradle JVM 14/14 va TypeScript 7/7 o‘tdi. APK imzosi, ZIP alignment va resurslar mosligi tekshirildi. Redmi Note 11 dagi kadr va yuklanish vaqtlari ushbu build uchun o‘lchanmagan. Ish Android loyihasida mahalliy bajarildi.
