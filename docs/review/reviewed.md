### 1. Mimari — ViewModel monolitliği (Kesit 3, 11–12, 14)

Tek `StateFlow<LauncherUiState>` yaklaşımı kişisel ölçekli bir uygulama için başlangıçta pratik olsa da, mevcut haliyle hem gereksiz yayılım hem de yüksek bağımlılık maliyeti üretiyor:

* **Recomposition maliyeti:** `MainActivity` root seviyesinde `viewModel.uiState.collectAsStateWithLifecycle()` okuyor ve tüm `LauncherUiState` nesnesini `OrbitRoot`'a aktarıyor (Kesit 3). `query`, `message` veya `lastArrangement` gibi tek bir alan değiştiğinde 25+ alanlı veri sınıfı yeniden kopyalanıyor; üstelik `recomputeOrbit` sonunda `persistArrangement` DataStore'a yazdığında `settings` akışı tekrar tetiklenip yeni bir `_state.update` üretiyor (Kesit 12–13). İkonların `IconStore`'a (Kesit 11, 17) ve sürükleme ilerlemesinin `OrbitPanelState`'e (Kesit 34) ayrılması en sıcak yolları korumuş; ancak `OrbitRoot` ve alt ekranların kodları **bu kesitte görünmüyor**, bu nedenle alt composable'ların fiilen ne kadar skip edildiği doğrulanamıyor.
* **Test edilebilirlik:** Saf domain mantığı (`OrbitRanker`, `OrbitLayout`, `PrefsCodec`, `IconRequestQueue`, `FlingPredictor`) iyi ayrıştırılmış. Buna karşılık `LauncherViewModel` bir `AndroidViewModel` ve içinde `RoleManager`, `WallpaperManager` ve somut repository örnekleriyle doğrudan çalışıyor (Kesit 12, 15); bu yapı ViewModel orkestrasyonunu JVM birim testlerine kapatıyor.
* **Yaşam döngüsü:** `widgetHost.startListening()` hem `ViewModel.init`'te (Kesit 12) hem `MainActivity.onStart()`'ta (Kesit 3) çağrılıyor; `onCleared` içinde ise 6 farklı kaynağın temizliği tek metodda toplanmış (Kesit 14).
* **Öneri:** 5 ayrı ViewModel'e bölmek yerine, `LauncherUiState`'i değişim sıklığına göre alt akışlara ayırmak (ör. `HomeState`, `PanelSearchState`, `SettingsState`) ve wallpaper/widget/rol koordinasyonunu ayrı yardımcı sınıflara taşımak en dengeli çözümdür.



---

### 2. Performans — IconStore ve eviction politikası (Kesit 16–18)

* **`SnapshotStateMap` yaklaşımı:** `IconStore` sınıfının alan tanımları (`home`, `panel`) ve `trim()` gövdesi **bu kesitte görünmüyor** (Kesit 17 satır 1–35 eksik). Eğer `SnapshotStateMap<String, ImageBitmap>` kullanılıyorsa önemli bir Compose nüansı vardır: `SnapshotStateMap` okuma takibini key bazlı değil, harita seviyesinde yapar; haritaya herhangi bir ikon eklendiğinde haritayı okuyan tüm aktif tile scope'ları yeniden okuma (recomposition) tetikler (ancak ikon parametresi ayrı bir composable'a geçiriliyorsa alt çizim skip edilebilir). Gerçek key-bazlı izolasyon için `Map<String, MutableState<ImageBitmap?>>` daha etkilidir. Yazımların `flushLoop` üzerinden ana thread'de batch edilmesi (Kesit 18) ise thread-safety açısından doğrudur.
* **Eviction ve pencere kaybı riski:** Kesit 17'deki `if (home.put(appKey, icon) == null) homeOrder.addLast(appKey)` kodu **LRU değil, FIFO** (ilk giren ilk çıkar) sırası uyguluyor. `MAX_HOME = 48` küçük görünebilir, fakat `IconProfile.HOME` yalnızca Orbit (≤10) ve Dock (≤5) için değil, eylem sayfası ve ayar önizlemeleri için de kullanılıyor (Kesit 16). Kullanıcı zamanla 48'den fazla farklı uygulamanın eylem sayfasını açarsa, en önce eklenen **Orbit ve Dock ikonları FIFO yüzünden bellekten atılabilir**. `MAX_PANEL = 300` ise 300'den fazla uygulaması olan cihazlarda uzun kaydırma sonrası üstteki ikonları düşürür (diskten yeniden yükleme gerekir). Ayrıca bilinen sorunlarda belirtilen `onPanelVisibilityChanged` trim gecikmesinin iptal edilmemesi de açık panelde gereksiz boşaltma riski taşır (ilgili kod **bu kesitte görünmüyor**).



