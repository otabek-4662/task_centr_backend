---
name: render-deployment
description: "Render servisining deploy konfiguratsiyasini tayyorlang yoki so‘ralgan deployni bajaring va aynan shu versiya sog‘lom ishga tushganini tekshiring."
metadata:
  priority: "Yuqori"
---

# Render’ga joylash

Avval `render.yaml`, build manbasi yoki `Dockerfile`, kerakli runtime profil va health check yo‘lini solishtiring. Xizmat, muhit va chiqariladigan commit yoki image’ni aniqlang. O‘zgarish turiga qarab Render’ning mavjud Blueprint, web service, deploy yoki debug vositasini tanlang.

Choylashamizda diskning doimiyligi, `STORAGE_TYPE`, JVM xotirasi va Hikari pool sozlamalari joriy rejaga mosligini tekshiring. Maxfiy qiymatlarni ko‘rsatmasdan zarur o‘zgaruvchi nomlari va bog‘lanishlari mavjudligini aniqlang. Production PostgreSQL ulanish satrini agent vositasiga uzatmang.

Konfiguratsiya tayyorlash so‘ralganda diff va tekshiruv natijasi yetarli. Deploy so‘ralganda aniq maqsadga bitta deploy yuboring. Oldindan davom etayotgan deploy yoki noaniq javob bo‘lsa, qayta yuborishdan oldin uning identifikatori, commit va holatini tekshiring.

Yakuniy build/runtime holati, versiya va sozlangan health check javobini tekshiring. Ishga tushmasa, bosqich va sababni maxfiy ma’lumotsiz yozing. Migratsiyadan keyin rollback kerak bo‘lsa, oldingi versiya bilan sxema mosligini va operatsiya vakolatini tekshiring.
