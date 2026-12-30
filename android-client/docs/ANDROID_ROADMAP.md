# Android reliz bosqichlari

| Bosqich | Holat |
|---|---|
| Frontend auditi, Android build va texnik hujjatlar | Mahalliy loyiha tayyor |
| UI, REST, STOMP, Gmail va Telegram qurilma kodi | Alohida mock backend bilan sinovdan o‘tdi |
| Android Telegram OIDC sessiyasi | Alohida patch tayyor. Stage’da o‘rnatib, fizik qurilmada brauzerdan qaytishni sinash kerak |
| Android App Links | Mahalliy intent filter bor. Domen egasi production imzo SHA-256 bilan `/.well-known/assetlinks.json` sozlaydi |
| FCM | Task va chat kanallari tayyor. Firebase loyiha, Android konfiguratsiya, backend device registration va token lifecycle kerak |
| Biometriya | Native tizim qulfini sessiya himoyasiga bog‘lash va qurilmada sinash rejalashtirilgan |
| Release signing | Egasi qo‘llaydigan keystore va release talablarining verifikatsiyasi kerak |
| Native Compose | Profil va sozlamalardan boshlab bosqichma-bosqich |

Yuklash va performance natijalari `ANDROID_TEST_REPORT.md` va `ANDROID_PERFORMANCE.md` da.

## HTTPS App Links

Imzolangan release tanlangach, backend `https://task-centr-backend.onrender.com/.well-known/assetlinks.json` ni sessiyasiz HTTPS orqali 200 va `application/json` bilan xizmat qilishi kerak. Digital Asset Links yozuvi `delegate_permission/common.handle_all_urls` munosabatini, `uz.choylashamiz.app` paketini va production imzolash sertifikatining SHA-256 fingerprintini ishlatadi. Play App Signing holatida fingerprint Google Play tarqatadigan imzoga tegishli bo‘ladi. Qurilmada `adb shell pm get-app-links uz.choylashamiz.app` bilan tekshiring.

[Android App Links sozlash](https://developer.android.com/training/app-links/configure-assetlinks)
