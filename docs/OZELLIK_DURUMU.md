# Warden Quick_Notes — V1 Özellik Durumu

Bu belge, `Warden_Quick_Notes_Tam_Proje_Plani.txt` içindeki 255 maddelik kataloğun
V1 kodundaki karşılığını gösterir. Plan V0/V1/V2 diye bölünmedi; uygulanabilen her şey tek sürümde toplandı.

İşaretler:

- ✅ Var: uygulamada çalışan bir karşılığı var.
- 🟡 Kısmen: basitleştirilmiş ya da sınırlı bir karşılığı var (not sütununda açıklanır).
- ❌ Yok: V1'de yok. Çoğu sunucu, hesap, yapay zekâ modeli veya ağır bir kütüphane gerektiriyor.

> Önemli: Bu ortamda Android emülatörü çalıştırılamadı (KVM yok). Kod derleniyor ve lint'ten geçiyor;
> birim testleri ve Robolectric veritabanı testleri geçiyor. Ancak hiçbir özellik gerçek cihazda
> elle denenmedi. Fast Note testleri FN-01..FN-15 cihazda yapılmalıdır.

## Fast Note (Bölüm 02)

| Şart | Durum | Not |
|---|---|---|
| Hızlı Ayarlar kutucuğu, izinsiz açılış | ✅ | `FastNoteTileService` + şeffaf `FastNoteActivity` (overlay izni yok) |
| Kilit ekranında açma | ✅ | `unlockAndRun` ile önce kilit açtırılır |
| Genişlik %90, 3:5 oran, üstte konum | ✅ | `FastNoteGeometry` (birim testli) |
| Üst tutamaç yalnız taşır, alt tutamaç yalnız boy değiştirir | ✅ | |
| Ekran ve klavye sınırları, sistem çubukları ve çentik | ✅ | `WindowInsets` (systemBars ∪ displayCutout, ime) |
| Konum ve boyutun yön başına saklanması ve sıfırlanması | ✅ | |
| Otomatik kayıt, taslak günlüğü, kapanışta kayıt | ✅ | 400 ms gecikmeli kayıt, `DraftStore`, `NonCancellable` |
| Revizyon çakışmasında sessizce ezmeme | ✅ | Çakışmada kopya oluşturulur (Robolectric testli) |
| Kapatma sorunu diyaloğu (kaydet / kopyala / tekrar dene) | ✅ | |
| Freeform penceresi | 🟡 | Ayarlardan seçilebilir, deneysel. Desteklenmeyen cihazda diyalog yöntemine düşer |
| Overlay / Bubbles yöntemi | ❌ | Plan gereği isteğe bağlı; izin gerektirmeyen yöntem seçildi |

## 4.1 Temel not işlemleri

| # | Özellik | Durum | Not |
|---|---|---|---|
| 001 | Sınırsız not | ✅ | |
| 002 | Düzenleme | ✅ | |
| 003 | Silme | ✅ | |
| 004 | Çoğaltma | ✅ | |
| 005 | Birleştirme | ✅ | |
| 006 | Bölme | ✅ | İmleç konumundan |
| 007 | Otomatik kaydetme | ✅ | |
| 008 | Geri alma | ✅ | |
| 009 | İleri alma | ✅ | |
| 010 | Sabitleme | ✅ | |
| 011 | Favoriler | ✅ | |
| 012 | Arşiv | ✅ | |
| 013 | Çöp kutusu | ✅ | Gün sayısı ayarlanabilir, sonra otomatik temizlenir |
| 014 | Silinenleri kurtarma | ✅ | |
| 015 | Salt okunur mod | ✅ | |

## 4.2 Metin düzenleyici

İçerik Markdown olarak saklanır. Biçimlendirme araç çubuğu Markdown işaretlerini ekler; önizleme bunları zengin metin olarak çizer.

| # | Özellik | Durum | Not |
|---|---|---|---|
| 016–019 | Kalın, italik, altı çizili, üstü çizili | ✅ | |
| 020 | Yazı tipi seçimi | 🟡 | Yalnız normal / eşaralıklı (kod); serbest yazı tipi seçimi yok |
| 021 | Yazı boyutu | ✅ | Editör yakınlaştırma + başlık seviyeleri |
| 022 | Yazı rengi | ❌ | |
| 023 | Vurgu rengi | 🟡 | Tek renk vurgu (`==metin==`) |
| 024 | Metin hizalama | ❌ | |
| 025 | Satır aralığı | 🟡 | Sabit, ferah satır yüksekliği; ayar yok |
| 026 | Harf aralığı | ❌ | |
| 027 | Paragraf girintisi | ✅ | Liste girinti / girinti azaltma |
| 028–029 | Üst ve alt simge | ✅ | |
| 030–035 | Başlık, madde, numara, onay kutusu, alıntı, ayırıcı | ✅ | |
| 036 | Tablo | ✅ | Tablo ekleme diyaloğu + Markdown tablo çizimi |
| 037–038 | Kod bloğu ve sözdizimi renklendirme | ✅ | Basit anahtar kelime / dize / yorum renklendirmesi |
| 039 | Markdown | ✅ | |
| 040 | Matematik formülleri | 🟡 | `$$...$$` blok olarak ayrı biçimde gösterilir; LaTeX dizgisi yapılmaz |
| 041 | Bul ve değiştir | ✅ | |
| 042 | Katlanabilir bölümler | ✅ | `+++ Başlık` ... `+++` |
| 043 | İçindekiler | ✅ | Gezinme diyaloğu ve nota ekleme |
| 044–045 | Kelime ve karakter sayacı | ✅ | |

