# ORBIT Launcher — Gerçek Duvar Kağıdı + Varsayılan Ana Ekran Raporu

Bu rapor, V1.1 performans sürümünün üzerine yapılan iki hedefli iyileştirmeyi ve cihazda
doğrulanan/doğrulanamayan her maddeyi kaydeder.

- Proje: `orbit-launcher/` (`dev.orbit.launcher`, `compileSdk`/`targetSdk` 35, `minSdk` 26)
- Cihaz: Samsung SM-G780G (Galaxy S20 FE), **Android 13 / API 33**, 1080×2400 @480 dpi, 120 Hz, `user` derleme
- Seri numarası: `ORBIT_SERIAL` ortam değişkeni (başka bir cihaz kullanılmadı)

---

## 1. Özet

| İş | Durum |
| --- | --- |
| Sistem duvar kağıdının launcher'ın arkasında gerçekten gösterilmesi (native `FLAG_SHOW_WALLPAPER` yolu) | **Yapıldı**, cihazda duvar kağıdı değiştirilerek kanıtlandı |
| Duvar kağıdı değişimi → palet otomatik yenilenmesi | **Yapıldı**, logla kanıtlandı (vurgu rengi duvar kağıdına göre değişiyor) |
| "ORBIT'u varsayılan ana ekran yap" kartı + `RoleManager.ROLE_HOME` akışı | **Yapıldı**, gerçek sistem diyaloğuyla uçtan uca test edildi |
| Ayarlar > "Varsayılan Ana Ekran" bölümü (durum + rehber) | **Yapıldı**, hem "ORBIT varsayılan" hem "başka launcher varsayılan" durumu doğrulandı |
| Tek seferlik ilk açılış onboarding'i | **Yapıldı**, "bir daha gösterilmez" davranışı cihazda doğrulandı |
| Geometri / dock / panel / jestler / yerleşim / widget / erişilebilirlik / performans korunumu | **Korundu** (aşağıdaki regresyon tabloları) |
| Yedek yol: duvar kağıdı yoksa kendi gradyanı | Kod yolu var, **cihazda tetiklenemedi** (bkz. §9) |
| Duvar kağıdı değişimi WallpaperStudio üzerinden | **Kısmen**: uygulama yalnızca "İndir" sunuyor, uygula düğmesi yok (bkz. §9) |

Derleme: `BUILD SUCCESSFUL` · Unit test **59/59** · Lint **0 hata / 14 uyarı**

---

## 2. Duvar kağıdı: ne değişti

### 2.1 Pencere seviyesi (native yol)

`res/values/themes.xml`:

```xml
<item name="android:windowBackground">@android:color/transparent</item>
<item name="android:windowShowWallpaper">true</item>
```

`MainActivity.kt`:

```kotlin
window.addFlags(WindowManager.LayoutParams.FLAG_SHOW_WALLPAPER)
```

Böylece duvar kağıdı **WindowManager'ın kendi yüzeyi** olarak activity'nin arkasına konur;
ORBIT onu kopyalamaz, bitmap olarak da tutmaz (ek bellek yok, SurfaceFlinger besteliyor).
Tema arka planı şeffaf olmadan bu çalışmazdı, bu yüzden `res/values/colors.xml` içindeki
kullanılmayan opak `orbit_background` rengi kaldırıldı (lint `UnusedResources` uyarısı da gitti).

### 2.2 Okunabilirlik: cam yüzeyler + scrim

`ui/theme/OrbitPalette.kt` — `overWallpaper: Boolean` alanı eklendi. Duvar kağıdı üstündeyken:

- `glass` fırçası daha şeffaf (≈%58–66 alfa) → ikon yuvarlağının arkası duvar kağıdını gösterir
- `panel` fırçası ≈%80–86 alfa → Niagara paneli hâlâ okunur ama duvar kağıdını tamamen öldürmez
- yeni `wallpaperScrim`: dikey gradyan (0.55 → 0.22 → 0.38 → 0.68 alfa). Üstte saat için,
  altta dock/arama için karartma sağlar; ortada duvar kağıdı en görünür halindedir.

