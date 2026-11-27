# Mimari — ORBIT Launcher

## 1. Teknoloji yığını ve bağımlılıklar

| Katman | Teknoloji / sürüm | Not |
|---|---|---|
| Dil / JDK | Kotlin 2.0.21, Java 17 | `kotlinOptions.jvmTarget = "17"` |
| Android | minSdk 26, targetSdk/compileSdk 35 | `namespace/applicationId dev.orbit.launcher` |
| UI | Compose BOM 2024.12.01, Material 3, Activity Compose 1.9.3 | Tek aktivite |
| Yaşam döngüsü | Lifecycle ViewModel/runtime Compose 2.8.7 | `AndroidViewModel` + `StateFlow` |
| Kalıcılık | DataStore Preferences 1.0.0 | Tek dosya `orbit_settings` |
| Build | AGP 8.9.2, Gradle 8.14.3 | Release'te R8 + shrinkResources |
| Test | JUnit 4.13.2 (JVM birim testleri) | 106 test |

Ağ izinleri ve `QUERY_ALL_PACKAGES` yoktur; manifestte yalnızca `PACKAGE_USAGE_STATS`
(özel app-op) ve hedefli `<queries>` bulunur (Kesit 2).

## 2. Klasör yapısı

```text
app/src/main/java/dev/orbit/launcher/
  MainActivity.kt                 tek aktivite, edge-to-edge, ViewModel + tema
  data/
    AppEntry.kt                   uygulama modeli
    LauncherAppsRepository.kt     LauncherApps keşif + başlatma + paket callback
    OrbitSettings.kt              tercih modeli (tema, geometri, dock, animasyon, jest)
    SettingsRepository.kt         DataStore okuma/yazma + anahtarlar
    PrefsCodec.kt                 saf codec (liste/recent/launch sayacı)
    UsageStatsRepository.kt       isteğe bağlı UsageStats
    WallpaperPaletteProvider.kt   WallpaperColors → palet; API 27 izolasyonu
    WallpaperAppearance.kt        duvar kağıdı katman modeli
    IconProfile.kt / IconStore.kt / IconRequestQueue.kt / IconLoader.kt /
    IconRepository.kt / IconDiskCache.kt — ikon pipeline'ı
  domain/
    OrbitRanker.kt                akıllı yörünge sıralama
    OrbitLayout.kt                uyarlanabilir geometri
    OrbitPalettes.kt              8 tema modu + palet üretimi
    AppListOrganizer.kt           filtreleme, Türkçe gruplama, A–Z indeksi
    FlingPredictor.kt             fling iniş satırı tahmini
  state/LauncherViewModel.kt      UI durumu + iş akışlarının orkestrasyonu (991 satır)
  ui/screen/                      OrbitRootScreen, OrbitHomeScreen, OrbitPanelState
  ui/components/                  AppPanel, OrbitDial, DockBar, ClockBlock, HomeWidgets vb.
  ui/settings/                    SettingsScreen + bölümler
  ui/theme/                       OrbitTokens, OrbitPalette, OrbitTheme
  widget/OrbitWidgetHost.kt       AppWidgetHost sarmalayıcı
  util/TurkishText.kt             tr-TR Collator, arama katlama ve tarih biçimi
  debug/                          ProbeReceiver (yalnız debug), IconProbe, AppearanceProbe …
app/src/debug/                    yalnızca debug manifest + ProbeReceiver
app/src/main/AndroidManifest.xml  ana manifest (release'te ProbeReceiver 'remove' işaretli)
app/src/main/res/values/          themes.xml, strings.xml, colors.xml
app/src/test/java/dev/orbit/launcher/  11 dosya, 106 test
```

## 3. Modüller ve bağımlılıklar

```mermaid
flowchart TB
    MA[MainActivity] --> VM[LauncherViewModel]
    VM --> LAR[LauncherAppsRepository]
    VM --> SR[SettingsRepository]
    VM --> UR[UsageStatsRepository]
    VM --> WP[WallpaperPaletteProvider]
    VM --> WH[OrbitWidgetHost]
    VM --> IL[IconLoader]
    IL --> IQ[IconRequestQueue]
    IL --> IR[IconRepository]
    IL --> IS[IconStore]
    IR --> DC[IconDiskCache]
    VM --> RK[OrbitRanker]
    VM --> ORG[AppListOrganizer]
    VM --> LAY[OrbitLayout]
    VM --> PAL[OrbitPalettes]
    VM --> TR[TurkishText]
    SR --> PC[PrefsCodec]
    UI[Compose UI<br/>OrbitRoot / Panel / Ayarlar] -->|olaylar| VM
    VM -->|StateFlow UiState| UI
```

Bağımlılık yönü: UI → ViewModel → Repository/Domain. Saf `domain/` Android tipi içermez
(JVM testi). `IconStore` `LauncherUiState` dışında tutulur; ikon yayını yalnızca ilgili
tile'ı recompose eder.

## 4. Veri akış şeması

```mermaid
sequenceDiagram
    participant K as Kullanıcı
    participant UI as OrbitRoot Compose
    participant VM as LauncherViewModel
    participant LA as LauncherAppsRepository
    participant DS as DataStore orbit_settings
    participant US as UsageStatsRepository
    participant RK as OrbitRanker
    participant IL as IconLoader→IconStore

    K->>UI: panel aç / arama / uzun basış
    UI->>VM: setQuery / setFilter / launchApp / setFavorite
    VM->>DS: preferences/settings Flow
    DS-->>VM: OrbitPreferences + OrbitSettings
    VM->>LA: loadInstalledApps LauncherApps.getActivityList
    LA-->>VM: List AppEntry
    VM->>US: signalsByPackage izin varsa 5 dk önbellek
    US-->>VM: package→UsageSignal yoksa null
    VM->>RK: rank + applyPreviousArrangement
    RK-->>VM: List OrbitSlot
    VM->>UI: _state.update StateFlow
    VM->>IL: requestAll VISIBLE / DESTINATION / NEARBY / BACKGROUND
    IL-->>UI: SnapshotStateMap yayını tile başına
    K->>VM: dokun → launchApp → LA.startMainActivity
    VM->>DS: recordLaunch recent + launchCounts
```

## 5. Temel tasarım kararları

- **Tek aktivite, iki intent-filter:** HOME + LAUNCHER; activity-alias yok, tek giriş.
- **İkon pipeline'ı:** 4 worker, önceliklendirme ve olay güdümlü yayın (sayaçla yayılan
  uyandırma; 1.2.1 düzeltmesi).
- **Sıralama deterministik:** skor eşitliğinde Türkçe label ile kırılır; `lastArrangement`
  yeniden başlatmada aynı dial'ı gösterir.
- **Duvar kağıdı:** ORBIT duvar kağıdını yönetmez; `FLAG_SHOW_WALLPAPER` + `WallpaperColors`
  ile okur.
- **Debug/test yüzeyi:** `ProbeReceiver` yalnızca debug source set'te; release manifestte
  `tools:node="remove"` + R8 ile yok.
