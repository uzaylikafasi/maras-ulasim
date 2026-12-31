<p align="center">
  <img src="docs/banner.png" alt="Kahramanmaraş silueti ve hat çizgileri üzerinde Maraş Ulaşım simgesi ve yazısı" width="100%">
</p>

<h1 align="center">Maraş Ulaşım</h1>

<p align="center">
  Kahramanmaraş otobüslerini haritada canlı izle, durağa yaklaşan otobüsleri gör.<br>
  Durağı ana ekrana ya da bildirime sabitle; internet zayıfken tahminle devam et.
</p>

<p align="center">
  <a href="https://github.com/uzaylikafasi/maras-ulasim/releases/latest">
    <img src="https://img.shields.io/badge/APK_indir-son_s%C3%BCr%C3%BCm-0E6A7A?style=for-the-badge" alt="Son sürümün APK dosyasını indir">
  </a>
</p>

<p align="center">
  <img src="https://img.shields.io/github/v/release/uzaylikafasi/maras-ulasim?color=0E6A7A&label=s%C3%BCr%C3%BCm" alt="Son sürüm">
  <img src="https://img.shields.io/badge/Android-6.0%2B-0E6A7A" alt="Android 6.0 ve üzeri">
  <a href="LICENSE"><img src="https://img.shields.io/badge/lisans-MIT-0E6A7A" alt="MIT lisansı"></a>
</p>

> [!IMPORTANT]
> Bağımsız bir uygulamadır; belediye veya Kahramankart'ın resmî uygulaması değildir. Varış süreleri kaynağın tahminidir.

<table>
  <tr>
    <td align="center"><img src="docs/ekran/harita.png" width="170" alt="Açık temada H/1 hattının güzergâhı ve canlı otobüsler"></td>
    <td align="center"><img src="docs/ekran/durak.png" width="170" alt="Durak menüsü ve yaklaşan otobüsler"></td>
    <td align="center"><img src="docs/ekran/cevrimdisi.png" width="170" alt="Bağlantı yokken durakta çevrimdışı tahmin kartı"></td>
    <td align="center"><img src="docs/ekran/ayarlar.png" width="170" alt="Tema, koyu harita ve çevrimdışı mod ayarları"></td>
    <td align="center"><img src="docs/ekran/diger.png" width="170" alt="Ayarlar, duyurular, bildirimler ve bağlantıların bulunduğu Diğer ekranı"></td>
  </tr>
  <tr>
    <td align="center">Canlı otobüsler</td>
    <td align="center">Durak menüsü</td>
    <td align="center">Çevrimdışı tahmin</td>
    <td align="center">Ayarlar</td>
    <td align="center">Diğer</td>
  </tr>
</table>

<p align="center">
  <a href="#neden-yaptım">Neden yaptım?</a> ·
  <a href="#neler-yapabilirsin">Özellikler</a> ·
  <a href="#kurulum">Kurulum</a> ·
  <a href="#nasıl-kullanılır">Kullanım</a> ·
  <a href="#nasıl-çalışır">Nasıl çalışır?</a> ·
  <a href="#kullanılan-teknolojiler">Teknolojiler</a> ·
  <a href="#geliştirme">Geliştirme</a>
</p>

## Neden yaptım?

Kahramanmaraş'ta otobüs saatini öğrenmek için kullanılan mevcut uygulama bana yeterince kararlı gelmiyordu. Durakta beklerken istediğim şey basitti: otobüs nerede, kaç dakikaya gelir? Maraş Ulaşım bu soruya hızlı cevap vermek için yazıldı. Açık kaynak harita kullanıyor, sık kullandığın hatları öne çıkarıyor ve internet zayıfken bile tahmin göstermeye devam ediyor.

## Neler yapabilirsin?

- **Canlı harita:** En çok 4 hattı gidiş ve dönüş yönleriyle aynı anda izle.
- **Durak bilgisi:** Durağa dokun, en yakın 3 otobüsü gör; kalabalık duraklarda gerisi "Tümünü göster" ile açılır. Uğrayan hatlar katlanır.
- **Yakındaki duraklar:** Konumuna yakın durakları ve geçen hatları bul.
- **Widget'lar:** Durak (boyuna göre 1, 3 ya da 6 otobüs), Sıradaki otobüs ve Favori duraklar. Durak kartındaki "Ana ekrana ekle" ile tek dokunuşta.
- **Bildirime sabitle:** Durağın sonraki 4 otobüsü bildirimde ve kilit ekranında; en çok 90 dakika, kaydırınca kapanır.
- **Favoriler:** Hat, durak ve plaka kaydet.
- **Bildirim ve takip:** Otobüs belirli dakikaya gelince uyarı al; okul ve iş hatırlatmaları kur.
- **Bağlantı yokken:** Canlı veri 3 saniyede gelmezse (internet hiç yoksa hemen) son canlı veriden geri sayılır: 4 dakika önce "10 dk" görülen otobüs "~6 dk" olur. 15 dakikadan eski veride tarifeden tahmin edilir. Bağlantı gelince beklemeden canlı veriye döner. Bu süreler mor renkte ve etiketli görünür.
- **Gündüz ve gece:** Açık gri gündüz, lacivert gece haritası. Hat renkleri her iki haritada da okunacak kontrastta.
- **Güncelleme:** Yeni sürümleri günde bir kontrol eder.

