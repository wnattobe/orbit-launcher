# ORBIT Launcher 1.1 — Teslim ve Son Doğrulama Raporu

> Bu rapor, V1.1'in **son doğrulama ve kararlılık geçişini** anlatır. Yeni özellik eklenmedi;
> yalnızca cihazda test edildi, bulunan hatalar düzeltildi ve test edilmeyenler açıkça yazıldı.
> Buradaki hiçbir madde "denenmediği hâlde geçti" olarak işaretlenmemiştir.
>
> **Güncel sürüm notu (2026-11-24):** Bu belge V1.1/V1.2 geçmişinin kaydıdır; cihazda kurulu
> sürüm artık **1.2.1 (versionCode 4)**. Aşağıdaki eski ölçümler dönemine aittir. V1.2.1 denetimi
> birkaç iddiayı düzeltmiştir — özellikle "boşta CPU ≈ %2,1" yanlıştı (gerçek: 12 fps'te %14,
> onarım sonrası 8 fps'te %6; efekt kapalıyken %0,4). Güncel doğrulama ve ölçümler için
> **`ORBIT_PERSONAL_USE_FINAL_AUDIT.md`**, değişiklikler için `CHANGELOG.md`.

Cihaz: **Samsung Galaxy S20 FE (SM-G780G)**, Android 13 (API 33), 1080×2400, 480 dpi,
seri: `ORBIT_SERIAL` ortam değişkeni. Emülatör kullanılmadı. Tüm testler fiziksel cihazda yapıldı.

---

## 1. Özet

| Alan | Sonuç |
| --- | --- |
| Fiziksel yeniden başlatma (reboot) sonrası widget geri yükleme | **Geçti** (gerçek reboot yapıldı) |
| Varsayılan ana ekran (HOME) davranışı | **Geçti** (9/9) |
| Kullanım erişimi (izinli / izinsiz) | **Geçti** (9/9) |
| Performans ve kararlılık | **Geçti** (kare ölçümleriyle) |
| Erişilebilirlik (TalkBack) | **Kısmen geçti** (tek eksik: panel arama alanı etiketi) |
| Widget yaşam döngüsü | **Geçti** (ekle/yapılandır/kaldır/geri yükle) |
| Birim testleri | **59/59** |
| Otomatik cihaz kontrolleri | **59 kontrolün 55'i geçti**, 4'ü bilinçli olarak "geçmedi" |

Bu geçişte **6 gerçek hata** bulundu ve düzeltildi (bölüm 2). Cihaz, testlerden sonra eski
durumuna döndürüldü (bkz. bölüm 6, madde 8).

---

## 2. Bu geçişte yapılan düzeltmeler

1. **Yapılandırma ekranı `RESULT_CANCELED` dönen sağlayıcılar**
   `widget/OrbitWidgetHost.kt` → `isBound(id)`; `ui/settings/SettingsSections.kt` → yapılandırma
   sonucu `RESULT_OK` **veya** widget gerçekten bağlıysa kimlik kaydediliyor.
   Samsung Analog Saat (`AnalogClockSettingActivity`) kaydete basıldıktan sonra `result=0`
   döndürüyordu; ORBIT bunu "iptal" sanıp widget'ı siliyordu. Artık kalıcı (kanıt: `2/2 widget ekli`,
   `dumpsys appwidget` → `id=15`).
2. **Sahipsiz widget kimlikleri** `OrbitWidgetHost.releaseOrphans(keep)` + `restoreWidgets()`
   içinden çağrı. Kullanıcının tutmadığı ama host'un elinde kalmış kimlikler serbest bırakılıyor
   (kanıt: log `releasing orphan widget id 11`).
3. **Ana ekranda geri tuşu** `ui/screen/OrbitRootScreen.kt` → `BackHandler` artık panel kapalıyken
   de aktif ve tuşu yutuyor. Önce aktivite kapanıyor, arkasındaki uygulama öne geliyordu.
4. **Türkçe arama** `util/TurkishText.kt` (`matchesStrict` / `matchesFolded`) +
   `domain/AppListOrganizer.kt`. `"insta"` yazınca `Instagram` bulunamıyordu (tr-TR küçültmesi
   `I` harfini `ı` yapıyor). Artık önce birebir Türkçe eşleşme, sonuç yoksa aksan/ı-i duyarsız
   ikinci geçiş. Yeni test dosyası: `TurkishTextTest` (7 test).