## 4.3 Organizasyon

| # | Özellik | Durum | Not |
|---|---|---|---|
| 046–048 | Klasör, alt klasör, defter | ✅ | |
| 049 | Defter kapakları | 🟡 | Kapak rengi var; kapak görseli yok |
| 050–051 | Etiket ve alt etiket | ✅ | |
| 052 | Renk kategorileri | ✅ | |
| 053 | Özel simgeler | 🟡 | Klasör simgesi olarak emoji |
| 054 | Akıllı klasörler | ✅ | Son 24 saat, son 7 gün, yapılacak içeren, ekli, etiketsiz, kilitli |
| 055–057 | Toplu seçim, taşıma, silme | ✅ | |
| 058 | Sürükle bırak | ❌ | Yerine "başa taşı" ve özel sıralama var |
| 059–060 | Özel sıralama, tarihe göre sıralama | ✅ | |

## 4.4 Medya ve dosyalar

| # | Özellik | Durum | Not |
|---|---|---|---|
| 061 | Fotoğraf | ✅ | |
| 062 | Video | 🟡 | Dosya olarak eklenir, sistem oynatıcısıyla açılır |
| 063 | Ses dosyası | ✅ | |
| 064 | Ses kaydı | ✅ | `MediaRecorder` |
| 065–066 | PDF ve dosya ekleme | ✅ | PDF sistem görüntüleyicisinde açılır |
| 067 | GIF | 🟡 | Eklenir; animasyon oynatılmaz |
| 068 | Kameradan çekim | ✅ | |
| 069 | Belge tarama | ❌ | Kenar algılama / perspektif düzeltme yok |
| 070 | Görsel kırpma | ❌ | |
| 071–072 | Döndürme ve boyutlandırma | ✅ | |
| 073 | Metin arasına görsel | ✅ | `![](att:ID)` |
| 074 | Dahili medya oynatıcı | 🟡 | Yalnız ses (`MediaPlayer`); video harici oynatıcıda |
| 075 | Ek sıkıştırma | ✅ | Görseli küçültüp JPEG %85 olarak kaydetme |

## 4.5 Çizim ve el yazısı

| # | Özellik | Durum | Not |
|---|---|---|---|
| 076–081 | Serbest çizim, kurşun, tükenmez, dolma, fosforlu, silgi | ✅ | |
| 082–084 | Kalınlık, saydamlık, renk paleti | ✅ | |
| 085 | Basınç hassasiyeti | ✅ | Kalem basıncını destekleyen cihazlarda |
| 086 | Avuç içi algılama | 🟡 | "Yalnız kalem" modu |
| 087 | Kement seçimi | ❌ | |
| 088 | Cetvel | ✅ | Düz çizgi kilidi |
| 089 | Otomatik şekil düzeltme | 🟡 | Çizgi, dikdörtgen ve daire için basit sezgisel düzeltme |
| 090 | El yazısını metne çevirme | ❌ | Tanıma modeli gerekir |

## 4.6 Sayfa tasarımı

| # | Özellik | Durum | Not |
|---|---|---|---|
| 091 | Sonsuz tuval | ❌ | |
| 092–093 | A4 ve özel sayfa boyutu | 🟡 | Yalnız PDF çıktısında (sistem yazdırma diyaloğu) |
| 094–097 | Çizgili, kareli, noktalı, boş kâğıt | ✅ | Çizim tuvalinde |
| 098 | Özel arka plan | 🟡 | Not rengi |
| 099 | Sayfa numaraları | ❌ | |
| 100 | Sayfa yönü | 🟡 | Yalnız yazdırma diyaloğunda |
| 101 | Çok sütunlu düzen | 🟡 | Not listesi ızgara görünümü; not içinde yok |
| 102–103 | Hazır şablonlar, özel şablon | ✅ | |
| 104 | Yakınlaştırma | ✅ | |
| 105 | Serbest nesne yerleştirme | ❌ | |

