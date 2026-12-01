# ORBIT Launcher — Sorunlar, Çözümler ve Bırakılanlar

Bu belge, `docs/review/reviewed.md` dış incelemesinin kaynak kodla doğrulanması sonucunda **düzeltilen** bulguları, **yanlış pozitif** çıkanları ve bilinçli olarak **düzeltilmeyen** konuları tek yerde toplar. Kapsam sürüm **1.2.1** (versionCode 4) ve `dev.orbit.launcher` paketidir.

- İnceleme kaynağı: `docs/review/reviewed.md`
- Doğrulama: JVM birim testleri + `assembleDebug` / `assembleRelease` + fiziksel **Samsung Galaxy S22 (SM-S901E, Android 16 / One UI 8.0)**
- İlke: yalnızca kodla doğrulanabilen ve gerçekten kırık olan bulgular düzeltildi; davranışı/semantiği değiştiren veya spekülatif öneriler bırakıldı.

---

## 1. Düzeltilen sorunlar

### 1.1 ProbeReceiver yetkilendirmesi — Yüksek (yalnızca debug)

**Sorun:** `onReceive` içinde `Binder.getCallingUid()` kullanılıyordu. Broadcast asenkron teslim edildiği için bu çağrı gönderenin değil uygulamanın kendi UID'sini döndürür; kontrol fiilen devre dışıydı. Debug APK kurulu cihazda herhangi bir uygulama `dev.orbit.PROBE` göndererek duvar kağıdı/görünüm probe'larını tetikleyebilirdi.

**Çözüm:**
- `src/debug/AndroidManifest.xml` içindeki receiver'a `android:permission="android.permission.DUMP"` eklendi. Yetki, platform tarafından **gönderen UID'sine** uygulanır; receiver'a ulaşmadan reddedilir.
- API 34+ için `getSentFromUid()` tabanlı savunma eklendi; `-1` (kimlik paylaşılmamış), shell (2000), root (0) ve kendi UID'si kabul edilir, diğerleri loglanıp reddedilir.
- Release manifestinde receiver `tools:node="remove"` ile zaten yok; R8/debug ayrımı korundu.

**Cihaz kanıtı (S22):**
- Pozitif: shell (uid 2000) → `OrbitProbe: recompose probe reset`.
- Negatif: `com.qrstudio.app.debug` (uid 10534) → `SKIPPED ... Permission Denial ... requires android.permission.DUMP`; receiver'a ulaşmadı.
- `dumpsys` receiver kaydı: `permission=android.permission.DUMP`, `exported=true`.

### 1.2 Dock'ta kaldırılan uygulamaların yetim anahtarları — Orta

**Sorun:** Kaldırılan bir uygulama `dockApps` içinde kalıyor, 5 slotluk dock'un bir slotunu kalıcı olarak tüketiyordu. `dockApps` yalnızca kullanıcı işlemleriyle güncelleniyordu.

**Çözüm:**
- `registerPackageChanges` artık `onRemoved(packageName, user)` de geri çağırıyor; ViewModel yalnızca o paketin dock anahtarlarını siliyor.
- Açılışta ve ayarlar yeniden yüklendiğinde `pruneStaleDockKeys(apps)` çalışıyor; `LauncherAppsRepository.uninstalledKeys`, `getApplicationInfo` yalnızca `NameNotFoundException` verdiğinde anahtarı "ölü" sayıyor.
- Devre dışı uygulamalar, erişilemeyen profiller ve geçici olarak bağlı olmayan hacimler **korunuyor** (yanlış silme yok).
- DataStore yazımı `removeDockApps(keys)` ile hedefli; eşzamanlı ayar düzenlemeleri ezilmiyor.

**Test:** `PrefsCodecTest."uninstalling a package drops only its own dock keys"` — `com.example/...` ve `com.examples/...` ile `#10` profili ayrımı doğrulanıyor.

### 1.3 UsageStats taramasında eski olayların tutulması — Orta

**Sorun:** Tek sorguda `MAX_EVENTS` sınırına ulaşıldığında en **eski** olaylar tutuluyor, son günlerin verisi kayboluyordu; sıralama bayatlıyordu.