5. **Yatay (landscape) yerleşim** `ui/screen/OrbitHomeScreen.kt` → kısa ekranlarda sütun
   kaydırılabilir, yörünge sabit yükseklik alıyor. Önce widget kartı yörüngenin alt yarısını
   örtüyordu.
6. **Erişilebilirlik etiketleri** `ui/components/HomeWidgets.kt` (ana ekran arama hapı) ve
   `ui/components/AppPanel.kt` (uygulama satırları, filtre çipleri) → `clearAndSetSemantics` ile
   tek düğüm, ad + eylem. ORBIT'e ait isimsiz tıklanabilir öğe sayısı **16 → 0** (ana ekran) ve
   **16 → 1** (panel: arama alanı) düştü.

Test araçlarında da düzeltmeler yapıldı (`tools/vprobe.py` uzun basış, çip etiketleri, yatay
ekran koordinatları); bunlar ürüne dâhil değildir.

---

## 3. Fiziksel cihazda geçen testler

### 3.1 Yeniden başlatma sonrası widget geri yükleme (en önemli madde)

| Adım | Sonuç | Kanıt |
| --- | --- | --- |
| Güncel debug APK kuruldu | ✅ | `adb install -r` → Success |
| ORBIT varsayılan ana ekran | ✅ | `cmd role get-role-holders` → `dev.orbit.launcher` |
| Gerçek widget eklendi (Samsung Health) | ✅ | `docs/v11_1-widget-bind-1.png` |
| Ayarlı widget eklendi (Analog saat, siyah arka plan) | ✅ | `2/2 widget ekli`, `docs/v11_1-widget-config-saved.png` |
| Widget'lar ana ekranda görünüyor | ✅ | `docs/v11_1-widgets-before-reboot.png` |
| **Cihaz tamamen yeniden başlatıldı** | ✅ | `adb reboot`, `sys.boot_completed=1` (≈53 sn) |
| Önyükleme sonrası ORBIT ana ekran olarak geldi | ✅ | `FallbackHome` → `dev.orbit.launcher/.MainActivity` |
| İki widget da geri geldi | ✅ | `docs/v11_1-widgets-after-reboot.png` (sağlık kartı + siyah analog saat) |
| Saat widget'ı yapılandırmasını korudu | ✅ | Siyah arka plan/2. stil korunmuş |
| Widget içeriği çalışıyor | ✅ | Sağlık kartına dokunma `com.sec.android.app.shealth` açtı |
| Logcat'te widget hatası yok | ✅ | `bindLoadedWidgetsLocked` id 11/12/15, ardından `Widget update scheduled/received`; ORBIT kaynaklı hata yok |

### 3.2 Widget yaşam döngüsü

* **Ekle + yapılandır:** 250 sağlayıcı listelendi; hem yapılandırmasız (Samsung Health) hem
  yapılandırmalı (Analog saat) widget eklendi.
* **Kaldır:** `Widget'ı kaldır` → `dumpsys appwidget` tarafında kimlik (id 12) tamamen silindi,
  ana ekranda kalan tek kart kaldı.
* **Güncelleme:** saat saniye ibresi akıyor, reboot sonrası `Widget update received` düşüyor.
* **Süreç/aktivite yeniden başlatma:** uygulama `force-stop` sonrası widget'lar geri geliyor.

### 3.3 Varsayılan ana ekran (HOME)

`tools/check_home_role.py` → **9/9**

* Rol sahibi: yalnızca `dev.orbit.launcher`; `query-activities` çıktısında ORBIT'ten **tek** HOME
  aktivitesi var (çift kayıt yok).
* Başka uygulamadayken Home tuşu ORBIT'i açıyor, **panel kapalı** geliyor.
* Panel açıkken geri tuşu paneli kapatıyor, ana ekranda kalıyor.
* Ana ekranda (panel kapalı) geri tuşu hiçbir şey yapmıyor — arkasındaki uygulamaya dönmüyor.
* Uygulamadan dönüşte ana ekran doğru durumda (panel kapalı).
* Test sonunda varsayılan ana ekran **One UI** launcher'a geri alındı.

### 3.4 Kullanım erişimi (Usage Access)

`tools/check_usage_access.py` → **9/9**