---

### 3. Güvenlik — ProbeReceiver (Kesit 2, 26–27)

Release katmanındaki koruma güçlü, ancak debug derlemesindeki UID kontrolü **bozuk ve atlatılabilir** durumdadır:

* **Kritik bulgu (`Binder.getCallingUid()`):** Kesit 27'de `onReceive` içinde `Binder.getCallingUid()` ile gönderenin UID'si kontrol ediliyor. Android'de `BroadcastReceiver.onReceive()` normal bir senkron Binder çağrısı içinde değil, ana thread handler'ı üzerinden asenkron çalışır; bu nedenle `Binder.getCallingUid()` broadcast'i gönderen uygulamanın UID'sini değil, **uygulamanın kendi UID'sini (`Process.myUid()`)** döndürür. Sonuç olarak `callingUid != Process.myUid()` koşulu üçüncü parti uygulamalar tarafından gönderilen `dev.orbit.PROBE` intent'lerinde bile `false` olur ve koruma tamamen devre dışı kalır.
* **Etki:** Debug APK kurulu bir cihazda herhangi bir uygulama `w_dim`/`w_tint` görünüm ayarlarını değiştirebilir, `clear_wallpaper` veya `set_wallpaper` çağırabilir (`validateWallpaperPath` metodunun gövdesi **bu kesitte görünmüyor**).
* **Release izolasyonu:** Ana manifestteki `tools:node="remove"` (Kesit 2), `src/debug` ayrımı (Kesit 26) ve R8 dead-code elimination (Kesit 29) release APK için doğru bir savunmadır.
* **Öneri:** Debug derlemesinde `exported=true` yerine API 34+ üzerinde `getSentFromUid()` kullanılmalı veya yalnızca `signature` seviyesinde bir izinle korunmalıdır.



---

### 4. Doğruluk — UsageStats ve `mergeUsage` (Kesit 8, 10, 13, 22)

