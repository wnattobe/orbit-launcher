# ORBIT Launcher 1.2.1 — çalışan Android ana ekranı (kişisel kullanım denetimi)

> **1.2.1 (versionCode 4)** = V1.2 kişisel kullanım onarımının bağımsız denetiminden geçmiş
> günlük kullanım derlemesi. Kodu yeniden yazmadı; doğruladı, üç gerçek hata onardı
> (boşta pil, ikon çözücü havuzu, dock/ayar erişilebilirliği). Ayrıntı:
> **`ORBIT_PERSONAL_USE_FINAL_AUDIT.md`**, değişiklik listesi: `CHANGELOG.md`.

`ORBIT_Launcher_Design_Kit` tasarım setinden üretilmiş, gerçek bir Android **HOME** uygulaması.
Kotlin + Jetpack Compose + Material 3. Tek ekranda iki durum: merkezdeki **Orbit** ve sağdan
kayarak gelen **Niagara tarzı uygulama paneli**.

| Kapalı | Panel açık |
| --- | --- |
| ![kapalı](docs/v11-home-dock.png) | ![açık](docs/v11-panel.png) |

---

## Belgeler

| Dosya | İçerik |
| --- | --- |
| **`FEATURES.md`** | **Özellik kataloğu: ne var, ne yok, ölçülen sayılar, bilinen sınırlar** |
| `ORBIT_LAUNCHER_V1_1_DELIVERY_REPORT.md` | V1.1 teslimat raporu + sonraki geçişlerin özeti |
| **`ORBIT_PERSONAL_USE_REPAIR_REPORT.md`** | **V1.2 kişisel kullanım onarım raporu: hata düzeltmeleri, güvenlik, pil, cihaz testleri** |
| **`ORBIT_PERSONAL_USE_FINAL_AUDIT.md`** | **V1.2.1 denetim raporu: doğrulananlar, onarılan 3 hata, ölçümler, kalan sınırlar** |
| `CHANGELOG.md` | Sürüm sürüm değişiklik listesi |
| `ORBIT_LAUNCHER_V1_1_PERFORMANCE_REPORT.md` | Performans geçişi (açılış, panel, boşta, bellek) |
| `ORBIT_LAUNCHER_WALLPAPER_HOME_FIX_REPORT.md` | Duvar kağıdı + varsayılan ana ekran düzeltmesi |
| `ORBIT_LAUNCHER_APP_PANEL_FLUIDITY_REPORT.md` | Panel akıcılığı (ikon hattı geçişi) |
| `ORBIT_LAUNCHER_ICON_MEMORY_OPTIMIZATION_REPORT.md` | İkon bellek + sert fling geçişi (son geçiş) |

---

## V1.2 — kişisel kullanım onarım döngüsü (2026-11-24)

V1.1’i sıfırdan yeniden yazmadan, denetimde çıkan hataları öncelik sırasına göre onardık: P0 güvenlik (debug `ProbeReceiver` kilitlendi; release APK’tan debug sınıfları ve `SET_WALLPAPER` tamamen çıkarıldı — merged manifest + dex ile doğrulandı), P1 veri bütünlüğü (favori kaybı yok: 12+ favori desteklendi, yörünge yuva sayısı 5–10 anında ve kalıcı, Usage Access gerçek sistem ekranından test edildi, gerçek açılış sayacı, dock yarışları ve sürükleme, tam aranabilir seçiciler, API 26 koruması, canlı duvar kağıdı algısı), P2 pil (IconLoader olay güdümlü kuyruk, saat dakika bazlı, AmbientPulse yaşam döngüsü uyumlu), P3 arayüz/erişilebilirlik, P4 widget düzeltmeleri.

Sonuç: birim testleri **106/106**, lint 0 hata, debug + release APK derleniyor; release APK’ta yalnızca `PACKAGE_USAGE_STATS` izni ve HOME aktivitesi var. Fiziksel cihazda (S20 FE) tüm fonksiyonlar gerçek arayüzle test edildi; ayrıntılar `ORBIT_PERSONAL_USE_REPAIR_REPORT.md`.

### V1.2.1 — denetim geçişi (2026-11-24)

V1.2’nin iddiaları kaynak ve **kurulmuş APK** üzerinden tek tek doğrulandı (106/106 test, lint 0
hata, release dex’de 0 debug sınıfı). Üç gerçek hata bulunup onarıldı:

