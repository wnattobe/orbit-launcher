# Veri Modeli — ORBIT Launcher

Uygulama relasyonel veritabanı kullanmaz; kalıcılık tek DataStore Preferences dosyası
`orbit_settings` üzerindedir. Bütün değerler primitive/string kodlamasıdır; migration
dosyası yoktur (anahtarlar `_v1` uzantılıdır).

## 1. Veri sınıfları

| Sınıf | Dosya | Alanlar |
|---|---|---|
| `AppEntry` | `data/AppEntry.kt` 8–19 | `key` (paket/activity + user serial, kalıcı kimlik), `packageName`, `activityName`, `label`, `isWorkProfile`, `user` |
| `OrbitPreferences` | `data/SettingsRepository.kt` 26–32 | `favorites: List<String>`, `hidden: Set<String>`, `recent: List<RecentEntry>`, `launchCounts: Map<String,Int>` |
| `RecentEntry` | `data/SettingsRepository.kt` 24 | `key`, `launchedAt` (epoch ms) |
| `OrbitSettings` | `data/OrbitSettings.kt` 25–53 | Tema, geometri, yerleşim, dock, animasyon, efektler, duvar kağıdı görünümü, jest, `lastArrangement`, `widgetIds`, `homePromptDone` |
| `LauncherUiState` | `state/LauncherViewModel.kt` 67–105 | Uygulamalar, gruplar, yörünge yuvaları, dock, palet, arama/filtre, HOME rolü durumu (ikonlar `IconStore` alanında) |

## 2. DataStore anahtarları (`Keys`, satır 369–405)

| Anahtar (değer) | Tip | Anlam |
|---|---|---|
| `favorites_v1` | String (Unit-Separator U+001F) | Sıralı favoriler |
| `hidden_v1` | StringSet | Gizli uygulama anahtarları |
| `recent_v1` | String (satır bazlı) | `anahtar<TAB>zaman` satırları, sıralı |
| `launch_counts_v1` | String (satır bazlı) | `anahtar<TAB>sayı`; ORBIT'in kendi açma sayacı |
| `theme_mode_v1` / `custom_accent_v1` | String / Int | Tema modu ve özel renk (ARGB) |
| `geometry_v1` / `preset_v1` | String / String | `diameter,icon,center,ring,spacing,slotCount` CSV + preset adı |
| `glow_v1` / `show_ring_v1` | Float / Boolean | Yörünge efektleri |
| `placement_v1` / `period_v1` | String / Int | Yerleşim modu + kullanım penceresi (7 veya 30) |
| `dock_enabled_v1` / `dock_apps_v1` / `dock_icon_v1` / `dock_labels_v1` | — | Dock görünürlük, sıralı yuvalar, ikon ölçeği, etiketler |
| `anim_speed_v1` / `motion_style_v1` | String | Animasyon hızı ve hareket tarzı |
| `effect_ring_v1` / `effect_entrance_v1` / `effect_ambient_v1` / `effect_press_v1` | Boolean | Efekt anahtarları |
| `wallpaper_mode_v1` / `wallpaper_dim_v1` / `wallpaper_tint_v1` / `wallpaper_layers_v1` / `wallpaper_waves_v1` / `wallpaper_glow_v1` / `wallpaper_vignette_v1` / `wallpaper_glass_v1` | — | Duvar kağıdı görünüm katmanları |
| `gesture_band_v1` / `handle_visible_v1` | Int / Boolean | Kenar bandı (32–84 dp) ve tutamaç |
| `last_arrangement_v1` | String (U+001F, en fazla 12) | Son hesaplanan dial düzeni |
| `widget_ids_v1` | String (virgüllü) | Kalıcı widget host id'leri |
| `home_prompt_done_v1` | Boolean | İlk açılış HOME kartı kapatıldı mı |

## 3. Codec ve kısıtlar

- `PrefsCodec` (`data/PrefsCodec.kt`): liste, recent ve launch sayacının saf (JVM-test
  edilebilir) parse/encode kuralları; bozuk satırları atlar, count'u `> 0` filtreler.
- Dock en fazla 5 (`DOCK_MAX_SLOTS`), recent en fazla 24 (`MAX_RECENT`),
  `setLastArrangement` en fazla 12 anahtar; geometri/sürgü değerleri `sanitized()` ile kırpılır.
- `settings` akışı bozuk değeri yalnızca `IOException`'de boş tercih ile karşılar; diğer
  hataları fırlatır.
- Widget id'leri `","` ile (trim + `toIntOrNull` filtreli) çözülür.

## 4. İlişkiler ve tutarlılık

- `AppEntry.key` üç kalıcı listeye açılan tek anahtardır (`favorites`, `hidden`,
  `recent`/`launchCounts`, `dockApps`, `lastArrangement`).
- Paket kaldırıldığında `iconStore.retainOnly()` (ViewModel `refreshApps`) ve
  `removePackage` ile ikonlar düşer; DataStore'daki artık anahtarlar yetim olarak kalabilir,
  ranking/filter'da yok sayılır.

## 5. Disk önbelleği

- `IconDiskCache`: `cacheDir/launcher-icons/` altında WebP dosyaları; dosya adı
  `hash(anahtar)_sizePx_stamp.webp` (SHA-1), `stamp` = `lastUpdateTime`. Limit 8 MB /
  400 dosya; atomik `*.tmp` yazma + doğrulanmış rename ile prune (yaş).
- Bellek: `IconRepository` 24 MB `LruCache` (byte-tabanlı); `IconStore` HOME 48 /
  PANEL 300 kayıt cap (sıra tabanlı üst eviction).
- Belirsiz: eski sürüm anahtarlarından migration yoktur; `v1` anahtar değişirse tek
  seferlik sıfırlama kabul edilmiş sayılır (kodda migration kodu görülmedi).
