---
name: production-ready
description: "Reliz nomzodining production’ga tayyorligini testlar, migratsiyalar, muhit sozlamalari va tiklanish imkoniyati asosida baholang."
metadata:
  priority: "Yuqori"
---

# Relizga tayyorlikni baholash

Reliz nomzodini commit yoki aniq diff bilan belgilang. Qaysi iste’molchilar, sxema, profil va tashqi bog‘lanishlar o‘zgarishini aniqlang. Qaror uchun dalil aynan shu versiyaga tegishli bo‘lsin.

Choylashamizda `AGENTS.md` va `.github/workflows/ci.yml`dan amaldagi tekshiruvlarni oling. H2/profil sinovlari, PostgreSQL Testcontainers, kerakli OpenAPI moslik tekshiruvi va production profilidagi ishga tushish dalilini baholang. Hisobotda bajarilgan, yiqilgan va muhit sabab sinalmagan tekshiruvlarni ajrating.

Yangi schema bilan eski ilova ishlashini tekshirmasdan oldingi image’ga qaytishni tiklanish rejasi deb hisoblamang. Saqlanadigan fayl, sessiya yoki tashqi xabar kabi qaytarib bo‘lmaydigan ta’sirlarni o‘zgarish doirasiga qarab baholang.

Xulosada chiqarish mumkinligi, qarorni to‘suvchi dalil yoki yetishmayotgan tekshiruv va kuzatiladigan sog‘liq mezonini yozing. Tayyorlikni baholash yakunini deploydan ajrating.
