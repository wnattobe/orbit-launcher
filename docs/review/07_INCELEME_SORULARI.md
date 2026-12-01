# İnceleme Soruları (harici AI'a)

Her soruya kesit referanslı, somut cevaplar bekleniyor. "Bu kesitte görünmüyor" işaretlenebilir;
varsayım üretilmemeli.

1. **Mimari — ViewModel monolitliği:** `LauncherUiState` (~30 alan) ve 991 satırlık
   `LauncherViewModel` tek StateFlow ile 5 domain alanı arasında köprü kuruyor (Kesit 11–12).
   Bu tasarım recomposition maliyeti, test edilebilirlik ve yaşam döngüsü açısından doğru mu,
   yoksa state alt bileşenlere bölünmeli mi?
2. **Performans — IconStore:** İkonlar `LauncherUiState` dışında tutuluyor ve yalnızca kendi
   tile'ını recompose ediyor (Kesit 16–18). `SnapshotStateMap` yaklaşımı doğru mu?
   `MAX_HOME 48 / MAX_PANEL 300` üst eviction pencere kaybına yol açabilir mi?
3. **Güvenlik — ProbeReceiver:** Debug-only `ProbeReceiver` UID 2000/0 + `BuildConfig.DEBUG`
   ile korunuyor, `tools:node="remove"` ile release'ten atılıyor (Kesit 2, 26–27).
   `exported=true` + shell yetkisi yeterli bir koruma mı?
4. **Doğruluk — UsageStats:** Sistem ölçeğinde kullanım verisi için `UsageStats` zorunlu mu,
   yoksa kendi `recordLaunch` geçmişi yeterli midir? `mergeUsage`'de `maxOf` birleştirme
   sayaçları şişirir mi? (Kesit 13)
5. **Algoritma — FlingPredictor:** `TAIL_MS 320`, `MAX_TRAVEL_ROWS 90`, `LANDING_WINDOW 6`
   sabitleri (Kesit 20) cihaz dağıtımından genelleştirilebilir mi? Tracker'ın monotonluk
   kuralı yön değişiminde doğru mu?
6. **Kod kalitesi — PrefsCodec:** `U+001F` ayırıcı ve `TAB` satırlar (Kesit 8) aktivite/paket
   adında ayırıcı karakter varsa veri kaybına yol açar mı?
7. **Güvenlik — IconDiskCache:** `hash(key)_sizePx_stamp.webp` ve atomik `*.tmp → rename`
   (Kesit 24) çökme durumunda dosyayı korur mu? OEM `renameTo` davranışı riskli midir?
8. **Performans — IconLoader:** Sayaçla yayılan uyandırma (Kesit 18) doğru mudur?
   `WAKEUP_TIMEOUT_MS 2000` güvenli mi?
9. **Widget — onay akışı:** `bindAppWidgetIdIfAllowed` dönüşü `false` ise sistem onay diyaloğu
   (Kesit 21) doğru mu? `RESULT_CANCELED` sonrası korunan id + `releaseOrphans` yetim
   birikimini önler mi?
10. **Kalıcılık — Yetim anahtarlar:** Uygulama kaldırılınca DataStore favori/gizli/dock
    anahtarları temizlenmez (Kesit 6, 11). Bu bilinçli tercih mi, borç mu?
11. **Duvar kağıdı — API 26 izolasyonu:** `Api27` iç içe objesi (Kesit 23) yeterli midir?
    `FLAG_SHOW_WALLPAPER` + `wallpaperInfo` kontrolü canlı duvar kağıdını doğru algılar mı?
12. **Genelleme — Cihaz yanlılığı:** Ölçümler yalnızca S20 FE'de alındı. `OrbitLayout`
    (Kesit 30) ve IconLoader sabitleri küçük ekran/katlanabilir/düşük RAM cihazlarında
    güvenli midir?
