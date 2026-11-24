# ORBIT Launcher — V1.1 Performans Optimizasyonu Raporu

Bu rapor, V1.1 sürümünde yapılan derin performans geçişinin ölçümlerini, kök nedenlerini,
yapılan değişiklikleri ve **ölçülmüş** önce/sonra sonuçlarını içerir. Ölçülmeyen hiçbir iyileşme
bu raporda "kazanç" olarak yazılmamıştır; denenen ama işe yaramayan iki deney de sonuçlarıyla
birlikte "reddedilen deneyler" bölümünde duruyor.

---

## 1. Ölçüm ortamı (tek seferde sabitlendi)

| Alan | Değer |
|---|---|
| Cihaz | Samsung SM-G780G (Galaxy S20 FE), fiziksel |
| Android | 13 (API 33) |
| Çözünürlük / yoğunluk | 1080 × 2400 px / 480 dpi |
| Ekran yenileme | **120 Hz → kare bütçesi 8,33 ms** (60 Hz değil) |
| Derleme tipi | `user` (kullanıcı yapısı; `simpleperf` donanım sayaçları kapalı) |
| Termal durum | `mStatus=0` (throttle yok) — tüm ölçümlerde doğrulandı |
| Uygulama sürümü | `dev.orbit.launcher` 1.1 (versionCode 2) |
| Ölçüm araçları | `tools/bench.py`, `tools/stages.py`, `tools/panel.py`, `tools/worst_frames.py` |

Ölçümlerde ekranın uyanık kalması şart (`svc power stayon true`, `KEYCODE_WAKEUP`,
`wm dismiss-keyguard`); aksi halde her sayı sahte sıfır çıkıyor. Tüm senaryolar bunu yapıyor.

Ham veriler `perf/` altında: `base-env.json`, `baseline.json`, `base-idle.json`,
`step1-idle.json`, `step1b-panel.json`, `step2-scrim.json`, `step3-panel.json`,
`step4-startup.json`, `step4b-startup.json`, `step5-startup.json`, `step6-mem.json`,
`rel-startup.json`, `rel-idle.json`, `rel-panel.json`.

---

## 2. Kök nedenler (tahmin değil, ölçüm)

### 2.1 Ev ekranı boşta saniyede 119,5 kez yeniden çiziliyordu

En büyük bulgu: hiçbir etkileşim yokken bile ekran **20 saniyede 2391 kare** üretiyordu
(≈ 119,5 fps, yani her dikey senkron). Sebep `rememberInfiniteTransition`: Compose'da bu API
**her ekran karesinde** yeni bir değer yayar. `OrbitBackdrop` ve `OrbitDial` bu değeri okuyunca
tüm alt ağaç her karede yeniden kompoze ediliyor, tam ekran canvas yeniden kaydediliyordu.
Dekoratif 4–9 saniyelik bir nabız için bu tamamen gereksizdi.

Kanıt: recomposition probe (yalnız debug derlemesinde) + `dumpsys gfxinfo` kare sayacı:
2391 kare/20 s → nabız 83 ms'lik ortak saate taşındıktan sonra 419 kare/20 s.

### 2.2 Tam ekran vektör arka plan kare başına 5,7–6,2 ms GPU yiyordu

`OrbitBackdrop` her karede 3 radyal gradyan shader'ı, 5 anti-aliased kübik bezier ve
1080×2400 vignette'i yeniden rasterize ediyordu. Kare bütçesi 8,33 ms olduğu için tek başına
bütçenin %70'i.

### 2.3 Açma/kapama tutamacı her animasyon karesinde yeniden kompoze oluyordu

`DrawerHandle(progress: Float)` — animasyon boyunca progress değiştikçe parametre değişiyor,
composable her karede yeniden çalışıyordu.

### 2.4 Açılışta ~150 uygulamanın ikonu birden çözülüyordu

`LauncherViewModel.loadIcons()` tüm kurulu uygulamalar için bitmap üretiyordu; bu onlarca MB
bitmap ve ilk saniyelerde yoğun IO demekti.

### 2.5 İkon önbelleği giriş sayısıyla sınırlıydı

`LruCache(128)` — 216 px ARGB bir ikon ~186 KB olduğu için en kötü durumda ~24 MB.

### 2.6 Panel kaydırma: recomposition temiz, maliyet ana iş parçacığında layout/measure

