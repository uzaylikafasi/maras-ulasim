# Varış süresi araştırması — 5 Kasım 2026

## Elimizde ne var?

Android, `/v1/stops/{id}` yanıtındaki `remaining_time` ve sayısal `timeToStop` alanlarını kullanıyor. Canlı örnekte 91 saniye ile “1 dk 31 sn” eşleşti. API sunucusu `BusStop` yanıtını 10 saniye önbellekleyip aktarıyor; kendi ETA modeli yok. `fetched_at` sunucunun aldığı zamanı gösterir, GPS ölçüm zamanı değildir. Kaynağın Google sürüş tahmini kullandığı iddiası kod veya yayımlanmış yöntemle doğrulanamadı.

Samet'in uygulama tarafında eklediği seçenekler: sıradaki durak ile hedef arasındaki durak sayısı × 15 saniye ve konum/durak çizgisinin 30 m yakınındaki ışık sayısı × 20 saniye. Gömülü OSM ışıkları yanında cihazda tekrar eden duruşlardan öğrenilen adaylar var. Trafikte beklemek, yolcu almak ve kırmızı ışıkta durmak konumdan kesin ayrılamaz. Duraklar arasındaki düz çizgi gerçek yol değildir; harita geometrisinin temizlenmesi bu tahmini otomatik olarak yol geometrisine dönüştürmez. Terminalde kalkış saati yoksa süre hâlâ bilinmiyor; pay eklenmiyor.

## Ölçüm yöntemi ve sınırları

6968 (Demokrasi Meydanı), 6826 (Gözde) ve 6796 (Büyükşehir Belediyesi) durakları yaklaşık 30 saniyede bir örnekleniyor. Ham yanıtlar ve analiz dış raporun `kanitlar/eta-live.jsonl`, `eta-lines.json`, `eta-summary.json` dosyalarında. İlk Python HTTP istemcisi 403 aldı; curl ile başarılı toplama başladı. Başarısız istekler de kayıtlıdır.

Bu bir saha doğruluğu ölçümü değildir. Yolcu iniş/biniş zamanı ve gerçek GPS zaman damgası yoktur. Ölçülen olay: araç önce duraktan 100 m uzaktayken, sonraki en çok 90 saniye içindeki örnekte 50 m içine girer ve önceki/sonraki durak kimliklerinden biri hedefi gösterir. İki örneğin orta noktası yaklaşık varış; yarı aralık zaman belirsizliğidir. Her durak/plaka için bir olay alınır. Tahmin, bu olaydan 1–10 dakika önceki, kaynak ETA'sı 1–10 dakika olan ilk kullanılabilir kayıttır. Aynı kaynak zaman damgası tekrar sayılmaz. İşaretli hata = tahmin − gözlenen kalan süre; negatif değer erken tahmindir. MAE mutlak hataların ortalamasıdır.

<!-- OLCUM -->
Ölçüm penceresi **2026-11-05T14:00:20.727242+00:00 – 2026-11-05T14:23:13.838137+00:00 (UTC)**, yaklaşık 23 dakika. Üç durakta **123 başarılı yanıt**, ölçüm sırasında 3 başarısız istek (ayrıca ilk Python denemelerinde 15 adet 403; toplam 18 hata kaydı), **4367 araç satırı** ve **58 yaklaşık varış olayı** bulundu. Bunlar 35 farklı plakayı kapsıyor. Kaynak MAE **226.57 sn**, medyan mutlak hata 230.79 sn, işaretli ortalama hata -226.38 sn. Eşleştirilmiş aynı 58 olayda +15 sn/durak MAE **162.71 sn**, yalnız gömülü ışık payı MAE 211.71 sn; ikisi birlikte 150.82 sn. Varış zaman aralığının yarı genişliği medyan 15.77 sn, en çok 40.22 sn. GPS yaşı bilinmediği için gerçek belirsizlik bunun üzerinde olabilir.

Bu örnekler aynı koridordaki ardışık üç durağı ve aynı otobüsleri içerir; bağımsız ve şehir geneline yayılmış yolculuklar değildir. Bu nedenle sayılar **gerçek yolcu varış hatası değil, API konumundan türetilen yaklaşık varışa göre hatadır**. +15 saniye örnek içinde daha iyi sonuç verdi; bağımsız saha verisi olmadan tüm hatlara doğru bir düzeltme olduğu sonucuna varılmadı.
<!-- /OLCUM -->

Işık denemesi yalnız gömülü bilinen ışıklarla, uygulamanın düz durak çizgisi yaklaşımıyla yapıldı; cihazın öğrendiği ışıklar ve gerçek kırmızı fazı ölçülmedi. Bu nedenle +20 saniyenin doğruluğu doğrulanmış değildir. +15 saniye bu küçük örnekte ortalama hatayı azaltsa da her otobüs her durakta durmaz; yoğun saat, yön, terminal beklemesi ve kaynak hatası birbirine karışır. Sabit payın genellenmesi için yeterli kanıt yok.

## Seçenekler

