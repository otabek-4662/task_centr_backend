---
name: backend-architecture
description: "Backend o‘zgarishi uchun xizmatlar, tranzaksiyalar, API va saqlash chegaralarini loyihalang. Arxitektura qarorini mavjud chaqiruv yo‘li orqali asoslang."
metadata:
  priority: "Yuqori"
---

# Backend arxitekturasini tanlash

Bitta real so‘rovni controllerdan service va repositorygacha kuzating. Uni chaqiruvchi mijozlar, saqlanadigan invariant va operatsiya uzilganda qoladigan holatni aniqlang. Choylashamizda `docs/PROJECT_MAP.md`dan kerakli fayllarni topib, imzo va sxemani manba kodi hamda migratsiyadan tekshiring.

Masalan, vazifa saqlanib, Telegram xabari yetib bormasa, foydalanuvchiga ko‘rinadigan natija va qayta urinish semantikasini belgilang. Tashqi HTTP chaqiruvini ochiq DB tranzaksiyasidan tashqarida bajaring. Yetkazish kafolati kerak bo‘lsa, loyihada bor hodisa yoki navbat mexanizmini avval tekshiring.

REST va STOMP iste’molchilari uchun DTO shartnomasini saqlang. Sxema o‘zgarsa Flyway migratsiyasi, eski ma’lumotni o‘qish, yangi va eski versiyaning birga ishlashi hamda keshni yangilash oqibatini tekshiring.

Natijada tanlangan chegarani, qaysi kodga tegishini, asosiy murosa va qarorni tasdiqlaydigan sinovni ko‘rsating. Arxitektura bo‘yicha maslahatni foydalanuvchi so‘ragan darajada yakunlang.