Probe ile doğrulandı: 3 kaydırma boyunca `AppRow=25 AppIconTile=25` (yalnız görünen satırlar),
`AppPanel`/`OrbitRoot` **hiç** yeniden kompoze olmadı. Yani kaydırma maliyeti recomposition
değil; `trav` (measure/layout) p50 10,18 / p90 16,84 ms ve input dispatch p50 9,08 ms.
Kontrol deneyi: aynı cihazda sistem Ayarlar uygulamasında kaydırma `gpu p50 2,07 ms`,
`latency p50 4,8 ms` — cihazın kendisi sorunlu değil.

---

## 3. Yapılan değişiklikler

| Dosya | Değişiklik |
|---|---|
| `ui/components/AmbientPulse.kt` (yeni) | Ortak `LocalAmbientClock`; `rememberAmbientClock(enabled, 83 ms)` ≈ 12 fps; saf `ambientPulse(...)` üçgen dalga. Döngü `withFrameNanos` ile döner, `RESUMED` altında durur. Tek saat → arka plan ve kadran **aynı** karede güncellenir (tek yeniden çizim). |
| `ui/components/OrbitBackdrop.kt` | Statik görsel **bir kez** `Dispatchers.Default` üzerinde `BackdropArt(base, glow)` olarak rasterize edilir (`CanvasDrawScope`). Taban opak `Argb8888`, parlama **1/3 çözünürlükte** upscale edilir. Kare başına yalnızca iki `drawImage`; parlama alfası `ambientPulse` ile `drawWithCache` içinde okunur. Vektör çizim ilk kareler için yedek olarak korunur (tek doğruluk kaynağı). |
| `ui/components/OrbitDial.kt` | Sonsuz geçiş yerine `LocalAmbientClock`; hale + halka parlaması önbellekli katmanda (`CacheDrawScope`), alfa yalnız `graphicsLayer` içinde okunur. |
| `ui/components/HomeWidgets.kt` | `DrawerHandle(progress: Float)` → `DrawerHandle(open: Boolean)`. |
| `ui/screen/OrbitRootScreen.kt` | `showHandle`/`handleOpen` artık `derivedStateOf` boolean; `ambientEnabled = settings.effectAmbient && !panelVisible`; saat `CompositionLocalProvider` ile verilir. |
| `state/LauncherViewModel.kt` | **Tembel ikon yükleme**: önce yalnızca kadran + dock + ilk 24 uygulama çözülür; kalanı `requestIcon(app)` ile talep üzerine gelir. Talepler tekilleştirilir (`pendingIcons` + `pendingIconApps`), tek coroutine 12'lik partiler halinde boşaltır, eşzamanlılık 4 (`Semaphore`), zaten yüklü olanlar atlanır. Kadran/dock listeleri hesaplandıktan sonra ikonları açıkça istenir. Kaldırılan uygulamaların ikonları durumdan budanır. |
| `data/IconRepository.kt` | Önbellek **bayt** ile sınırlı: 16 MB (`sizeOf = w*h*4`); `invalidate(key)` ile paket güncellemesinde tek giriş düşürülür. |
| `data/LauncherAppsRepository.kt` | `registerPackageChanges` artık değişen paket adını iletir (ikon geçersizleştirme için). |
| `app/build.gradle.kts` | Release: R8 + kaynak küçültme + yerel imza (yalnız cihazda ölçüm/deneme için). |
| `debug/RecomposeProbe.kt`, `src/debug/.../ProbeReceiver.kt` | Yalnız **debug** derlemesinde derlenen recomposition sayacı; release'e hiç girmez. |

---

## 4. Önce / sonra (ölçülmüş)

### 4.1 Boşta ev ekranı (20 s, etkileşim yok)

| Ölçüm | Önce | Sonra (debug) | Sonra (release) |
|---|---|---|---|
| Çizilen kare / 20 s | **2391** (119,5 fps) | 419 (21 fps) | **243 (12,2 fps)** |
| draw p50 | 3,38 ms | 2,01 ms | — |
| gpu p50 | 6,55 ms | 4,63 ms | **4,63 ms** |
| frame latency p50 | 16,24 ms | 12,25 ms | **10,0 ms** |

Boştaki yeniden çizim sayısı kadran/arka plan nabzının 12 fps'e indirilmesiyle **9,8 kat** azaldı;
görsel olarak 4–9 saniyelik bir nabız için 12 fps ile 120 fps arasında fark yok (aynı eğri,
sadece daha az örnek).