| Onarım | Ölçüm (S20 FE, release, 20 s boşta) |
|---|---|
| **Boşta pil**: ortam darbesi `withFrameNanos` yerine `delay` ile ilerliyor (12 → 8 fps) | CPU **%14 → %6**; efekt kapalıyken %0,4 |
| **İkon çözücüler**: uyandırma “tek alıcıya” gidiyordu, 4 çözücü 1 gibi çalışıyordu; artık yayın (sayaç) | soğuk ısıtma: t=2 s’de **91 → 185** ikon, ~1 s daha erken bitiyor |
| **Erişilebilirlik**: dock yuvası ve ayar satırları aynı etiketi iki düğüm olarak sunuyordu | dock: 2 uygulama için **4 → 2** düğüm |

Fiziksel cihazda doğrulananlar: HOME rolü, panel/jest/arama/A–Z, uygulama açma ve dönüş, favori
ekle/çıkar, dock ekle/sırala/kaldır, tema ve duvar kağıdı modu kalıcılığı, kullanım erişimi,
arka planda boşta (%0,9 CPU, 0 kare), süreç yeniden başlatma ve **gerçek reboot** (veri korunuyor).
Doğrulanamayanlar dürüstçe listelendi: parmakla dock sürükleme, TalkBack seslendirmesi, iş profili,
portre/yatay yeniden testi, widget’lar (bu cihazda yapılandırılmış widget yok).

Günlük kullanım için release APK: `apk/ORBIT_Launcher_v1.2.1_audit_release.apk` (aynı imza anahtarı —
1.2 üzerine doğrudan kurulur, veri kaybı olmaz; cihazda denendi).

## 1. Kurulum ve çalıştırma

```bash
export JAVA_HOME="/c/Program Files/Eclipse Adoptium/jdk-17.0.20.8-hotspot"   # JDK 17
./gradlew :app:assembleDebug          # APK: app/build/outputs/apk/debug/app-debug.apk
./gradlew :app:testDebugUnitTest      # 106 birim testi
adb install -r app/build/outputs/apk/debug/app-debug.apk
```

* `appId`: `dev.orbit.launcher`, `versionName 1.2.1` (`versionCode 4`), `minSdk 26`,
  `targetSdk/compileSdk 35`.
* Gereken tek şey JDK 17 + Android SDK (build-tools 35, platform android-35).

**Varsayılan ana ekran yapma:** Uygulama açıldığında sol üstteki `Ana ekran olarak ayarla`
düğmesi `RoleManager.ROLE_HOME` istek diyaloğunu açar (Android 10+). Android 8–9'da düğme
`Ayarlar → Varsayılan uygulamalar → Ana ekran` ekranını açar. Rol hiçbir zaman zorla
alınmaz; kullanıcı onaylar.

---

## 2. V1.1'de yeni olanlar

