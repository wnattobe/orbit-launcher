# Bilinen Sorunlar ve Teknik Borç

Bu dosya koddan görülen ve dokümantasyona dayalı sınırlarla riskli noktaları ayırarak listeler.
Kod değişikliği yapılmadı.

## 1. Bilinen sınırlar (dokümante)

| Konu | Durum |
|---|---|
| Parmakla dock sürükleme (fiziksel) | Otomasyonla yeniden doğrulanamadı (`adb input` gerçek bas-tut-sür-bırak akışı üretemiyor). Uzun basma ve ayarlardan sıralama doğrulandı. |
| TalkBack seslendirmesi (kullanıcı deneyimi) | Semantik ağacı dökümde doğrulandı; odak sırası/telaffuz dinlenmedi. |
| İş profili ikonları | Cihazda bulunmadığından donanımda doğrulanmadı; kod yolu korumalı. |
| Cihazda yapılandırılmış widget kurulmaması | Önceki sürümde gerçek reboot ile doğrulanmıştı; 1.2.1'de kurulmadı. |
| Hava durumu / klasör / telemetri | Bilinçli yok. |
| Arayüz dışı diller | Yalnız Türkçe; tarih `tr-TR`. |

## 2. Koddan görülen teknik borç / riskli noktalar

1. **ViewModel monolitliği (991 satır):** `LauncherUiState`, orkestrasyon, dock, widget, HOME
   rolü, wallpaper, ikon kalkanları tek dosyada. Saf mantık `domain/`'e çıkarılmış olsa da UI
   durumu ve atomik DataStore çağrıları tek sınıfta yoğunlaşıyor. Risk: değişiklik kırılganlığı.
2. **Tanılama kodu kod tabanında:** `debug/*`, `MainActivity`/`ViewModel` içindeki
   `BuildConfig.DEBUG` dalları. Release R8 ile atılması hedefleniyor; atılma varsayımı risklidir.
3. **Yetim DataStore anahtarları:** `iconStore`/`appsByKey` uygulama silinince temizlenir ama
   `favorites`, `hidden`, `dockApps`, `launchCounts` kaldırılan pakette öksüz kalır.
4. **Kırılgan string kodlamaları:** Geçiş karakteri `U+001F` ve `TAB` ile ayrılmış satırlar;
   paket/aktivite adlarında bu karakterler geçerse parse karışır.
5. **Widget bağlama toleransı riskli:** `bindAppWidgetIdIfAllowed` başarısızlığı `false` döner;
   ViewModel'de "ORBIT varsayılan ana ekran olmalı" mesajı verilir.
6. **Disk önbellek damgası:** `stamp = lastUpdateTime` yalnızca sistem saatine dayanır; saat
   geri alınırsa eski ikon dönebilir.
7. **API 26 izolasyonu hassas:** `WallpaperPaletteProvider` içinde API 27+ referansı yalnızca
   `Api27` inner objesinde. Yeni bir alan/initializer bu API'lere dokunursa
   `NoClassDefFoundError` riski.
8. **Çift duvar kağıdı kaynağı:** Renk listener (`OnColorsChangedListener`) + `ACTION_WALLPAPER_CHANGED`
   receiver aynı anda dinler; çift kaynaklı tazelik yarışı mümkün.
9. **Panel trim gecikmesi:** `onPanelVisibilityChanged(open=true)` bekleyen trim delay'ini iptal
   etmez; açılışla kapanış arasındaki ara durumda gereksiz trim çalışabilir.

## 3. Belirsiz olanlar (harici AI için soru işareti)

- `orbit-launcher/private-diagnostics/` ve `docs/*.png` pakete dahil değildir; ölçüm iddiaları
  kesit ile bağımsız doğrulanamaz.
- `tools/` ve `*.py` araçları (ADB/perf probing) paket dışıdır.
- `ORBIT_Launcher_Design_Kit/` tasarım seti pakete dahil değildir.

## 4. Gizlilik taraması

Kaynak ve kesitlerde API anahtarı, token, şifre veya gerçek kullanıcı verisi bulunamadı.
`app/build.gradle.kts` içindeki imza şifreleri ve `local.properties` içindeki SDK yolu
`***REDACTED***` ile maskelendi.