<details>
<summary>Daha fazla ayrıntı</summary>

- **Tahmin:** Ayar gerektirmez. Model küçük bir dosyadır, günde bir kez kendiliğinden güncellenir. Tahmin otobüsün gerçek konumu değildir; anahtar ya da hız sınırı hataları tahminle gizlenmez.
- **Widget yenileme:** Android arka planda en sık 15 dakikada bir izin verir. Widget verinin saatini yazar, 10 dakikadan eskiyse "veri eski" der; Yenile düğmesi hemen günceller. Durak bildirime sabitliyken aynı durağın widget'ı da 30 saniyede bir güncellenir.
- **Koyu tema:** Ayarlar > Tema. “Koyu temada koyu harita” kapatılırsa harita açık kalır.
- **Daha hafif harita:** Duraklar yalnız yakından görünür; şehir ölçeğinde gizlenir. Konum yaklaşık 30 saniyede bir sorgulanır.
- **Bildirimler:** Bildirimler > Otobüs ekle ile durak ve otobüs seç. Arka planda en çok iki saat takip edilir. Süresi bilinmeyen otobüs için uyarı verilmez.
- **Süre payları:** Canlı varış süresine, ölçülen durak ve kırmızı ışık beklemesi kendiliğinden eklenir. [Ölçüm notları](docs/eta-arastirma.md).

</details>

## Kurulum

