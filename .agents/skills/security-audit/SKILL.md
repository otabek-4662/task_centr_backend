---
name: security-audit
description: "Manba kodi va konfiguratsiyani himoya nuqtayi nazaridan audit qiling. Ruxsat chegaralari, ma’lumot chiqishi va himoya sozlamalarini dalillar asosida baholang."
metadata:
  priority: "Juda yuqori"
---

# Himoyaviy xavfsizlik auditi

Audit doirasidagi ma’lumot, uni o‘qishi yoki o‘zgartirishi mumkin bo‘lgan rol va siyosatni aniqlang. Repo xavfsizlik qoidalarini o‘qing. REST, STOMP va fon vazifalaridan shu amalni bajara oladigan kirish nuqtalarini manba kodida solishtiring.

Masalan, workspace resursini qaytarishdan oldin shu resursga a’zolik qayerda tekshirilishini aniqlang. Umumiy filtr, service darajasidagi ruxsat, so‘rov filtri va javob DTOsini birga o‘qing. Bir annotatsiya ko‘rinmasligi o‘z-o‘zidan zaiflikni tasdiqlamaydi.

Har topilmada talab, haqiqiy nazorat, fayl va qator, ehtimoliy ta’sir hamda eng kichik himoyaviy tuzatishni yozing. Noaniqlikni qayd eting. Himoyani tekshirish uchun mahalliy testdagi kutiladigan ruxsat qarori yoki DTO xususiyatini belgilang.

Dalillarni kod, sozlama va mavjud testlardan oling. Hisobotda maxfiy qiymatni niqoblang. Choylashamizda production DB izolyatsiyasiga rioya qiling. Audit doirasi faol hujumni takrorlash, eksploit yaratish yoki jonli tizimni sinashga o‘tmaydi.
