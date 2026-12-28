# Yapılacaklar

Bir işe başlayan, maddenin sonuna adını yazsın. Ekran değiştiren işlerde önce taslak gösterilir.

## Sırada

- [ ] [PR #4](https://github.com/uzaylikafasi/maras-ulasim/pull/4) (ortak bekleme payı, serbest harita, il haritası): son commit'i derle, telefonda dene, birleştir. Önce il haritasının kendiliğinden inip inmeyeceğine karar ver.

## Yeni özellikler

- [ ] **Ulaşım kartı ve bakiye.** Kullanıcı kartını ekler, bakiyesini görür. Önce Kahramankart'tan bakiyenin çekilip çekilemediğine bak; çekilemiyorsa bakiyeyi kullanıcı elle girer.
- [ ] **Durak takibi.** "Bildirime sabitle" (`StopPin.kt`) bugün bir durağı en çok 90 dakika gösteriyor. Eksik olan: takip edilen durağın ana ekranda az yer kaplayan bir satırda da görünmesi ve bunun ayarlardan açılması.
- [ ] **Hat takip widget'ı.** Durak, Sıradaki otobüs ve Favori duraklar var; hat için olan yapılmadı.
- [ ] **Android 16 canlı bildirimi.** Kalan süre durum çubuğunda görünür. `compileSdk` 36 ister. Notlar: `docs/2.0/widget-arastirma.md`.
- [ ] **Hatırlatmada sefer bilgisi.** Okul ve iş hatırlatması şimdi yalnız "hat ve sefer bilgilerini kontrol et" diyor; favori hattın sıradaki seferini yazsın.

## Düzeltme ve bakım

- [ ] Çevrimdışı tahmin: Kasım'da bir durakta 13 dakika sapma görüldü. Yeni modelle yeniden ölç.
- [ ] Varış süresi düzeltmesi tek bir öğleden sonra, merkez duraklarda ölçüldü. Sabah ve akşam yoğunluğunda, dış mahalle hatlarında da ölç (`tools/eta/`).
- [ ] Haritadan bir hat kaldırılınca kalan hatların rengi değişebiliyor: `lineColorFor` rengi listedeki sıraya göre veriyor.
- [ ] APK'yı küçült: R8 kapalı (`isMinifyEnabled = false`). arm64 dosyası 25 MB, genel dosya 44 MB. Açınca harita, widget ve bildirimler telefonda denenmeli.
- [ ] README: "Süre payları" satırı 2.1.0'da kaldırılan ayarı anlatıyor; indirme tablosunun lite satırı da bozuk.

## Telefonda denenecekler

2.0 ve 2.1 telefonda denenmeden yayınlandı.

- [ ] Widget'lar, "Ana ekrana ekle", "Bildirime sabitle", varış uyarısı
- [ ] Gerçek bir Android 6 telefonda kurulum ve uygulama içi güncelleme
- [ ] Lite sürüm
- [ ] Android 14 ve 15'te uzun takip ve pil kullanımı
- [ ] Tablette açık temayla açılış (harita yüklenirken siyah ekran kalmamalı)
- [ ] `src/androidTest` testleri

## Varış süresi

- [ ] Otobüs takip sistemi veriyi doğrudan kaynaktan çekiyor, kırmızı ışık ve durak bekleme sürelerini eklemiyor. Varış süresi hesabına bu bekleme sürelerini ekle.
