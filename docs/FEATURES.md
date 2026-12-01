# ORBIT Launcher — Özellik Kataloğu

`dev.orbit.launcher` · sürüm **1.2.1** (`versionCode 4`) · minSdk 26 (Android 8.0) · targetSdk 35
Kotlin + Jetpack Compose + Material 3 · tek aktivite · ağ erişimi yok

Bu belge **ne var, ne yok** sorusunun tek kaynağıdır. Her satır koddaki karşılığıyla yazıldı;
"ölçüldü" etiketi yalnız gerçekten cihazda ölçülen sayılar için kullanıldı. Ayrıntılı raporlar
listenin sonundadır.

---

## 1. Ana ekran — kapalı durum (Orbit)

| Özellik | Durum | Not |
|---|---|---|
| Merkezdeki yörünge kadranı | ✅ | Halka üzerinde **5–10** uygulama (varsayılan 8); konumlar kiriş (chord) hesabıyla çakışmadan yerleşir |
| Uyarlanabilir geometri | ✅ | Çap, ikon boyu (44–92 dp), merkez konumu, halka kalınlığı ve aralık; 4 hazır boyut: **Kompakt / Dengeli / Geniş / Minimal** + ince ayar |
| Aşırı uçlarda taşma koruması | ✅ | `OrbitLayoutTest` 11 test; küçük önizleme ve uç değerler doğrulanıyor |
| Canlı saat | ✅ | Gerçek cihaz saati; saniye gösterilmez, **dakika sınırında** tazelenir (boşta gereksiz uyanma yok) |
| Türkçe uzun tarih | ✅ | `tr-TR` biçiminde ("23 Kasım Pazartesi"), sistem yerelinden bağımsız |
| Hava durumu | ❌ bilinçli yok | Sahte/gömülü hava verisi gösterilmez |
| Gerçek uygulama ikonları | ✅ | `LauncherApps` → `AdaptiveIconDrawable`/`BadgedIconDrawable`; harf yalnız yüklenene kadar yedek |
| Merkez düğme | ✅ | Işıyan çekirdek düğme: dokununca panel açılır, uzun basınca ayarlar |
| İsteğe bağlı dock | ✅ | 3–5 yuva, kapalıyken hiç yer kaplamaz |
| Panel tutamacı | ✅ | Sağ kenarda 48 dp dokunma hedefi; kapalıyken panelden hiçbir çizgi görünmez |
| Rol rozeti | ✅ | Varsayılan ana ekran değilken kart/rozet; rol verilince tamamen kaybolur |

## 2. İki durum, tek hareket kaynağı

| Özellik | Durum | Not |
|---|---|---|
| Niagara tarzı sağ panel | ✅ | Sağdan içeri girer; Orbit sola kayar, `scale 0.94`, karartma artar |
| Tek `openProgress` (0f..1f) | ✅ | Kayma, ölçek, saydamlık, karartma ve panel konumu aynı değerden türetilir |
| Parmak takibi | ✅ | Sürükleme sırasında panel parmağın altında kalır (animasyon yok, birebir) |
| Bırakınca oturma | ✅ | Hız ölçülür, eşik **%42**, fling ±780/850 dp/s; yay veya tween ile oturur |
| Geri tuşu | ✅ | Önce paneli, sonra ayarları kapatır; çıplak ana ekranda yutulur (uygulama kapanmaz) |
| Uygulama açınca panel kapanır | ✅ | `openProgress` anında 0'a çekilir |
| Hareket azaltma | ✅ | Sistem "animasyonları kaldır" açıksa animasyonsuz geçiş |

## 3. Uygulama paneli

