# Warden Quick_Notes

Çevrimdışı çalışan, hesap gerektirmeyen bir Android not uygulaması.
Öne çıkan özelliği **Fast Note**: Hızlı Ayarlar'daki kutucuğa dokunduğunuzda,
overlay izni istemeden ekranın üstünde küçük bir not penceresi açılır.

- Ürün planı: [`docs/Warden_Quick_Notes_Tam_Proje_Plani.txt`](docs/Warden_Quick_Notes_Tam_Proje_Plani.txt)
- Katalogdaki 255 maddenin durumu: [`docs/OZELLIK_DURUMU.md`](docs/OZELLIK_DURUMU.md)

## Özellikler (özet)

- **Fast Note**
  - Pencere ekran genişliğinin %90'ı kadardır, 3:5 oranlıdır ve üstte açılır.
  - Üst tutamaç yalnız taşır, alt tutamaç yalnız yüksekliği değiştirir.
  - Konum ve boyut ekran yönü başına saklanır.
  - Otomatik kaydeder ve taslak günlüğü tutar.
  - Çakışmada notun üzerine yazmaz, kopya oluşturur.
- **Notlar**
  - Markdown tabanlı düzenleyici: başlık, liste, onay kutusu, tablo, kod, formül, katlanabilir bölüm.
  - Bul ve değiştir, içindekiler, geri alma ve ileri alma.
  - Klasör, defter, alt etiket, akıllı klasör, renk kategorisi.
  - Sabitleme, favori, arşiv, çöp kutusu.
  - Birleştirme, bölme, sürüm geçmişi.
- **Medya**: fotoğraf, kamera, ses kaydı, dosya ve PDF eki; kalem, fosforlu, silgi, cetvel ve şekil düzeltmeli çizim.
- **Arama**: FTS4 tam metin arama; tam ifade, büyük/küçük harf, tarih ve ek filtreleri; arama geçmişi, kayıtlı aramalar.
- **Planlama**
  - Görevler: alt görev, öncelik, son tarih, hatırlatıcı, tekrar.
  - Takvim, haftalık görünüm, Kanban, alışkanlık takibi.
- **Bağlantılar**: notlar arası bağlantı, geri bağlantılar, bilgi grafiği.
- **Güvenlik**
  - PIN ve biyometrik kilit, not kilidi, otomatik kilitlenme, ekran görüntüsünü engelleme.
  - İnternet izni yok.
- **Yedek ve aktarım**
  - AES-256-GCM ile isteğe bağlı şifreli ZIP yedeği ve bütünlük kontrolü.
  - Otomatik günlük yedek.
  - TXT, Markdown, HTML ve JSON olarak dışa aktarma; PDF ve yazdırma; içe aktarma.
- **Arayüz**
  - Açık, koyu, AMOLED ve sistem teması; vurgu rengi.
  - Kart, liste, ızgara ve kompakt görünüm.
  - Odak modu, Lite modu, yüksek kontrast, azaltılmış animasyon.
- **Entegrasyon**: paylaşım menüsü, hızlı not widget'ı, uygulama kısayolları.

## Derleme

Gereksinimler: JDK 17 ve Android SDK 35 (`local.properties` içinde `sdk.dir`).

```bash
./gradlew :app:assembleDebug        # APK: app/build/outputs/apk/debug/app-debug.apk
./gradlew :app:testDebugUnitTest    # birim ve Robolectric testleri
./gradlew :app:lintDebug
```

Ağ erişimi kısıtlıysa Robolectric, Android çalışma zamanı jar'larını indiremeyebilir.
Bu durumda jar'ları önceden bir klasöre indirip yolunu verin:

```bash
./gradlew :app:testDebugUnitTest -ProbolectricDepsDir=/klasor/yolu
```

### İmzalı release APK

Release imzası için proje köküne `keystore.properties` koyun (bu dosya ve anahtar git'e girmez):

```properties
storeFile=signing/warden-release.jks
storePassword=...
keyAlias=warden
keyPassword=...
```

```bash
./gradlew :app:assembleRelease      # APK: app/build/outputs/apk/release/app-release.apk
```

Dosya yoksa release derlemesi imzasız üretilir. Anahtarı kaybetmeyin: kurulu uygulamayı güncellemek için aynı anahtar gerekir.

- Teknoloji: Kotlin, Jetpack Compose (Material 3), Room (FTS4), DataStore, WorkManager, AndroidX Biometric.
- minSdk 24, targetSdk 35.

## Test durumu

- 41 JVM / Robolectric testi geçiyor. Kapsadıkları:
  - Fast Note geometrisi;
  - Markdown;
  - biçimlendirme;
  - geri alma geçmişi;
  - şifreleme;
  - yedek kodlayıcısı;
  - veritabanı: kayıt, revizyon çakışması, Türkçe tam metin arama, çöp kutusu, birleştirme ve bölme, bağlantılar, şifreli yedekten geri yükleme, tekrarlanan görevler.
- Uygulama henüz gerçek bir cihazda ya da emülatörde çalıştırılmadı. Plandaki FN-01..FN-15 Fast Note testleri cihazda yapılmalı.