## 4.7 Arama

| # | Özellik | Durum | Not |
|---|---|---|---|
| 106–110 | Tüm notlarda, not içinde, anlık, vurgulu, etikete göre arama | ✅ | Room FTS4 (unicode61, Türkçe uyumlu) |
| 111 | Tarih filtresi | ✅ | |
| 112 | Dosya türü filtresi | 🟡 | "Ekli dosyası olan"; türe göre ayrım yok |
| 113–115 | Klasör filtresi, tam ifade, büyük-küçük harf | ✅ | |
| 116 | OCR | ❌ | |
| 117 | PDF içinde arama | ❌ | |
| 118 | El yazısında arama | ❌ | |
| 119–120 | Arama geçmişi, kayıtlı aramalar | ✅ | |

## 4.8 Görev ve planlama

| # | Özellik | Durum | Not |
|---|---|---|---|
| 121–126 | Yapılacaklar, alt görevler, hatırlatıcı, tekrar, son tarih, öncelik | ✅ | |
| 127 | Takvim görünümü | ✅ | Aylık ızgara |
| 128–130 | Günlük, haftalık, aylık planlayıcı | ✅ | |
| 131 | Kanban | ✅ | Yapılacak / Yapılıyor / Bitti |
| 132 | İlerleme göstergeleri | ✅ | Görev ve onay kutusu ilerlemesi |
| 133 | Tamamlanan görev geçmişi | ✅ | |
| 134 | Alışkanlık takibi | ✅ | Seri sayısı ve son 7 gün |
| 135 | Takvim entegrasyonu | 🟡 | Sistem takvimine etkinlik olarak gönderme; iki yönlü eşitleme yok |

## 4.9 Bağlantılı bilgi

| # | Özellik | Durum | Not |
|---|---|---|---|
| 136–137 | Notlar arası bağlantı, geri bağlantılar | ✅ | `[[note:ID\|başlık]]` |
| 138 | Bağlantı önizlemesi | ❌ | Bağlantıya dokununca not doğrudan açılır; önizleme yok |
| 139 | Bilgi grafiği | ✅ | Basit kuvvet yerleşimli graf |
| 140 | Zihin haritası | ❌ | |
| 141–142 | Blok referansı, başlığa bağlantı | ❌ | |
| 143 | Harici web bağlantıları | ✅ | |
| 144–145 | Kaynakça, dipnot | ❌ | |
| 146 | Özel içerik türleri | 🟡 | Şablonlar ve bağlam etiketi |
| 147 | Metadata | ✅ | Not bilgisi ekranı |
| 148 | İlişkili not önerileri | ❌ | |
| 149 | Gömülü notlar | ❌ | |
| 150 | Veritabanı görünümleri | ❌ | |

## 4.10 Güvenlik ve gizlilik

| # | Özellik | Durum | Not |
|---|---|---|---|
| 151 | PIN | ✅ | PBKDF2 özeti |
| 152 | Parola | ❌ | Yalnız sayısal PIN |
| 153–154 | Parmak izi, biyometrik | ✅ | |
| 155 | Tekil not kilidi | ✅ | Erişim kilidi; içerik ayrıca şifrelenmez |
| 156 | Klasör kilidi | ❌ | |
| 157 | Yerel veri şifreleme | ❌ | Veritabanı şifrelenmiyor (SQLCipher eklenmedi) |
| 158 | Uçtan uca şifreli eşitleme | ❌ | Eşitleme yok |
| 159 | Otomatik kilitlenme | ✅ | |
| 160 | Önizlemeyi gizleme | ✅ | `FLAG_SECURE` |
| 161 | Kurtarma anahtarı | ❌ | |
| 162 | Minimum izin | ✅ | İnternet izni yok |
| 163 | İsteğe bağlı telemetri | ✅ | Hiç telemetri yok |
| 164 | Hesapsız kullanım | ✅ | |
| 165 | Şifreli yedek | ✅ | AES-256-GCM + PBKDF2 |

## 4.11 Depolama ve kurtarma

| # | Özellik | Durum | Not |
|---|---|---|---|
| 166–167 | Çevrimdışı, yerel depolama | ✅ | |
| 168–172 | Bulut, otomatik ve manuel eşitleme, cihazlar arası aktarım, çakışma çözümü | ❌ | Sunucu yok. Aktarım yalnız yedek dosyasıyla yapılır; geri yüklemede daha yeni olan not korunur |
| 173 | Sürüm geçmişi | ✅ | |
| 174–176 | Otomatik ve manuel yedek, geri yükleme | ✅ | WorkManager ile günlük yedek |
| 177 | Depolama kullanımı | ✅ | |
| 178 | Bozuk kayıt kurtarma | 🟡 | Kaydedilmemiş taslak günlükten geri yüklenir; veritabanı bütünlük kontrolü yok |
| 179 | Yedek bütünlüğü | ✅ | sha256 manifestosu |
| 180 | Atomik kayıt | ✅ | Transaction + revizyon kontrolü |

