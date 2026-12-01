# Genel Bakış — ORBIT Launcher

## 1. Uygulama ne yapıyor?

**ORBIT Launcher** (`dev.orbit.launcher`, 1.2.1, `versionCode 4`) kişisel kullanımda varsayılan
ana ekran (HOME launcher) olarak çalışan yerel bir Android uygulamasıdır. Sistem duvar kağıdı
şeffaf pencere arkasında görünürken merkezde "Orbit" kadranı ve sağdan kayarak gelen Niagara
tarzı uygulama paneli sunar.

Temel özellikler:

- **Orbit kadranı:** 5–10 uygulama (varsayılan 8) halka üzerinde; uyarlanabilir çap/ikon/
  merkez/kalınlık/aralık ve 4 hazır boyut (Kompakt/Dengeli/Geniş/Minimal).
- **Uygulama paneli:** Sağdan açılan panel; Türkçe alfabetik liste, harf başlıkları, A–Z indeksi,
  arama, `Tümü / Favoriler / Son / Gizli` filtreleri ve uzun basış eylem sayfası (Aç, Favori,
  Yörüngede öne al, Dock, Uygulama bilgisi, Gizle).
- **Akıllı yerleşim:** Favorileri sabitleyen; kalan yuvaları sıklık + tazelik skoruyla dolduran
  hibrit sıralama (`OrbitRanker`). İsteğe bağlı `UsageStatsManager` verisi, yoksa launcher'ın
  kendi açış geçmişi kullanılır.
- **Favoriler / Gizli / Son:** DataStore'da kalıcı; gizleme yalnız panelden gizler, silme yapmaz.
- **Dock:** 3–5 yuva, uzun basıp sürükleyerek sıralama, ikon ölçeği ve etiket seçeneği.
- **Widget'lar:** Gerçek `AppWidgetHost` (RemoteViews barındırma, ekleme, yapılandırma, silme,
  yeniden başlatmada geri yükleme, yetim temizliği); `BIND_APPWIDGET` istenmez.
- **Tema ve duvar kağıdı görünümü:** 8 tema modu (Otomatik + 6 hazır + Özel renk); otomatik palet
  `WallpaperColors`'tan türetilir. Gerçek duvar kağıdı `FLAG_SHOW_WALLPAPER` ile görünür;
  ORBIT duvar kağıdını kopyalamaz/ayarlamaz (debug test kancası hariç).
- **Varsayılan ana ekran:** `RoleManager.ROLE_HOME` ile kullanıcı onaylı rol isteği; rol asla
  zorlanmaz.
- **Erişilebilirlik ve performans:** Türkçe `Collator` sıralama/arama, 48 dp dokunma hedefleri,
  ikon pipeline'ında önceliklendirme ve olay güdümlü yayın.

Bilinçli eksikler: hava durumu yok, klasör (folder) desteği yok, ağ erişimi/telemetri yok
(bkz. `06_BILINEN_SORUNLAR.md`).

## 2. Hedef kullanıcı

Tek bir kişisel cihazda (ör. Samsung S20 FE) kendi ana ekranını özelleştirmek isteyen kullanıcı.
Çok kullanıcılı/mağaza dağıtımı hedeflenmiyor; imza anahtarı yerel `~/.android/debug.keystore`
(release `perf` signing), paket imzası `1.2` üzerine doğrudan kurulumu mümkün kılacak şekilde
korunuyor.

## 3. Teknoloji yığını (özet)

- Dil: Kotlin 2.0.21, Java 17.
- UI: Jetpack Compose + Material 3 (tek aktivite, edge-to-edge).
- Sistem API'leri: `LauncherApps`, `WallpaperManager`, `WallpaperColors` (API 27+),
  `AppWidgetHost/AppWidgetManager`, `RoleManager` (API 29+), `UsageStatsManager` (isteğe bağlı),
  DataStore Preferences.
- Minimum/target: `minSdk 26`, `targetSdk/compileSdk 35`.
- Mimari: tek `AndroidViewModel` (`LauncherViewModel`) + `StateFlow<LauncherUiState>`; saf Kotlin
  `domain/` sıralama/geometri mantığı.
- Build: AGP 8.9.2, Gradle 8.14.3, Compose BOM 2024.12.01. Detay için `02_MIMARI.md` ve kesitler.

## 4. Çalıştırma adımları

Gerekenler: JDK 17 + Android SDK (build-tools 35, platform android-35).

```bash
export JAVA_HOME="/c/Program Files/Eclipse Adoptium/jdk-17.0.20.8-hotspot"   # JDK 17 (örnek yol)
./gradlew :app:assembleDebug          # APK: app/build/outputs/apk/debug/app-debug.apk
./gradlew :app:testDebugUnitTest      # 106 birim testi
adb install -r app/build/outputs/apk/debug/app-debug.apk
```

Varsayılan ana ekran yapma: uygulamada sol üstteki "Ana ekran olarak ayarla" düğmesi Android
10+ için `RoleManager.ROLE_HOME` diyaloğunu açar; Android 8–9'da `Ayarlar → Varsayılan
uygulamalar → Ana ekran` ekranını açar.

## 5. Ortam değişkenleri ve yapılandırma

Uygulama `.env` kullanmaz; ağ erişimi yoktur. Bilinen yapılandırma girdileri:

| Ad | Kaynak | Not |
|---|---|---|
| `sdk.dir` | `local.properties` | Yerel SDK yolu — değer pakette `***REDACTED***` |
| `storeFile`, `keyAlias`, `storePassword`, `keyPassword` | `app/build.gradle.kts` (`signingConfigs.create("perf")`) | Yerel debug keystore (`~/.android/debug.keystore`); imza değerleri `***REDACTED***` ile maskelendi |
| Arayüz dilleri | Arayüz sabitleri | Arayüz Türkçe; tarih biçimi `tr-TR` |

Gerçek kullanıcı/kayıt verisi, token veya API anahtarı bulunamadı; tarama hakkında `MANIFEST.md`'ye bakın.

## 6. Belirsizlikler

- Cihaz ölçümleri (`%14 → %6` CPU, `91 → 185` ikon vb.) yalnızca S20 FE'de alındı; başka
  cihazlarda doğrulanmadı.
- İş profili ikonları bu cihazda bulunmadığı için donanımda doğrulanmadı (kod yolu mevcut).
- `adb input` kısıtı nedeniyle parmakla dock sürükleme otomasyonla yeniden doğrulanamadı.