`ui/components/OrbitBackdrop.kt` — `overWallpaper` parametresi eklendi:
opak gradyan yerine `wallpaperScrim` çizilir, dekoratif dalgaların alfa çarpanı `0.55`, glow
`0.6×`'a düşer, zemin bitmap'i `hasAlpha = true` olarak üretilir. Duvar kağıdı yoksa eski opak
yol aynen çalışır (aynı `drawWithCache`, aynı 2 blit) — yani V1.1 performans optimizasyonu bozulmadı.

`ui/theme/OrbitTheme.kt` — `overWallpaper` parametresi palete `remember(palette, overWallpaper)`
ile taşınır; `ui/screen/OrbitRootScreen.kt` kök arka planı duvar kağıdı varken `SolidColor(Transparent)`,
yokken `palette.background` olur.

### 2.3 Durum ve dinleyiciler

`state/LauncherViewModel.kt`:

- `nativeWallpaper: Boolean` — `WallpaperManager.getWallpaperId(FLAG_SYSTEM) >= 0`
- `refreshWallpaper()` — `init`, `onResume()` **ve** duvar kağıdı gözlemcisinin callback'i içinde çağrılır
- mevcut `WallpaperManager.OnColorsChangedListener` → renk değişimi + `refreshPalette()` + `refreshWallpaper()`

Yani hem **görüntü** hem **palet** duvar kağıdı değişimini canlı takip eder; uygulama yeniden
başlatmak gerekmez.

---

## 3. Varsayılan ana ekran akışı

### 3.1 Ana ekrandaki kart (`ui/components/DefaultHome.kt`, yeni dosya)

- `DefaultHomeCard(onRequest, compact)` — başlık **"ORBIT'u varsayılan ana ekran yap"**,
  gövde **"Telefonunun ana ekranını ORBIT olarak kullan."**, düğme **"Varsayılan yap"**
  (`PrimaryPill`, `contentDescription` ile TalkBack uyumlu).
- Kart yalnızca `!state.isDefaultHome` iken `OrbitHomeScreen` tarafından çizilir; rol alındığında
  bileşen tamamen kaldırılır (yer tutucu boşluk kalmaz, dial yeniden ölçülür).
- Eski `DefaultHomeChip` `HomeWidgets.kt`'den silindi (aynı işi iki farklı bileşen yapmasın).

### 3.2 Tek seferlik onboarding

`DefaultHomeOnboarding(otherHomeLabel, onRequest, onDismiss)` — kartın modal hâli:
"Şu anda varsayılan ana ekran: One UI Ana Ekranı" satırı, **"Varsayılan yap"** ve **"Şimdi değil"**,
altında "Bu kart bir daha gösterilmez; ayarlardan 'Varsayılan Ana Ekran' bölümünü istediğin zaman
kullanabilirsin."

Kalıcılık: `OrbitSettings.homePromptDone` + `SettingsRepository.Keys.HOME_PROMPT_DONE`
(`booleanPreferencesKey("home_prompt_done_v1")`) → DataStore. "Şimdi değil" bunu `true` yapar.
Onboarding yalnızca `!isDefaultHome && !homePromptDone && !settingsOpen` iken görünür; kart ise
her zaman (rol alınana kadar) görünür.

### 3.3 Rol isteği

`LauncherViewModel.requestDefaultHome()` (root ekranda tek yerden yönetilir):

- API 29+ → `RoleManager.createRequestRoleIntent(RoleManager.ROLE_HOME)`
- API 26–28 → `homeSettingsIntent()` ile sistemin "varsayılan uygulamalar" ekranı
- **Rol asla zorlanmaz**: `addPersistentPreferredActivity` / `cmd role add-role-holder` uygulama
  içinden çağrılmaz; tek yol Android'in kendi onay ekranıdır.
- `onResume()` → `refreshHomeRole()`: kullanıcı diyaloğu iptal etse de durum her zaman yeniden okunur.

### 3.4 Ayarlar > "Varsayılan Ana Ekran"