* **`UsageStats` zorunluluğu:** Bildirimlerden, Son Uygulamalar'dan, widget'lardan veya deep-link'lerden açılan uygulamalar `LauncherViewModel.launchApp` yolundan geçmez (Kesit 14). Sistem genelinde gerçek kullanım sıralaması için `UsageStats` gereklidir; iznin isteğe bağlı tutulup reddedildiğinde kendi geçmişine düşülmesi (Kesit 10) doğru bir tasarımdır.
* **`mergeUsage` ve `maxOf` etkisi:** `maxOf` toplama yapmadığı için klasik anlamda çift sayım yapmaz, ancak **üç somut çarpıklık** üretir:
1. **Zaman penceresi uyumsuzluğu:** `UsageStatsRepository.signalsByPackage(periodDays)` yalnızca son 7 veya 30 günü sayar (Kesit 10). Oysa `launchCounts` (Kesit 8) ömür boyu kümülatif bir sayaçtır ve zamanla azalmaz (Kesit 22 satır 197–200'de `launches = launchCounts[entry.key] ?: 1` görünüyor). Aylar önce çok açılmış ama son 30 günde kullanılmamış bir uygulama, `maxOf` nedeniyle yüksek eski sayacını koruyarak dönem filtresini etkisizleştirir.
2. **Olay şişmesi:** `UsageStatsRepository` (Kesit 10) `ACTIVITY_RESUMED` olaylarını sayıyor. Tek bir oturumda uygulama içinde birden fazla ekrana geçilmesi birden fazla `ACTIVITY_RESUMED` ürettiği için sistem sayacı gerçek açılış sayısından yüksek çıkar.
3. **Kırpılma ve paket paylaşımı:** `MAX_EVENTS = 20_000` (Kesit 10) kronolojik taramada 30 günlük yoğun kullanımda erken dolup en güncel günleri dışarıda bırakabilir. Ayrıca `mergeUsage` paket bazlı sinyali aynı paketteki tüm launcher activity'lere aynen kopyalar (Kesit 13).





---

### 5. Algoritma — FlingPredictor (Kesit 20)

`TAIL_MS`, `MAX_TRAVEL_ROWS`, `LANDING_WINDOW` ve `MIN_ROWS_PER_MS` sabitlerinin tanımlandığı satırlar **bu kesitte görünmüyor**; değerlendirme Kesit 20'deki formül ve soru metnindeki değerlere dayanmaktadır:

* **Sabitlerin genelleştirilebilirliği:** `(rowsPerMs * TAIL_MS).roundToInt()` doğrusal bir yaklaşıklıktır; Android'in `splineBasedDecay` fiziği ise yüksek hızda daha uzun süre sönümlenir ve ekran yoğunluğu/satır yüksekliğinden etkilenir. `LANDING_WINDOW = 6` (±6 satır, 13 satırlık pencere) standart telefonlarda bu doğrusal hata payını yumuşatır; ancak küçük ekranlarda gereğinden fazla prefetch yapar, büyük/katlanabilir ekranlarda ise görünür alanın tamamını kapsayamayabilir. Pencereyi `last - first + 1` (görünür satır sayısı) ile ölçeklemek daha genellenebilirdir. `MAX_TRAVEL_ROWS = 90` ise 300+ uygulamalı cihazlarda sert kaydırmalarda kısa kalabilir.
* **Monotonluk kuralı ve yön değişimi:** `if (direction != 0 && sampleDirection != direction) reset()` satırı aktif yön tersine döndüğünde eski `landing` değerini sıfırlıyor — bu kısım doğru. Ancak bir kenar durum var: hız `MIN_ROWS_PER_MS` altına düştüğünde (`travel == 0`), `sampleDirection` `else -> direction` dalıyla **eski yönü korur**. Kullanıcı hızlı bir fling'i parmağıyla yakalayıp çok yavaş ters yöne çektiğinde, `scrolling == true` kaldığı sürece `maxOf(landing, predicted)` eski uzak hedefi tutmaya ve gereksiz prefetch yapmaya devam eder.



---

### 6. Kod kalitesi — PrefsCodec (Kesit 8–9)

* **Mevcut kullanım için güvenli:** `AppEntry.key`, `"${component.packageName}/${component.className}#$serial"` biçiminde üretiliyor (Kesit 9). Android'de paket ve sınıf adları Java tanımlayıcı kurallarına (`[A-Za-z0-9_.$]`), `serial` ise tam sayıya bağlı olduğundan geçerli bir `ComponentName` içinde `U+001F`, `\t` veya `\n` bulunmaz. Bu nedenle mevcut anahtar formatında veri kaybı riski pratikte yoktur.
* **Savunmacı tasarım eksikliği:** `PrefsCodec` genel amaçlı bir codec görünümünde olmasına karşın kaçış (escaping) veya ayırıcı doğrulaması içermez (Kesit 8). Gelecekte aynı codec'e uygulama etiketi (`label`) veya kullanıcı metni geçirilirse satırlar sessizce düşer (`mapNotNull`). Basit bir `require` veya karakter temizliği eklemek bu riski sıfırlar.



---

### 7. Güvenlik ve dayanıklılık — IconDiskCache (Kesit 24)

* **Çökme koruması:** `*.tmp` dosyasına yazıp `renameTo` ile taşıma yaklaşımı normal uygulama çökmesinde (process kill) yarım kalmış dosyayı önler. Ancak `OutputStream` kapatılırken `fd.sync()` yapılmadığı için ani güç kaybında 0 byte dosya riski teorik olarak kalır (önbellek olduğu için kritik veri kaybı sayılmaz).
* **Eşzamanlılık (concurrency) riski:** `IconLoader` 4 worker ile çalışıyor; buna karşılık `IconDiskCache.write()` sabit bir geçici dosya adı (`file.name + ".tmp"`) kullanıyor ve dosya bazlı kilitleme yapmıyor (Kesit 24). Aynı `(key, sizePx, stamp)` için iki yazma çakışırsa biri dosyayı yazarken diğeri `decodeFile`/`renameTo` yapıp yarış durumuna girebilir. Geçici dosya adına benzersiz bir ek (ör. thread/sayaç) koymak gerekir.
* **OEM `renameTo` davranışı:** Android'in dahili `cacheDir` dizini (ext4/f2fs) üzerinde aynı dizin içi `renameTo` atomik üzerine yazma yapar. `if (!tmp.renameTo(file)) { file.delete(); check(tmp.renameTo(file)) }` fallback'i yalnızca bu atomik taşıma başarısız olursa devreye girer; o dar pencerede çökme olursa en fazla eski önbellek kaydı silinir ve bir sonraki açılışta yeniden üretilir.
* **Ek gözlem:** Her `write` içinde `BitmapFactory.decodeFile(tmp)` çalıştırmak disk yazma maliyetini ciddi artırır; `read()` zaten bozuk dosyayı `runCatching` ile yutup `null` döndürdüğü için bu doğrulama gereksiz I/O/CPU yükü oluşturuyor. Ayrıca `prune()` çağrı noktası **bu kesitte görünmüyor**.



---

### 8. Performans — IconLoader uyandırma ve timeout (Kesit 18)

* **Sayaçla uyandırma:** `val seen = enqueued.value` okuması `queue.take()` çağrısından önce yapıldığı için, `take()` boş döndükten hemen sonra başka bir thread yeni iş ekleyip sayacı artırsa bile `enqueued.first { it != seen }` anında uyanır (Kesit 18). Bu generation-counter deseni kayıp uyandırmayı (lost wake-up) doğru biçimde önler. (`enqueued` artış kodu ve `publishSignal` kanalının `CONFLATED` olup olmadığı **bu kesitte görünmüyor**; `publishSignal` conflated değilse `trySend` düşme riski doğar.)
* **`WAKEUP_TIMEOUT_MS = 2000` değerlendirmesi:** Hata emniyeti olarak güvenlidir, ancak **pil ve boşta CPU tüketimi açısından gereksiz maliyetlidir**. Launcher ana ekranda hareketsiz beklerken 4 worker + 1 `flushLoop` olmak üzere 5 coroutine her 2 saniyede bir uyanıp kilit alıp (`synchronized`) boş kuyruk kontrolü yapar. Generation-counter zaten kayıp sinyali önlediği için bu süreyi çok daha yukarı çekmek (ör. 30–60 sn) veya tamamen olay-güdümlü beklemeye geçmek daha doğrudur.



---

### 9. Widget — onay akışı ve yetim temizliği (Kesit 21)

* **Kod kesiti eksikliği ve çelişki:** `bindAppWidgetIdIfAllowed` çağrısı, sistem onay diyaloğu (`ACTION_APPWIDGET_BIND`) ve `RESULT_CANCELED` işleme kodu **Kesit 21'de görünmüyor**. Buna karşılık `06_BILINEN_SORUNLAR.md` madde 5'te `bindAppWidgetIdIfAllowed` `false` döndüğünde onay diyaloğu açılmak yerine "ORBIT varsayılan ana ekran olmalı" mesajı verildiği belirtiliyor. Eğer durum buysa, Android'in standart `ACTION_APPWIDGET_BIND` onay akışı uygulanmamış demektir; o akış eklendiğinde uygulama HOME rolüne sahip değilken de kullanıcı onayıyla widget bağlayabilir.
* **`RESULT_CANCELED` ve `releaseOrphans`:** Android widget sözleşmesinde yapılandırma aktivitesi `RESULT_CANCELED` döndürürse kullanıcı eklemeyi iptal etmiş sayılır ve o id'nin `deleteAppWidgetId` ile silinmesi gerekir; id'yi koruyup DataStore'a yazmak yapılandırılmamış/bozuk widget bırakır. Üstelik `releaseOrphans(keep)` (Kesit 21) yalnızca `keep` (DataStore'daki `widgetIds`) listesinde **olmayan** id'leri temizler; dolayısıyla `RESULT_CANCELED` sonrası korunan ve kalıcılaştırılan bir id yetim sayılmaz ve **birikmeye devam eder**. Çökme nedeniyle DataStore'a yazılamayan gerçek yetimler için ise `releaseOrphans` (ayarlar yüklendikten sonra çalıştığı sürece, Kesit 12) doğru çalışır.



