# Değişiklik günlüğü

Biçim: [Keep a Changelog](https://keepachangelog.com/tr-TR/1.1.0/). Sürümler [SemVer](https://semver.org/lang/tr/).

## [Yayınlanmadı]

### Değişti
- Durak ve kırmızı ışık beklemesi için eklenen pay artık her yerde aynı: durak ekranı, otobüs ayrıntısı, otobüs ekleme, takip kartı, varış uyarıları, widget'lar ve sabit durak bildirimi aynı süreyi gösterir. Pay 2.1.0'da ölçülen düzeltmedir, üstüne ikinci kez eklenmez.
- Varış uyarıları artık ekrandaki süreye göre çalışır (önceden kaynağın beklemesiz süresine göre, genelde erken). Takip kartında en erken süre de yazar.
- Otobüsün sıradaki durağı bakılan duraksa pay kalkar; birden değil bir dakikada azalarak, ekrandaki süre birkaç dakika düşmesin diye.
- Eski veri eski görünür: veri gecikince widget "canlı" yerine verinin saatini, bekleyen ekran ve takip kartı "son veri" yazar.
- Yukarıdaki değişikliklerin, il haritasının ve pusulanın her biri derleme zamanı anahtarıyla kapatılabilir: `ozellikler.properties`. Kapalı olan 2.1.0'daki gibi davranır.

### Harita
- İnternet varken bütün harita serbest; açılış yine Kahramanmaraş'ta.
- İnternet yokken harita Kahramanmaraş'la sınırlanır: ilin dışı düz zemin rengiyle örtülür, dışarı kaydırılamaz ve uzaklaştırılamaz (lite sürümde altlık harita yok).
- Ayarlar > Çevrimdışı Maraş haritası: ilk açılışta kendiliğinden telefona iner (yaklaşık 25 MB; tarifesiz Wi-Fi beklenir, yarım kalırsa sürer), internet yokken kullanılır. Vazgeçilir ya da silinirse yeniden inmez, istenince aynı yerden başlatılır.
- Harita döndürülünce sağ üstte çıkan pusula kaldırıldı; döndürme aynı.

### Başarım
- Harita, durak ve güzergâhları yalnız veri ya da ayar değişince yeniden hazırlıyor; duran otobüsler her karede yeniden çizilmiyor.
- Işık öğrenme ve ayarlardaki çevrimdışı model bilgisi arka planda okunuyor.

### Düzeltildi
- Bağlantı kopunca son canlı veriden geri sayım beklemesiz süreyle yapılıyordu; widget ve bildirimde süre birden birkaç dakika kısalabiliyordu.
- İki yenileme arasında süre 45 saniyeye kadar geri uzuyorsa önceki süre korunur.

## [2.1.0] - 2026-12-08

### Eklendi
- Lite sürüm (`maras-ulasim-vX.Y.Z-lite.apk`): eski ve zayıf telefonlar için küçük, haritasız APK (Android 6+). Seçili hatların durakları, güzergâh çizgisi ve canlı otobüsler şematik çizilir.
- Arama geçmişi: son 8 arama, tek tek ya da hepsi silinebilir.
- Mahalle araması: mahalle adını yazınca o mahalledeki duraklar listelenir (mahalle bilgisi OpenStreetMap'ten, internetsiz de çalışır).

### Değişti
- Varış süreleri düzeltilmiş gösterilir. Kaynağın süresi otobüsün durakta ve trafikte beklemesini saymadığı için genelde 2 dakika kadar erken kalıyordu; 260 gerçek varışla ölçülen düzeltmeyle ortalama sapma 130 saniyeden 70 saniyeye indi. Otobüs ayrıntısında "en erken" süre de görünür.
- Yeni uygulama simgesi: konum iğnesi içinde otobüs, sarı tabela ve farlar, petrol rengi zemin. Bildirim simgesi de sadeleşti.
- Koyu temada hat çizgileri daha koyu ve sakin tonlarda; gece haritasında göz almıyor.
- Otobüs ayrıntısı düz pencere yerine alt panel: kalan süre, sonraki durak, hız ve tek dokunuşla izle / uyarı kur / plakayı favorile / hattın durakları.
- Ayarlar, Diğer ve hat paneli kart düzeninde.
- Aramada sabit duran H/1 önerisi ve örnek yazılar kalktı.

### Kaldırıldı
- Deneysel "durak payı", "kırmızı ışık payı" ve "kaynak süresi" ayarları; yerlerini ölçülmüş düzeltme aldı.

### Düzeltildi
- Android 6'da uygulama içi güncelleme indirilen dosyayı kuramıyordu; artık kurulum ekranı açılıyor.
- Ayarlarda tema açıklamaları 2.0'daki renklerle uyuşmuyordu.
- Harita durak menzilinde 1,5 km seçeneği "1 km" yazıyordu.

## [2.0.0] - 2026-12-08

### Eklendi
- Widget'lar: Durak (boyuna göre 1, 3 ya da 6 otobüs), Sıradaki otobüs ve Favori duraklar. Durak seçme ekranı, sonradan durağı değiştirme, Yenile düğmesi, verinin saati ve canlı/tahmin/eski durumu.
- Durak kartında "Ana ekrana ekle" ve "Bildirime sabitle". Sabit bildirim sonraki 4 otobüsü gösterir, en çok 90 dakika sürer, kaydırınca kapanır.
- Varış kartında büyük dakika ve canlı/tahmin işareti.

### Değişti
- Yeni görünüm: petrol rengi vurgu, Inter yazı tipi, yüzen alt menü, sade kartlar. Turuncu ve amber renkler kalktı.
- Harita: siyah gece haritası yerine lacivert, gündüz haritası açık gri. Stil uygulamayla geliyor, harita daha hızlı açılıyor.
- Hat renkleri iki tema için ayrı; her renk kendi haritasında okunacak kontrastta.
- Çevrimdışı mod seçimi (Düğme/Otomatik/Kapalı) kalktı. Canlı veri 3 saniyede gelmezse (internet hiç yoksa hemen) durakta son canlı veriden geri sayılır; 15 dakikadan eskiyse tarifeden tahmin edilir. Bağlantı gelince beklemeden canlı veriye döner.
- Durak listesi açılışta bir kez, arka planda okunuyor.
- Gereksiz açıklama yazıları kısaltıldı.

### Düzeltildi
- Uygulama açılırken "Harita yükleniyor" yazısının sekme değiştirene kadar kalması.
- Otobüs takibinin telefonu 2 saat uyanık tutması.
- Takip bildirimi kaydırılınca 30 saniye sonra geri gelmesi.

## [1.2.1] - 2026-11-14

Önceki sürümlerin notları [GitHub sürümlerinde](https://github.com/uzaylikafasi/maras-ulasim/releases).
