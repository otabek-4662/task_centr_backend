---
name: automated-testing
description: "Regressiyani ushlaydigan avtomatik unit, integratsion yoki API shartnoma testini tanlang, yozing yoki tuzating."
metadata:
  priority: "Yuqori"
---

# Avtomatik testni tanlash

Qaysi xatti-harakat buzilishi mumkinligini tashqaridan kuzatiladigan natijaga aylantiring. Sinov eng arzon qaysi qatlamda xatoni ushlashini tekshiring. Masalan, sana hisoblash uchun soatni boshqaring, PostgreSQL blokirovkasi uchun esa haqiqiy PostgreSQL semantikasiga tayangan integratsion testdan foydalaning.

Mavjud JUnit, fixture, profil va helperlardan boshlang. `Choylashamiz`da PostgreSQL/Flyway holatini tekshiruvchi Testcontainers sinovi uchun `LexoRankReorderPostgresIntegrationTest`dagi dinamik xossalarni ko‘ring. H2 profili PostgreSQL migratsiyasi bajarilganini tasdiqlamaydi.

Xato tuzatilayotganda, imkon bo‘lsa test avval aynan tegishli sababdan yiqilishini kuzating, so‘ng tuzatish bilan qayta ishga tushiring. Parallel yoki retry ssenariysida yakuniy saqlangan holatni tekshiring. Tasodifiy kutish vaqtiga tayangan testdan qoching.

Bajarilgan buyruq va natijani, o‘tkazib yuborilgan testlar va sababini yozing. Commit yoki push ham so‘ralganda repodagi to‘liq pre-flight talablari qo‘llanadi.