* **İzin yok (`appops deny`):** yörünge doluyor, uygulama çökmüyor, yeniden başlatmalar arasında
  sıralama **aynı** (deterministik). Logcat'te `USAGE_ACCESS_SETTINGS` isteği **0** — izin
  kendiliğinden dürtmüyor; yalnızca ayarlardaki düğme açıyor.
* **İzin var (`appops allow`):** "Sık kullanılan", "Son açılan" ve "Hibrit" modları **farklı**
  dizilim üretiyor (ör. `TikTok` sık kullanılanda var, son açılanlarda yok) → gerçek UsageStats
  verisi sıralamayı etkiliyor. Favoriler her modda ilk sırada kalıyor.
* Test sonunda izin `default` (verilmemiş) durumuna geri alındı.

### 3.5 Performans ve kararlılık

`tools/check_perf2.py` → **11/11**

| Ölçüm | Değer |
| --- | --- |
| Panel açılış animasyonu kare sayısı | 120 |
| Açılış p50 / p90 / en kötü kare | 14,7–16,6 ms / ≤17,6 ms / ≤31,8 ms |
| Kapanış en kötü kare | ≤16,2 ms |
| Hızlı aç/kapa döngüsünde janky kare oranı (`gfxinfo`) | **%9,8** |
| 20 hızlı aç/kapa döngüsü + 10 döngü daha | tamamlandı, çökme yok |
| Bellek (TOTAL PSS) | 15 döngü sonunda **-18,9 MB** (sızıntı yok) |
| `FATAL EXCEPTION` / `ANR` (ORBIT) | yok |
| Döndürme (yatay → dikey), azaltılmış hareket, klavye açık arama, dock sürükle-bırak, eylem sayfası | hepsi çalışıyor |

Ek: sistem animasyonları kapalıyken (`animator_duration_scale=0`) panel anında açılıyor
(`docs/v11-reduced-motion.png`).

### 3.6 Yatay ekran

* Yörünge artık widget kartı tarafından örtülmüyor; sütun kaydırılabiliyor:
  `docs/v11_1-landscape-compact.png`, `docs/v11_1-landscape-scrolled.png`,
  `docs/v11_1-landscape-dock.png`.
* Panel yatayda **orta düğmeden** açılıyor ve kapanıyor.
* Bilinen sınır: yatayda dock ve arama çubuğu ekranın altında kalıyor, kaydırarak erişiliyor.

### 3.7 Erişilebilirlik (TalkBack)

* Samsung TalkBack cihazda bağlandı, dokunma keşfi açıldı, SamsungTTS sentezledi (logcat).
* `tools/check_a11y.py` → **8/9**; `tools/check_focus_order.py` → **6/7**.
* Ana ekran odak sırası: `ORBIT ayarlarını aç → Ayarlar → Niagara Launcher → MacroDroid →
  Instagram → Chrome Beta → Reddit → WhatsApp → TikTok` (hepsi adlı).
* Panel odak sırası: `Uygulama panelini kapat → Tümü → Favoriler → Son → (uygulama satırları)`.
* ORBIT'e ait isimsiz tıklanabilir: ana ekran **0**, panel **1** (arama alanı — TalkBack
  "düzenleme kutusu" olarak okuyor, ipucu metni ayrı düğümde).
* Widget içindeki (RemoteViews) düğmeler sağlayıcıya aittir; ORBIT bunları etiketleyemez.

---

## 4. Otomatik testlerle geçenler

### 4.1 Birim testleri — `./gradlew :app:testDebugUnitTest`

```
AppListOrganizerTest  13  0 hata
OrbitLayoutTest       11  0 hata
OrbitMotionTest        7  0 hata
OrbitPalettesTest      7  0 hata
OrbitRankerTest       14  0 hata
TurkishTextTest        7  0 hata   (bu geçişte eklendi)
------------------------------------
toplam                59  0 hata, 0 atlanan
```

Başlıklar: yörünge geometrisi (aşırı değerler dâhil), hareket eşiği/hız çözümü, palet türetimi,
sıralama motoru (hibrit/favori/sık/son, ağırlıklar), liste gruplama, Türkçe arama katlama.

### 4.2 Cihaz kontrol betikleri