| Yöntem | Beklenen yarar | Maliyet / risk |
| --- | --- | --- |
| Kaynak ETA'yı kısa süreli yumuşatma | Kartta sıçramayı azaltır | Gerçek değişimi geciktirir; varışa yaklaşırken ham tahmine dönmek gerekir. Doğruluğu kendiliğinden artırmaz. |
| GPS geçmişinden durak kesim süreleri | Yerel trafik ve hat hızını öğrenebilir | Sunucuda zamanlı, yön/sefer eşleşmiş konum geçmişi gerekir. Pi'de saklama, örnekleme ve kalite kontrol maliyeti var. |
| Durak bekleme süreleri | Durak payını gerçekten ölçer | Duruşu ışık/kuyruktan ayırmak gerekir. Hat ve saat bazında örnek sayısı gerekir. |
| Gün ve saat profilleri | Yoğun saat etkisini yakalar | Birkaç haftalık geçmiş, tatil/hafta sonu ayrımı gerekir. |
| Kullanıcı “geldi/geçti” bildirimi | Saha varışını doğrulayabilir | Henüz ürün kararı yok; yanlış/tekrarlı bildirim, mahremiyet ve kötüye kullanım kontrolü gerekir. |
| Sabit +15 sn/durak, +20 sn/ışık | Ucuz, açıklanabilir | Küçük örneğe aşırı uyum, kullanılmayan durak, aynı kavşak ve yol dışı çizgi hataları. |

## Karar

Bu sürümde yeni bir ETA kestirimi uygulanmadı. Pay seçenekleri korundu; yeni kurulumlarda varsayılan kapalı ve deneysel olarak açıklanıyor. Kullanıcı daha önce açmışsa tercihi korunuyor. “Işık yakınında bekliyor” ifadesi kırmızı fazın bilindiğini iddia etmiyor. Bildirim eşiği bu deneysel paylardan değil taze kaynak ETA'sından hesaplanmalı.

Önerilen sonraki adım: backend'i bu sürümde değiştirmeden, birkaç gün farklı hat/yön/saatlerde aynı kayıt yöntemi ve bağımsız gerçek durak varış gözlemleriyle örnek toplamak. Eğitim ve değerlendirme günlerini ayırmak; 1/3/5/10 dakika ufuklarında örnek sayısı, MAE, medyan/P90 hata, erken/geç tahmin ve veri bulunabilirliği raporlamak. Sonra hat/saat bazlı medyan durak beklemesi denenebilir; ham kaynakla aynı olaylarda karşılaştırılmalı. Sadece ortalama iyileşme değil erken uyarıyı kaçırma oranı da değerlendirilmelidir.