| Özellik | Durum | Not |
|---|---|---|
| Gerçek uygulama keşfi | ✅ | `LauncherApps.getActivityList`; implant edilmiş sahte liste yok |
| Alfabetik liste + harf başlıkları | ✅ | Türkçe alfabe: **A B C Ç D E F G Ğ H I İ J K L M N O Ö P R S Ş T U Ü V Y Z #** |
| Türkçe sıralama | ✅ | `tr-TR` `Collator`; I/İ ve ı/i doğru sıralanır (`TurkishText`) |
| Türkçe arama | ✅ | Önce birebir Türkçe eşleşme; sonuç yoksa aksan/ı-i katlanmış ikinci geçiş ("sisli" → Şişli) |
| Arama kapsamı | ✅ | Filtreden bağımsız, tüm uygulamalarda; gizli uygulamalar da aranabilir |
| Filtreler | ✅ | `Tümü / Favoriler / Sık Kullanılan / Son / Gizli`; **Gizli** çipi yalnız gizli uygulama varken görünür |
| Son kullanılanlar | ✅ | Launcher'ın kendi açtığı uygulamalar; isteğe bağlı `UsageStats` verisiyle birleşir (ORBIT dışında açılan uygulama da ilk sıraya geçer) |
| Sık Kullanılan filtresi | ✅ | Açılış sayısına göre sıralı liste; uzunluk Ayarlar'dan **6 / 12 / 18 / 24** (varsayılan 12) |
| A–Z indeksi | ✅ | Sağ kenarda dikey indeks; dokununca ilgili harfe atlar, sürükleyince gezinir; **tüm harfler aynı renkte**, yalnız aktif bölüm vurgulu |
| Sonuçsuz aramada indeks | ✅ | "Sonuç bulunamadı" ekranında A-Z şeridi kalır; harfe dokunmak aramayı temizler ve o bölüme atlar |
| Uzun basış eylemleri | ✅ | Aç · Favorilere ekle/çıkar · Yörüngede öne al · Dock'a ekle/çıkar · Uygulama bilgisi · Gizle/Gizliden çıkar · **Uygulamayı sil** (kırmızı, en altta) |
| Uygulama silme | ✅ | Uzun basış → “Uygulamayı sil” → **Android'in kendi onay diyaloğu**; ORBIT kendi başına hiçbir şey silmez. Silinen paketin dock/favori/gizli/son/sayaç kayıtları temizlenir. İş profili uygulamalarında bu satır gösterilmez |
| Satır yoğunluğu | ✅ | Satır yüksekliği **56 dp**, ikon **40 dp** (M3 liste ölçüleri) |
| Yer tutucu davranışı | ✅ | Altında harf yer tutucusu her zaman çizilir, ikon gelince 90 ms yumuşak geçiş; geometri kaymaz |
| Boş / yükleniyor / hata durumları | ✅ | "Uygulama bulunamadı", "Aramanla eşleşen yok", izin hatası ve **Yeniden dene** |
| Sanal klavye davranışı | ✅ | Arama açılınca odak, kapatınca klavye gizlenir; IME paneli örtmez |

## 4. Favoriler · Gizli · Son