`SettingsSections.DefaultHomeSection(...)` üç kart çizer:

1. **Durum** — noktalı gösterge + `"ORBIT varsayılan ana ekran"` **veya**
   `"Başka bir launcher varsayılan"`; altında `"Şu anda açılan ana ekran: One UI Ana Ekranı"`;
   One UI özel açıklaması: *"Samsung One UI hâlâ varsayılan ana ekran. Aşağıdaki düğme Android'in
   kendi seçim ekranını açar; ORBIT'i seçtiğinde ana ekran tuşu ORBIT'i açar."*
2. **Varsayılan ana ekran yap** — `PrimaryPill` ("Varsayılan yap" / "Ana ekran ayarlarını aç"),
   `ActivityResultContracts.StartActivityForResult` ile açılır ve dönüşte `refreshHomeRole()`
   çağrılır.
3. **Nasıl çalışır?** — rol mantığının kısa, dürüst açıklaması.

Hub listesine en üstte `DEFAULT_HOME("Varsayılan Ana Ekran", "ORBIT'i telefonunun ana ekranı yap")`
rotası eklendi.

---

## 4. Değişen dosyalar

| Dosya | Değişiklik |
| --- | --- |
| `res/values/themes.xml` | şeffaf `windowBackground`, `windowShowWallpaper=true` |
| `res/values/colors.xml` | kullanılmayan opak `orbit_background` kaldırıldı |
| `MainActivity.kt` | `FLAG_SHOW_WALLPAPER`, `OrbitTheme(..., overWallpaper = state.nativeWallpaper)` |
| `ui/theme/OrbitPalette.kt` | `overWallpaper`, şeffaf `glass`/`panel`, `wallpaperScrim` |
| `ui/theme/OrbitTheme.kt` | `overWallpaper` parametresi + yeniden hatırlanan palet |
| `ui/components/OrbitBackdrop.kt` | scrim yolu, ölçeklenmiş dalga/glow, alfalı zemin bitmap'i |
| `ui/components/DefaultHome.kt` | **yeni** kart + `PrimaryPill` + onboarding |
| `ui/components/HomeWidgets.kt` | eski `DefaultHomeChip` silindi |
| `ui/screen/OrbitHomeScreen.kt` | `DefaultHomeCard(compact = compact)` |
| `ui/screen/OrbitRootScreen.kt` | şeffaf kök, `requestDefaultHome()`, onboarding kaplaması |
| `ui/settings/SettingsScreen.kt` | `DEFAULT_HOME` rotası (hub ilk satır + `when(route)`), "Duvar kağıdı paleti" satırı |
| `ui/settings/SettingsSections.kt` | `DefaultHomeSection` |
| `state/LauncherViewModel.kt` | `nativeWallpaper`, `otherHomeLabel`, `refreshWallpaper()`, `dismissHomePrompt()`, `currentHomeLabel()`, debug-only palet logu |
| `data/OrbitSettings.kt` | `homePromptDone` |
| `data/SettingsRepository.kt` | `home_prompt_done_v1` anahtarı + `setHomePromptDone()` |
| `src/debug/…/ProbeReceiver.kt` | **test-only** `set_wallpaper` / `clear_wallpaper` kancaları |
| `src/debug/AndroidManifest.xml` | **yalnızca debug** `SET_WALLPAPER` izni |
| `tools/make_wallpapers.py` | **yeni**: test duvar kağıtlarını (a/b/restore) üreten betik |

`SET_WALLPAPER` izni yalnızca `src/debug` manifest'indedir: **release APK'sı bu izni istemez**,
ORBIT hiçbir zaman duvar kağıdı yazmaz. Kanca yalnızca "sistem duvar kağıdı değişince ORBIT ne
yapıyor" testini deterministik hâle getirmek için var.

---

## 5. Derleme ve statik kontroller

```
./gradlew :app:testDebugUnitTest :app:lintDebug :app:assembleDebug :app:assembleRelease --console=plain
BUILD SUCCESSFUL in 4m 14s
```