| Alan | Ne geldi |
| --- | --- |
| Yörünge | Uyarlanabilir çap/ikon/merkez/kalınlık/aralık; 5–10 yuva (varsayılan 8); canlı önizleme; 4 hazır boyut (Kompakt, Dengeli, Geniş, Minimal); tüm değerler aşırı uçlarda bile taşmıyor |
| Akıllı yerleşim | Hibrit / Yalnızca favoriler / Sık kullanılan / Son açılan modları (Ayarlar'ın ilk kartı), 7–30 gün penceresi, deterministik ağırlıklı sıralama (favori sabit + sıklık + tazelik). Kural yalnızca **üyeliği** belirler: yuvalar sabit kalır, sadece yörüngeden düşen uygulamanın yuvası yenilenir; Hibrit'te en son açılan uygulama her zaman bir yuva alır |
| Kullanım verisi | İsteğe bağlı `UsageStatsManager`; izin verilmezse launcher kendi açtığı uygulamalarla çalışmaya devam eder |
| Favoriler | Yörüngede sabitleme, ok tuşlarıyla sıra değiştirme, kaldırma; panelden uzun basışla "Yörüngede öne al" |
| Dock | 3–5 yuva, uzun basıp sürükleyerek sıralama, ikon boyutu, etiket aç/kapa, DataStore'da kalıcı |
| Widget | Gerçek `AppWidgetHost`: sağlayıcı listesi (250 sağlayıcı), ekle, yapılandır, sil, yeniden başlatmada geri yükle; `BIND_APPWIDGET` yoksa sistem onay diyaloğu |
| Tema | `WallpaperColors` tabanlı otomatik palet + 7 elle mod (Mor, Elektrik mavisi, Camgöbeği, Turkuaz, Pembe, Nötr gri, Özel renk) → 8 mod |
| Animasyon | Hız (Yavaş/Normal/Hızlı), hareket tarzı (Akıcı / Doğal yay), efekt anahtarları (halka parlaması, ikon girişi, ortam animasyonu, basış geri bildirimi), sistem "animasyonları kaldır" desteği |
| Hareketler | Ayarlanabilir kenar bandı (dp), tutamaç aç/kapa, sistem hareketleri bilgisi |
| Ayarlar | 9 bölümlü M3 ayar merkezi: Görünüm, Yörünge, Uygulamalar, Dock, Widget'lar, Animasyonlar, Hareketler, Hakkında |
| Simge | Gerçek adaptive launcher icon (arka plan gradyanı + yörünge halkaları + monokrom katman) |
| Duvar kağıdı | Telefonun **gerçek duvar kağıdı** pencere yüzeyi olarak arkada görünür (`FLAG_SHOW_WALLPAPER`, şeffaf pencere); cam yüzeyler ve dikey scrim okunabilirliği korur; duvar kağıdı yoksa kendi gradyanı |
| Varsayılan ana ekran | Ana ekranda "ORBIT'u varsayılan ana ekran yap" kartı + tek seferlik onboarding + `RoleManager.ROLE_HOME` akışı (rol asla zorlanmaz) ve Ayarlar > "Varsayılan Ana Ekran" durum/rehber bölümü |

---

## 3. Ekran ve etkileşim

* **Kapalı durum:** saat + uzun Türkçe tarih, ortada halka üzerinde uygulamalar ve merkez
  düğme, isteğe bağlı dock, altta arama çubuğu, sağ kenarda panel tutamacı. Kapalıyken
  panelden hiçbir çizgi/parça görünmez.
* **Panel açık:** panel sağdan girer; Orbit içeriği sola kayar + `scale 0.94`, karartma
  katmanı ve saat/arama yazıları yumuşakça kaybolur.
* **Tek kaynak:** `OrbitPanelState.progress` (0f..1f) hem Orbit kaymasını, hem panel
  konumunu, hem saydamlıkları, hem karartmayı sürer. Sürükleme parmağı birebir takip eder.
* **Bırakınca oturma:** hız ölçülür (`OrbitMotion.resolveOpenTarget`, eşik %42, fling
  ±780/850 dp/s) ve yay/tween ile oturur; parmak 90 ms hareketsiz kaldıysa hız sıfırlanır.
* **Geri tuşu:** panel açıkken önce paneli kapatır; ayarlar açıkken ayarları kapatır.
* **Kenar hareketi:** ekranın sağ bandında (varsayılan 46 dp, ayarlanabilir) başlayan yatay
  sürükleme paneli açar; dikey hareketler ve ekran ortasından başlayan hareketler yok sayılır.
  Tutamaç 48 dp dokunma hedefiyle hem düğme hem sürükleme kaynağıdır.
* **Panel içi:** arama (filtreden bağımsız, tüm uygulamalarda arar), `Tümü / Favoriler / Sık
  Kullanılan / Son / Gizli` filtreleri, harf başlıklı liste, sağdaki Türkçe A–Z indeksi (tüm harfler
  aynı renkte), uzun basınca eylem sayfası (Aç / Favorilere ekle / Yörüngede öne al / Dock'a ekle /
  Uygulama bilgisi / Gizle). Sonuçsuz aramada A–Z şeridi kalır; harfe dokunmak aramayı temizleyip o
  bölüme atlar. "Sık Kullanılan" listesinin uzunluğu Ayarlar'dan (6/12/18/24) seçilir.
* **Erişilebilirlik:** tüm ikon ve düğmeler `contentDescription` taşır, dokunma hedefleri
  ≥ 48 dp, sabit piksel yok (her ölçü token + `BoxWithConstraints`).

---

## 4. Dosya haritası

```
app/src/main/java/dev/orbit/launcher/
  MainActivity.kt                  tek aktivite, edge-to-edge, ViewModel + tema
  data/AppEntry.kt                 uygulama modeli (profil, anahtar, ikon)
  data/LauncherAppsRepository.kt    LauncherApps ile gerçek keşif + paket değişim dinleyicisi
  data/IconProfile.kt              iki çözünürlük profili (HOME 72 dp, PANEL 40 dp) + anahtar
  data/IconStore.kt                görünür ikonların tek sahibi (profil başına SnapshotStateMap)
  data/IconRequestQueue.kt         öncelikli istek kuyruğu (görünür → iniş → komşu → arka plan)
  data/IconLoader.kt               4 çözücü iş parçacığı + olay güdümlü birleşik yayın (iş gelince ~8 ms)
  data/IconDiskCache.kt            WebP disk önbelleği (paket + boyut + lastUpdateTime)
  data/IconRepository.kt           gerçek AdaptiveIcon/BadgedIcon çizimi (ana thread dışı, LruCache)
  data/OrbitSettings.kt             tüm tercihlerin modeli (tema, geometri, dock, animasyon, jest)
  data/SettingsRepository.kt        DataStore yazma/okuma (tek akış)
  data/WallpaperPaletteProvider.kt  WallpaperColors → palet (duvar kağıdı seçici yok)
  data/UsageStatsRepository.kt      isteğe bağlı UsageStats; izin yoksa boş döner
  domain/AppListOrganizer.kt        filtreleme, Türkçe gruplama, A–Z indeksi
  domain/OrbitLayout.kt             uyarlanabilir geometri: çap, ikon, merkez, kiriş sınırı
  domain/OrbitPalettes.kt           8 tema modu + palet üretimi
  domain/OrbitRanker.kt             akıllı yörünge yerleşimi (favori/sıklık/tazelik)
  domain/FlingPredictor.kt          fling hızı → iniş satırı tahmini (ön yükleme + iptal)
  domain/TurkishText.kt             tr-TR Collator, TR alfabesi (Ç Ğ İ I Ö Ş Ü + #)
  state/LauncherUiState.kt          UI durumu
  state/LauncherViewModel.kt        yükleme, filtre, açma, favori/gizli, dock, widget, rol
  ui/theme/OrbitTokens.kt           renk/boyut/hareket token'ları
  ui/theme/OrbitPalette.kt          palet veri modeli + fırçalar
  ui/theme/OrbitTheme.kt            M3 şeması + palette CompositionLocal
  ui/components/AmbientPulse.kt     8 fps'lik ortak ortam saati (tek sürekli animasyon, delay tabanlı)
  ui/components/DefaultHome.kt      "varsayılan ana ekran yap" kartı + onboarding
  ui/components/OrbitBackdrop.kt    palet gradyanı + ışımalar + dalga + vinyet
  ui/components/ClockBlock.kt       canlı saat, Türkçe uzun tarih
  ui/components/OrbitDial.kt        halka, ikonlar, merkez düğme
  ui/components/AppIconTile.kt      cam yüzeyli ikon (gerçek ikon, harf yedeği), dock varyantı
  ui/components/DockBar.kt          dock + uzun basıp sürükle sıralama
  ui/components/HomeWidgets.kt      arama çubuğu, tutamaç, rol rozeti
  ui/components/WidgetRail.kt       AppWidgetHost görünümleri (gerçek RemoteViews)
  ui/components/AppPanel.kt         panel: arama, filtreler, liste, boş durumlar
  ui/components/AlphabetIndex.kt    dikey Türkçe A–Z
  ui/components/AppActionSheet.kt   M3 ModalBottomSheet eylemleri
  ui/screen/OrbitHomeScreen.kt      kapalı durum kompozisyonu
  ui/screen/OrbitPanelState.kt      tek `progress` kaynağı
  ui/screen/OrbitRootScreen.kt      jest, geri tuşu, ayar katmanı, snackbar
  ui/settings/SettingsScreen.kt     9 bölümlü ayar merkezi + tema/yörünge bölümleri
  ui/settings/SettingsComponents.kt kart, satır, kaydırıcı, çip bileşenleri
  ui/settings/SettingsSections.kt   uygulamalar, dock, widget, animasyon, hareket, hakkında
  widget/OrbitWidgetHost.kt         AppWidgetHost sarmalayıcı: allocate/bind/delete/restore
  debug/IconProbe.kt                sayaçlar (istek/decode/yayın gecikmesi, tahmin, iptal) — debug
```

---

## 5. Uygulama keşfi ve izinler

* Keşif **`LauncherApps`** ile: `getProfiles()` + `getActivityList()`; devre dışı/askıya
  alınmış uygulamalar ayıklanır, ikonlar `getBadgedIcon()` ile ana thread dışında üretilir.
* **`QUERY_ALL_PACKAGES` KULLANILMAZ.** Manifest'te yalnızca dar bir `<queries>` bloğu var.
* `PACKAGE_USAGE_STATS` yalnızca kullanıcı ayarlardan "Kullanım verisi"ni açarsa istenir;
  verilmezse yerleşim launcher'ın kendi açtığı uygulamalarla çalışır (özellik kapanmaz).
* Widget'lar için `BIND_APPWIDGET` normal uygulamaya verilmediğinden ilk eklemede sistem
  `ACTION_APPWIDGET_BIND` diyaloğu açılır; kullanıcı onaylarsa bağlama sürer.
* HOME rolü alınmadan da uygulama normal uygulama olarak açılır; yalnızca "varsayılan yap"
  rozeti görünür.

---

## 6. Testler

### Birim testleri — 106/106 geçiyor (`:app:testDebugUnitTest`, `--rerun` ile doğrulandı)

> 80/80 rakamı V1.1 tabanıydı. Aşağıdaki tablo güncel 11 sınıfın tamamını gösterir.

| Sınıf | Test | Kapsam |
| --- | --- | --- |
| `AppListOrganizerTest` | 13 | Türkçe sıralama (Ç/Ğ/İ/I/Ö/Ş/Ü), '#' grubu, filtreleme, A–Z, arama filtreden bağımsız |
| `FlingPredictorTest` | 11 | okuma hızında tahmin yok, ±yön, sınır kırpma, sabit iniş satırı, yön değişimi, uç hız |
| `IconRequestQueueTest` | 10 | öncelik sırası (görünür → iniş → komşu → arka plan), tekilleştirme, öncelik yükseltme, iptal, kapasite |
| `OrbitLayoutTest` | 11 | çap/ikon/merkez sınırları, komşuların çakışmaması, merkezin içeri taşmaması, küçük önizleme, aşırı uçlar |
| `OrbitMotionTest` | 7 | eşik, fling yönü, sınır değerler, hız→px dönüşümü |
| `OrbitPalettesTest` | 7 | 8 mod, özel renk, kontrast/geri dönüş, eksik duvar kağıdı paleti |
| `OrbitRankerTest` | 14 | hibrit/favori/sık/son modları, 7–30 gün, favori sabitleme, deterministik sıra, boş veri |
| `TurkishTextTest` | 7 | Türkçe küçültme, ı/i katlama, aksansız yazım ("sisli" → Şişli), gruplama harfi |
| `PrefsCodecTest` | 5 | favori/dock listeleri, son listesi, açılış sayaçları kodlaması |
| `WallpaperAppearanceTest` | 9 | mod ön ayarları, `effective()` sıfırlaması, aralık kırpma, temiz duvar kağıdı |
| `OrbitRepairRegressionTest` | 12 | V1.2 onarımlarının regresyonları (favori sırası, yuva sayısı, dock, izin) |

### Cihaz testleri — Galaxy S20 FE (SM-G780G, API 33, 1080×2400, 480 dpi)

`device_check.py` **8/8**, `device_check2.py` **9/9** geçti: keşif, panel jestleri, A–Z,
arama, eylem sayfası, favori kalıcılığı, uygulama açma, "Son" filtresi, gizle/gizliden çıkar,
logcat'te fatal yok. Ayrıca son doğrulama geçişinde:

| Betik | Sonuç | Kapsam |
| --- | --- | --- |
| `tools/check_home_role.py` | 9/9 | HOME rolü, tek HOME kaydı, Home/geri tuşu, dönüşte panel kapalı |
| `tools/check_usage_access.py` | 9/9 | kullanım erişimi izinli/izinsiz, mod farkları, çökme yok |
| `tools/check_perf2.py` | 11/11 | kare süreleri (p90 ≤17,6 ms), yatay ekran, 20 döngü, bellek, çökme |
| `tools/check_a11y.py` | 9/9 | isimsiz tıklanabilir taraması (tıklanabilir düğümün alt etiketi de sayılır) |
| `tools/check_focus_order.py` | 7/7 | odak sırası adları (her TAB'dan sonra yeniden döküm) |
| `tools/close_jank.py` | ölçüm aracı | panel **kapanış animasyonu** jank'i: animasyona kapsanmış, 8–10 döngü medyanı |
| `tools/frame_timeline.py` | ölçüm aracı | tek animasyonun vsync dağılımı, kare süresi ve GPU dökümü |
| `tools/icon_probe_bench.py` | ölçüm aracı | ikon hattı sayaçları: istek/decode/yayın gecikmesi, görünür satırın ikon beklemesi |
| `tools/scroll_bench.py` | ölçüm aracı | sabit girdili liste kaydırması: fps, kare süresi, trav ve GPU yüzdeleri |
| `tools/icon_mem_bench.py` | ölçüm aracı | ikon bellek/fling ölçümü: soğuk yavaş kaydırma, sert/ters fling, uzak atlama, tam gezinme, disk soğuk/sıcak, 7 aşamalı PSS |
| `tools/cold_icon_probe.py` | ölçüm aracı | en sert tek senaryo: disk önbelleği silinmiş, süreç yeni, panel erken açılıp hemen fling — sayaçlar + ekran görüntüsü |
| `tools/icon_bench.py` | yardımcı | panel/orbit durum yardımcıları + `uiautomator`/logcat sonda ayrıştırıcıları |

**Fiziksel yeniden başlatma sonrası widget geri yükleme doğrulandı** (gerçek reboot):
`docs/v11_1-widgets-before-reboot.png` → `docs/v11_1-widgets-after-reboot.png`.

V1.1 için elle doğrulananlar (screenshot'lar `docs/`):

| Kontrol | Sonuç |
| --- | --- |
| Tema değiştirme (Elektrik mavisi) tüm ekranı yeniden renklendiriyor | ✅ `v11-settings-appearance.png` |
| Yörünge hazır boyutları + kaydırıcılar + canlı önizleme | ✅ `v11-settings-orbit.png` |
| Tüm kaydırıcılar maksimum: taşma/çakışma yok (ana ekran ve önizleme) | ✅ `v11-extreme-preview.png`, `v11-extreme-home.png` |
| Yörüngeye sabitleme + ok tuşlarıyla sıra + kaldırma | ✅ `v11-settings-slots-pinned.png` |
| Dock: açma, 3 uygulama, uzun basıp sürükleyerek sıralama | ✅ `v11-home-dock.png` |
| Dock ikonuna dokunma uygulamayı açar, uzun basış eylem sayfasını açar | ✅ |
| Gerçek widget ekleme (Samsung Health) → ana ekranda gerçek RemoteViews | ✅ `v11-home-widget.png` |
| Widget listesi 250 sağlayıcı buluyor, yapılandırma ekranı açılıyor (Google Photos) | ✅ |
| Yeniden başlatma sonrası widget + dock + favori + tema kalıcı | ✅ `v11-restart.png` |
| Eylem sayfası navigasyon çubuğunun üstünde, son satır görünür | ✅ `v11-action-sheet.png` |
| Sistem animasyonları kapalıyken panel anında ve tam açılıyor | ✅ `v11-reduced-motion.png` |
| Küçük ekran 720×1280 @320 dpi: taşma yok | ✅ `v11-small-screen.png` |
| Yatay (landscape) yerleşim: taşma yok | ✅ `v11-landscape.png` |
| Ayar ekranında boşluğa dokunma/sürükleme arkadaki uygulamayı açmıyor | ✅ (`tools/gesture_probe.py`) |
| Lint: 0 hata, 13 uyarı (sürüm önerileri, KTX, allowBackup) | ✅ |

Test sonrası cihazın varsayılan ana ekranı **One UI Ana Ekranı**'nda bırakıldı; ekran
boyutu/yoğunluğu/animasyon ölçeği varsayılana döndürüldü.

---

## 7. Bilinen eksikler / yapılmayanlar

* **Çalışma profili (work profile)** kod yolu var ama test cihazında iş profili olmadığı
  için denenmedi.
* **`UsageStatsManager` izni**: izinli ve izinsiz iki durum cihazda ayrı ayrı doğrulandı
  (`tools/check_usage_access.py`); izin verilmediğinde kendi açılış geçmişiyle çalışıyor.
* **Widget geri yükleme**: cihazın tam yeniden başlatılması (reboot) sonrası doğrulandı;
  widget yapılandırması (saat stili/arka planı) da korunuyor.
* **Widget yeniden boyutlandırma** yok (widget kendi boyutunda, tam genişlikte gösterilir).
* **Klasör, ikon paketi, duvar kağıdı seçici** kapsam dışı (duvar kağıdı yalnızca palet
  kaynağı olarak okunur).
* **Hava durumu yok** — veri kaynağı olmadığı için uydurma veri gösterilmedi.
* **TalkBack**: cihazda bağlandı, konuştu, odak sırası doğrulandı; telaffuz metni (ses kaydı)
  doğrulanmadı ve panel arama alanı "düzenleme kutusu" olarak okunuyor (bilinen tek etiket eksiği).
  **1.2.1 denetiminde** konuşma yeniden dinlenmedi; yalnızca semantik ağacı dökümle doğrulandı
  (yinelenen dock/ayar düğümleri kaldırıldı, etiketler ve 48 dp hedefler yerinde).
* **Parmakla dock sürükleme**: 1.2.1'de otomasyonla yeniden doğrulanamadı (`adb input` tek
  kesintisiz bas-tut-sür-bırak akışı üretemiyor). Uzun basma ve ayarlardan sıralama doğrulandı.
* **Yatay/portre dönüşü ve widget kartı**: bu denetimde yeniden çalıştırılmadı (cihazın döndürme
  ayarları bilinçli olarak değiştirilmedi; cihazda yapılandırılmış widget yok).
* **Yatay ekran**: yörünge artık widget kartı tarafından örtülmüyor, sütun kaydırılıyor; dock ve
  arama çubuğu yatayda ekran altında kaldığı için kaydırmak gerekiyor.
* **"Son" listesi** varsayılan olarak launcher'ın kendi açtığı uygulamalardan gelir; sistem
  genel kullanım istatistikleri yalnızca izin verilirse eklenir.
* **Emülatör/AVD yok**; tüm doğrulama fiziksel cihazda yapıldı.
* Cihazda `com.wallpaperstudio.app` kendini sık sık öne getirdiği için otomatik testlerde
  zaman zaman odak çakışması oldu (uygulama kapatılarak testlere devam edildi).

## 8. Performans (V1.1 optimizasyon geçişi)

Ayrıntılı rapor: `ORBIT_LAUNCHER_V1_1_PERFORMANCE_REPORT.md`. Ölçümler 120 Hz ekranlı
SM-G780G'de (API 33, 1080×2400) yapıldı; kare bütçesi 8,33 ms.

> Bu tablo **V1.1 geçişinin** ölçümleridir (12 fps ortam saati). **1.2.1** ile boşta ekran:
> **8 fps, 162 kare / 20 s, ~%6 CPU** (release); ortam efekti kapalıyken **%0,4**.
> Ayrıca tartışılan "boşta CPU %0" değeri hiçbir sürümde ölçülmemişti — gerçek değer 12 fps'te
> %14'tü ve bu onarıldı. Ayrıntı: `ORBIT_PERSONAL_USE_FINAL_AUDIT.md` §4.1.

| Ölçüm | Önce | Sonra (release) |
|---|---|---|
| Boşta çizilen kare | 2391 / 20 s (≈120 fps) | 243 / 20 s (≈12 fps) |
| Soğuk açılış | 727 ms | **285 ms** |
| Ilık açılış | 336 ms | **55 ms** |
| Panel açma p90 / jank | 62,5 ms / %44 | **16 ms / %0,93** |
| Panelde kaydırma p50 / p90 | 31 / 48 ms | **9 / 10 ms** |
| APK boyutu | 9,58 MB (debug) | **1,31 MB** |
| Oturmuş bellek (PSS) | — | 153 MB |

## 9. Uygulama paneli akıcılığı (ikon hattı geçişi)

Ayrıntılı rapor: `ORBIT_LAUNCHER_APP_PANEL_FLUIDITY_REPORT.md`.

| Ölçüm (release) | Değer |
|---|---|
| Panelde kaydırma | **112–118 fps**, kare p50 **7,5–8,8 ms**, %100 kare ≤16 ms |
| Görünür satırın ikon beklemesi | yavaş kaydırmada **5,1 ms** (n=1); sert fling'de p50 55,9 ms |
| İkon decode | p50 7,31 ms → **2,4–2,6 ms** (disk önbelleği) |
| Liste kaydırmasında tam ağaç recomposition | 66× → **0–1×** |
| Niagara Launcher (aynı cihaz/girdi) | 87,9–91,8 fps, p50 9,4–10,1 ms |
| Bellek (PSS, 16 döngü) | 126,0 MB → **163,6 MB** (+37,5 MB, ısınmış ikon kümesi) |

> Bu geçişteki +37,5 MB bellek maliyeti, izleyen **ikon bellek geçişinde** kapatıldı: panel ikonları
> 40 dp profiline indirildi ve panel kapalıyken ikon kümesi serbest bırakılıyor (boşta 127,1 MB,
> panel açıkken 123,2 MB). Ayrıntı: `ORBIT_LAUNCHER_ICON_MEMORY_OPTIMIZATION_REPORT.md`.

Yeni bileşenler: `data/IconStore.kt` (anahtar bazlı abonelik), `data/IconRequestQueue.kt` (öncelik
kuyruğu), `data/IconLoader.kt` (4 çözücü + **olay güdümlü** yayın; iş gelince ~8 ms'lik pencere),
`data/IconDiskCache.kt` (WebP disk önbelleği), `debug/IconProbe.kt` (sayaçlar). Açılıştan 1,5 s
sonra listenin tamamı arka planda ısıtılır: hızlı kaydırmada ikon yer tutucusu kalmaz.

Temel fikirler: (1) sonsuz animasyon yerine tek ortam saati (1.2.1'de **8 fps**) — değer yalnız
`graphicsLayer`/`drawWithCache` içinde okunur, kompozisyon hiç tetiklenmez; (2) tam ekran vektör
arka plan bir kez bitmap'e raster edilir (taban opak, parlama 1/3 çözünürlükte); (3) ikonlar
talep üzerine çözülür (kadran + dock + ilk 24 uygulama açılışta, gerisi kaydırınca), önbellek
baytla sınırlı; (4) release derlemesi R8 + kaynak küçültme ile.

Bilinen sınır: baseline profile eklenmedi (macrobenchmark modülü gerekir).

## 10. İkon bellek ve sert fling geçişi

Ayrıntılı rapor: `ORBIT_LAUNCHER_ICON_MEMORY_OPTIMIZATION_REPORT.md`.

| Ölçüm | Önce | Sonra |
|---|---|---|
| Boşta PSS (panel kullanıldıktan sonra) | 163,6 MB | **127,1 MB** (−36,5 MB) |
| Panel açık PSS | 167,7 MB | **123,2 MB** (−44,5 MB) |
| Panel ikonu başına piksel | 216×216 (72 dp) | **133×133 (44 dp)** (−62 %) |
| Panel kaydırma akıcılığı (release) | 112–118 fps, p50 7,5–8,8 ms | **111,8–118,2 fps, p50 7,3–8,5 ms** |
| Soğuk sert fling'de harf yer tutucusu | 8 satır | **0 satır** (görsel doğrulandı) |
| Açılış (release) | 285–299 ms | **181 ms** (medyan, 5 ölçüm) |

* **İki çözünürlük profili** (`data/IconProfile.kt`): kadran/dock 72 dp (`HOME`), panel 40 dp + %10
  fazla örnekleme (`PANEL`). Önbellek anahtarı `paket/etkinlik#profil`; disk önbelleği dosya adı
  paket + boyut + `lastUpdateTime` taşır, yani panel ikonu asla kadrana düşük çözünürlükle
  servis edilmez ve iş profili rozetli ikon yolu değişmez.
* **Hız farkındalıklı ön yükleme** (`domain/FlingPredictor.kt`): kaydırma konumu satır altı
  hassasiyetle okunur, fling hızından iniş bölgesi (≈1 ekran) tahmin edilir ve bu satırlar
  `DESTINATION` önceliğiyle kuyruğa girer; fling sırasında bu pencerenin dışındaki spekülatif
  istekler iptal edilir. İniş satırı tek yönlü ilerler (yavaşlayan fling'de geri sıçramaz).
* **Bellek kontrolü**: panel kapandıktan 10 s sonra panel ikonları hem `IconStore`'dan hem
  `IconRepository` LruCache'inden bırakılır (10 s, panel→ana ekran→panel dolaşımı bedava kalsın
  diye). LruCache 32 → **24 MB**, `IconStore` profil başına sınırlı (kadran 48, panel 300).

## 11. Duvar kağıdı ve varsayılan ana ekran

* **Gerçek duvar kağıdı:** tema `windowShowWallpaper=true` + `windowBackground=transparent` ve
  `MainActivity` içinde `FLAG_SHOW_WALLPAPER`. Duvar kağıdı WindowManager yüzeyi olarak gelir,
  ORBIT onu kopyalamaz. Üstüne yalnızca saydam cam yüzeyler ve dikey `wallpaperScrim` çizilir
  (`OrbitPalette.overWallpaper`); panel %80–86 opak kalır. Duvar kağıdı yoksa
  (`WallpaperManager.getWallpaperId < 0`) eski opak gradyan çalışır.
* **Palet:** `WallpaperManager.OnColorsChangedListener` → `refreshPalette()` + `refreshWallpaper()`;
  duvar kağıdı değişince uygulama yeniden başlatılmadan vurgu rengi güncellenir.
* **Ana ekran kartı:** rol alınana kadar ana ekranda "ORBIT'u varsayılan ana ekran yap" kartı;
  ilk açılışta bir kez gösterilen modal (`homePromptDone` DataStore'da) ve Android'in kendi
  seçim ekranı (`RoleManager.createRequestRoleIntent`; Android 8/9'da ayarlar ekranı).
  Rol verilince kart tamamen kaldırılır.
* **Ayarlar > Varsayılan Ana Ekran:** güncel durum ("ORBIT varsayılan ana ekran" /
  "Başka bir launcher varsayılan"), açık olan launcher'ın adı, Samsung One UI için kısa rehber.
* Ölçüm ve cihaz testleri: bkz. `ORBIT_LAUNCHER_WALLPAPER_HOME_FIX_REPORT.md`.
