# ORBIT Launcher — İnceleme Paketi: Okuma Rehberi

Bu paket, `orbit-launcher` Android uygulamasının kaynak koduna erişimi olmayan bir harici AI'ın
uygulamayı kendi başına anlayıp denetlemesi için hazırlanmıştır. Kod değiştirilmeden, yalnızca
`review/` altına belgeler ve kod kesitleri kopyalandı.

Proje kökü: `orbit-launcher/` (Gradle modülü `app`).
Uygulama: **ORBIT Launcher** (`dev.orbit.launcher`), v1.2.1 (`versionCode 4`).

## Okuma sırası

1. `01_GENEL_BAKIS.md` — Uygulama ne yapıyor, nasıl çalıştırılıyor?
2. `02_MIMARI.md` — Teknoloji yığını, klasör yapısı, modüller, şemalar.
3. `03_VERI_MODELI.md` — DataStore anahtarları, veri sınıfları, kodlamalar.
4. `04_AKISLAR.md` — HOME rolü, keşif/açma, sıralama, panel, widget, duvar kağıdı.
5. `05_KOD_KESITLERI.md` — Birebir kod kesitleri (dosya + satır aralığı ile).
6. `06_BILINEN_SORUNLAR.md` — Bilinen sınırlar, teknik borç, riskli noktalar.
7. `07_INCELEME_SORULARI.md` — Harici AI'a yöneltilecek inceleme soruları.
8. `MANIFEST.md` — Kesit seçim gerekçesi ve istatistikler.

## Dosya rolleri

| Dosya | Rol |
|---|---|
| `00_OKUBENI.md` (bu dosya) | Paket yapısı ve okuma sırası |
| `01_GENEL_BAKIS.md` | Amaç, hedef kullanıcı, özellikler, çalıştırma, ortam |
| `02_MIMARI.md` | Mimari, bağımlılıklar, şemalar |
| `03_VERI_MODELI.md` | Kalıcılık modeli, anahtarlar, kodlamalar |
| `04_AKISLAR.md` | Akışlar ve Android bileşen etkileşimleri (API yok) |
| `05_KOD_KESITLERI.md` | Birebir kod kanıtı; satır referansları |
| `06_BILINEN_SORUNLAR.md` | Sınırlar, borç, riskli noktalar |
| `07_INCELEME_SORULARI.md` | İnceleme soruları |
| `MANIFEST.md` | Seçim gerekçesi ve istatistik |

## Kullanım notları

- Tüm belgeler Türkçe; kod, dosya adları ve kod blokları orijinal dilindedir.
- `05_KOD_KESITLERI.md` içindeki kod blokları birebir kopyadır; yalnızca gizli bilgi
  taraması için gerekli yerlerde `***REDACTED***` kullanılmıştır (bkz. `MANIFEST.md`).
- Üretilen `.apk`, `docs/` ekran görüntüleri, `private-diagnostics/`, `tools/`, `images/`
  ve `ORBIT_Launcher_Design_Kit/` pakete dahil değildir.
- Bu pakette kaynak kodda değişiklik yapılmadı.

## Çapraz referans

- Commit/branch bilgisi pakete dahil edilmedi (kod klasörü ve git geçmişi harici AI'a
  görünmeyecek).
- `FEATURES.md`, `README.md` ve rapor dosyaları paket dışı bırakıldı; aynı olgular
  `01`–`06` altında yeniden, kesit referanslı olarak yazıldı.