| Kontrol | Sonuç |
| --- | --- |
| Unit testler (`testDebugUnitTest`) | **59 / 59**, 0 hata, 0 atlanan |
| `lintDebug` | **0 hata / 14 uyarı** (`GradleDependency` 8, `InlinedApi` 1, `ExportedReceiver` 1, `DataExtractionRules` 1, `ObsoleteSdkInt` 1, `UseKtx` 2) |
| `assembleRelease` (R8 + resource shrink) | Başarılı |

| Artefakt | Boyut | sha256 (ilk 32) |
| --- | --- | --- |
| `app-debug.apk` | 10.129.827 B | `9b63180b00e1eabfd9b87cf548f3c06f` |
| `app-release.apk` | 1.307.582 B | `d059280f21c1b2f8562dd391aa649e4d` |

Release APK yerel debug anahtarıyla imzalıdır (cihaz denemesi için; mağaza dağıtımı için değil).

---

## 6. Cihaz testleri — duvar kağıdı

İki farklı, kolay ayırt edilebilir duvar kağıdı uygulandı (`tools/make_wallpapers.py`):

- **A**: macenta→amber gradyan + ortada büyük soluk daire
- **B**: koyu yeşil→camgöbeği gradyan + geniş koyu çapraz şeritler

| # | Test | Yöntem | Sonuç | Kanıt |
| --- | --- | --- | --- | --- |
| W1 | Gerçek duvar kağıdı launcher'ın arkasında | A uygulandı, ORBIT öne alındı, ekran görüntüsü | **GEÇTİ** — macenta gradyan + büyük soluk daire ikonların arkasında görünür | `docs/wall-A-orbit-home.png` |
| W2 | Duvar kağıdı değişimi **uygulama yeniden başlatılmadan** yansır | B uygulandı, ORBIT ön planda (`topResumedActivity` = ORBIT) | **GEÇTİ** — çapraz şeritli yeşil duvar kağıdı anında geldi | `docs/wall-B-orbit-home.png` |
| W3 | Yeniden başlatma sonrası kalıcı | `am force-stop` + yeniden aç | **GEÇTİ** — aynı duvar kağıdı | `docs/wall-B-orbit-restart.png` |
| W4 | Paletin duvar kağıdına uyması (AUTO mod) | Palet logu (debug) | **GEÇTİ** — B: `accent=FF55A4FA`, A: `accent=FFFAA6B3` | logcat `OrbitLauncher: palette mode=AUTO …` |
| W5 | Panel duvar kağıdı üstünde okunur | Panel açıldı, ekran görüntüsü | **GEÇTİ** — panel yarı saydam, duvar kağıdı sızıyor, uygulama adları net | `docs/wall-B-orbit-panel.png` |
| W6 | Saat/tarih okunur | Vision değerlendirmesi (A, B, restore) | **GEÇTİ** — "16:24 / 23 Kasım Pazartesi" net | `docs/wall-final-home.png` |
| W7 | Kapalı panelde çıkıntı yok | Kapalı ekran görüntüsü | **GEÇTİ** — sağ kenarda yalnızca tutamaç | `docs/wall-A-orbit-home.png` |
| W8 | Yatay mod + geri dönüş | `user_rotation 1` → 0 | **GEÇTİ** — duvar kağıdı görünür, dial ortada; yatay düzen V1.1 tabanıyla **birebir aynı** (kaydırılabilir sütun) | `docs/wall-final-landscape.png` vs `docs/v11_1-landscape-compact.png` |

Not: W4'te ölçülen şey **gerçek** bir değişimdir — ölçüm iki farklı duvar kağıdı için iki farklı
vurgu rengi verdi, yani `OnColorsChangedListener` → `refreshPalette()` zinciri sahiden çalışıyor.

---

## 7. Cihaz testleri — varsayılan ana ekran