Kaynaklar: [GTFS Realtime referansı: zaman, belirsizlik ve varış güncellemeleri](https://gtfs.org/documentation/realtime/reference/), [GTFS Realtime iyi uygulamalar: güncelleme zamanı ve geçmiş duraklar](https://gtfs.org/documentation/realtime/best-practices/), [ABD Ulaştırma Bakanlığı: toplu taşıma tahminlerinin değerlendirilmesi](https://rosap.ntl.bts.gov/view/dot/77190).

## 2. ölçüm ve uygulanan düzeltme — 8 Aralık 2026

Yöntem aynı, ölçek daha büyük: 8 merkez durak (Belediye, Demokrasi Meydanı, Gözde, Azerbaycan Bulvarı, Piazza Bankalar, Fatma Gölcü Camii, Erzurumluoğlu Camii, Kaledibi PTT) her 15 saniyede yoklandı, hafta içi 14:55–16:15 arası. 800 yanıt, 108 otobüs, 72 hat, **260 yaklaşık varış**, kaynak süresi 1–20 dakika olan **8264 tahmin**. Kayıt ve analiz betikleri: `tools/eta/topla.py`, `tools/eta/analiz.py`. Varış olayı: otobüsün durağa 50 m içine girdiği ya da yakındayken (400 m / 150 sn içinde) listeden düştüğü an.

Bulgu: kaynak süreyi mesafeden sabit bir hızla hesaplıyor (mesafe/hız ve kaynak×oran yöntemleri birebir aynı sonucu verdi). Otobüs durakta ve trafikte beklediği için gerçek varış **hemen her zaman daha geç**: ortalama işaretli hata −128 sn, mutlak hata 130 sn.

Zamana göre ikiye bölündü (ilk yarı öğrenme, ikinci yarı deneme). Deneme yarısında:

| Yöntem | MAE | Medyan | P90 | Ort. hata | 60 sn+ geç tahmin |
|---|---|---|---|---|---|
| Ham kaynak | 130 sn | 109 | 271 | −128 | %0,3 |
| Kaynak + sabit 172 sn | 93 | 88 | 166 | +43 | %51 |
| Kaynak × tek oran (1,54) | 79 | 51 | 177 | +8 | %24 |
| **Süre aralığına göre oran, %40'lık dilim** | **70** | **51** | **156** | **+2** | **%24** |

Durak bazında da tutarlı (her durakta MAE 41–84 sn). Seçilen tablo kaynak süresi aralığına göre gerçek/kaynak oranının %40'lık dilimi: ortalamadan biraz erken tarafta. Oran yakın otobüste en büyük (2–4 dk için ~1,55), uzak otobüste küçülüyor (15+ dk için ~1,04). Uygulamada `data/Eta.kt`.

Kalan risk: düzeltilmiş süre her dört tahminden birinde gerçek varıştan bir dakikadan fazla geç. Bu yüzden otobüs ayrıntısında kaynağın süresi "en erken" diye ayrıca gösteriliyor (kaynak neredeyse hiç geç kalmıyor) ve varış uyarıları düzeltilmemiş kaynak süresiyle çalışıyor. Ölçüm tek öğleden sonra ve merkez duraklarda yapıldı; sabah/akşam yoğunluğu ve dış mahalle hatları için tablo yeniden ölçülmeli.

Kaldırılanlar: deneysel "durak payı", "kırmızı ışık payı" ve "kaynak süresi" ayarları. Ölçülen düzeltme bunların yerine geçti; ayrıca açılıp kapanan üç anahtar yerine tek, varsayılan davranış var.

## Bekleme payının tek yerde uygulanması — Aralık 2026

Ölçülen düzeltme durak ve ışık beklemesinin toplamıdır. Bu yüzden ayrıca durak başına 15 sn ya da ışık başına 20 sn eklenmez: aynı bekleme iki kez sayılır. İlk ölçümde sayaçlı yöntem (15 sn + 20 sn) ham kaynağın hatasını 227 sn'den ancak 151 sn'ye indirmişti; oran tablosu ikinci ölçümde 130 sn'den 70 sn'ye indirdi (iki ölçüm farklı günlerde, doğrudan yan yana karşılaştırılmadı).

Hesap artık canlı durak yanıtı alınır alınmaz uygulanır (`data/Eta.kt`, `StopEta`); ekran, takip, uyarı, widget, sabit bildirim ve bağlantısız geri sayım aynı sayıyı kullanır. Varış uyarıları da buna bağlandı; yukarıdaki "uyarılar düzeltilmemiş süreyle çalışır" kararının yerini aldı. Uyarı kaçırma riski buna göre artar (her dört tahminden biri 1 dk'dan fazla geç kalabiliyor); takip kartı bu yüzden en erken süreyi de gösterir.

Ölçülmemiş sınır kuralları: pay en çok 10 dakika; 45 sn'ye kadar geri sıçrama gösterilmez; sıradaki durak kuralında payın kalkma süresi bir dakika (aşağıda). Bunlar telefonda ve gerçek varışlarla doğrulanmalı.

### Sıradaki durak bakılan duraksa pay — 24 Aralık 2026

Önceki hâlinde pay, otobüsün sıradaki durağı bakılan durak olunca birden kalkıyordu; ekrandaki süre bir yenilemede dakikalarca düşebiliyordu. "Kural mı yanlış, geçiş mi?" sorusuna depodaki öğrenilmiş sefer sürelerinden bakıldı (`tools/eta/tek_aralik.py`): ardışık iki durak arasındaki gerçek süre, kaynağın sabit hızıyla (tek kayıttan 682 m / 81 sn = 8,42 m/sn) hesaplanan süreye bölündü.

| İki durak arası | Gerçek / kaynak (medyan) | Aralık sayısı |
|---|---|---|
| 100–300 m | 1,58 | 1693 |
| 300–500 m | 1,47 | 1876 |
| 500–750 m | 1,14 | 371 |
| 750–1000 m | 1,02 | 192 |
| 1000–2000 m | 0,85 | 118 |
| 2000 m üstü | 0,75 | 35 |

Payın kalkması uzun aralıkta (payın dakikaları bulduğu yerde) doğru yönde: gerçek süre kaynağa eşit ya da ondan kısa. Bu yüzden kural kaldı, yalnız geçiş yumuşatıldı: pay bir dakikada azalarak kalkar (30 saniyelik yenilemeyle ör. 7 → 5 → 4 dk). Bir dakika ölçüm değil, gösterim seçimidir; daha uzunu daha yumuşak olur ama otobüsü kaçırtabilir. Kısa aralıkta oran yüksek görünüyor; bu süreler duraktaki beklemeyi de içerdiğinden otobüs yaklaşırken ne kadar pay gerektiğini tek başına göstermez.

Sınırlar: hız tek kayıttan çıkarıldı, öğrenilmiş süreler gürültülü, 8 Aralık ölçümünün ham kayıtları depoda yok. Gerçek varışlarla ayrıca ölçülmeli.

"Kalan süre 60 sn ve altındaysa pay yok" kuralı kaldırıldı: tam eşikte süreyi bir anda 19 sn değiştiriyordu. Tablo zaten yakında kesintisiz sıfıra iniyor.

Cihazda öğrenilen ışıklar (`data/TrafficLights.kt`) toplanmaya devam ediyor ama hesapta kullanılmıyor. Hat bazında yeniden ölçüm yapılırsa girdi olabilir.