**Çözüm:**
- En yeniden eskiye 7 günlük parçalar hâlinde, en fazla 5 sorgu.
- Global `MAX_EVENTS = 20_000`; bütçe dolarsa **en yeni** olaylar korunur.
- Parça sınırındaki çift sayım `timeStamp >= chunkEnd` kontrolüyle engellenir.
- Debug'da `OrbitUsage: usage <gün>d: <paket> packages, <olay> events scanned` logu.

**Cihaz kanıtı (S22):** `usage event budget (20000) exhausted; kept the newest events` + `usage 30d: 52 packages, 20000 events scanned`. Bu cihazda bütçe gerçekten doldu; düzeltme sahadaki veriyi doğrudan etkiliyor.

### 1.4 IconStore FIFO tahliyesi ve görünür ikon kaybı — Düşük/Orta

**Sorun:** Yeniden yayınlanan anahtar sıranın sonuna taşınmıyordu (FIFO) ve görünür orbit/dock anahtarlarını koruyan bir pin yoktu. HOME profili bugün yalnızca orbit ve dock tarafından kullanıldığı için 48 sınırına pratikte yaklaşılmıyordu; ancak politika ileride HOME anahtar sayısı artarsa görünür ikonları kaybedebilecek kadar kırılgandı.

**Çözüm:**
- `putRecentlyUsed`: mevcut anahtar `order` içinden çıkarılıp sona ekleniyor (gerçek LRU).
- Orbit ve dock anahtarları `pinHome(keys)` ile sabitleniyor; `trim` pinli anahtarları atlamıyor.
- `remove` pin işaretini de temizliyor; `retainOnly` pin kümesini buduyor.
- `IconStore` KDoc'u düzeltildi: `SnapshotStateMap` okuma takibi **harita bazında**, anahtar bazında değil.

**Test:** `IconStoreTest` — pinli ikon 60 yayına rağmen hayatta kalıyor; yeniden yayın sırayı tazeliyor; `remove` pin'i düşürüyor.

### 1.5 IconDiskCache geçici dosya çakışması — Düşük/Orta

**Sorun:** Sabit `.tmp` adı, paralel worker yazmalarında çakışabiliyor; yarım/eski geçici dosya kalabiliyordu.

**Çözüm:**
- Her yazmada `File.createTempFile("${file.name}.", TMP_SUFFIX, dir)` ile benzersiz ad.
- `prune` yalnızca 1 saatten eski `.tmp` dosyalarını siliyor.
- Yazma sonrası doğrulama decode'u korundu (bozuk dosya önbelleğe terfi etmiyor).

**Cihaz kanıtı (S22):** Önbellek silinip soğuk açılış + yoğun panel kaydırması sonrası **239 WebP**, **0 `.tmp`**; ikinci açılışta `disk hits=239/239 (%100)`.

### 1.6 Çift `widgetHost.startListening()` — Düşük

**Sorun:** Hem `ViewModel.init` hem `MainActivity.onStart` dinlemeyi başlatıyordu.

**Çözüm:** ViewModel'den kaldırıldı; dinleme yalnızca activity yaşam döngüsünde (`onStart`/`onStop`). Cihazda HOME→ORBIT dönüşünde tek `startListening` kaydı ve çökme yok.

---

## 2. Yanlış pozitifler / değişiklik gerektirmeyenler

- **Widget `ACTION_APPWIDGET_BIND` / `RESULT_CANCELED` / `releaseOrphans`:** Akış doğru; iptal edilen id siliniyor, yetimler ayar yüklendikten sonra serbest bırakılıyor.
- **Duvar kağıdı API 26 izolasyonu:** `Api27` ayrımı ve `SDK_INT` kapıları doğru; canlı duvar kağıdı algısı da doğru.
- **`IconStore`'un eylem sayfası/ayarlarda kullanıldığı iddiası:** HOME profili yalnızca orbit ve dock tarafından kullanılıyor.
- **Panel trim işinin iptal edilmediği iddiası:** `onPanelVisibilityChanged` içinde `idleTrimJob?.cancel()` var.
- **`SnapshotStateMap` okuma izolasyonu:** Harita bazında izleme doğru; yazımlar ana thread'de batch'leniyor. Anahtar bazlı haritalara geçmek gereksiz karmaşıklık olurdu.
- **`PrefsCodec` ayırıcı enjeksiyonu:** Anahtarlar `ComponentName` kaynaklı; `U+001F`/satır sonu pratikte mümkün değil. Katı `require` eski/bozuk veride çökmeye yol açabilir; toleranslı ayrıştırma korundu.
- **`FlingPredictor` bulgusu:** İncelemenin kendisi ilgili kodun kesitte olmadığını söylüyor; kaynakla doğrulanamadı.
- **`OrbitLayout` 180 dp taşması:** Matematiksel olarak doğru, ancak `OrbitLayoutTest` ile açıkça sabitlenmiş bilinçli okunabilirlik alt sınırı; değiştirilmedi.