| Özellik | Durum | Not |
|---|---|---|
| Favori ekleme/çıkarma | ✅ | Panel uzun basışı (“Favorilere ekle/çıkar”); DataStore'da kalıcı |
| Favorileri yörüngede sabitleme | ✅ | Sıra ok düğmeleriyle değiştirilebiliyor (Ayarlar › Uygulamalar › Yörünge yerleşimi); sıra favori listesinden gelir |
| Yörünge kuralı (mod) | ✅ | Ayarlar'ın **ilk kartı**: “Ana ekranda ne gösterilsin” — **Hibrit** (favoriler sabit, kalanı kullanım), **Yalnızca favoriler**, **Sık kullanılan**, **Son açılan**. Ayarlar › Uygulamalar'da da aynı ayar var; altında canlı dağılım (kaç favori / sık / son / otomatik) |
| Sabit yuva (sakin yörünge) | ✅ | Kural yalnızca **üyeliği** belirler: yörüngedeki uygulama yerinde kalır, sadece yörüngeden düşen uygulamanın yuvası yenilenir. Aynı uygulamayı tekrar açmak hiçbir ikonu oynatmaz |
| Yeni açılan her zaman görünür | ✅ | Hibrit modda uzun vadeli puan tek açılışı geçemese bile **en son açılan uygulama bir yuvaya girer** (`anchorInHybrid`); favoriler asla yerinden edilmez |
| Kural değişince yeniden sıralama | ✅ | Mod / favori listesi / yuva sayısı değişimi, **Yenile** ve **Otomatik yerleşime dön** yörüngeyi baştan sıralar |
| Gizleme | ✅ | Yalnız panelden gizler; "Gizli" filtresinden geri alınır, hiçbir şey silinmez |
| Son listesi | ✅ | En son açılanlar (launcher'ın kendi kaydı + izin varsa sistem verisi), panelde "Son" filtresi |
| Sık Kullanılan listesi | ✅ | Açılış sayısına göre; uzunluk Ayarlar › Uygulamalar'dan 6/12/18/24 |

## 5. Dock

| Özellik | Durum | Not |
|---|---|---|
| Yuva sayısı | ✅ | **3–5** (ayarlardan) |
| Sıralama | ✅ | Uzun basıp sürükle; hedef yuva canlı vurgulanır |
| Görünüm | ✅ | İkon ölçeği, etiket aç/kapa, cam arka plan |
| Kalıcılık | ✅ | Yuva listesi ve sırası DataStore'da |
| Başlatma | ✅ | `LauncherApps.startMainActivity` (kullanıcı/profil bilgisiyle) |

## 6. Widget'lar

| Özellik | Durum | Not |
|---|---|---|
| Gerçek `AppWidgetHost` | ✅ | `WidgetRail` gerçek `RemoteViews` barındırır; sahte kart yok |
| Sağlayıcı listesi | ✅ | Cihazdaki tüm widget sağlayıcıları (bu cihazda 250) |
| Ekleme + yapılandırma | ✅ | Yapılandırma aktivitesi olan sağlayıcılar için tam akış; sağlayıcı `RESULT_CANCELED` dönse bile yapılandırma kalıcı yazılır |
| Silme | ✅ | Host id serbest bırakılır, tercih güncellenir |
| Yeniden başlatmada geri yükleme | ✅ | Fiziksel reboot sonrası doğrulandı (`docs/v11_1-widgets-before-reboot.png` → `docs/v11_1-widgets-after-reboot.png`) |
| Yetim widget temizliği | ✅ | `releaseOrphans(keep)` — sistemde artık olmayan host'lar bırakılır |
| İzin modeli | ✅ | `BIND_APPWIDGET` **istenmez**; HOME rolü gerekeni sağlar, rol yoksa sistem onay diyaloğu |

## 7. Görünüm ve tema

| Özellik | Durum | Not |
|---|---|---|
| Tema modları | ✅ **8** | Otomatik · Mor · Elektrik mavisi · Camgöbeği · Turkuaz · Pembe · Nötr gri · Özel renk |
| Otomatik palet | ✅ | `WallpaperColors`'tan türetilir; duvar kağıdı değişince `OnColorsChangedListener` ile yenilenir, uygulama yeniden başlatılmaz |
| Duvar kağıdı hiç yoksa | ✅ | Kendi gradyanı + `NEUTRAL` palete düşer |
| Özel vurgu rengi | ✅ | Tek renk seçilir, ikincil/üçüncül tonlar türetilir |
| Efekt anahtarları | ✅ | Halka neon ışıması · ikon giriş animasyonu · ortam (nefes) animasyonu · basış geri bildirimi |
| Cam yüzeyler + ışıma | ✅ | Tek seferlik raster'lanmış arka plan (2 blit/kare), 8 fps ortak saat (1.2.1) |
| Gerçek duvar kağıdı | ✅ | `windowShowWallpaper` + şeffaf pencere + `FLAG_SHOW_WALLPAPER`; ORBIT duvar kağıdını kopyalamaz/ayarlamaz |
| Kontrast | ✅ | Panel %80–86 opak; cam yüzeyler ve dikey scrim okunabilirliği korur |

## 8. Animasyonlar ve hareketler

| Özellik | Durum | Not |
|---|---|---|
| Hız | ✅ | Yavaş (×1,45) · Normal (×1,0) · Hızlı (×0,72) |
| Hareket tarzı | ✅ | Akıcı · Doğal yay (varsayılan) · Hafif · Minimal |
| Sistem ayarına saygı | ✅ | Animasyon ölçeği 0 ise geçişler animasyonsuz |
| Kenar bandı | ✅ | 32–84 dp (varsayılan 46) |
| Tutamaç | ✅ | Aç/kapa; açıkken hem düğme hem sürükleme kaynağı |
| Panel fling eşiği | ✅ | %42 + hız yönü; dikey hareketler yok sayılır |
| Ayarlar sayfa geçişi | ✅ | Fade-through (solma + %1,5 ölçek, ~190 ms × hız ayarı); boyut animasyonu yok, kaydırma konusu bozulmaz |
| Basış geri bildirimi | ✅ | Ayarlar satırları ve pill düğmeler basınca hafifçe küçülür (0.985 / 0.97, 90 ms) |
| Seçim geçişi | ✅ | Tema/mod çipleri seçim değişiminde dolgu, kenar ve yazı rengini ~180 ms'de geçirir (zıplama yok) |
| Hareket azaltma (ayarlar) | ✅ | Sistem animasyonları kapalıysa (`areAnimatorsEnabled`) sayfa geçişi ve çip geçişi anında olur |

## 9. Ayarlar

| Bölüm | İçerik |
|---|---|
| **Ana ekranda ne gösterilsin** | Ayarlar açılır açılmaz en üstte: **Hibrit / Favoriler / Sık kullanılan / Son açılan** + canlı dağılım. Aynı ayar Ayarlar › Uygulamalar'da da durur |
| **Varsayılan Ana Ekran** | Güncel durum, açık olan launcher'ın adı, `RoleManager` isteği, Samsung One UI için kısa rehber |
| **Görünüm** | Tema modu ızgarası, özel renk, efekt anahtarları |
| **Yörünge** | Hazır boyutlar, çap/ikon/merkez/kalınlık/aralık kaydırıcıları, **canlı önizleme** |
| **Uygulamalar** | **Durum kartı** (kullanım izni rozeti, veri kaynağı, favori / sık kullanılan (dolu/limit) / son açılan / gizli / toplam sayıları), yerleşim modu + canlı dağılım, kullanım penceresi (7–30 gün), **Sık Kullanılan listesi uzunluğu (6/12/18/24)**, yörünge yerleşimi listesi (favori sırası oklarla değişir, kaldır), Dock'a ekle |
| **Dock** | Yuva sayısı, uygulama seçimi, sıralama, ölçek, etiketler |
| **Widget'lar** | Sağlayıcı listesi, ekleme, silme |
| **Animasyonlar** | Hız, hareket tarzı, efektler |
| **Hareketler** | Kenar bandı genişliği, tutamaç, sistem hareketleri bilgisi |
| **ORBIT Hakkında** | Sürüm, cihaz bilgisi, izin durumları |

Ayarlar panelin arkasında **canlı** çalışır: her değişiklik anında görünür, kaydet düğmesi yok.

## 10. Varsayılan ana ekran (HOME)

| Özellik | Durum | Not |
|---|---|---|
| Rol isteği | ✅ | `RoleManager.createRequestRoleIntent(ROLE_HOME)`; Android 8–9'da ayarlar ekranı |
| Zorlama yok | ✅ | Rol yalnız Android'in kendi onay ekranıyla verilir; uygulama kendini varsayılan yapmaz |
| Ana ekran kartı | ✅ | Rol alınana kadar kart; alınınca tamamen kaldırılır |
| Tek seferlik onboarding | ✅ | `homePromptDone` DataStore'da |
| Manifest | ✅ | `ACTION_MAIN`+`CATEGORY_HOME`+`DEFAULT` ve `MAIN`+`LAUNCHER` tek aktivitede, `excludeFromRecents` |
| Ana ekran olarak davranış | ✅ | `KEYCODE_HOME` ile her zaman geri döner; geri tuşu uygulamadan çıkarmaz |

## 11. Erişilebilirlik

| Özellik | Durum | Kanıt |
|---|---|---|
| Anlamlı etiketler | ✅ | Tüm ikon/düğme/çip `contentDescription`; `check_a11y.py` **9/9** |
| Odak sırası | ✅ | Satır ve çipler mantıklı sırada; `check_focus_order.py` **7/7** |
| Dokunma hedefleri | ✅ | ≥ 48 dp; ayarlardaki tüm pill düğmeler ve seçim çipleri **tam 48 dp** (cihazda ölçüldü) |
| Düğme yazı hizası | ✅ | Pill düğmelerde etiket merkezi = düğme merkezi (**0 px** sapma, cihaz dökümünden ölçüldü) |
| Satır hizası | ✅ | Ayarlar ana sayfasında nokta + başlık + ok aynı satırda; alt satırlar başlık hizasından girintili |
| Panel açıkken ana ekran ağacı | ✅ | TalkBack'e kapalı (`clearAndSetSemantics`) — gömülü ikonlar okunmaz |
| Yer tutucu harfleri | ✅ | Ekran okuyucudan gizli (gerçek ikon gelince tekrar duyurulmaz) |
| Sabit piksel yok | ✅ | Tüm ölçüler dp/token; `BoxWithConstraints` ile duyarlı |
| Azaltılmış hareket | ✅ | Sistem ayarına uyar |

## 12. Performans (cihazda ölçüldü)

Cihaz: **Samsung SM-G780G (Galaxy S20 FE)**, Android 13, 1080×2400 @480 dpi, **120 Hz**.
Release derlemesi, aksi belirtilmedikçe.

| Ölçüm | Değer |
|---|---|
| Panel kaydırması | **111,8–118,2 fps**, kare p50 **7,3–8,5 ms**, %100 kare ≤16 ms |
| Niagara Launcher (aynı cihaz/girdi) | 87,9–91,8 fps, p50 9,4–10,1 ms |
| Panel açılışı | p50 **5,46 ms**, p90 9,54 ms, framework jank **0** |
| Panel kapanışı | jank medyanı **%3,66**, p50 6,0 ms |
| Soğuk açılış | **181 ms** (medyan, 5 ölçüm) |
| Boşta | Sonsuz animasyon yok; ortak ortam saati **8 fps** (162 kare / 20 s), kare p50 ~10 ms |
| Boşta CPU (release, 20 s) | **1260 ms ≈ %6** bir çekirdek; ortam efekti kapalıyken 80 ms **≈ %0,4** (ölçüldü, 1.2.1) |
| PSS — panel açık | **123,2 MB** |
| PSS — boşta (panel kullanıldıktan sonra) | **127,1 MB** |
| PSS — tam gezinme zirvesi | 171,5 MB |
| İkon decode | p50 1,7–1,9 ms (disk önbelleği), 6,1–6,2 ms (ilk çizim) |
| Liste kaydırmasında tam ağaç recomposition | 66× → **0–1×** |

## 13. İkon hattı (mimari)

| Bileşen | Görevi |
|---|---|
| `IconProfile` | İki çözünürlük profili: kadran/dock **72 dp**, panel **40 dp + %10 fazla örnekleme**; anahtar `paket/etkinlik#profil` |
| `IconStore` | Görünür ikonların tek sahibi; profil başına `SnapshotStateMap` (kadran 48, panel 300) — bir ikon gelince yalnız o satır bestelenir |
| `IconRequestQueue` | Öncelik kuyruğu: görünür → **fling iniş bölgesi** → komşu → arka plan; tekilleştirme, öncelik yükseltme, iptal |
| `IconLoader` | 4 çözücü iş parçacığı + **olay güdümlü** birleşik yayın: iş kuyruğa girince tüm boş çözücüler yayınla uyarılır, 8 ms'lik pencere yalnızca gerçek iş varken çalışır |
| `IconDiskCache` | WebP disk önbelleği (`cacheDir/launcher-icons`), dosya adı paket + boyut + `lastUpdateTime`; 400 dosya / 8 MB |
| `IconRepository` | Bellek (24 MB LruCache) → disk → sistem sırası; profil duyarlı çözümleme |
| `FlingPredictor` | Hız → iniş satırı tahmini (≈1 ekran), tek yönlü `Tracker`, spekülatif iptal |

Panel ikonları, panel kapandıktan 10 s sonra hem store'dan hem LruCache'ten bırakılır (boşta bellek).

## 14. Veri, gizlilik, izinler

| Konu | Durum |
|---|---|
| Kalıcılık | Tek DataStore dosyası (ayarlar, favoriler, gizli, son, açılış sayaçları, dock, widget id'leri, onboarding, yörünge kuralı, sık kullanılan listesi uzunluğu) |
| Ağ erişimi | **Yok** — hiçbir izin, hiçbir istek, telemetri yok |
| `QUERY_ALL_PACKAGES` | **Beyan edilmedi** (Play politikası); dar `<queries>` + `LauncherApps` kullanılır |
| `SET_WALLPAPER` | Yalnız **debug** derlemesinde (test kancası); release APK'da yok |
| `BIND_APPWIDGET` | İstenmez; HOME rolü yeter |
| `REQUEST_DELETE_PACKAGES` | Yalnız uzun basış menüsündeki “Uygulamayı sil” için; normal izin, kurulumda verilir. Diyaloğu sistem gösterir, silmeyi kullanıcı onaylar (cihazda doğrulandı) |
| Kullanım verisi | İsteğe bağlı `UsageStats` (kullanıcı izin verirse); verilmezse launcher kendi kayıtlarıyla çalışır |
| Uygulama verisi silme | Yalnız kendi `cacheDir`'i; başka uygulamanın verisine dokunmaz |

## 15. Yapılmayanlar / bilinen sınırlar

* Hava durumu bilinçli olarak yok (sahte veri gösterilmez).
* `QUERY_ALL_PACKAGES` yok — yalnız launcher etkinliği olan uygulamalar listelenir.
* Klasör (folder) desteği yok; gruplama harf başlıklarıyla yapılır.
* İş profili bu cihazda bulunmadığı için iş profili ikonları **donanımda doğrulanmadı** (kod yolu korunuyor).
* 60 Hz davranışı ölçülmedi; tüm sayılar 120 Hz'de alındı.
* Hızlı fling'de ön yükleme penceresini aşan sıçramalar hâlâ bekleme yaratabilir; A–Z ile uzak atlama tahmin edilmiyor (p90 **184 ms**).
* Baseline profile (macrobenchmark modülü) eklenmedi — açılış 181 ms'de kaldı.
* **Parmakla dock sürükleme** otomasyonla yeniden doğrulanamadı (`adb input` tek kesintisiz bas-tut-sür-bırak akışı üretemiyor); uzun basma ve ayarlardan sıralama doğrulandı.
* **TalkBack seslendirmesi** dinlenmedi: semantik ağacı dökümde doğrulandı (etiket, rol, yinelenen düğümler kaldırıldı, 48 dp), odak sırası/telaffuz doğrulanmadı.
* **Widget'lar**: bu cihazda yapılandırılmış widget yok; widget kartı kurulmadı/geri yüklenmedi (önceki sürümde gerçek reboot ile doğrulanmıştı).
* TalkBack'in kendi çökmeleri (`Controller's expected state`) ORBIT'e ait değil.
* **Yörünge sırası kullanıma göre kendiliğinden değişmez** (sabit yuva kuralı): sıra yalnız yörüngeye giren/çıkan uygulamada değişir. Sıralamayı veriden yeniden üretmek için Ayarlar › Uygulamalar › **Yenile** ya da **Otomatik yerleşime dön** kullanılır.
* Yörüngeye **elle yuva sabitleme (pin)** henüz yok; sabitlik yalnız favoriler ve mevcut yuva sırası üzerinden sağlanır.

## 16. Belgeler

| Dosya | İçerik |
|---|---|
| `README.md` | Kurulum, ekran/etkileşim, dosya haritası, testler, sürüm notları |
| `FEATURES.md` | Bu katalog: ne var, ne yok |
| `ORBIT_LAUNCHER_V1_1_DELIVERY_REPORT.md` | V1.1 teslimat raporu ve sonraki geçişlerin özeti |
| `ORBIT_PERSONAL_USE_REPAIR_REPORT.md` | V1.2 onarım raporu (güvenlik, pil, cihaz testleri) |
| `ORBIT_PERSONAL_USE_FINAL_AUDIT.md` | V1.2.1 denetim raporu (doğrulama, 3 onarım, ölçümler, sınırlar) |
| `CHANGELOG.md` | Sürüm sürüm değişiklik listesi |
| `ORBIT_LAUNCHER_V1_1_PERFORMANCE_REPORT.md` | Performans geçişi (açılış, panel, boşta, bellek) |
| `ORBIT_LAUNCHER_WALLPAPER_HOME_FIX_REPORT.md` | Duvar kağıdı + varsayılan ana ekran düzeltmesi |
| `ORBIT_LAUNCHER_APP_PANEL_FLUIDITY_REPORT.md` | Panel akıcılığı (ikon hattı geçişi) |
| `ORBIT_LAUNCHER_ICON_MEMORY_OPTIMIZATION_REPORT.md` | İkon bellek + sert fling geçişi (bu sürümün son geçişi) |

## 17. Sürüm geçmişi

| Sürüm | Ne geldi |
|---|---|
| **1.0** | Orbit ana ekran, Niagara paneli, gerçek keşif/başlatma, favoriler, gizli, arama, Türkçe sıralama, A–Z, DataStore |
| **1.1** | Uyarlanabilir kadran + canlı önizleme, duvar kağıdı uyumlu 8 tema, dock (3–5), gerçek widget'lar, animasyon ayarları, 9 bölümlü ayarlar, akıllı yerleşim (`HYBRID` varsayılan), HOME rolü akışı, gerçek duvar kağıdı |
| **1.1 + geçişler** | Performans (açılış 285 ms, panel 112–118 fps, boşta 12 fps), duvar kağıdı/varsayılan ana ekran, panel akıcılığı (ikon hattı), ikon bellek + fling tahmini (boşta 127 MB, yer tutucu 0) |
| **1.2.1 (denetim)** | V1.2'nin bağımsız doğrulaması + 3 gerçek hata onarımı: boşta pil (%14 → %6 CPU, 8 fps), ikon çözücü yayını (t=2 s'de 91 → 185 ısınmış ikon), dock/ayar erişilebilirlik düğümleri (4 → 2). Doküman yanlışlıkları giderildi (8 ms döngü → olay güdümlü, 80/80 → 106/106). Test: 106/106 birim, lint 0 hata, gerçek reboot sonrası veri korunuyor |
| **Sonraki sürüm (hazırlanıyor)** | Panelde **Sık Kullanılan** sekmesi + uzunluk ayarı (6/12/18/24), "Son" listesinin son açılanı anında göstermesi (sistem verisi birleşimi), sonuçsuz aramada A-Z şeridi + harfe dokununca aramayı temizleyip atlama, A-Z harf renklerinin eşitlenmesi, **sabit yuva (sakin yörünge)** + Hibrit'te yeni açılan uygulama garantisi, "Ana ekranda ne gösterilsin" kartı (ayarların ilk kartı) + Uygulamalar'da **Durum** kartı, ayarlar UI düzeltmeleri (48 dp pill/çip, ortalanmış etiketler, hizalı hub satırları) ve sayfa geçiş animasyonları |
| **1.2 (onarım)** | Güvenlik sertleştirmesi (debug problar release’ten yok), favori veri kaybı giderildi (12+ favori), yuva sayısı 5–10 anında/kalıcı, gerçek açılış sayacı + Usage Access düzeltmesi, dock yarışı/sürükleme/a11y, tam aranabilir seçiciler (limit yok), API 26 koruması, canlı duvar kağıdı algısı, IconLoader boş döngüsü kaldırıldı (olay güdümlü), saat dakika bazlı, IconRepository eşzamanlılık + geçersiz kılma, atomik disk önbelleği, widget genişliği/anahtarları, 48 dp dokunma hedefleri. Test: 106/106 birim, cihazda uçtan uca doğrulandı |