### 4.2 Panel açma / kapama (deterministik, a11y düğümleriyle sürülerek)

| Ölçüm | Önce (debug) | Sonra (debug) | Sonra (release) |
|---|---|---|---|
| Açma p50 | — | 11,0 ms | **9,0 ms** |
| Açma p90 | 62,45 ms | 18,0 ms | **16,0 ms** |
| Açma p95 | 84,79 ms | 19,0 ms | 16,0 ms |
| Açma takılma (jank) | **%44,07** | %26,27 | **%0,93** |
| Kapama p50 / p90 | — | 12,0 / 19,0 ms | **10,0 / 16,0 ms** |
| Kapama jank | — | %47,49 | **%1,18** |

> Not: "önce" değerleri yalnız debug derlemesinde ölçüldü (release derlemesi o zaman yoktu) ve
> 120 karelik halka tamponundan geliyordu; bu yüzden p50/p90 yerine yalnız jank oranı güvenilir.
> Nihai değerler çerçevenin kümülatif histogramından alınır.

### 4.3 Panel içinde kaydırma (4 hızlı kaydırma)

| Ölçüm | Önce (debug) | Sonra (release) |
|---|---|---|
| p50 / p90 | 31 / 48 ms | **9 / 10 ms** |
| Kare başına aşamalar | trav p50 10,18, input p50 9,08 | input 0,40 · trav 2,10 · record 0,15 · sync 0,21 · swap 1,31 · gpu 4,67 · **latency 9,08** |
| Jank | %96,05 (`Slow_UI_thread` 161/177) | **%1,62** |

### 4.4 Soğuk / ılık açılış

| Ölçüm | Önce (debug) | Sonra (debug) | Sonra (release) |
|---|---|---|---|
| Soğuk açılış (medyan, `am start -W`) | **727,5 ms** | 749 ms | **285 ms** |
| Ilık açılış (medyan) | 336 ms | 348 ms | **55 ms** |

Tembel ikon yükleme **açılış süresini değiştirmedi** (749 vs 727 ms — ölçüm gürültüsü içinde);
çünkü ilk kare zaten ikonları beklemiyordu. Kazanç release derlemesinde: R8 + kaynak küçültme
ile dex küçülüp sınıf doğrulama yükü azalıyor → **2,6 kat** soğuk, **6,1 kat** ılık açılış.

### 4.5 Bellek (PSS)

| An | Debug | Release |
|---|---|---|
| Açılıştan 3 s sonra | 428 MB | 301 MB |
| Oturmuş hâl (7 s sonra) | 160 MB | **153 MB** |
| Panel açık | 164,8 MB | — |
| Ayarlar açık | 163,8 MB | — |
| 16 aç/kapa döngüsünden sonra | **167,3 MB** | — |

16 döngü sonunda artış ~2 MB: sızıntı yok. Açılışın ilk saniyelerindeki geçici yükseliş
(dex/JIT doğrulaması + ilk ikon çözümü + arka plan rasterize) ölçüldü ama **kök nedeni tam
izole edilemedi**; oturmuş değer bu yüzden raporda esas alınıyor.

### 4.6 CPU / pil

Boşta `dumpsys cpuinfo`: **%0 user + %0 kernel** (üç örnekleme). Nabız saati `RESUMED` altında
durduğu için arka planda hiç iş yapılmıyor; panel açıkken de nabız kapanıyor.

### 4.7 APK boyutu

| Derleme | Boyut |
|---|---|
| Debug | 9.693.659 bayt |
| **Release (R8 + shrink)** | **1.307.774 bayt** |

---

## 5. Reddedilen deneyler (ölçüldü, geri alındı)