---

## 3. Bırakılan sorunlar ve gerekçeleri

| Konu | Neden bırakıldı | Kalan risk |
|---|---|---|
| ViewModel monoliti / 25+ alanlı tek state | İşlevsel hata değil; 5 ViewModel'e bölmek geniş, yüksek regresyon riskli refactor | Büyük state kopyaları ve test edilebilirlik sınırı sürüyor |
| `UsageStats` dönem penceresi ile ömür boyu `launchCounts` uyumsuzluğu (`maxOf`) | Sıralama semantiği/ürün kararı; mevcut davranış korunmalı | Aylardır açılmayan uygulama eski sayacıyla yüksek kalabilir |
| `ACTIVITY_RESUMED`'ın her activity için sayılması | Oturum/tekilleştirme mantığı gerektirir; kapsam dışı | Kullanım sıklaması gerçek "açılış"tan yüksek olabilir |
| `launchCounts` / `hidden` sınırsız büyümesi | Yeniden kurulumda tercihleri geri getirme amacına hizmet ediyor | Anahtar sayısı uygulama sayısıyla sınırlı; kabul edilebilir |
| `PrefsCodec` kaçış/sertleştirme | Mevcut anahtarlarda sömürülebilir değil; katı doğrulama veri kaybı/çökme riski | Gelecekte serbest metin anahtar eklenirse gözden geçirilmeli |
| `IconDiskCache` doğrulama decode'unun kaldırılması | Bozuk dosyanın önbelleğe terfi etmesini engelliyor | Küçük ek CPU maliyeti |
| `IconLoader` 2 sn uyanma | Ölçülebilir pil sorunu gösterilmedi | Düşük öncelikli optimizasyon |
| Düşük RAM ölçekleme, dokunma hedefi boyutları, katlanabilir yoğunluk önbelleği | Cihaz ölçümü/tasarım kararı gerektiriyor | Düşük RAM'li cihazlarda ağır yük |
| Paket durup launch activity'si yeniden adlandırılırsa dock anahtarı | Kullanıcı tercihini silmemek için muhafazakâr davranılıyor | Nadir yetim anahtar |

---

## 4. Doğrulama özeti

- `:app:testDebugUnitTest`: **110 test, 0 hata, 0 atlama**.
- `:app:assembleDebug` ve `:app:assembleRelease`: **BUILD SUCCESSFUL** (R8 + lintVital dahil).
- Release APK: `SET_WALLPAPER` yok, `ProbeReceiver` yok (manifest + dex). Debug APK: receiver `permission=android.permission.DUMP`.
- S22 (Android 16 / One UI 8.0): debug soğuk açılış 698 ms, release 188 ms; panel kaydırmada `FATAL`/`ANR`/R8 hatası yok; probe pozitif/negatif testleri geçti; önbellek 239 WebP / 0 `.tmp`; `home=8` panel kaydırması boyunca korundu.
- Test sonrası `GET_USAGE_STATS` `default` değerine, HOME rolü değişmeden (`bitpit.launcher`) bırakıldı; cihazda **release** APK kurulu kaldı.

---

## 5. Kalan riskler (özet)

1. 30 günlük usage verisi 20.000 olayı aşarsa daha eski olaylar sıralamaya girmez (en yeniler korunur).
2. Dock temizliği yalnızca erişilebilir profillerde "kesin yok" denilen paketleri siler; activity yeniden adlandırma senaryosu açık kalır.
3. `SnapshotStateMap` yayını haritayı okuyan tüm tile'ları geçersiz kılar; batch'leme bunu pratikte sınırlar.
4. Release imzası debug keystore (`perf`); yalnızca kişisel/yan yükleme kullanımına uygundur.
5. Debug probe'ları shell'in `DUMP` iznine bağlıdır; kısıtlı OEM kabuklarında debug araçları etkilenebilir (release etkilenmez).