| # | Test | Yöntem | Sonuç | Kanıt |
| --- | --- | --- | --- | --- |
| H1 | Kart ana ekranda görünür (rol yokken) | a11y dökümü + ekran görüntüsü | **GEÇTİ** — başlık/gövde/düğme metinleri birebir | `docs/wall-A-orbit-home.png` |
| H2 | İlk açılış onboarding'i | `pm clear` sonrası ilk açılış | **GEÇTİ** — modal, "Şu anda varsayılan ana ekran: One UI Ana Ekranı" | `docs/wall-first-run-onboarding.png` |
| H3 | "Şimdi değil" → bir daha gösterilmez | Kapat, `force-stop`, yeniden aç | **GEÇTİ** — onboarding yok, kart var | a11y dökümü (`Şimdi değil` yok) |
| H4 | "Varsayılan yap" → gerçek sistem diyaloğu | Karta dokun | **GEÇTİ** — `RequestRoleActivity` açıldı; seçenekler: Niagara Launcher, **One UI Ana Ekranı (Mevcut varsayılan)**, **ORBIT**; düğmeler: İptal / Varsayılan olarak ayarla | `docs/home-role-dialog.png` |
| H5 | ORBIT seçilip onaylanınca rol verilir | Dokunuşlarla seç + onayla | **GEÇTİ** — `cmd role get-role-holders android.app.role.HOME` → `dev.orbit.launcher` | `docs/home-role-selected.png` |
| H6 | Rol alınınca kart kaybolur | a11y dökümü | **GEÇTİ** — "varsayılan ana ekran yap" düğümü yok | `docs/home-default-orbit-A.png` |
| H7 | Ana ekran tuşu ORBIT'i açar | Android Ayarlar açıkken `KEYCODE_HOME` | **GEÇTİ** — ön plan `dev.orbit.launcher/.MainActivity` | `dumpsys activity activities` |
| H8 | One UI açılmıyor | Aynı testte ön plan kontrolü | **GEÇTİ** — One UI hiç öne gelmedi | aynı döküm |
| H9 | Ayarlar > Varsayılan Ana Ekran: olumlu durum | Bölüm açıldı | **GEÇTİ** — "ORBIT varsayılan ana ekran" | `docs/home-settings-default.png` |
| H10 | Ayarlar: olumsuz durum + One UI rehberi | Rol One UI'ye verildi, uygulama yeniden açıldı | **GEÇTİ** — "Başka bir launcher varsayılan", "Şu anda açılan ana ekran: One UI Ana Ekranı", One UI açıklaması | `docs/home-settings-notdefault.png` |
| H11 | Ayarlardaki düğme de aynı akışı açar | `PrimaryPill` → diyalog → onay | **GEÇTİ** — rol yeniden ORBIT'e geçti | `cmd role get-role-holders` |
| H12 | Uygulamadan dönüşte panel kapalı | `check_home_role.py` | **GEÇTİ** — "returning from an app restores closed home" | betik çıktısı |

Gözlem (kusur değil, davranış): rol verildikten sonra sistem diyaloğu kapanınca `MainActivity`
yeniden oluşturuluyor ve ayarlar kaplaması kapanıyor; kullanıcı ana ekrana dönüyor. Kartın
kaybolduğunu tam o anda görüyor — istenen sonuç.

---

## 8. Regresyon

### 8.1 İşlevsel betikler (cihaz, debug APK)

| Betik | Sonuç |
| --- | --- |
| `device_check.py` (liste, A–Z indeksi, arama, uzun basma, favori kalıcılığı, açılış, panel kapanışı) | **8 / 8** |
| `device_check2.py` (Son/Gizli filtreleri, gizle/göster, çökme yok) | **9 / 9** |
| `tools/check_home_role.py` | **9 / 9** |
| `tools/check_usage_access.py` | **9 / 9** |
| `tools/check_a11y.py` | **8 / 9** — tek eksik: panel arama alanı uiautomator'a isimsiz `EditText` (bilinen, V1.1'den beri aynı) |
| `tools/check_focus_order.py` | **7 / 7** |

### 8.2 Performans (release APK, aynı cihaz)