---

### 10. Kalıcılık — Yetim DataStore anahtarları (Kesit 5–6, 11)

Bu durum tamamen siyah-beyaz değil; alan bazında farklı etkileri var:

* **Bilinçli tercih sayılabilecek alanlar:** `favorites`, `hidden` ve `launchCounts` içinde kaldırılmış bir uygulamanın anahtarının kalması, uygulama yeniden yüklendiğinde kullanıcı tercihlerinin geri gelmesini sağlar; `OrbitRanker` zaten yalnızca `apps` listesinde mevcut uygulamalarla kesişim alır (Kesit 22).
* **Teknik borç / somut hata riski taşıyan alanlar:**
* **`dockApps`:** Kesit 5'te `dockAppsResolved(limit) = dockApps.take(limit)` (`DOCK_MAX_SLOTS = 5`) görülüyor. Eğer kaldırılmış uygulamalar `dockApps` listesinin başında yetim kalırsa ve `refreshDock` filtrelemeyi `take(5)` sonrasında yapıyorsa, görünür dock yuvaları eksilir ve kullanıcı yeni uygulama eklerken 5'li limite erken takılır (`refreshDock` gövdesi **bu kesitte görünmüyor**).
* **Sınırsız birikme:** `launch_counts_v1` ve `hidden_v1` uzun vadede kaldırılan tüm uygulamaları tek DataStore dosyasında büyütür.