1. [Son sürümün sayfasını aç](https://github.com/uzaylikafasi/maras-ulasim/releases/latest) ve telefonuna uyan APK'yı indir:

   | Telefonun | İndirilecek dosya |
   |---|---|
   | Android 8.0 ve üzeri (çoğu telefon) | `maras-ulasim-vX.Y.Z-arm64.apk`; açılmazsa `maras-ulasim-vX.Y.Z.apk` |
   | **Android 6.0 ve 7.x (eski telefon, ör. Galaxy J7)** | **`maras-ulasim-vX.Y.Z-android6.apk`** |
   | Android 6.0 ve üzeri, eski ve zayıf telefonlar için haritasız hafif sürüm | `maras-ulasim-vX.Y.Z-lite.apk` |

2. APK dosyasını aç.
3. Android sorarsa, dosyayı açtığın uygulamaya “bilinmeyen kaynaklardan yükleme” izni ver ve kurulumu bitir.

> [!NOTE]
> Android 6 APK'sı ayrı bir dosyadır; normal APK Android 8.0 ister ve eski telefona kurulmaz. Android 8 ve üzerinde `-android6` dosyasını kullanma. Play Store dışından kurulumda Play Protect uyarı gösterebilir. Android 6 APK'sı henüz gerçek bir Android 6 cihazında denenmedi.

## Nasıl kullanılır?

Sabah okula giden H/1 otobüsünü takip etmek için:

1. **Ara** sekmesine `H/1` yaz ve hattı seç. Güzergâh ve şu an yoldaki otobüsler haritada belirir.
2. Bineceğin durağa dokun. Durağa yaklaşan otobüsler ve kalan süreleri listelenir.
3. Durak kartında **Ana ekrana ekle**'ye dokun: durağın widget'ı ana ekrana gelir. Evden çıkarken **Bildirime sabitle** ile otobüsleri kilit ekranından izle.
4. Evden çıkmadan önce **Bildirimler > Otobüs ekle** ile durağı ve otobüsü seç, kaç dakika kala uyarılmak istediğini belirle. Otobüs o süreye gelince bildirim gelir.
5. Bağlantı koparsa durak kartı tahmine geçer; süreler mor renkte ve "tahmin" etiketiyle görünür.

## Nasıl çalışır?

Uygulama veriyi doğrudan belediye sistemine değil, aradaki [Maraş Ulaşım API](https://mithrixa.com/ulasim-api/docs)'sine sorar ([kaynak kodu](https://github.com/uzaylikafasi/kahramankart-ulasim-api)). Bu API, Kahramankart ulaşım servisindeki hat, durak, canlı araç ve sefer saati verilerini tek, düzenli bir biçime çevirir. Uygulama haritayı MapLibre ile OpenFreeMap karolarından çizer, canlı otobüsleri yaklaşık 15 saniyede bir yeniler (bağlantı kötüyse aralık uzar).

Canlı yanıt 3 saniyede gelmezse ya da internet yoksa önce son kayıtlı yanıt, o da yoksa çevrimdışı model kullanılır: sefer saatleri ve geçmiş ölçümlerden üretilen küçük bir dosya (yaklaşık 400 KB). Uygulamanın içinde bir kopyası gelir, günde bir kez arka planda güncellenir. Ayrıntılar: [model şeması](docs/offline-model-sema.md), [varış süresi ölçümleri](docs/eta-arastirma.md).

```mermaid
flowchart LR
  K[Kahramankart<br>ulaşım servisi] --> A[Maraş Ulaşım API]
  A -->|canlı otobüs, durak, hat| U[Android uygulaması]
  A -->|günde bir| M[Çevrimdışı model]
  M --> U
  H[OpenFreeMap<br>OpenStreetMap] -->|harita karoları| U
```

## Kullanılan teknolojiler

| Parça | Ne kullanıldı | Neden |
|---|---|---|
| Dil ve arayüz | Kotlin, Jetpack Compose, Material 3 | Widget, bildirim ve arka plan işleri Android'e özgü; yerel uygulama bunları en sorunsuz yapıyor. |
| Harita | MapLibre Native, OpenFreeMap, OpenStreetMap | Açık kaynak ve ücretsiz; anahtar ya da kota derdi yok. Harita kodu küçük bir katmanda tutuldu, kütüphane değişirse uygulamanın geri kalanı etkilenmesin diye. |
| Ağ | OkHttp | Kısa zaman aşımlarıyla zayıf bağlantıda ekranın donmasını önlemek için; büyük model dosyası ayrı, uzun süreli istemciyle iner. |
| Yerel veri | DataStore | Favoriler, ayarlar ve hatırlatmalar küçük veriler; veritabanı gerektirmiyor. |
| Widget | Jetpack Glance | Widget'ı Compose benzeri kodla, gündüz/gece renkleri ve boyuta göre düzenle yazmak için. |
| Arka plan | WorkManager | Çevrimdışı modeli ve güncellemeleri pili yormadan, Android'in uygun gördüğü zamanda indirmek için. |
| Derleme | Gradle (Kotlin DSL) | Android'in standart derleme aracı. ARM64 Linux'ta (Raspberry Pi) da derlenebiliyor. |

<details>
<summary>Proje yapısı</summary>

```text
app/src/main/java/com/uzaylikafasi/marasulasim/
  data/      API istemcisi, modeller, çevrimdışı model, yerel kayıt, ortak varış önbelleği
  ui/        Compose ekranları, tema, harita, görünüm modeli
  widget/    Glance widget'ları, durak seçimi, yenileme
  *.kt       bildirimler, hatırlatmalar, widget, güncelleme denetimi
app/src/test/  birim testleri
docs/          ölçüm notları, model şeması, ekran görüntüleri
tools/         harita stili üretici (harita_stili.py)
surumler/      Raspberry Pi'de derlenmiş APK'lar
```

</details>

## Geliştirme

```sh
./gradlew :app:assembleDebug        # geliştirme sürümü
./gradlew :app:testDebugUnitTest    # birim testleri
./gradlew :app:assembleRelease -Peski=true   # Android 6.0+ için ayrı APK (minSdk 23)
./gradlew :app:assembleRelease -Plite=true   # Haritasız hafif APK (MapLibre yok, minSdk 23)
./gradlew :app:assembleDebug -PPUSULA_GIZLI=false   # Bir özelliği kapatarak derle; liste: ozellikler.properties
```

<details>
<summary>İmzalı sürüm ve Raspberry Pi derlemesi</summary>

Yayın imzası depoda yoktur. `~/.config/maras-ulasim-imza/signing.properties` dosyası (veya `MARAS_SIGNING` ortam değişkeni) varsa `assembleRelease` imzalı APK üretir. Raspberry Pi gibi ARM64 Linux makinelerde `./build-pi.sh` kullanılabilir. `-Peski=true` ile derlenen APK `maras-ulasim-vX.Y.Z-android6.apk` adıyla yayına eklenir; uygulama kendini güncellerken kendi türünün dosyasını seçer.

</details>

## Katkı ve geri bildirim

Hata ya da öneri için [Issues](https://github.com/uzaylikafasi/maras-ulasim/issues) sayfasından kayıt açabilirsin. Mümkünse ekran görüntüsü, hat ve durak adını ekle.

## Lisans

[MIT lisansı](LICENSE). Üçüncü taraf lisansları: [THIRD_PARTY_NOTICES.txt](THIRD_PARTY_NOTICES.txt).