| Betik | Sonuç | Kapsam |
| --- | --- | --- |
| `device_check.py` | **9/9** | panel sürükleme, liste kaydırma, A–Z indeksi, arama, uzun basış eylem sayfası, favori kalıcılığı, uygulama açma, dönüşte panel kapalı |
| `device_check2.py` | **9/9** | "Son" filtresi, son açılanın görünmesi, gizleme, `Gizli` çipi, gizliden çıkarma, filtre tutarlılığı, logcat temizliği |
| `tools/check_home_role.py` | **9/9** | HOME rolü, tek HOME kaydı, Home/geri davranışı, dönüşte panel kapalı |
| `tools/check_usage_access.py` | **9/9** | izinli/izinsiz iki yol, mod karşılaştırması, çökme yok |
| `tools/check_perf2.py` | **11/11** | kare süreleri, yatay ekran, 20 döngü, bellek, çökme taraması |
| `tools/check_a11y.py` | **8/9** | etiketsiz tıklanabilir taraması (tek eksik: panel arama alanı) |
| `tools/check_focus_order.py` | **6/7** | odak sırası (panelde TAB metin alanında kilitleniyor) |
| `tools/gesture_probe.py` | ✅ | ayarlarda kaydırma/dokunma ana ekrana sızmıyor |

Toplam: **59 otomatik kontrolün 55'i geçti**; geçmeyen 4'ü bölüm 5'te tek tek açıklandı.

### 4.3 Lint

`./gradlew :app:lintDebug` → **0 hata, 13 uyarı** (bağımlılık sürüm önerileri, `allowBackup`/
`dataExtractionRules`, KTX/AutoMirror önerileri, `@RequiresApi` bilgisi).

---

## 5. Test edilmeyenler (dürüst liste — "geçti" sayılmadı)

1. **Work profile / ikinci kullanıcı:** kod yolu var, cihazda profil yok.
2. **Sağlayıcı uygulaması kaldırılınca kimlik temizliği:** `validIds()` yolu var, cihazda bir
   sağlayıcıyı kaldırıp denenmedi.
3. **Widget yeniden boyutlandırma:** uygulanmadı; widget'lar tam genişlikte sabit yüksekliğe
   yerleşiyor. (Kod değişikliği riskli görüldüğü için yapılmadı.)
4. **TalkBack'in gerçekten ne söylediği:** ses kaydı alınamadı; etiketler, odak sırası ve
   TalkBack'in bağlı/konuşuyor olması doğrulandı, telaffuz metni doğrulanmadı.
5. **Panel arama alanı etiketi:** TalkBack alanı "düzenleme kutusu" olarak okuyor; ipucu metni
   ayrı düğümde (a11y denetiminde kalan tek "isimsiz" öğe).
6. **Panelde TAB ile gezinme:** metin alanı odağı bırakmadığı için panelde yalnızca sonuç
   düğümüne kadar yürünebildi; TalkBack kaydırma hareketiyle tam tur yapılmadı.
7. **Yatay ekranda tutamaç dokunuşu:** enjekte edilen dokunuşlar tutamacı güvenilir şekilde
   bulamadı (cutout girintisi); panel orta düğme ve sağ kenardan kaydırma ile açılıyor.