* **Öneri:** `EXTRA_REPLACING == false` ile gerçek kaldırma algılandığında en azından `dockApps` ve `lastArrangement` temizlenmeli; `launchCounts` için de periyodik temizlik/üst sınır düşünülmelidir.



---

### 11. Duvar kağıdı — API 26 izolasyonu ve canlı duvar kağıdı algısı (Kesit 15, 23, 28)

* **`Api27` izolasyonu:** API 27+ tiplerini (`WallpaperColors`, `OnColorsChangedListener`) `private object Api27` içine izole edip yalnızca `Build.VERSION.SDK_INT >= Build.VERSION_CODES.O_MR1` kontrolü ardından çağırmak (Kesit 23), ART/Dalvik sınıf doğrulama hatalarını (`VerifyError`/`NoClassDefFoundError`) önleyen standart ve yeterli desendir. (`WallpaperPaletteProvider.observe()` gövdesi **bu kesitte görünmüyor**; orada da aynı `SDK_INT` kapısının bulunması şarttır.)
* **Canlı duvar kağıdı algısı:** `FLAG_SHOW_WALLPAPER` (Kesit 3, 28) + `manager.wallpaperInfo != null || manager.getWallpaperId(FLAG_SYSTEM) >= 0` kontrolü (Kesit 15) statik ve canlı duvar kağıtlarını ayırmak için doğru yöntemdir. Ancak iki pratik sınır vardır:
1. Kısıtlı profillerde veya bazı OEM'lerde `WallpaperManager` sorgusu `SecurityException` fırlatırsa `runCatching` bunu yutup `false` döndürür; uygulama çökmez ama geçerli duvar kağıdının üstüne opak fallback gradient çizer.
2. Bazı OEM canlı/video duvar kağıtları `OnColorsChangedListener` tetiklemez; `ACTION_WALLPAPER_CHANGED` receiver'ı (Kesit 12, 15) bunu telafi etmeye çalışır, ancak bu broadcast deprecated olduğundan her Android 14–15 OEM'inde garanti edilmez.





---

### 12. Genelleme — Cihaz yanlılığı (Kesit 2, 16–17, 24, 30)

S20 FE (480 dpi, orta-üst RAM, tek düz ekran) varsayımlarına dayanan sabitler farklı form faktörlerinde şu somut riskleri taşır:

* **`OrbitLayout` (Kesit 30):**
* **Taşma hatası:** `diameter = (ceiling * c.diameterScale).coerceAtMost(ceiling).coerceIn(MIN_DIAMETER_DP, MAX_DIAMETER_DP)` sıralamasında `coerceIn` en sonda yer alıyor (`MIN_DIAMETER_DP` değeri **bu kesitte görünmüyor**). Küçük ekran, yatay mod veya bölünmüş ekranda `ceiling < MIN_DIAMETER_DP` olduğunda `coerceIn` tavanı delerek kadranı ekrandan taşırır; `.coerceAtMost(ceiling)` en sona alınmalıdır. Ayrıca `safeHeight * 1.02f` dar dikey alanlarda %2 taşma payı bırakır.
* **Dokunma hedefi:** Kiriş hesabı çakışmayı önlüyor ancak `MIN_ICON_EDGE_DP = 30f` ve `MIN_CENTER_EDGE_DP = 44f` değerleri küçük ekranlarda 48 dp erişilebilirlik hedefinin altına düşebilir (dokunma alanının UI'da genişletilip genişletilmediği **bu kesitte görünmüyor**).


* **Düşük RAM cihazlar (2–4 GB):** `IconStore` için sabit `MAX_PANEL = 300` + `MAX_HOME = 48` (Kesit 17) ve `IconRepository` için sabit 24 MB `LruCache` (`03_VERI_MODELI.md`) bellek sınıfına göre ölçeklenmiyor. Aynı şekilde 4 sabit decode worker, 4 çekirdekli düşük segment cihazlarda UI thread ile çekirdek çekişmesi yaratabilir; `ActivityManager.isLowRamDevice` / `memoryClass` ve `availableProcessors()` bazlı dinamik sınırlar gerekir.
* **Katlanabilir cihazlar:** `MainActivity` `screenSize|screenLayout|smallestScreenSize` yapılandırma değişikliklerini kendisi yönetiyor (Kesit 2), bu sayede `OrbitLayout.compute` yeni boyutla akıcı yeniden hesaplanır. Ancak katlanabilir ekran açılıp kapandığında `density` değişirse `IconStore` anahtarları yoğunluğu içermediği için (Kesit 17) eski yoğunlukta decode edilmiş bitmap'ler önbellekte kalmaya devam eder.