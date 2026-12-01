# Akışlar — ORBIT Launcher

İstemci-sunucu API'si yok; tüm "uçlar" Android denetleyici/OS etkileşimleridir.

## 1. Kimlik doğrulama ve yetki (uygulama içi "auth")

Kullanıcı kimliği yoktur. Yetki üç katmanlıdır:

| Alan | Mekanizma | Kesit |
|---|---|---|
| HOME rolü | `RoleManager.ROLE_HOME`, kullanıcı onayı zorunlu | 12 |
| Kullanım erişimi | `PACKAGE_USAGE_STATS` + `AppOpsManager.MODE_ALLOWED` kontrolü | 10 |
| Widget bağlama | `AppWidgetManager.bindAppWidgetIdIfAllowed` (HOME rolü yeterli) | 18 |
| Debug tanılama | `ProbeReceiver`: UID 2000 (shell)/0 (root)/kendi UID yalnızca + `BuildConfig.DEBUG` | 25 |

## 2. Ana akışlar

### 2.1 İlk açılış ve HOME rolü

`MainActivity.onCreate` → ViewModel `init` (DataStore Flow'ları, wallpaper listener, package
callback, `refreshApps`, `refreshHomeRole`, `refreshWallpaper`). Varsayılan değilse ilk açılış
kartı görünür; `homeRoleRequestIntent()` sistem onayını açar, kullanıcı kabul etmese de uygulama
çalışmaya devam eder.

### 2.2 Uygulama keşfi ve açma

`LauncherAppsRepository.loadInstalledApps`: launchable profiller üzerinden `getActivityList`
çağrılır; anahtar `paket/sınıf#serial` ile yazılır. Açma `launchApp → repository.launch →
LauncherApps.startMainActivity`; başarıda `recordLaunch` (recent + gerçek sayaç) yazılır,
hata `message` alanında gösterilir.

### 2.3 Panel, arama ve filtre

`OrbitRoot` → `AppPanel` listesi `AppListOrganizer.buildGroups` ile kurulur. Arama doluysa
filtre `HIDDEN` hariç `ALL`'a genişletilir; önce katı Türkçe eşleşme, boşsa katlanmış eşleşme
arama yapılır. A–Z indeksi `ALPHABET` üzerinden; boş/hatalar "Yeniden dene" ile gösterilir.

### 2.4 Yörünge sıralama

`recomputeOrbit` (yalnızca açık tetikleyicilerde): UsageStats önbelleği 5 dk ise yeniden
sorgulanmaz. Sistem sinyalleri `mergeUsage` ile ORBIT'in kendi geçmişi (`maxOf` ile
birleştirilir). `OrbitRanker.rank` favorileri sabitler, kalanları skorlar;
`applyPreviousArrangement` eski diziyi korur, yeni uygulama en sona eklenir. Sonuç
`last_arrangement_v1`'e yazılır.

### 2.5 İkon hattı

`IconLoader` 4 worker (varsayılan). `requestAll` görünür → iniş (destination) → komşu →
arka plan önceliği ve dedup yapar; sayaçla yayılan uyandırma (broadcast) ile kayıp sinyal
önlenir. `flushLoop` ana thread'de ~8 ms birleştirerek `IconStore.put` eder. Panel
kapanınca 10 sn sonra panel bitmap'leri serbest bırakılır.

### 2.6 Dock ve favoriler

Ekleme/çıkarma/sıralama DataStore transaction'ı içinde atomik okuma-değiştirme-yazma ile
çalışır. Dock en fazla 5 yuvadır; gizlenen uygulamalar dock'tan otomatik çıkar.

### 2.7 Widget'lar

`OrbitWidgetHost`: `allocateId → bind (bindAppWidgetIdIfAllowed) → persistWidgetId`.
Yapılandırma aktivitesi için sistem config akışı koşar; `RESULT_CANCELED` dönse bile
bağlanmış id korunur. Yeniden başlatmada `restoreWidgets` yetim id'leri serbest bırakır;
`MainActivity.onStart/onStop` ile `startListening/stopListening` koşar.

### 2.8 Duvar kağıdı ve tema

`WallpaperPaletteProvider.observe`: API 27+ `OnColorsChangedListener` ve
`getWallpaperColors`; API 26 cihazda sınıf hiç yüklenmez. `refreshWallpaper` canlı duvar
kağıdını `wallpaperInfo != null` ile algılar. Palet `OrbitPalettes.forMode` ile profil ise
duvar kağıdından, değilse hazır preset/custom accent ile üretilir. Pencere
`FLAG_SHOW_WALLPAPER` ile saydamdır.

## 3. Component etkileşim tablosu

| Bileşen | Tür | Tetikleyici | Amaç |
|---|---|---|---|
| `MainActivity` | Activity (HOME + LAUNCHER) | Sistem | Tek giriş, edge-to-edge, ViewModel + tema |
| `OrbitWidgetHost.host` | AppWidgetHost | Sistem | Widget host id 0x0B17, dinleme |
| `ProbeReceiver` | BroadcastReceiver (yalnız debug) | `am broadcast -a dev.orbit.PROBE ...` | Recompose ikon sayaçları + test duvar kağıdı |
| `ACTION_APPLICATION_DETAILS_SETTINGS` | Intent | Uzun basış | Uygulama bilgisi |
| `ACTION_USAGE_ACCESS_SETTINGS` / `ACTION_HOME_SETTINGS` | Intent | Ayarlar | Sistem izin ekranları |

## 4. Hata yönetimi yaklaşımı

- Çoğu sistem çağrısı `runCatching` + `Log.w` ile yutulur ve uygulama harf yer tutucu/boş
  durumla devam eder (ör. ikon decode, provider sorgusu).
- Açma hataları `LaunchOutcome.Failure` ile arayüze taşınır (kullanıcı mesajı).
- DataStore `IOException` → boş tercih, diğer hatalar yukarı taşınır.
- Widget bind hatası `false` + mesaj; id silinerek rebound engellenir.
- Sorgu boyutları sınırlarla korunur (`MAX_EVENTS 20_000`, `MAX_RECENT 24` vb.).

```mermaid
flowchart TB
    A[Kullanıcı etkileşimi] --> B[MainActivity]
    B --> C[LauncherViewModel StateFlow]
    C --> D[LauncherAppsRepository]
    C --> E[SettingsRepository DataStore]
    C --> F[OrbitRanker]
    C --> G[IconLoader]
    G --> H[IconRepository + DiskCache]
    C --> I[WidgetHost]
    C --> J[WallpaperPaletteProvider]
```
