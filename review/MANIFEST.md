# MANIFEST — Paket İçeriği ve Kesit Seçimi

Son güncelleme: 2026-11-27. Proje kökü `orbit-launcher/`.

## Paket sayıları

- Belge sayısı: 9 (`00`–`07` + `MANIFEST.md`)
- Kesit sayısı: 34 (`05_KOD_KESITLERI.md` içinde)
- Kesit satırları: ~2.100 satır (kod blokları dahil)
- Toplam Kotlin kaynak: 60 dosya / ~13.065 satır (main + test); test: 11 dosya / 106 test

## Kesit seçim ilkesi

"Harici AI bu olmadan uygulamayı yanlış değerlendirir" ilkesiyle çekirdek iş mantığı, giriş
noktası, controller'lar (tek aktivite + receptör), veri modeli, auth/rol, yapılandırma ve
kritik state/algorithm dosyaları seçildi. Logo, lock, boilerplate, `.apk`, ekran görüntüleri
ve araç betikleri alınmadı.

## Kesit listesi

| No | Dosya | Satır aralığı | Neden eklendi |
|---|---|---|---|
| 1 | `app/build.gradle.kts` | tam | Bağımlılıklar, SDK, imza, R8 |
| 2 | `AndroidManifest.xml` | tam 1–96 | Tek aktivite, izinler, `tools:node="remove"` |
| 3 | `MainActivity.kt` | tam | Giriş noktası |
| 4 | `data/AppEntry.kt` | tam 1–26 | Kalıcı anahtar |
| 5 | `data/OrbitSettings.kt` | tam 1–75 | Tercih modeli |
| 6 | `data/SettingsRepository.kt` | 1–60 + Keys 369–405 | DataStore çekirdeği |
| 7 | `data/SettingsRepository.kt` | 271–282 + 294–334 | `lastArrangement` ve çözme |
| 8 | `data/PrefsCodec.kt` | tam 1–49 | Saf codec |
| 9 | `data/LauncherAppsRepository.kt` | 41–90 | Keşif |
| 10 | `data/UsageStatsRepository.kt` | 26–99 | İsteğe bağlı kullanım |
| 11 | `state/LauncherViewModel.kt` | 67–105 | State alanı |
| 12 | `state/LauncherViewModel.kt` | 160–218 | Init orkestrasyonu |
| 13 | `state/LauncherViewModel.kt` | 431–478 + 511–529 | Sıralama + merge |
| 14 | `state/LauncherViewModel.kt` | 543–558 + 366–381 | Açma + yaşam döngüsü |
| 15 | `state/LauncherViewModel.kt` | 858–907 | Rol + wallpaper |
| 16 | `data/IconProfile.kt` | tam 1–32 | Çift çözünürlük |
| 17 | `data/IconStore.kt` | 36–62 + 92–114 | Sahiplik/eviction |
| 18 | `data/IconLoader.kt` | 110–130 + 136–171 | Öncelik + yayın |
| 19 | `data/IconRequestQueue.kt` | tam 1–125 | Kuyruk mantığı |
| 20 | `domain/FlingPredictor.kt` | 50–73 + 90–138 | Fling tahmini |
| 21 | `widget/OrbitWidgetHost.kt` | 39–44 + 71–92 | Widget bağlama |
| 22 | `domain/OrbitRanker.kt` | 75–143 + 197–216 | Sıralama skoru |
| 23 | `data/WallpaperPaletteProvider.kt` | 25–40 + 58–93 | API 26 izolasyonu |
| 24 | `data/IconDiskCache.kt` | tam 1–106 | Disk önbellek |
| 25 | `data/IconRepository.kt` | 108–135 + 168–192 | Decode sırası |
| 26 | `app/src/debug/AndroidManifest.xml` | tam | Debug manifest |
| 27 | `debug/ProbeReceiver.kt` | 60–100 + 133–152 | Tanılama güvenliği |
| 28 | `values/themes.xml` | tam | Şeffaf pencere |
| 29 | `values/strings.xml` + `proguard-rules.pro` | tam | Ad + R8 |
| 30 | `domain/OrbitLayout.kt` | 78–143 | Geometri |
| 31 | `domain/AppListOrganizer.kt` | 30–55 | Arama genişletme |
| 32 | `domain/OrbitPalettes.kt` | 110–125 | Palet çözümü |
| 33 | `util/TurkishText.kt` | 1–40 | Türkçe sıralama |
| 34 | `ui/screen/OrbitPanelState.kt` | tam 1–63 | Panel state |

## Gizli bilgi taraması

Tarama: `*.kts`, `*.xml`, `*.kt`, `local.properties`, `.env*`, `google-services.json`,
keystore referansları arandı. Bulgular:

- `app/build.gradle.kts` içinde `storePassword`/`keyPassword` (yerel debug keystore) —
  `***REDACTED***` ile maskelendi.
- `local.properties` içinde `sdk.dir` — `***REDACTED***` ile maskelendi.
- Üretim sunucusu, API anahtarı, token veya gerçek kullanıcı verisi bulunmadı.
- `SET_WALLPAPER` yalnızca debug manifestinde; uygulama kendisi bu izni istemez.
- Bu tarama yalnızca bu paket için yapılmıştır; `private-diagnostics/` ve `apk/` pakete
  dahil değildir.

## Çoğaltma notu

Bu paket salt inceleme amaçlıdır; hiçbir kaynak dosyada değişiklik yapılmadı.
