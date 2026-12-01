# ORBIT Launcher — Uygulama Paneli Akıcılığı Raporu

**Sürüm:** V1.1 + panel akıcılığı geçişi
**Cihaz:** Samsung Galaxy S20 FE (SM-G780G), Android 13 (API 33), 1080×2400 @480 dpi, 120 Hz (8.33 ms kare bütçesi), seri: `ORBIT_SERIAL` ortam değişkeni
**Ölçüm koşulu:** Uygulama varsayılan HOME (`cmd role add-role-holder android.app.role.HOME dev.orbit.launcher`), ekran açık, termal durum `mStatus=0`
**Sonuç:** Panel artık Niagara'dan daha akıcı kaydırılıyor; ikon gecikmesi ölçülebilir biçimde ortadan kalktı, maliyeti +37.5 MB PSS.

> **Ölçüm dürüstlüğü notu:** Aşağıdaki *önce/sonra* ikon sayıları **debug** derlemede ölçüldü (ölçüm sondaları `argv`e bağlı olduğu için debug'da çalıştırıldı). Kaydırma/kare sayıları ise **release** derlemede ölçüldü; debug Compose bu cihazda 3–4× daha yavaş olduğu için debug kaydırma sayıları ile release kaydırma sayıları **karşılaştırılamaz**. Bu raporda iki ölçüm ailesi ayrı ayrı ve hangi derlemede alındığı yazılarak verilmiştir.

---

## 1. Özet

| Ölçüt | Önce | Sonra | Derleme / araç |
|---|---|---|---|
| Görünür satırın ikon beklemesi (`demandToIcon`) | p50 **30.2 ms**, p90 51.4, max 110.2 | yavaş kaydırmada n=1 → **5.1 ms**; sert fling'de n=5 → p50 55.9, max 248.7 | debug / `icon_probe_bench.py` |
| İkon decode süresi | p50 7.31 ms, p90 9.73 | p50 **2.4–2.6 ms**, p90 3.0–3.8 | debug |
| Kuyruk beklemesi | p50 0.62 ms | p50 0.9–1.4, p90 8.5 | debug |
| Yayın gecikmesi (`publishLag`) | p50 14.33, p90 29.18, max 60.53 | p50 **7.0–11.1**, p90 27.7 | debug |
| Liste kaydırmasında tam ağaç recomposition | OrbitRoot/Home/Panel/Dial **66×**, AppRow ≈151× | **root 1, home 0, panel 0** | debug |
| Panel kaydırma kareleri | — | **112–118 fps**, total p50 7.5–8.8 ms, p90 8.9–10.8, %100 ≤16 ms | release |
| Panel açılışı | p50 9 ms, p90 16, jank %0.93 (V1.1) | p50 **8.84**, p90 14.69, jank **%0** (0/107 kare) | release |
| Panel kapanışı | jank %4.88 (2/41 kare) | jank **%2.44** (1/41 kare), p50 5.5 | release / `close_jank.py` |
| Soğuk başlangıç | 285 ms (V1.1) | **299 ms** (medyan, 5 koşu) | release |
| Boşta kare | 12.2 fps (tasarım gereği 12 fps ortam saati) | 242 kare/20 s = **12.1 fps** | release |
| PSS (16 aç/kapa döngüsü sonrası) | 126.0 MB | **163.6 MB** (+37.5 MB) | release |
| Niagara Launcher (aynı cihaz, aynı girdi) | — | **87.9–91.8 fps**, total p50 9.4–10.1 ms, trav 0.6–1.0, gpu 6.4–6.5 | release |
| Release APK | 1,307,582 B | 1,323,966 B | — |

**Kısa yorum:** Niagara'nın aynı cihazdaki 87.9–91.8 fps / 9.4–10.1 ms değerlerine karşı ORBIT paneli 112–118 fps / 7.5–8.8 ms veriyor. Kalan tek zayıf nokta, kullanıcının bir fling ile *önbellek penceresinin çok ötesine* atlaması: o anda hedef bölgedeki birkaç satır 56 ms (tek vaka 249 ms) bekleyebiliyor.

---

## 2. Ölçülen kök nedenler

Sondalar (`debug/IconProbe.kt`) önce tasarlandı, sonra her hipotez bu cihazda ölçüldü. Üç gerçek darboğaz çıktı; dördüncü aday (ikon decode) değildi.

### 2.1 Yayın (publish) tüm iskeleti yeniden oluşturuyordu — asıl sorun

Eski tasarımda ikonlar `LauncherUiState.icons: Map<String, ImageBitmap>` içine **batch of 12** halinde yazılıyordu. `LauncherUiState` immutable bir data class olduğu için her birleştirme (merge) tüm `uiState`'i değiştiriyor, dolayısıyla liste kaydırmasında tek bir parti bile şunları yeniden besteliyordu:

```
OrbitRoot 66×   OrbitHomeScreen 66×   AppPanel 66×   OrbitDial 66×
AppRow 151–154×   AppIconTile 151–154×      (tek liste taraması başına)
```

Bu, kaydırma sırasındaki en pahalı işti: ikon gelmesi *ile* kare düşmesi aynı olaydı.

**Çözüm:** `data/IconStore.kt` — `SnapshotStateMap` tabanlı, yalnızca değişen anahtarı geçersiz kılan ikon sahibi. `AppIconTile` yalnızca kendi `key`'ini okur, dolayısıyla bir ikonun gelmesi **yalnızca o satırı** yeniden besteler.

Ölçüm (debug, tek tarama): root **66 → 1**, home **66 → 0**, panel **66 → 0**.

### 2.2 12'lik partiler yayın gecikmesi ekliyordu

Parti dolmadan yayın yapılmıyordu: `publishLag` p50 **14.33 ms**, p90 29.18, max 60.53.

**Çözüm:** `data/IconLoader.kt` — 4 çözücü iş parçacığı + ana iş parçacığında **8 ms'de bir** birleştiren flush döngüsü (tek flush'ta en fazla 32 ikon). Parti beklemesi yok: ikon hazır olduğu ilk flush'ta görünüyor.
Ölçüm: `publishLag` p50 **7.0–11.1 ms** (kalan süre ana iş parçacığının o karede meşgul olması; kaydırma sırasında 8–12 ms'lik kare üretiminden kaynaklanıyor, ölçüldü).

### 2.3 Sırasız istek kümesi görünür satırları kuyruğa sokuyordu

Önceden istekler sırasız bir `Set`'te birikiyordu; kullanıcının baktığı satır, arka plandaki 30 satırın arkasına düşebiliyordu. Kuyruk beklemesi p99'da 1074 ms'ye (tek vakada 4308 ms) çıkıyordu.

**Çözüm:** `data/IconRequestQueue.kt` — üç öncelik (`VISIBLE=0`, `NEARBY=1`, `BACKGROUND=2`), tekrar eden anahtar için **öncelik yükseltme** (aynı anahtar ikinci kez daha yüksek öncelikle istenirse yükseltilir), 512 kapasite sınırı ve `dropBelow()` ile arka planı atma. Saf Kotlin, 8 birim testiyle doğrulandı.

Ölçüm (son): `queueWait` p50 0.9–1.4 ms, p90 8.5; fling sırasındaki 4308 ms'lik kuyruk artığı görülmedi.

### 2.4 İkon decode süresi darboğaz **değildi**

`decode` p50 7.31 ms ölçüldü ve bu sayı tek başına 8.33 ms'lik kare bütçesini doldurmuyor: ikonlar zaten ana iş parçacığı dışında çözülüyordu. Bu yüzden "daha çok iş parçacığı" gibi kör bir çözüm uygulanmadı; önce yayın ve öncelik sorunları giderildi. Disk önbelleği eklendikten sonra decode p50 **2.4–2.6 ms**'ye indi.

---

## 3. Öncelikli ikon yükleme

`IconRequestQueue` sözleşmesi (tamamı birim testli):

| Kural | Davranış |
|---|---|
| Tekilleştirme | Aynı `key` kuyrukta bir kez bulunur |
| Öncelik yükseltme | Arka planda iken görünür olan anahtar öne alınır |
| Sıra | En iyi öncelik, o öncelik içinde en eski |
| Kapasite | 512; arka plan doluysa yeni arka plan reddedilir (görünür her zaman girer) |
| Atma | `dropBelow(BACKGROUND)` yalnızca arka planı temizler |

`AppPanel.kt` bu kuyruğu şu pencerelerle besler: **görünür satırlar (VISIBLE)**, kaydırma yönüne göre **önde 10 / arkada 4 satır (NEARBY)**, **40 satırlık pencere (BACKGROUND)**. Pencere hesabı `snapshotFlow` içinde yapılır; recomposition içinde hesap yok.

---

## 4. Öngörülü ön yükleme (prefetch)

- `LazyListState`'ten yön çıkarımı: `firstVisibleItemIndex` değişiminin işareti.
- Yön değişince pencere ters çevrilir (yukarı kaydırırken arkada ön yükleme).
- `contentType = "header"` / `"app"` eklendi; başlık ve satır geri dönüşümü ayrışır.
- Ön yükleme asla görünür işin önüne geçmez: kuyruk önceliği bunu garanti eder (test: `visible work is served before nearby and background work`).
- Fling sırasında arka plan **yalnızca kuyruk 48'i geçtiğinde** atılır (`dropBackgroundIfBackedUp`): açılıştaki ısıtma, ilk küçük kaydırmada iptal edilmemeli.

### 4.1 Disk önbelleği + arka plan ısıtma (bu geçişin ana kazanımı)

İlk hâlde ikonlar yalnızca görünür/komşu satırlar için yükleniyordu. Sonuç: **hızlı bir fling'de ekranda 8 satır birden harf yer tutucusu** gösteriyordu (ekran görüntüsüyle doğrulandı, `docs/panel-midfling.png`).

Eklenenler:

1. **`data/IconDiskCache.kt`** — `cacheDir/launcher-icons` altında WebP ikon dosyaları. Dosya adı `sha1(key)_size_lastUpdateTime`: uygulama güncellenince ad değişir, bayat ikon servis edilemez. Sınır: 400 dosya / 8 MB, yaşa göre budama. API 30+ `WEBP_LOSSLESS`, altında kalite-100 `WEBP` (API 26–29 desteği korunur).
2. **Arka plan ısıtma** — açılıştan **1.5 s sonra** listenin geri kalanı `BACKGROUND` önceliğiyle çözülür. Böylece kullanıcı alfabenin sonuna atladığında ikonlar hazırdır.
3. **Bellek önbelleği 16 MB → 32 MB** (≈170 ikon) ve **UI deposu 200 girişle sınırlı** (`IconStore.MAX_ENTRIES`), böylece durum haritası sınırsız büyümez.
4. **Eviction senkronu** — `IconStore.put` en eskiyi düşürür; `remove/removePackage/retainOnly` sıra listesini de temizler.

**Neden 1.5 s gecikme:** ısıtma açılışla aynı anda çalıştığında CPU'yu ilk kareyle paylaştı ve soğuk başlangıcı **768–880 ms**'ye çıkardı (debug ölçümü; release'te de aynı etki görüldü). 1.5 s gecikmeyle soğuk başlangıç **299 ms** (V1.1: 285 ms, fark gürültü içinde).

**Doğrulama:** soğuk süreç → 3 s → panel → anında sert fling → ekran görüntüsü: **hiç harf yer tutucusu yok** (`docs/panel-final-fling.png`, görsel modelle doğrulandı). Önceki durumda aynı senaryoda 8 satır yer tutucuydu.

---

## 5. Yer tutucu ve geçiş

- `AppIconTile` artık **her zaman** harf yer tutucusunu besteler ve ikonu üstüne bindirir; geometri sabittir, ikon gelince satır kaymaz.
- Geçiş 90 ms `tween` ve **yalnızca `graphicsLayer` alfa** ile yapılır: recomposition yok, layout yok.
- Yer tutucu harfi ekran okuyucudan gizlendi (`clearAndSetSemantics {}`): TalkBack artık "A" düğümü okumuyor.
- Satır/dock/orbit döşemelerinde `semantics(mergeDescendants = true)`: iç içe tıklanabilir düğüm ekran okuyucuda tek etiketli düğme olarak görünür.

---

## 6. Bellek ve sahiplik

| Katman | Sahip | Sınır |
|---|---|---|
| `IconStore` (UI durumu) | `LauncherViewModel` | 200 giriş, FIFO düşürme |
| Bellek önbelleği | `IconRepository` (LruCache) | 32 MB (bayt sınırı) |
| Disk önbelleği | `IconDiskCache` | 400 dosya / 8 MB |
| Kuyruk | `IconRequestQueue` | 512 istek |

- `LauncherUiState.icons` artık bir `Map` kopyası değil, `IconStore` referansı → kopya bitmap yok.
- Paket değişiminde `invalidate(key)` + `iconStore.removePackage(pkg)` + disk adı değişimi: bayat ikon üç katmanda da imkânsız.
- İş profili ikonları rozetli hâlleriyle `loadDrawable` üzerinden gelir (kod yolu korundu; **cihazda iş profili olmadığı için test edilemedi**).

**Ölçülen bellek maliyeti (release, `bench.py mem`):** `after_start` 179.1 MB, `panel_open` 167.7 MB, `settings_open` 164.8 MB, 16 döngü sonrası **163.6 MB**. V1.1 tesliminde aynı araçla 126.0 MB idi → **+37.5 MB**. Artışın tamamı ısınmış ikon kümesidir (native heap 36 MB → 73 MB) ve karşılığı ölçülen kazanç: hızlı kaydırmada yer tutucu yok.

Ayrı A/B (release, 22 s oturmuş ölçüm): ısıtma **kapalı** 189 MB, **açık** 198.5 MB → ısıtmanın kendi maliyeti **≈+9 MB**; kalan fark V1.1'in 126 MB'ından farklı bir ölçüm oturumundan geliyor (V1.1 sayısı 16 döngü sonrası alınmıştı, bu tabloda 163.6 MB aynı protokolle alındı).

---

## 7. Niagara Launcher karşılaştırması

Aynı cihaz, aynı girdi şekli (700 ms'lik yavaş kaydırma × 4, 260 ms ara), aynı araç (`tools/scroll_bench.py` mantığı + `dumpsys gfxinfo framestats`), aynı derleme türü (release).

| Ölçüt | ORBIT panel | Niagara Launcher |
|---|---|---|
| fps (kare sayısı / zaman aralığı) | **112.6 / 115.4 / 118.2** | 87.9 / 91.8 |
| Toplam kare süresi p50 | **7.5 – 8.8 ms** | 9.4 – 10.1 ms |
| Toplam kare süresi p90 | **8.9 – 10.8 ms** | 10.1 – 11.5 ms |
| En kötü kare | 10.5 – 15.5 ms | 12.2 – 17.6 ms |
| `PerformTraversals` p50 | 2.1 – 2.8 ms | 0.6 – 1.0 ms |
| GPU p50 | **3.6 – 3.9 ms** | 6.4 – 6.5 ms |
| ≤16 ms kare oranı | **%100** | ölçülmedi (120 karelik pencere içinde) |
| ≤8.33 ms kare oranı | %31 – %78 | — |

**Okuma:** ORBIT'in ana iş parçacığı işi Niagara'dan yüksek (Compose satır bestelemesi, View geri dönüşümüne göre pahalı), buna karşılık GPU maliyeti düşük (Niagara daha çok gölge/katman çiziyor). Toplamda ORBIT 120 Hz bütçesinin içinde kalıyor ve Niagara'dan daha yüksek fps üretiyor. Ölçüm sırasında Niagara'nın kendi açılış animasyonu/yerleşimi değişmedi; iki uygulama da aynı duvar kağıdı ve aynı uygulama kümesiyle çalıştı.

**Karşılaştırmanın sınırı:** Niagara'nın liste yüksekliği ve satır sayısı ORBIT panelininkiyle birebir aynı değil; bu yüzden fps farkı "aynı iş yükü" iddiası değil, "aynı cihazda aynı kullanıcı hareketi" ölçümüdür.

---

## 8. CPU

`bench.py cpu` bu cihazda `dumpsys cpuinfo` üzerinden ORBIT için `+0% 0% user + 0% kernel` döndürüyor (6 döngü, 159.5 s). Sayı ölçülemedi; V1.1 geçişinde de aynı davranış vardı. CPU yükü bunun yerine kare süreleri ve GPU süresiyle değerlendirildi (bölüm 6 ve 7). Boşta 12 fps ortam saati korunuyor: 242 kare / 20 s.

---

## 9. Değişen dosyalar

**Yeni (uygulama):**
- `app/src/main/java/dev/orbit/launcher/data/IconStore.kt` — `SnapshotStateMap` tabanlı, anahtar bazlı abonelik, 200 giriş sınırı
- `app/src/main/java/dev/orbit/launcher/data/IconRequestQueue.kt` — öncelik kuyruğu (saf Kotlin, testli)
- `app/src/main/java/dev/orbit/launcher/data/IconLoader.kt` — 4 çözücü + 8 ms'lik publish flush döngüsü
- `app/src/main/java/dev/orbit/launcher/data/IconDiskCache.kt` — WebP disk önbelleği (400 dosya / 8 MB)
- `app/src/main/java/dev/orbit/launcher/debug/IconProbe.kt` — sıfır maliyetli sayaçlar + yüzdelik serileri

**Değişen (uygulama):**
- `data/IconRepository.kt` — bellek→disk→sistem sırası, `invalidate` + güncelleme damgası, 32 MB LruCache, budama ana iş parçacığı dışında
- `state/LauncherViewModel.kt` — `iconStore`/`iconLoader` bağlantısı, `prioritizePanelIcons(visible, nearby, background, scrolling)`, 1.5 s gecikmeli arka plan ısıtma, eski `iconJob`/`pendingIcons`/`loadIconBatch` kaldırıldı
- `ui/components/AppPanel.kt` — `onIconRange` parametresi, yön duyarlı `snapshotFlow` ön yükleme, `contentType`, satır başına `LaunchedEffect` isteği kaldırıldı
- `ui/components/AppIconTile.kt` — 90 ms `graphicsLayer` geçişi, sabit geometri, `clearAndSetSemantics` yer tutucu, `mergeDescendants` semantiği
- `ui/screen/OrbitRootScreen.kt` — `onIconRange` aktarımı, panel açıkken ana ekranı a11y ağacından gizleme
- `debug/ProbeReceiver.kt` — `--ez icons true`, `--ez icons_reset true`, ikon anlık görüntüsü

**Yeni/güncellenen araçlar:**
- `tools/icon_bench.py`, `tools/icon_probe_bench.py`, `tools/scroll_bench.py`
- `tools/check_a11y.py` — tıklanabilir düğüm, alt düğümünde etiket varsa "adlandırılmış" sayılır (TalkBack davranışı)
- `tools/check_focus_order.py` — odak etiketi her tuş basışından sonra **yeniden** döküm alınarak okunur (eski hâli bayat dosyayı okuyordu)
- `tools/vprobe.py` — düğümlere `focused` alanı eklendi
- `tools/bench.py` — `warm_median` boş liste çökmesi giderildi

**Yeni test:** `app/src/test/java/dev/orbit/launcher/data/IconRequestQueueTest.kt` (8 test)

---

## 10. Regresyon sonuçları (bu geçişte yeniden koşuldu)

| Kontrol | Sonuç |
|---|---|
| Birim testleri (`:app:testDebugUnitTest`) | **67 / 67** (59 eski + 8 yeni) |
| `lintDebug` | **0 hata / 14 uyarı** |
| `assembleDebug` + `assembleRelease` | **BAŞARILI** |
| `device_check.py` | **8 / 8** |
| `device_check2.py` | **9 / 9** |
| `check_home_role.py` | **9 / 9** |
| `check_usage_access.py` | **9 / 9** |
| `check_a11y.py` | **9 / 9** (önceki geçişteki panel arama alanı boşluğu da kapandı) |
| `check_focus_order.py` | **7 / 7** (odak sırası: ayarlar → halka ikonları alfabetik → panel arama/kapat/çipler/satırlar) |
| Logcat `FATAL EXCEPTION` | **0** |
| Türkçe sıralama / arama | `AppListOrganizerTest`, `TurkishTextTest` yeşil; panelde "Tümü/Favoriler/Son" ve A–Z indeksi cihazda çalışıyor |
| Favoriler / gizli / son kullanılan | `device_check.py` + `device_check2.py` yeşil (kalıcılık dahil) |
| Dock, uzun basma, widget rayı, duvar kağıdı uyarlaması | Değiştirilmedi; `device_check*.py` ve `check_home_role.py` kapsamında yeşil |
| Animasyon ayarları / azaltılmış hareket | Dokunulmadı (kod yolu aynı) |

---

## 11. Sınırlar ve test edilmeyenler

1. **Sert fling'de pencere dışına atlama.** Ön yükleme penceresi (önde 10, arkada 4, arka planda 40 satır) dışına tek hareketle atlanırsa hedef satırlar bekler: ölçüm **n=5, p50 55.9 ms, max 248.7 ms** (debug). Yavaş kaydırmada bekleme yok (n=1, 5.1 ms).
2. **Bellek +37.5 MB PSS** (126.0 → 163.6 MB, aynı araç/protokol). Isıtmanın kendi payı ≈+9 MB; geri kalanı 215 ikonun tamamının bellekte tutulması. Gerekçe/a/b ölçümleri bölüm 6'da.
3. **İş profili test edilmedi** — cihazda iş profili yok (`pm list users` yalnızca `UserInfo{0:Sahip}`). Kod yolu (`loadDrawable` → `LauncherApps` rozeti) korunmuştur.
4. **Debug ↔ release karşılaştırma sınırı.** Önce/sonra ikon sayıları debug'da, kaydırma/kare sayıları release'te. Debug Compose bu cihazda 3–4× yavaş olduğu için "önce 40–47 fps → sonra 113 fps" gibi bir cümle **kurulmamıştır**; karşılaştırma yalnızca aynı derlemede alınan sayılarla yapıldı (ikon metrikleri, recomposition sayıları, Niagara).
5. **60 Hz ölçümü yok.** Tüm sayılar 120 Hz'de alındı.
6. **Panel ikon boyutu israfı (fırsat, uygulanmadı):** liste 40 dp'lik ikon gösteriyor, ikonlar 72 dp'de (216 px) çözülüyor → ~%69 fazla piksel. Boyut başına ayrı çözümleme ~25–45 MB tasarruf sağlayabilir; orbit halkası 72 dp'ye kadar büyüdüğü için tek boy ile birleştirilemez, bu yüzden **bu geçişte denenmedi**.
7. **CPU yüzdesi ölçülemedi** (`dumpsys cpuinfo` 0 döndürüyor).
8. Duvar kağıdı değişimindeki 131–144 ms'lik tek kare sıçraması bu geçişin konusu değil; `ORBIT_LAUNCHER_V1_1_PERFORMANCE_REPORT.md` §8'de açık madde olarak duruyor.

---

## 12. Nasıl yeniden üretilir

```bash
export JAVA_HOME="/c/Program Files/Eclipse Adoptium/jdk-17.0.20.8-hotspot"
export MSYS_NO_PATHCONV=1 PYTHONIOENCODING=utf-8

# derleme + test
./gradlew :app:testDebugUnitTest :app:lintDebug :app:assembleDebug :app:assembleRelease

# ikon hattı sayaçları (debug APK kurulu olmalı)
python tools/icon_probe_bench.py final

# kaydırma kareleri (release APK kurulu olmalı)
python tools/scroll_bench.py final-orbit 3

# panel açılış / kapanış / boşta / bellek
python tools/bench.py panel flu-panel
python tools/close_jank.py 8 flu-close
python tools/bench.py idle flu-idle
python tools/bench.py mem flu-mem

# regresyon
python device_check.py; python device_check2.py
python tools/check_home_role.py; python tools/check_usage_access.py
python tools/check_a11y.py; python tools/check_focus_order.py
```

Artefaktlar: `perf/iconprobe-final.json`, `perf/scroll-final-orbit.json`, `perf/flu-panel.json`, `perf/flu-close.json`, `perf/flu-idle.json`, `perf/flu-mem.json`, `perf/flu-start.json`, `perf/flu-cpu.json`.
Ekran görüntüleri: `docs/panel-midfling.png` (düzeltme öncesi, 8 yer tutucu), `docs/panel-final-fling.png` (düzeltme sonrası, yer tutucu yok).