| Ölçüm | Önce (V1.1) | Şimdi (duvar kağıdı katmanı ile) |
| --- | --- | --- |
| Boşta kare / 20 s | 243 | **243** |
| Boşta kare süresi p50 / p90 | 10 / 17 ms | **10 / 16 ms** |
| Boşta jank | %4.12 | **%3.70** |
| Panel aç p50 / p90 / jank | 9 / 16 / %0.93 | **9 / 15 / %0.88** (2. ölçüm: 8 / 14 / %0.94) |
| Panel kapat p50 / p90 / jank | 10 / 16 / %1.18 | **9 / 15 / %4.00** (2. ölçüm: 9 / 15 / %4.12) — **aşağıdaki düzeltmeye bakın** |
| Yerleşik PSS (16 aç/kapa döngüsü sonrası) | 126–167 MB | **126 MB** |

Yorum: boşta ve panel açılışında maliyet **artmadı** (duvar kağıdı SurfaceFlinger tarafından
besteleniyor, ORBIT yalnızca saydam scrim + aynı 2 bitmap blit'i çiziyor).

> **Düzeltme (odaklı inceleme sonrası).** Yukarıdaki "kapanış jank %1.2 → %4.0" satırı **yanlış
> bir ölçüm aracından** geliyordu: o araç, kapanış animasyonu (~41 kare) ile animasyon sonrası
> 12 fps'lik ortam karelerini aynı pencereye koyuyor, jank yüzdesi de kare sayısı 41–175 arasında
> oynadıkça değişiyordu. Animasyona kapsanmış yeni araçla (`tools/close_jank.py`, 8–10 döngü
> medyanı) aynı derlemede kapanış jank'i **%4.88**, duvar kağıdı öncesi eşdeğerinde de **%4.88**;
> jank kare sayısı ikisinde de **2/41**. Yani panel kapanışında duvar kağıdı kaynaklı bir regresyon
> **yok** (p50 ve GPU süresi duvar kağıdı sürümünde daha iyi: 5.0 ms / 3.02 ms vs 6.5 ms / 4.13 ms).
> Scrim zaten kare başına yeniden üretilmiyor, bir kez rasterleniyor; kalan maliyet tam ekran
> saydam blit'in ~0.5 ms'lik dolgu maliyeti ve hiçbir görsel kayıpsız azaltılamadı.
> Ölçümler, yedi deney varyantı ve kararın tamamı:
> `ORBIT_LAUNCHER_V1_1_PERFORMANCE_REPORT.md` §8.

---

## 9. Test edilmeyenler ve bilinen sınırlar

1. **Yedek yol (duvar kağıdı yok) cihazda test edilemedi.** `WallpaperManager.clear(FLAG_SYSTEM)`
   çağrıldığında Samsung cihazı kendi varsayılan fotoğraf duvar kağıdına düşüyor, yani
   "duvar kağıdı yok" durumu bu cihazda üretilemiyor. Kod yolu (`nativeWallpaper == false` →
   opak gradyan + opak zemin bitmap'i) mevcut ve V1.1'de cihazda defalarca çalıştı, ancak bu
   sürümde **bu dal cihazda çalıştırılmadı**.
2. **WallpaperStudio ile duvar kağıdı uygulanamadı.** Uygulama (Türkçe, `com.wallpaperstudio.app`)
   yalnızca **"İndir"** sunuyor; "Uygula / Duvar kağıdı yap" düğmesi yok ve indirilen dosya
   MediaStore'a düşmedi. Bu yüzden iki test duvar kağıdı sistemin `WallpaperManager.setBitmap()`
   API'siyle, **yalnızca debug derlemesinde bulunan** bir test kancasıyla uygulandı. Hangi
   uygulamanın yazdığı önemli değil: launcher'ın gördüğü şey sistem duvar kağıdı ve dinleyici
   yolu aynı. Yine de "üçüncü parti uygulamadan seç → launcher'da gör" akışı **doğrulanmadı**.
3. **Android 8/9 yedeği (home settings intent)** API 33 cihazda test edilemez; kod yolu var,
   derleniyor, cihaz doğrulaması yok.
4. **Kilit ekranı duvar kağıdı** ayrı bir yüzeydir; yalnızca `FLAG_SYSTEM` kullanıldı.
5. **Çok açık duvar kağıtlarında kontrast.** Panel %80–86 opak olduğu için çok parlak bir
   duvar kağıdında metin kontrastı düşebilir (blur yok). Test edilen iki duvar kağıdı ve cihazın
   kendi gradyanında okunabilirlik doğrulandı; sistematik kontrast ölçümü (piksel analizi) yapılmadı.
6. **Cihazın orijinal duvar kağıdı değiştirildi.** Test için iki yapay duvar kağıdı yazıldı; sonra
   orijinaline (düz camgöbeği gradyan) eşdeğer bir gradyan geri uygulandı — **birebir aynı dosya değil**.
7. **`pm clear`** ile ORBIT'in test verisi (favoriler, gizli uygulamalar, widget bağlantıları,
   ayarlar) sıfırlandı; cihaz ilk açılış durumunda bırakıldı.
8. Kapsam dışı (değişmedi): klasörler, ikon paketleri, duvar kağıdı seçici/galeri, hava durumu,
   emülatör, iş profili, widget yeniden boyutlandırma.

---

## 10. Cihazın son durumu

| Öğe | Durum |
| --- | --- |
| Kurulu uygulama | `dev.orbit.launcher` (debug APK, **temiz veri** = ilk açılış) |
| Varsayılan ana ekran | **One UI** (`com.sec.android.app.launcher`) — test sonrası iade edildi |
| ORBIT açıldığında | Onboarding görünür (kart + "Varsayılan yap" / "Şimdi değil") |
| Duvar kağıdı | Camgöbeği gradyan (orijinaline eşdeğer) |
| `accelerometer_rotation` / `user_rotation` | `1` / `0` (test öncesi değerler) |
| Test dosyaları | `/sdcard/Download` ve uygulama `files/` altındaki test PNG'leri silindi |

---

## 11. Ekran görüntüleri

| Dosya | İçerik |
| --- | --- |
| `docs/wall-first-run-onboarding.png` | İlk açılış onboarding'i (temiz kurulum) |
| `docs/wall-1-home.png` | Onboarding + duvar kağıdı A |
| `docs/wall-1-home-clean.png` | "Şimdi değil" sonrası ana ekran |
| `docs/wall-A-orbit-home.png` | Duvar kağıdı A (macenta) + setup kartı |
| `docs/wall-B-orbit-home.png` | Duvar kağıdı B (yeşil/şeritli), yeniden başlatmadan |
| `docs/wall-B-orbit-restart.png` | Yeniden başlatma sonrası aynı duvar kağıdı |
| `docs/wall-B-orbit-panel.png` | Panel duvar kağıdı üstünde |
| `docs/home-role-dialog.png` | Android'in kendi rol seçim ekranı |
| `docs/home-role-selected.png` | ORBIT seçili |
| `docs/home-default-orbit-A.png` | Rol alındı, kart kayboldu |
| `docs/home-settings-default.png` | Ayarlar: "ORBIT varsayılan ana ekran" |
| `docs/home-settings-notdefault.png` | Ayarlar: "Başka bir launcher varsayılan" + One UI rehberi |
| `docs/wall-final-home.png` | Release derleme, duvar kağıdı + okunur saat |
| `docs/wall-final-panel.png` | Release derleme, panel |
| `docs/wall-final-landscape.png` | Yatay mod |
| `docs/wall-final-restored.png` | Son durum (eşdeğer gradyan geri yüklendi) |

---

## 12. Sonraki adım (öneri)

Kapanış jank'ının (%4.0) kök nedenini ölçmek: panel kapanırken ev yüzeyi yeniden çizilirken
`wallpaperScrim`'in her karede yeniden üretilip üretilmediği `dumpsys gfxinfo framestats` +
`tools/worst_frames.py` ile kare bazında bakılabilir; scrim'i de backdrop gibi bir kez
rasterleştirmek muhtemel düzeltme.