8. **Farklı Android sürümleri / katlanabilir / tablet:** yalnızca API 33, 1080×2400 telefon.
9. **İkon paketi, klasör, duvar kağıdı seçici, hava durumu:** kapsam dışı (V1.1'de de yoktu).

---

## 6. Bilinen sınırlar

1. Widget alanı sabit: kart yüksekliği sağlayıcıya göre değişiyor, kullanıcı boyutlandıramıyor.
2. Yatay ekranda clock + yörünge + dock + arama aynı ekrana sığmıyor; sütun kaydırılıyor.
3. Kullanım erişimi sistemin "özel uygulama izni"; ORBIT kendi diyaloğunu gösteremez, ayarlar
   ekranına yönlendirir.
4. Widget içeriğinin erişilebilirliği sağlayıcının RemoteViews'ına bağlı.
5. Ekranın en sağ kenarındaki birkaç dp sistem geri hareketine ait; ORBIT orayı kullanmıyor.
6. Arama: aksan duyarsız ikinci geçiş yalnızca birebir eşleşme yoksa devreye giriyor (bilinçli).
7. Panel açıkken yörünge küçülüp sola kayıyor; panel kapalıyken hiçbir çıkıntı görünmüyor.
8. **Test sonrası cihaz durumu:** varsayılan ana ekran **One UI** (ORBIT değil), kullanım erişimi
   verilmemiş, döndürme otomatik/dikey, animasyon ölçeği 1, ekran boyutu/yoğunluğu varsayılan,
   TalkBack kapalı. ORBIT cihazda kurulu ve 1 widget (analog saat) yapılandırılmış durumda.

---

## 7. APK

```
app/build/outputs/apk/debug/app-debug.apk
boyut : 9.579.279 bayt (~9,6 MB)
sha256: b998afd796ff6c52a701d3438a6c2315... (ilk 32 karakter)
sürüm : versionName=1.1, versionCode=2
kurulum: adb -s "$ORBIT_SERIAL" install -r app/build/outputs/apk/debug/app-debug.apk
```

Varsayılan ana ekran yapmak için: Ayarlar → Uygulamalar → Varsayılan uygulamalar → Ana ekran →
ORBIT (veya uygulamadaki "Varsayılan ana ekran yap" düğmesi).

---

## 8. Nasıl tekrar doğrulanır

```bash
export JAVA_HOME="/c/Program Files/Eclipse Adoptium/jdk-17.0.20.8-hotspot"
cd orbit-launcher
./gradlew :app:testDebugUnitTest :app:lintDebug :app:assembleDebug

export MSYS_NO_PATHCONV=1 PYTHONIOENCODING=utf-8
adb -s "$ORBIT_SERIAL" install -r app/build/outputs/apk/debug/app-debug.apk

python device_check.py                 # 9 kontrol
python device_check2.py                # 9 kontrol
python tools/check_home_role.py        # 9 kontrol (HOME rolü gerekir)
python tools/check_usage_access.py     # 9 kontrol
python tools/check_perf2.py            # 11 kontrol
python tools/check_a11y.py             # 9 kontrol
python tools/check_focus_order.py      # 7 kontrol
python tools/shots.py                  # tüm ayar bölümlerinin ekran görüntüleri
```

Widget geri yükleme testi (elle): cihazı yeniden başlat → kilit aç → ORBIT ana ekranında widget
kartlarının geri geldiğini doğrula (`docs/v11_1-widgets-before-reboot.png` /
`docs/v11_1-widgets-after-reboot.png`).

---

## Performans geçişi (bu teslimata eklendi)

V1.1 tesliminden sonra ayrı bir performans geçişi yapıldı; ayrıntılar
`ORBIT_LAUNCHER_V1_1_PERFORMANCE_REPORT.md` dosyasında (ortam, kök nedenler, dosya dosya
değişiklikler, reddedilen deneyler, sınırlar).

Özet (SM-G780G, API 33, 1080×2400, 120 Hz, `user` yapısı):

* **Boşta yeniden çizim**: 2391 kare/20 s (≈120 fps) → **243 kare/20 s (≈12 fps)** (1.2.1'de 8 fps'e indirildi; bkz. denetim raporu §4.1). Sebep
  `rememberInfiniteTransition`'ın her ekran karesinde değer üretmesiydi; yerine 83 ms'lik ortak
  `LocalAmbientClock` geldi ve nabız yalnız `graphicsLayer`/`drawWithCache` içinde okunuyor.
* **Tam ekran vektör arka plan** (kare başına 5,7–6,2 ms GPU) bir kez bitmap'e raster ediliyor;
  kare başına iki `drawImage`.
* **Soğuk açılış 727 ms → 285 ms**, ılık **336 ms → 55 ms** (release + R8 + kaynak küçültme).
* **Panel açma jank %44 → %0,93**, p90 62,5 ms → 16 ms; **kaydırma p50 31 → 9 ms**.
* **APK 9,58 MB (debug) → 1,31 MB (release)**; oturmuş PSS 153 MB; boşta CPU %0.
* İkonlar artık talep üzerine çözülüyor; önbellek baytla (16 MB) sınırlı.

Regresyon: birim 59/59, lint 0 hata, `device_check` 8/8, `device_check2` 9/9,
`check_home_role` 9/9, `check_usage_access` 9/9, `check_a11y` 8/9, `check_focus_order` 7/7,
`check_perf2` 10/11 (debug'da tek kare 50,7 ms; eşik 50 ms — release'de aynı senaryoda en yavaş
kare 16 ms).

Teslim edilen dosyalar:

* `app/build/outputs/apk/debug/app-debug.apk`
* `app/build/outputs/apk/release/app-release.apk` (R8, yerel debug anahtarıyla imzalı — yalnız
  cihazda deneme/ölçüm içindir)

## Duvar kağıdı + varsayılan ana ekran geçişi (bu teslimata eklendi)

Telefonun gerçek duvar kağıdı artık launcher'ın arkasında gösteriliyor
(`FLAG_SHOW_WALLPAPER` + şeffaf pencere + `wallpaperScrim`), palet `WallpaperColors`
dinleyicisiyle canlı güncelleniyor, ve ORBIT'i varsayılan ana ekran yapmak için ana ekranda kart,
tek seferlik onboarding ve `RoleManager.ROLE_HOME` akışı ile Ayarlar > "Varsayılan Ana Ekran"
bölümü eklendi. Rol asla zorlanmaz: tek yol Android'in kendi onay ekranı.

Cihazda doğrulananlar: iki farklı duvar kağıdı (yeniden başlatmadan ve yeniden başlatma sonrası),
palet değişimi (log: `accent=FF55A4FA` → `FFFAA6B3`), panel okunabilirliği, sistem rol diyaloğu →
rolün verilmesi → kartın kaybolması → ana ekran tuşunun ORBIT'i açması, One UI'nin açılmaması,
ayarlardaki durum metinlerinin iki hâli, onboarding'in bir kez gösterilmesi.
Regresyon: unit 59/59, lint 0/14, `device_check` 8/8, `device_check2` 9/9, home-role 9/9,
usage-access 9/9, a11y 8/9, focus order 7/7; boşta ve panel açılışında performans aynı,
panel kapanışında jank %4.88 (jank kare 2/41) — duvar kağıdı öncesi eşdeğerinde de %4.88,
yani duvar kağıdı kaynaklı regresyon yok; ilk rapordaki "%1.2 → %4.0" kaydı hatalı bir ölçüm
aracından geliyordu ve PERFORMANCE_REPORT §8'de düzeltildi.

Ayrıntı, ölçümler ve test edilmeyenler: `ORBIT_LAUNCHER_WALLPAPER_HOME_FIX_REPORT.md`.

## Uygulama paneli akıcılığı geçişi (bu teslimata eklendi)

Panelin ikon hattı yeniden yazıldı: ikonlar artık `LauncherUiState` kopyası yerine
`IconStore` (`SnapshotStateMap`) içinde tutuluyor (bir ikon gelince yalnızca o satır yeniden
besteleniyor), istekler `IconRequestQueue` öncelik kuyruğundan geçiyor (görünür → komşu → arka
plan, tekilleştirme ve öncelik yükseltme), çözümleme `IconLoader` içinde 4 iş parçacığında yapılıp
ana iş parçacığında (1.2.1'den itibaren **olay güdümlü**, iş gelince 8 ms'lik pencereyle) yayınlanıyor, ve `IconDiskCache` (WebP) sayesinde ikinci
açılışlar diskten besleniyor. Açılıştan 1,5 s sonra listenin tamamı arka planda ısıtıldığı için
hızlı kaydırmada ikon yer tutucusu kalmıyor.

Release ölçümleri: panelde kaydırma **112–118 fps**, kare p50 **7,5–8,8 ms** (%100 ≤16 ms);
aynı cihazda Niagara Launcher 87,9–91,8 fps / p50 9,4–10,1 ms. Görünür satırın ikon beklemesi
30,2 ms → **5,1 ms** (yavaş kaydırma); liste kaydırmasında tam ağaç recomposition 66× → **0–1×**.
Soğuk açılış 299 ms (V1.1: 285 ms). Bellek: PSS 126,0 → **163,6 MB** (+37,5 MB, ısınmış ikon
kümesi; ısıtmanın kendi payı ≈+9 MB, A/B ölçüldü).

Regresyon: birim testleri **67/67** (8 yeni kuyruk testi), lint **0 hata / 14 uyarı**,
`device_check` 8/8, `device_check2` 9/9, home-role 9/9, usage-access 9/9, **a11y 9/9**,
**focus order 7/7** (iki kontrol aracındaki ölçüm hatası da bu geçişte düzeltildi), 0 fatal.

Ayrıntı, kök nedenler, Niagara karşılaştırması ve test edilmeyenler:
`ORBIT_LAUNCHER_APP_PANEL_FLUIDITY_REPORT.md`.

## İkon bellek ve sert fling geçişi (bu teslimata eklendi)

Önceki geçişten kalan iki açık kapatıldı: **+37,5 MB PSS** ve **sert fling'de geç gelen ikonlar**.

* **İki çözünürlük profili** (`data/IconProfile.kt`): kadran/dock 72 dp (`HOME`), uygulama paneli
  40 dp + %10 fazla örnekleme (`PANEL`). Panel satırı zaten 40 dp çiziliyordu; ikonlar ise 72 dp
  çözülüyordu, yani piksel başına %69 israf. Önbellek anahtarı `paket/etkinlik#profil`, disk
  dosyası paket + boyut + `lastUpdateTime`. Düşük çözünürlüklü ikon kadrana asla servis edilmez.
* **Hız farkındalıklı ön yükleme** (`domain/FlingPredictor.kt`): kaydırma konumu satır altı
  hassasiyetle ölçülür, fling hızından iniş bölgesi tahmin edilir, o satırlar `DESTINATION`
  önceliğiyle kuyruğa girer; fling sırasında pencerenin dışındaki spekülatif istekler iptal edilir.
  İniş satırı yavaşlayan fling'de geri sıçramaz (`Tracker`), liste durunca sıfırlanır.
* **Bellek kontrolü**: panel kapandıktan 10 s sonra panel ikonları `IconStore`'dan **ve**
  `IconRepository` LruCache'inden bırakılır (yalnız store'u boşaltmak hiçbir şey kazandırmıyordu —
  aynı bitmap'ler önbellekte referanslı kalıyordu, ölçüldü). LruCache 32 → **24 MB**, `IconStore`
  profil başına sınırlı (kadran 48, panel 300).

Release ölçümleri (Galaxy S20 FE, aynı cihaz): boşta PSS **163,6 → 127,1 MB** (−36,5),
panel açık **167,7 → 123,2 MB** (−44,5), panel kaydırma **111,8–118,2 fps / p50 7,3–8,5 ms**
(regresyon yok), panel açılış p50 **5,46 ms** (jank %0), soğuk açılış medyanı **181 ms**,
soğuk sert fling'de harf yer tutucusu **8 satır → 0** (görsel doğrulandı).

Regresyon: birim testleri **80/80** (13 yeni: kuyruk profili + fling tahmini), lint
**0 hata / 14 uyarı**, `device_check` 8/8, `device_check2` 9/9, home-role 9/9, usage-access 9/9,
a11y 9/9, focus order 7/7, 0 fatal.

Ayrıntı, ölçüm tuzakları ve test edilmeyenler: `ORBIT_LAUNCHER_ICON_MEMORY_OPTIMIZATION_REPORT.md`.


---

# V1.2 — kişisel kullanım onarım döngüsü (2026-11-24)

V1.1 mimarisi korunarak denetim hataları onarıldı; sıfırdan yeniden yazılmadı. Öncelik sırası: P0 güvenlik → P1 veri/bügünlük işlev → P2 pil → P3 arayüz/erişilebilirlik → P4 widget.

- **P0:** debug `ProbeReceiver`UID allowlist + girdi doğrulama + yol beyaz listesi ile kilitlendi; release APK’tan debug sınıfları, `ProbeReceiver` ve `SET_WALLPAPER` tamamen yok (merged manifest, badging ve dex taraması ile doğrulandı). Sadece `PACKAGE_USAGE_STATS` + HOME aktivitesi dışa açık. Cihaz seri numaraları ve dump dosyaları `private-diagnostics/` altında gitignore’lı; `ORBIT_SERIAL` ortam değişkeni kullanılıyor.
- **P1:** favori yeniden sıralaması artık tam liste üzerinde (`OrbitRanker.moveFavorite`) — 12 favori cihazda doğrulandı; "Otomatik yerleşime dön" gerçekten sıfırlıyor; yuva sayısı 5–10 anında ve kalıcı (cihazda 5–10 tüm değerler test edildi, yeniden başlatma sonrası korundu); Usage Access düğmesi gerçek sistem ekranını açıyor, reddedildikten sonra uygulama çalışmaya devam ediyor; gerçek açılış sayacı (`launch_counts_v1`); dock atomik işlemler + anahtar bazlı sürükleme + a11y; seçicilerdeki `take()` limitleri kaldırıldı (dock 217, widget 250 sağlayıcı, aranabilir); API 26 izolasyonu; canlı duvar kağıdı algısı düzeltildi.
- **P2:** IconLoader `delay(8)` boş döngüsü yerine olay güdümlü kanal; saat dakika sınırında; AmbientPulse `repeatOnLifecycle` ile düzeltildi; IconRepository `ConcurrentHashMap` + doğru paket geçersiz kılma + boş bitmap koruması; disk önbelleği atomik yazıyor.
- **P3:** onboarding hydration bekliyor, modal dışarıya dokunuş geçirmez; kapalı panel a11y ağacından çıkıyor; saat/animasyon/tema düzeltmeleri; 48 dp hedefler.
- **P4:** widget genişliği gerçek ekran ölçüsü, `key(id)`, yalnızca boyutu değişince `updateSize`; bağlanmayan widget kaydedilmiyor.

Ölçümler (S20 FE, release v1.2 → **v1.2.1**): birim testleri **106/106**, lint **0 hata**, soğuk açılış `am start -W` 200–219 ms (v1.2.1; v1.2'de aynı metrik 692–775 ms), boşta CPU **≈ %6** (v1.2.1, 8 fps ortam saati; v1.2'de 12 fps'te ≈ %14 — bu raporda yazılan "%2,1" hiçbir ölçümle doğrulanmadı ve yanlıştı), ortam efekti kapalıyken **%0,4**, ekran kapalıyken boş döngü yok, boşta PSS ≈ 127 MB. Reboot sonrası favoriler/dock/yuva sayısı/duvar kağıdı korundu. Detay ve test matrisi: `ORBIT_PERSONAL_USE_REPAIR_REPORT.md`; güncel denetim: `ORBIT_PERSONAL_USE_FINAL_AUDIT.md`.

APK’lar: `apk/ORBIT_Launcher_v1.2.1_audit_release.apk` (günlük kullanım) ve `apk/ORBIT_Launcher_v1.2.1_audit_debug.apk` (geliştirme). Önceki `apk/ORBIT_Launcher_v1.2_repair_*.apk` dosyaları arşiv olarak yerinde duruyor.

## V1.2.1 denetim eki (2026-11-24)

V1.2'nin iddiaları kaynak ve kurulu APK üzerinden doğrulandı; üç gerçek hata onarıldı:

1. **Boşta pil** — ortam darbesi `withFrameNanos` ile ekran yenileme hızında çalışıyordu. `delay`
   tabanlı saate geçildi, aralık 83 → 125 ms (12 → 8 fps). Release boşta CPU **%14 → %6**
   (20 s, 162 kare); efekt kapalıyken **%0,4**.
2. **İkon çözücü havuzu** — uyandırma konflate kanal üzerinden tek alıcıya gidiyordu; 4 çözücü
   patlama anında 1 gibi çalışıyordu. Sayaç tabanlı yayın uyandırması: soğuk ısıtmada t=2 s'de
   **91 → 185** ikon, ısıtma ~1 s daha erken bitiyor.
3. **Erişilebilirlik** — dock yuvası ve ayar satırları aynı etiketi iki düğüm olarak sunuyordu.
   Dock `clearAndSetSemantics`, ayar satırları `mergeDescendants`: dock'ta 2 uygulama için
   **4 → 2** düğüm.

Ayrıca dokümantasyon yanlışları düzeltildi ("8 ms'lik yayın döngüsü" → olay güdümlü; "80/80" →
106/106; ölçüm metrikleri etiketlendi) ve `versionCode 3 → 4` / `versionName 1.2 → 1.2.1` yapıldı.
Cihazda: HOME rolü korunuyor, veriler (favori, tema, yörünge sırası) sağlam, **gerçek reboot**
sonrası ORBIT otomatik geri dönüyor, release APK'da debug sınıfı ve `SET_WALLPAPER` yok.
Doğrulanamayanlar: parmakla dock sürükleme, TalkBack seslendirmesi, iş profili, yatay/portre,
widget kartı (cihazda widget yok). Ayrıntı: `ORBIT_PERSONAL_USE_FINAL_AUDIT.md`.