## 4.12 İçe ve dışa aktarma

| # | Özellik | Durum | Not |
|---|---|---|---|
| 181–182 | TXT, PDF | ✅ | PDF, sistem yazdırma diyaloğuyla |
| 183 | DOCX | ❌ | |
| 184–185 | Markdown, HTML | ✅ | |
| 186–187 | PNG, JPEG | 🟡 | Yalnız çizimler |
| 188–189 | JSON, ZIP | ✅ | |
| 190–192 | TXT, Markdown, HTML içe aktarma | ✅ | |
| 193 | Diğer uygulamalardan aktarım | ❌ | |
| 194–195 | Yazdırma, toplu dışa aktarma | ✅ | |

## 4.13 Arayüz

| # | Özellik | Durum | Not |
|---|---|---|---|
| 196–200 | Açık, koyu, AMOLED, sistem teması, vurgu rengi | ✅ | |
| 201 | Özel uygulama simgesi | ❌ | |
| 202–205 | Kart, liste, ızgara, kompakt görünüm | ✅ | |
| 206 | Ayarlanabilir araç çubuğu | 🟡 | Çalışma moduna göre (Basit / Gelişmiş / Profesyonel) değişir; tek tek düzenlenemez |
| 207–208 | Tam ekran düzenleme, odak modu | ✅ | |
| 209 | Yatay ekran | ✅ | Fast Note geometrisi yöne göre ayrı saklanır |
| 210 | Tablet | 🟡 | Uyarlanabilir ama ayrı iki bölmeli düzen yok |

## 4.14 Paylaşım ve entegrasyon

| # | Özellik | Durum | Not |
|---|---|---|---|
| 211–212 | Metin ve dosya olarak paylaşma | ✅ | |
| 213–217 | Bağlantıyla paylaşma, ortak düzenleme, izinler, yorumlar, değişiklik izleme | ❌ | Sunucu gerekir |
| 218 | Web sayfası kaydetme | 🟡 | Paylaşılan bağlantı ya da metin not olur; sayfa indirilmez |
| 219 | Android paylaşım menüsü | ✅ | |
| 220–221 | Not widget'ı, hızlı not widget'ı | ✅ | |
| 222 | Arama widget'ı | 🟡 | Uygulama kısayolu olarak var; ayrı widget yok |
| 223 | Uygulama kısayolları | ✅ | |
| 224 | Klavye kısayolları | ❌ | |
| 225 | Eklenti sistemi | ❌ | |

## 4.15 Akıllı özellikler

| # | Özellik | Durum | Not |
|---|---|---|---|
| 226 | Yazım denetimi | 🟡 | Android klavyesinin kendi denetimi |
| 227 | Dil bilgisi denetimi | ❌ | |
| 228 | Başlık önerisi | 🟡 | Başlık boşsa listede ilk satır gösterilir |
| 229–230 | Etiket önerisi, akıllı tarih algılama | ❌ | |
| 231 | Sesten metne | 🟡 | Klavyenin ses girişiyle |
| 232–240 | Sesli okuma, özet, çeviri, yeniden yazma, soru üretme, bilgi kartı, soru sorma, anlamsal arama, yerel yapay zekâ | ❌ | Model veya servis gerekir |

## 4.16 Performans ve erişilebilirlik

| # | Özellik | Durum | Not |
|---|---|---|---|
| 241 | Lite modu | ✅ | Liste önizlemeleri kısalır, animasyonlar azalır |
| 242–247 | Düşük RAM, hızlı açılış, akıcı kaydırma, büyük not, tembel medya yükleme, pil | 🟡 | LazyColumn, görsel önbelleği, tembel yükleme var; cihazda ölçülmedi |
| 248 | Çökme sonrası kurtarma | ✅ | Taslak günlüğü |
| 249 | Ekran okuyucu | 🟡 | Simgelerde `contentDescription` var; TalkBack ile denenmedi |
| 250–251 | Yüksek kontrast, ölçeklenebilir yazı | ✅ | |
| 252 | Çoklu dil | ❌ | Yalnız Türkçe |
| 253 | Sağdan sola yazı | 🟡 | Compose'un yerleşik desteği; denenmedi |
| 254 | Erişilebilir dokunma alanları | 🟡 | Material bileşenlerinin varsayılan 48 dp alanı; ayrıca denetlenmedi |
| 255 | Azaltılmış animasyon | ✅ | |
