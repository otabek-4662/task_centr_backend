# Swagger ishi: umumiy qoidalar (har bosqichda o'qi)

Loyiha: Choylashamiz backend (Java 17, Spring Boot, PostgreSQL, springdoc-openapi).
Maqsad: frontend dasturchi Swagger'dan hech kimdan so'ramasdan ishlay olsin. Hujjat aniq,
tushunarli, ortiqcha shovqinsiz bo'lsin. Hujjat tili: sodda o'zbek, texnik atamalar inglizcha.

## Chegaralar
- Service qatlami va biznes mantiqqa tegma. Faqat controller, DTO, konfiguratsiya, hujjat.
- API xatti-harakatini o'zgartirma (URL, maydon nomi, status kod). Hujjat bilan kod mos
  kelmasa, kodni emas, muammoni STATE.md ga yoz.
- So'rov (request) DTO'larida kiruvchi maydonlar (`password`, `newPassword`, `oldPassword`,
  `token`) hujjatda ko'rinadi. `@Schema` uchun `requiredMode = REQUIRED` yoki mavjud
  validatsiyaga mos qiymat, `accessMode = WRITE_ONLY` va `format = "password"` qo'llanadi.
  Parol uchun misol qiymat berilmaydi. Faqat javob DTO'larida parol, hash va ichki maydonlar yashiriladi.
- Faqat joriy bosqich vazifasini bajar, keyingisiga o'tma.
- Taxmin qilma. Aniq bo'lmasa "bu aniq emas" de.
- Qaror talab qiladigan narsani jimgina hal qilma, menga savol sifatida yoz.

## Skillar
- Ish boshlashdan oldin ko'rinadigan skillar ro'yxatini ko'r va vazifaga mosini ishlat
  (OpenAPI/Swagger, Spring Boot, API dizayn, code review kabi).
- Mos skill bo'lmasa, to'xtama: 1-2 nomzod skill taklif qil (nomi, manbasi, nima qiladi).
  Men tasdiqlamaguncha yuklama. Faqat rasmiy yoki ishonchli manbadan ol.
- O'rnatishdan oldin SKILL.md va skriptlarini o'qi. Tarmoqqa chiqish, maxfiy fayl o'qish
  yoki noma'lum buyruq bajarish bo'lsa, menga ayt.

## Limitni tejash
- Avval rg/grep bilan qidir, keyin faqat kerakli fayl yoki qatorni och. Papkani butunlay o'qima.
- Bir faylni ikki marta o'qima. Topganingni STATE.md ga yoz.
- Chatga uzun kod yoki fayl matnini chiqarma. Faylga yoz, chatda 5-10 qatorli hisobot ber:
  nima qilindi, qaysi fayllar, nima qoldi.
- To'liq build o'rniga avval compile. To'liq testni faqat bosqich oxirida, bir marta ishga tushir.
- Bosqich tugagach STATE.md ni yangila va to'xta.

## STATE.md (docs/swagger/STATE.md, maksimum ~60 qator)
Bajarilgan bosqichlar, qabul qilingan qarorlar (nom berish qoidalari, tag ro'yxati,
ErrorResponse tuzilishi), ochiq muammolar, keyingi qadam.

## Qabul qilingan qarorlar (1-bosqich auditidan keyin)

- `springdoc-openapi` skilli o'rnatilmaydi. Mavjud skillar yetarli. Ish boshida `token-saver`ni ishlat.
- Tag nomlari inglizcha, qisqa va qavssiz (`Files`, `Config`). Tavsiflar o'zbekcha.
- `operationId` uchun `TaskController`dagi mavjud uslubga rioya qil.
- Maydon nomlari va statuslarni o'zgartirma. Nomuvofiqliklar (masalan, login javobidagi `token`
  va refresh javobidagi `accessToken`) faqat `@Schema` tavsifida aniq yoziladi va `STATE.md`ga qayd qilinadi.
- `SecurityConfig`dagi `/api/invitations/me` matcher xatosi va prod muhitidagi `SWAGGER_ENABLED`
  standart qiymati istisno tariqasida alohida kichik o'zgarish sifatida to'g'rilanadi.

## Git qoidalari (har bosqich oxirida bajar)
- Har commit xabarida [skip render] bo'lsin.
- Loyiha hali productionda emas, shuning uchun to'g'ridan-to'g'ri master'ga push qilinadi.
- Bosqich tugab, testlar o'tgandan keyin (testlar yiqilsa push qilma, menga ayt):
  1. git status va git diff --stat ni ko'r. Faqat shu bosqichga tegishli fayllarni qo'sh
     (git add -A ishlatma). .env, kalit, parol, token, *.log, target/ va build/ papkalarini
     hech qachon commit qilma. Shubhali fayl topsang, to'xta va menga ayt.
  2. Commit'larni mantiqan ajrat: xavfsizlik (SecurityConfig, SecurityTest) alohida, qolgan
     Swagger o'zgarishlari alohida. Format: "swagger(4A): Auth, User, Contact annotatsiyalari".
  3. git pull --rebase origin master. Konflikt chiqsa, o'zing hal qilma, menga ayt.
  4. git push origin HEAD:master
- Hech qachon git push --force, reset --hard, rebase -i yoki tarixni qayta yozadigan
  buyruq ishlatma.
- Agar worktree'da ishlayotgan bo'lsang, push shu worktree'dan HEAD:master bilan bajariladi.
- Push muvaffaqiyatsiz bo'lsa (tarmoq, ruxsat, rad etish), qayta urinib ko'r va baribir
  bo'lmasa, to'xtab sababini ayt. Boshqa yo'l izlama.