1. **Paneli ilk kareye ertelemek.** Panel ilk kareden 1 kare + 200 ms sonra kompoze edildi.
   Sonuç: soğuk açılış 760 ms (749 ms'ye göre kazanç yok), ama **ilk açılışta 342 ms takılma**.
   Kazanç yok + maliyet var → geri alındı (`OrbitRootScreen.kt` içinde yorum olarak duruyor).
2. **Nabzı panel açıkken de çalıştırmak.** İlk kare 561 ms'ye çıktı → geri alındı; nabız panel
   görünürken kapanıyor (hem görünmez hem ucuz).
3. **Kaydırma sırasında arka planı tamamen kaldırmak.** latency p50 29,15 ms (kaldırmadan
   25,79 ms) → arka plan kaydırmanın darboğazı değil.
4. **İkon karosundaki `clip` katmanını kaldırmak.** Ölçülebilir kazanç yok → özgün hâline
   döndürüldü.

---

## 6. Regresyon durumu (bu derleme üzerinde)

| Paket | Sonuç |
|---|---|
| Birim testleri (`:app:testDebugUnitTest`) | **59 / 59** |
| `lintDebug` | **0 hata**, 14 uyarı (1'i yalnız debug `ProbeReceiver`: `ExportedReceiver`) |
| `device_check.py` | **8 / 8** |
| `device_check2.py` | **9 / 9** |
| `tools/check_home_role.py` | **9 / 9** |
| `tools/check_usage_access.py` | **9 / 9** |
| `tools/check_a11y.py` | **8 / 9** (tek eksik: arama alanı `EditText` uiautomator'a etiketsiz görünüyor) |
| `tools/check_focus_order.py` | **7 / 7** |
| `tools/check_perf2.py` | **10 / 11** (debug'da açma animasyonunun en yavaş karesi 50,7 ms; eşik 50 ms. Release'de aynı senaryoda en yavaş kare 16 ms.) |

Ek doğrulamalar: panelde arama (`ayar` → yalnız `Ayarlar`, ekran görüntüsüyle teyit edildi),
kadran/dock ikonlarının gerçek ikonlarla çizilmesi (a11y: 12/12 düğüm etiketli, ev ekranında
**0** etiketsiz düğüm), uzun basma menüsü, favori/gizli kalıcılığı, uygulama başlatma ve dönüşte
panelin kapalı kalması.

---

## 7. Kalan sınırlar (dürüst liste)

- **Baseline Profile yok.** Compose açılışının en etkili ek iyileşmesi baseline profile'dır; bunun
  için `com.android.test` macrobenchmark modülü ve ölçüm koşucusu gerekir, bu geçişte eklenmedi.
  Soğuk açılış 285 ms'de kaldı.
- **`simpleperf` donanım sayaçları kullanılamadı** (`user` yapısında `permission denied`), bu
  yüzden CPU tarafı `atrace`/`gfxinfo`/`cpuinfo` ile ölçüldü.
- **İlk saniyelerdeki bellek tepesi** (301–428 MB) ölçüldü, kök nedeni izole edilemedi.
- Arama alanı hâlâ uiautomator'a etiketsiz görünüyor (TalkBack odak sırası ise tamamen etiketli).
- İkon önbelleği baytla sınırlı ama `state.icons` haritası kaydırılan her ikonu tutar; en kötü
  durum ~28 MB (150 ikon × 186 KB). Kullanıcı tüm listeyi kaydırırsa bu sınıra yaklaşır.
- Release imzası **yerel debug anahtarıyla** yapıldı (yalnız cihazda ölçüm/deneme için); mağaza
  dağıtımı kendi yükleme anahtarını gerektirir.
- Work profile, Usage Access'in gerçek Ayarlar anahtarı üzerinden verilmesi, widget yeniden
  boyutlandırma ve klasörler önceki sürümde olduğu gibi kapsam dışı.

---

## 8. Duvar kağıdı scrim'i ve panel kapanış jank'i (odaklı inceleme)

Duvar kağıdı entegrasyonundan sonra panel kapanış jank'inin %1.2'den %4.0'a çıktığı bildirildi.
Bu bölüm o iddiayı aynı cihazda yeniden ölçer ve sonucu kaydeder.

### 8.1 Önce ölçüm aracını düzeltmek gerekti

`bench.py panel` kapanışı şöyle ölçüyordu: `dumpsys gfxinfo reset` → paneli a11y düğümünden kapat →
1.0 s bekle → `Total frames rendered` ve `Janky frames` oku. Sorun: bu pencerede animasyon (~400 ms,
~41 kare) ile **animasyon sonrası 12 fps'lik ortam (ambient) kareleri** birlikte sayılıyor. Kare
sayısı 41 ile 175 arasında oynadığı için jank **yüzdesi** de 1.2–5.3 arasında oynuyordu. Yani
"%1.2 vs %4.0" karşılaştırması iki farklı kare popülasyonunun bölümüydü; iki ölçüm de tek örnekti.

Yeni araç: `tools/close_jank.py` — kapatma düğümünün koordinatını **bir kez** bulur, sonra her
döngüde koordinata dokunur (pencerede a11y dökümü yok), sayacı sıfırlar ve **550 ms** sonra
(animasyon ~400 ms) okur. Böylece ölçülen popülasyon yalnızca animasyon kareleridir. 8–10 döngü
aynı koşulda tekrarlanır ve medyan/min/maks raporlanır. `tools/frame_timeline.py` de tek bir
animasyonun vsync dağılımını ve kare sürelerini döker.

Aynı derleme, aynı cihaz, aynı gün, **eski araçla 8 döngü**: kapanış jank **min %1.81 / medyan
%2.40 / maks %4.17**. Yani eski ölçümün kendi gürültü bandı, "regresyon" diye rapor edilen aralığın
tamamını kapsıyor.

### 8.2 Aynı araçla, aynı koşulda: duvar kağıdı regresyonu yok

Panel kapanış animasyonu, `SM-G780G`, 120 Hz (8.33 ms bütçe), release APK, 8–10 döngü medyanı:

| Sürüm | jank | p50 | p90 | en kötü | gpu p50 | gpu p90 | jank kare/kapanış |
| --- | --- | --- | --- | --- | --- | --- | --- |
| **Duvar kağıdı sürümü (mevcut)** | **%4.88** | **5.5 ms** | 10.0 ms | 20.7 ms | **3.11 ms** | 3.77 ms | **2** |
| Duvar kağıdı sürümü, 10 döngü tekrarı | %4.88 | 5.0 ms | 10.0 ms | 19.4 ms | 3.02 ms | 3.79 ms | 2 |
| **Duvar kağıdı öncesi eşdeğeri** (opak gradyan + opak pencere) | **%4.88** | **6.5 ms** | 9.5 ms | 23.7 ms | **4.13 ms** | 5.21 ms | **2** |

Sonuç: jank ve jank kare sayısı **birebir aynı**; p50 ve GPU süresi duvar kağıdı sürümünde
**daha iyi** (scrim, eski tam gradyan + dalga + vinyet resminden daha ucuz). Panel kapanışında
duvar kağıdı kaynaklı bir regresyon **yok**.

### 8.3 Scrim darboğaz mı? Hayır — ve gerçek maliyet dağılımı

Scrim zaten **kare başına yeniden üretilmiyor**: `drawBackdropBase` bir kez bitmap'e raster ediliyor
(`BackdropArt.base`), kare başına yalnızca iki bitmap blit'i var. Yani "scrim'i bir kez rasterleştir"
optimizasyonu **hâlihazırda uygulanmış** durumda. Kalan maliyet, tam ekran saydam bitmap blit'inin
GPU dolgu (fill) maliyetidir. Bunu tek tek ölçtük (her satır ayrı derleme, aynı araç, 8 döngü;
"görsel değişim" sütunu kullanıcıya yansıyıp yansımadığını söyler):

| Deney | jank | p50 | p90 | gpu p50 | jank kare/kapanış | Görsel değişim |
| --- | --- | --- | --- | --- | --- | --- |
| Mevcut (taban + parlama) | %4.88 | 5.5 | 10.0 | 3.11 | 2 | — |
| Taban (scrim + dalgalar) çizilmesin | %2.44 | 5.0 | 8.0 | 2.49 | 1 | scrim + dalgalar kaybolur → **hayır** |
| Parlama (glow) çizilmesin | %2.70 | 5.0 | 8.0 | 2.66 | 1 | parlama kaybolur → **hayır** |
| Parlama dokusu 1/3 → 1/6 çözünürlük | %4.51 | 5.5 | 10.0 | 3.30 | 2 | fark yok, ama **kazanç da yok** (gpu p90 kötüleşti) |
| Arka plan karartması (dim) kapatılsın | %4.88 | 5.0 | 9.0 | 2.75 | 2 | panelin arkası aydınlanır → **hayır** |
| Panelin iki alfa katmanı kaldırılsın | %7.41 | 8.0 | 12.0 | 3.37 | 3 | panel saydamlığı kaybolur → **hayır** |
| Ev katmanının ölçek/kaydırma dönüşümü kapansın | %4.88 | 5.0 | 9.0 | 3.00 | 2 | animasyon kaybolur → **hayır** |

Okuma:
- Taban blit'i (scrim) ≈ **0.5 ms** GPU, parlama ≈ **0.45 ms** GPU. İkisi birlikte, kapanış
  animasyonundaki 41 karenin ~2'sini bütçenin üzerine itiyor; teki kaldırılınca 1'e düşüyor.
- Panelin alfa katmanlarını kaldırmak **daha da kötü** (jank %7.41) — cache'lenmiş katman aslında
  kazanç sağlıyor.
- Ev katmanının ölçek/kaydırma dönüşümü pratikte bedava (jank aynı, gpu p50 3.00).
- En kötü karelerin hepsi **GPU'da**: 9.2–10.3 ms (bütçe 8.33 ms), ana iş parçacığı her zaman
  ≤ 2.3 ms (`trav`), kayıt ≤ 0.7 ms. Yani sorun kompozisyon/recompose değil, **dolgu hızı**.
- Duvar kağıdı sürümünde ekran %78'i panel olan, %90 ölçekli ev + tam ekran saydam taban + parlama
  ile 120 Hz'de sınırda çalışıyor; aynı sınır opak sürümde de var (hatta daha belirgin).

### 8.4 Karar: görsel kayıpsız kazanç bulunmadı → kod değişikliği tutulmadı

Yukarıdaki yedi adayın hiçbiri "ölçülebilir iyileşme + görsel eşitlik" koşulunu birlikte sağlamıyor.
Bu yüzden **render yolunda hiçbir değişiklik bırakılmadı**: duvar kağıdı yüzeyi, scrim, iki blit'lik
optimizasyon, saydamlık, palet dinleyicisi ve bellek tüketimi teslim edilen sürümdeki gibi kaldı.
Tutulan tek şey **ölçüm araçları ve bu bölüm**: eski "%1.2 → %4.0" kaydı yanlış bir araçla alınmıştı.

### 8.5 Doğrulama (bu inceleme sonrası, teslim edilen kodla)

| Kontrol | Sonuç |
| --- | --- |
| `testDebugUnitTest` | **59 / 59** |
| `lintDebug` | **0 hata / 14 uyarı** |
| `assembleDebug` + `assembleRelease` | Başarılı (release 1.307.582 B, debug 10.129.851 B) |
| Panel açma (bench.py, aynı gün) | p50 8–9 ms, p90 10–15 ms, jank %0.88–2.13 (kare popülasyonu aracın penceresine göre değişiyor) |
| Panel kapanma (yeni kapsamlı araç) | medyan **%4.88**, p50 5.0 ms, p90 10.0 ms, en kötü 19.4 ms, gpu p50 3.02 ms |
| Boşta (20 s, dokunulmamış ev ekranı) | **243 kare = 12.2 fps**, p50 10–11 ms, p90 16–17 ms, gpu p50 4.0 ms (duvar kağıdı öncesiyle aynı) |
| Bellek (PSS, 16 aç/kapa döngüsü sonrası) | **126.0 MB** (önceki 126.2 MB) |
| Duvar kağıdı değişimi | 24–25 kare; **tek karede 131–144 ms** sıçrama; palet logla doğrulandı (`FF55A4FA` → `FFFAA6B3` → `FF53FAE6`); çökme yok |
| `device_check.py` / `device_check2.py` | **8 / 8** · **9 / 9** |
| `check_home_role` / `check_usage_access` | **9 / 9** · **9 / 9** |
| `check_a11y` / `check_focus_order` | **8 / 9** (bilinen tek eksik: panel arama alanı) · **7 / 7** |
| Görsel | `docs/perf-audit-home.png`, `docs/perf-audit-panel.png` — duvar kağıdı görünür, panel yarı saydam ve okunur |

### 8.6 Bu bölümde test edilmeyenler

- Duvar kağıdı değişimindeki **131–144 ms'lik tek kare sıçraması düzeltilmedi** (duvar kağıdı
  değişimi kullanıcı eylemiyle nadir olur; palet + backdrop bitmap'inin yeniden kurulmasından
  geliyor, arka planda raster edilip GPU'ya yükleniyor). Kök neden ayrıştırılmadı.
- `gfxinfo` sayaçları hâlâ çerçeve bazlı tek gerçek kaynak; `simpleperf`/HWUI sayaçları `user`
  yapısında yok. Kare popülasyonunu ayıran araç da bu sayaçlara dayanıyor.
- 60 Hz moduna zorlanmış ölçüm yapılmadı (cihaz 120 Hz'de tutuldu).
- Kapanış jank'i %4.88 → %0 hedefi bu geçişte **konmadı**; hedef "duvar kağıdı regresyonunu
  doğrulamak/çürütmek" idi.
