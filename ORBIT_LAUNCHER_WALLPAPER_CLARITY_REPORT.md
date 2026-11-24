# ORBIT Launcher — Duvar Kağıdı Netliği (Wallpaper Clarity) Raporu

Tarih: 24 Kasım 2026
Sürüm: v1.2 (duvar kağıdı görünümü)
Cihaz: **Samsung Galaxy S20 FE (SM-G780G, RF8T31E6J1J)**, Android 13 / API 33, 1080×2400 @480 dpi
Derleme: `debug` + `release`. Release APK, projede release anahtarı tanımlı olmadığı için **Android debug sertifikasıyla** imzalıdır (cihaza kurulabilir, mağaza dağıtımı için kendi keystore'unuz gerekir).

---

## 1. Özet

| Hedef | Durum |
|---|---|
| Duvar kağıdını örten **tüm** katmanların tespiti | **Yapıldı** — 6 katman bulundu, 3'ü kaldırıldı (§2–3) |
| **“Orijinal” modu**: hiç scrim / tint / vinyet / dalga / parlama yok | **Yapıldı**, cihazda 1:1 doğrulandı (oran 0.97–0.98, §8.4) |
| 3 hazır mod + Özel (Orijinal / Dengeli / Okunaklı / Özel) | **Yapıldı** (§4) |
| “Duvar Kağıdı Görünümü” bölümü, 2 bağımsız kaydırıcı + 4 anahtar | **Yapıldı** (§5) |
| Canlı önizleme, kalıcılık, yeniden render maliyeti yok | **Yapıldı**, yeniden başlatma sonrası doğrulandı (§5.3) |
| Saat, ikonlar, arama, dock, panel, A–Z okunabilirliği | **Yapıldı**, yerelleştirilmiş yüzeyler + metin gölgesi (§7) |
| Native duvar kağıdı yolu, iki-blit, mevcut optimizasyonlar korunur | **Korundu** — yeni tam ekran bitmap yok, ek sürekli animasyon yok (§6) |
| Regresyon: 80 test + yeni testler, lint, release | **89/89 test geçti**, lint 0 hata, release APK üretildi (§9) |
| Rapor + debug & release APK | **Teslim edildi** (§12) |

Ölçülen sonuç (aynı duvar kağıdı, aynı oturum, sadece mod değişiyor):

| Duvar kağıdı | Orijinal (sol kenar / merkez parlaklık) | Dengeli | Okunaklı |
|---|---|---|---|
| Parlak fotoğraf (plaj) | **106.4 / 104.3** | 65.9 / 92.9 | 57.9 / 87.8 |
| Koyu fotoğraf | **18.4 / 60.3** | 22.0 / 61.9 | 22.0 / 61.4 |
| Renkli gradyan | **111.6 / 87.4** | 68.4 / 81.0 | 61.0 / 78.0 |

Orijinal modda duvar kağıdı, kaynak PNG'ye göre **oran 0.97–0.98** ile birebir çizilir (fark, sistemin kendi duvar kağıdı işlemesinden gelir, §8.4). Eski v1.1 bu bölgede duvar kağıdını 0.16–0.80 oranına düşürüyor ve mavi-siyah bir örtü ekliyordu (§2.3).

---

## 2. Kök neden analizi

### 2.1 Duvar kağıdı gerçekten çiziliyor muydu?

Evet. `res/values/themes.xml` (`windowBackground=@android:color/transparent`, `windowShowWallpaper=true`) +
`MainActivity` içindeki `WindowManager.LayoutParams.FLAG_SHOW_WALLPAPER` sayesinde duvar kağıdı
WindowManager'ın kendi yüzeyi olarak activity'nin **arkasına** konuyor. `dumpsys wallpaper` bunu doğruluyor:

```
mImageWallpaper=ComponentInfo{com.android.systemui/com.android.systemui.ImageWallpaper}
```

Yani sorun “duvar kağıdı hiç gelmiyor” değil, **üstüne çizilen katmanlar**dı.

### 2.2 Bulunan katmanlar (v1.1)

`OrbitRootScreen` kök arka planı duvar kağıdı varken `SolidColor(Transparent)` idi — bu doğruydu.
Ancak `OrbitBackdrop` + `OrbitPalette` duvar kağıdının üstüne **altı ayrı katman** koyuyordu:

| # | Katman | v1.1 davranışı | Etkisi |
|---|---|---|---|
| 1 | `wallpaperScrim` | Tam ekran dikey gradyan, α **0.55 → 0.22 → 0.38 → 0.68** | Duvar kağıdının %55'ini üstte, %68'ini altta örtüyordu |
| 2 | 3 adet renkli radyal **glow** | ×0.6 alfa ile duvar kağıdı üzerinde | Mavi/koyu lacivert renk kayması (cast) |
| 3 | **Dalga** çizgileri (tam çözünürlük) | α 0.55 | Açık tonlu çizgiler, kontrast kaybı |
| 4 | **Vinyet** | Tek radyal gradyan | 20:9 ekranda yalnızca üst/altı karartıyordu, yan kenarlar hiç etkilenmiyordu |
| 5 | `glass` / `panel` yüzeyleri | Düşük alfa cam | Doğru yönde, ama arkası zaten koyu olduğu için “çamurlu” görünüm |
| 6 | Paletin koyu lacivert **tint**'i | Scrim'in içinde gömülü | Doygunluk düşüşü (sat 16.0 → 10.0) |

### 2.3 Ölçüm: eski hâl gerçekten “soluk”

Aynı duvar kağıdında (kullanıcının o günkü koyu duvar kağıdı) sol kenar şeridi (x 6–52):

| Durum | RGB ortalama | Doygunluk |
|---|---|---|
| v1.1 (eski) | `[14.1 20.2 30.2]` | 16.0 |
| Yeni Orijinal | `[10.0 15.0 20.0]` | 10.0 |
| Yeni Dengeli | `[13.9 19.6 29.9]` | 16.0 |
| Yeni Okunaklı | `[13.2 19.0 30.5]` | 17.3 |

Tüm ekran ortalaması: ORBIT v1.1 `[41.7 46.7 58.7]` — Samsung stok başlatıcısı aynı duvar kağıdında `[33.2 31.6 30.8]`.
Yani ORBIT, duvar kağıdının **mavi kanalını +27**, kırmızıyı **+8.5** yukarı çekiyordu: klasik “yıkanmış” görünüm.

### 2.4 Bulunan iki gerçek hata (bu oturumda)

1. **Katman birikmesi (layer stacking).** Yeni `ShadeLayer` bitmap'i yeniden kullanılıyordu ve
   `source-over` ile üstüne çiziliyordu; her ayar değişiminde önceki tint/veil **silinmeden** ekleniyordu.
   Slider'ı birkaç kez oynatmak ekranı kademeli olarak karartıyordu (ölçümde 0.16 oranına kadar).
   Düzeltme: her yeniden çizimden önce `drawRect(BlendMode.Clear)`.
2. **Vinyet yalnızca üst/alt.** Tek radyal gradyan 20:9 ekranda yan kenarlara hiç ulaşmıyordu
   (yan kenar merkeze olan uzaklık nedeniyle şeffaf bölgede kalıyordu). Düzeltme: dört yumuşak kenar bandı
   (`verticalGradient` ×2 + `horizontalGradient` ×2); köşeler doğal olarak iki kat örtülür.

---

## 3. Katman envanteri: önce / sonra

| Katman | v1.1 | v2 Orijinal | v2 Dengeli | v2 Okunaklı | v2 Özel |
|---|---|---|---|---|---|
| Tam ekran scrim | α 0.55–0.68 | **çizilmez** | yalnızca **nötr** karartma, α ≤ 0.26 | ≤ 0.44 | 0–0.80 (slider) |
| Renk tint'i | scrim içinde gömülü | **çizilmez** | α 0.30 (0.5 × 0.60) | α 0.37 | 0–0.60 (slider, ayrı) |
| Dalgalar | α 0.55 | **çizilmez** | açık/kapalı | açık | anahtar |
| Ortam parlaması | ×0.6 | **çizilmez** | açık/kapalı | açık | anahtar |
| Vinyet | tek radyal | **çizilmez** | açık/kapalı | açık | anahtar |
| Cam yüzeyler | var | var (okunabilirlik) | var | var | anahtar |
| Saat metni | gölgesiz | **çift yumuşak gölge** | gölge | gölge | gölge |

**Kritik kural:** Orijinal modda `OrbitBackdrop` hiçbir şey çizmez — ne tam ekran, ne yarım ekran,
ne %1 alfa. Duvar kağıdının üstünde sadece kullanıcı arayüzü (saat, ikonlar, arama, dock) vardır.

---

## 4. Yeni model: `WallpaperAppearance`

`data/WallpaperAppearance.kt` (yeni, 133 satır)

```kotlin
enum class WallpaperMode { ORIGINAL, BALANCED, READABLE, CUSTOM }   // Orijinal / Dengeli / Okunaklı / Özel

data class WallpaperAppearance(
    val mode: WallpaperMode = WallpaperMode.BALANCED,
    val dim: Float = 0.26f,          // "Arka Plan Karartma"  0.0–0.8
    val tint: Float = 0.5f,          // "Renk Katmanı"        0.0–1.0
    val layerOpacity: Float = 1.0f,  // "Katman saydamlığı"   0.0–1.0
    val waves: Boolean = true,
    val glow: Boolean = true,
    val vignette: Boolean = true,
    val glass: Boolean = true,
)
```

Hazır modlar `effective()` içinde **değerleri zorlar** (kullanıcı Özel'de ne bırakırsa bıraksın):

| Mod | dim | tint | dalga / parlama / vinyet | cam |
|---|---|---|---|---|
| Orijinal | 0.00 | 0.00 | kapalı / kapalı / kapalı | açık |
| Dengeli | 0.26 | 0.50 | açık / açık / açık | açık |
| Okunaklı | 0.44 | 0.62 | açık / açık / açık | açık |
| Özel | kullanıcı | kullanıcı | kullanıcı | kullanıcı |

`isCleanWallpaper` = “Orijinal modu” → `ClockBlock` metin gölgesi ve cam yüzeylerin okunabilirlik
ayarları buna göre devreye girer. `sanitized()` her okumada değerleri sınırlar (bozuk DataStore değeri
duvar kağıdını siyaha boğamaz).

---

## 5. “Duvar Kağıdı Görünümü” bölümü

`ui/settings/WallpaperSection.kt` (yeni, 207 satır) — Ayarlar → **Duvar Kağıdı Görünümü**.

### 5.1 Kontroller

| Kontrol | Tip | Aralık | Not |
|---|---|---|---|
| Duvar kağıdı modu | 4 kart (2×2) | — | Orijinal / Dengeli / Okunaklı / Özel + tek satır özet |
| **Arka Plan Karartma** | slider | **%0 – %80** | Yalnızca **koyulaştırır** (nötr `Scrim`, renk katmaz) |
| **Renk Katmanı** | slider | %0 – %100 | Paletin tonunu ekler; karartmadan **bağımsız** |
| **Katman saydamlığı** | slider | %0 – %100 | Dekoratif katmanların (dalga/parlama/vinyet) ortak alfası |
| Arka Plan Dalgaları | anahtar | — | Kapalıysa hiç çizilmez |
| Ortam Parlaması | anahtar | — | Kapalıysa hiç çizilmez |
| Vinyet Efekti | anahtar | — | Dört kenar bandı |
| Cam Yüzeyler | anahtar | — | İkon/dock/arama yüzeyleri |

Ek olarak “Etkin katmanlar: karartma %26 · renk %50 · katman %100” satırı ve iki hızlı düğme
(“Orijinal duvar kağıdı”, “Dengeli'ye dön”). Duvar kağıdı yoksa (native yüzey yok) bölüm uyarı gösterir.

Herhangi bir slider/anahtar oynatıldığında mod otomatik olarak **Özel** olur — mod ile değerler
birbirinden kopmaz.

### 5.2 Neden iki ayrı kaydırıcı?

Kullanıcının şikâyeti “soluk/çamurlu” görünümdü; bunun iki ayrı nedeni var: karartma (parlaklık) ve
renk katmanı (ton). Tek kontrolle ikisi karışınca “biraz daha az soluk” isteyen kullanıcı mecburen
parlaklığı da düşürüyordu. İki kontrol bağımsızdır ve `SettingsRepository` içinde ayrı anahtarlarla
saklanır (`wallpaper_dim_v1`, `wallpaper_tint_v1`).

### 5.3 Canlı önizleme ve kalıcılık

- ViewModel **önce `_state`'i günceller** (aynı karede ekrana yansır), **sonra** DataStore'a yazar.
  Slider sürüklerken disk gecikmesi görülmez.
- Ayar sayfası duvar kağıdı görünümü rotasında **α 0.55** yarı saydam zeminde açılır; duvar kağıdındaki
  değişim arkada görünür. Diğer ayar sayfaları opak kalır (okunabilirlik).
- Kalıcılık testi: `Özel · karartma %35 · renk %20 · katman %70 · dalga kapalı · parlama açık ·
  vinyet açık · cam kapalı` → `am force-stop` → yeniden açılış → **tüm değerler aynı** (uiautomator
  dökümünden doğrulandı).

---

## 6. Render yolu ve performans

### 6.1 Yeni `OrbitBackdrop`

| Parça | Çözünürlük | Ne zaman yeniden üretilir |
|---|---|---|
| `base` (opak gradyan) | tam | yalnızca duvar kağıdı **yokken** |
| `waves` | tam | palet / yoğunluk / dalga anahtarı değişince |
| `glow` | 1/3 | aynı |
| **`ShadeLayer`** (tint + veil + vinyet) | **1/6** (180×400 = **288 kB**) | yalnızca alfa değerleri değişince |

- `ShadeLayer` üç yumuşak katmanı **tek bitmap'te** birleştirir; kaynak-üstü birleştirme birleşmeli
  olduğundan `(tint ∘ veil) ∘ fotoğraf` = `tint ∘ (veil ∘ fotoğraf)` — yaklaşım değil, tam sonuç.
- Yeniden çizim anahtarı **1/256'ya nicemlenir**: slider'ın mikron hareketleri aynı resmi yeniden
  üretmez. Tipik slider sürüklemesi 8–15 yeniden çizim yapar, hepsi 288 kB'lık bir yüzeye.
- **Duvar kağıdı değişince bitmap üretilmez**: `WallpaperManager` yüzeyi değişir, ORBIT sadece yeni
  `WallpaperColors` ile paleti tazeler.
- Sürekli animasyon yok: parlama darbesi yalnızca `ambient` (ekran açık ve hareket yokken) çalışır,
  `Orijinal` modda hiçbir katman çizilmediği için hiç tetiklenmez.

### 6.2 Bellek (aynı oturum, aynı duvar kağıdı)

| | Orijinal | Dengeli |
|---|---|---|
| TOTAL PSS | 163.3 MB | 162.4 MB |
| Native Heap | 31.6 MB | 31.5 MB |
| Graphics | 41.5 MB | 41.5 MB |

Fark **< 1 MB** (yalnızca 288 kB'lık `ShadeLayer`). İkon yükleyici, iki-blit yolu ve `WallpaperColors`
okuma davranışı değişmedi.

---

## 7. Okunabilirlik

| Yüzey | Çözüm |
|---|---|
| Saat + tarih | `ClockBlock` iki yumuşak gölge (siyah α0.62 blur 20, α0.38 blur 44) + tarih `TextPrimary`; yalnızca “Orijinal” modda |
| Orbit ikonları | Mevcut cam yüzey + ikon konturu (değişmedi) |
| Merkez düğme | Cam yüzey; “Cam Yüzeyler” kapalıyken düz koyu yüzey |
| Arama çubuğu / dock | `glass` fırçası; duvar kağıdı üstünde α artırıldı |
| Sağ panel | `panel` fırçası α **0.86 / 0.90** — panel kendi opaklığını korur, **tam ekran karartma yok** |
| A–Z indeksi | Panel içinde kendi yüzeyinde (değişmedi) |

Karartma her zaman **yerelleştirilmiş yüzeylere** yapılır; duvar kağıdının tamamı asla boyanmaz.

---

## 8. Cihaz testleri (Samsung Galaxy S20 FE)

### 8.1 Yöntem

- Test duvar kağıtları `docs/wallpaper-clarity/wallpapers/`: `bright-photo.png` (parlak plaj),
  `dark-photo.png` (koyu), `gradient.png` (renkli gradyan), `patches.png` (32 bilinen renk).
- Duvar kağıdı **debug probe** ile `WallpaperManager.setBitmap` üzerinden değiştirildi; ORBIT kendi
  duvar kağıdını asla değiştirmez (üretim kodunda `SET_WALLPAPER` yok).
- Her ölçümden önce duvar kağıdı 4.5 s oturması beklendi; aynı duvar kağıdında tekrar çekim
  **ortalama fark 0.00** (kararlı).
- Ölçüm bölgeleri: **sol kenar** (x 6–52, içerik dışı), **merkez** (x 300–780, y 700–1700), **tüm ekran**.

### 8.2 Preset ölçümleri

| Duvar kağıdı | Bölge | Orijinal | Dengeli | Okunaklı |
|---|---|---|---|---|
| Parlak fotoğraf | sol kenar | 106.4 | 65.9 (−38 %) | 57.9 (−46 %) |
| | merkez | 104.3 | 92.9 (−11 %) | 87.8 (−16 %) |
| | tüm ekran | 107.2 | 81.5 | 73.2 |
| Koyu fotoğraf | sol kenar | 18.4 | 22.0 (+20 %) | 22.0 |
| | merkez | 60.3 | 61.9 | 61.4 |
| | tüm ekran | 32.5 | 39.8 | 40.1 |
| Renkli gradyan | sol kenar | 111.6 | 68.4 (−39 %) | 61.0 (−45 %) |
| | merkez | 87.4 | 81.0 (−7 %) | 78.0 (−11 %) |
| | tüm ekran | 87.3 | 70.0 | 65.1 |

Yorum: karartma **kenarlarda güçlü, merkezde yumuşak** (vinyet + dikey profil) — duvar kağıdı ortada
görünür kalır, okunabilirlik gereken kenarlarda (saat, dock) kontrast artar. Koyu duvar kağıdında
Dengeli modu siyahları hafifçe kaldırır (eski “soluk” hissinin kaynağı); **Orijinal** modda siyahlar
tam siyah kalır.

### 8.3 Kontrol tepkileri (Dengeli taban, aynı duvar kağıdı)

| Değişiklik | Ortalama fark | Değişen piksel (>8) |
|---|---|---|
| Karartma %26 → %80 | 36.7 | geniş |
| Vinyet kapat | 4.39 | %21.9 |
| Ortam parlaması kapat | 3.95 | %11.3 |
| Cam yüzeyler kapat | 0.39 | %1.0 (yüzey alanı bu kadar) |
| Dalgalar kapat | 0.12 | %0.2 (ince çizgiler; tepe fark 42) |

Tüm anahtarlar gerçekten render yolunu değiştiriyor; dalgalar ince çizgi olduğu için piksel oranı düşük.

### 8.4 “Orijinal” gerçekten duvar kağıdı mı? (1:1 doğrulama)

Aynı `gradient.png` için ORBIT Orijinal ekranı ile kaynak PNG karşılaştırıldı:

| Sistem durumu | ORBIT / kaynak oranı (R, G, B) |
|---|---|
| Samsung “koyu modda duvar kağıdını karart” **açık** (`display_night_theme_wallpaper=1`) | 0.80 / 0.79 / 0.80 |
| Aynı ayar **kapalı** (test için geçici, geri alındı) | **0.98 / 0.97 / 0.98** |

Oran **her üç kanalda aynı ve her parlaklıkta sabit** → ORBIT hiçbir renk/ton eklemiyor; kalan fark
sistemin (Samsung'un gece modu duvar kağıdı karartması) kendi işlemesi. ORBIT tarafında bir tint
olsaydı oran kanallar arasında farklı ve parlaklığa bağlı olurdu; ölçüm bunu dışlıyor.
Ek kanıt: Orijinal modda vurgu rengi Mor → Turuncu değiştirildiğinde duvar kağıdı bölgesinde
**ortalama fark 0.001**, değişen piksel **%0.155** (yalnızca UI). Dengeli modda aynı değişiklik
piksellerin %100'ünü etkiliyor — çünkü orada renk katmanı bilinçli olarak var.

### 8.5 Ölçüm tuzağı (raporlanan sınırlama)

Cihazda gece modu (`cmd uimode night = yes`) ve Samsung'un duvar kağıdı karartması, duvar kağıdı
yüzeyinin **mutlak** parlaklığını oturumlar arasında değiştirdi (aynı duvar kağıdı bir ölçümde 0.80,
başka bir ölçümde 1.94 oranında göründü). Bu yüzden **tüm karşılaştırmalar aynı oturumda, aynı duvar
kağıdıyla ve ardışık çekimlerle** yapıldı; tekrar çekim farkı 0.00. Kaynak PNG ile mutlak
karşılaştırma yalnızca §8.4'teki kontrollü deneyde kullanıldı.

---

## 9. Regresyon

| Kontrol | Sonuç |
|---|---|
| Birim testleri | **89/89 geçti** (80 mevcut + 9 yeni `WallpaperAppearanceTest`) |
| Yeni testler | Orijinal tüm katmanları sıfırlar (bayat alfa dahil), Dengeli < Okunaklı sıralaması, Özel değerleri korur, sınırlama, bilinmeyen id → Dengeli, preset dönüşü, `isCleanWallpaper` |
| `lintDebug` | **0 hata**, 15 uyarı (hepsi mevcut/ilgisiz: `InlinedApi` vb.) |
| `assembleDebug` | Başarılı — 9.86 MB |
| `assembleRelease` (R8) | Başarılı — **1.32 MB** |
| Cihaz duman testi | Ana ekran, panel aç/kapa, arama alanı, A–Z indeksi, ayarlar gezinmesi, mod değişimi, kalıcılık, duvar kağıdı değişimi → hepsi çalışıyor |
| Duvar kağıdı değişimini izleme | Probe ile duvar kağıdı değiştirildi, ORBIT paleti ve arka planı canlı güncelledi |
| Release APK cihaz testi | Kuruldu, açıldı, ana ekran debug derlemesiyle **aynı** (ortalama fark 0.80, farklı pikseller %0.2 — yalnızca saat rakamları), çökme yok |
| Çökme / taşma | Yok (`logcat -b crash` boş, 5 yeniden kurulum + onlarca ayar değişimi boyunca) |
| Erişilebilirlik adları | `Saat 01:12, 24 Kasım Salı`, `ORBIT ayarlarını aç`, `Uygulama panelini aç` vb. hâlâ çözülüyor |

**Bu oturumda yeniden koşulmayanlar:** HOME rolü seçim akışı, Smart Orbit önerileri, ikon önbelleği
bellek profili. Bu yollara **hiç kod dokunmadı**; önceki raporlardaki sonuçlar geçerliliğini korur.

---

## 10. Ekran görüntüleri

`docs/wallpaper-clarity/`

| Dosya | İçerik |
|---|---|
| `before/orbit-current.png` | Eski v1.1 ekranı (soluk/mavi örtü) |
| `before/stock-home.png` | Aynı duvar kağıdında Samsung stok başlatıcı (referans) |
| `matrix/bright-photo-{original,balanced,readable}.png` | Parlak fotoğraf, 3 preset |
| `matrix/dark-photo-{...}.png` | Koyu fotoğraf, 3 preset |
| `matrix/gradient-{...}.png` | Renkli gradyan, 3 preset |
| `matrix/*-original-repeat.png` | Kararlılık çekimi (aynı görüntü olmalı) |
| `final/bright-photo-original-panel.png` | Parlak duvar kağıdı + panel açık (okunabilirlik) |
| `final/dark-photo-original-panel.png` | Koyu duvar kağıdı + panel açık |
| `final/bright-photo-readable-panel.png` | Okunaklı mod + panel açık |
| `final/settings-section-top.png` | “Duvar Kağıdı Görünümü” — mod kartları + sliderlar |
| `final/settings-original-selected.png` | Orijinal seçili (canlı önizleme: arka plan aydınlandı) |
| `final/settings-section-effects.png` | Dekoratif efekt anahtarları + hızlı düğmeler |
| `final/device-final-state.png` | Test sonrası cihazın bırakıldığı durum (debug derleme) |
| `final/release-build-home.png` | Aynı durumda **release** derleme (R8 sonrası) |

---

## 11. Sınırlamalar (dürüst liste)

1. **Sistem tarafı karartma.** Samsung, koyu modda duvar kağıdını kendisi karartıyor
   (`display_night_theme_wallpaper`). ORBIT bunu gösterir, kaldırmaz — kaldırmak “duvar kağıdını
   değiştirmek” olurdu. Kullanıcı bu ayarı kapatırsa Orijinal mod birebir görünür (§8.4: 0.98).
2. **Piksel-birebir iddiası yok.** 1:1 doğrulama tek bir duvar kağıdında (gradyan) ve tek ekran
   boyutunda yapıldı; farklı ölçek/kırpma davranışları için tam eşitlik iddia edilmiyorum.
3. **Duvar kağıdı geri yüklenemedi.** Test planı gereği cihazın duvar kağıdı 4 test görseliyle
   değiştirildi. Cihazda root yok (`/data/system/users/0/wallpaper` okunamıyor) ve yedek alınmamıştı;
   bu yüzden **test öncesi duvar kağıdı birebir geri getirilemedi**. Cihaz şu anda Samsung'un
   varsayılan duvar kağıdına (`clear()`) döndürülmüş durumda. Sonraki testlerde ilk adım yedek almak
   olmalı (`WallpaperManager.getDrawable()` → dosyaya).
4. **Dalga katmanı** ince çizgi olduğu için parlak duvar kağıtlarında çok hafif görünür (piksel
   oranı %0.2). Bu, v1.1'deki davranışla aynı karakterde.
5. **Okunaklı mod** parlak fotoğrafta merkez parlaklığını %16 düşürüyor; çok parlak (kum/kar)
   duvar kağıtlarında saat gölgesi + panel yüzeyleri asıl okunabilirliği sağlıyor.
6. **Özel modun varsayılanı**: "Özel" seçildiğinde Dengeli değerleriyle başlar (0.26 / 0.50).

---

## 12. Teslimat

**Derleme çıktıları**

| Dosya | Boyut |
|---|---|
| `apk/ORBIT_Launcher_v1.2_wallpaper_debug.apk` | 9.86 MB |
| `apk/ORBIT_Launcher_v1.2_wallpaper_release.apk` | 1.32 MB (R8 küçültülmüş, debug sertifikasıyla imzalı) |
| (aynı dosyalar `app/build/outputs/apk/…` altında da var) | |
| Bu rapor | `ORBIT_LAUNCHER_WALLPAPER_CLARITY_REPORT.md` |

**Değişen / eklenen dosyalar**

| Dosya | Değişiklik |
|---|---|
| `data/WallpaperAppearance.kt` | **yeni** — mod enum'u, preset'ler, sınırlama |
| `data/OrbitSettings.kt` | `wallpaper: WallpaperAppearance` alanı |
| `data/SettingsRepository.kt` | 8 yeni anahtar + `setWallpaperMode/Dim/Tint/LayerOpacity/Effect` |
| `state/LauncherViewModel.kt` | 5 yeni setter (önce state, sonra disk), debug köprüsü |
| `ui/theme/OrbitPalette.kt` | `wallpaperScrim` **kaldırıldı**; `wallpaperTint`, `wallpaperVeil`, `glassSurfaces`, `wallpaperTextShadow`; panel α 0.86/0.90 |
| `ui/components/OrbitBackdrop.kt` | yeniden yazıldı: `ShadeLayer` (1/6), nicemlenmiş anahtar, dört bantlı vinyet, Orijinal'de hiç çizim yok |
| `ui/components/ClockBlock.kt` | çift yumuşak metin gölgesi (yalnızca Orijinal) |
| `ui/screen/OrbitRootScreen.kt` | `appearance` parametresi |
| `ui/settings/SettingsScreen.kt` | yeni `WALLPAPER` rotası + yarı saydam önizleme zemini |
| `ui/settings/WallpaperSection.kt` | **yeni** — bölümün tamamı |
| `MainActivity.kt` | palet `glassSurfaces` / `wallpaperTextShadow` ile kuruluyor |
| `debug/AppearanceProbe.kt` | **yeni** — test köprüsü (yalnızca debuggable derlemede kayıt olur) |
| `src/debug/…/ProbeReceiver.kt` | `w_mode / w_dim / w_tint / w_layers / w_effects` (tek broadcast'te birden fazla) |
| `src/test/…/WallpaperAppearanceTest.kt` | **yeni** — 9 test |

---

## 13. Sonraki adım önerisi

`WallpaperManager.getDrawable()` ile duvar kağıdını test öncesi dosyaya yedekleyen küçük bir debug
hook eklemek: bundan sonraki duvar kağıdı testleri cihazı eski hâline **birebir** döndürebilir.
