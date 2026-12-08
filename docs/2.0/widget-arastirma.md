# Maraş Ulaşım — Widget ve Canlı Bildirim Mimari Araştırması

---

## 1. Özet Öneri (10 Madde)

1. **Jetpack Glance 1.2.0 (`glance-appwidget` + `glance-material3`) seçin:** 26 Ağustos 2026’da kararlı sürüme geçen Glance 1.2.0, `minSdk 23` desteklediği için hem ana derleme (`minSdk 26`) hem `-Peski=true` (`minSdk 23`) ile uyumludur; uygulama zaten Compose kullandığından APK yükü düşüktür ve `requestPinGlanceAppWidget` ile uygulama içinden tek dokunuşla “Durağı Ana Ekrana Sabitle” akışı sunar.
2. **Hibrit kronometre modeli kullanın (Glance + `AndroidRemoteViews`):** Glance’ta yerel `Chronometer` composable’ı yoktur; API 24+ cihazlarda geri sayım için küçük bir XML `Chronometer` parçasını `AndroidRemoteViews` ile gömün, API 23 (`-Peski=true`) derlemesinde `setChronometerCountDown` çağrısı yapmadan `"~X dk (HH:mm)"` metnine düşürün.
3. **Dakikalık polling yerine “son veri zamanı + yerel geri sayım + tek dokunuşla yenile” mimarisi kurun:** Arka planda `WorkManager` (en sık 15 dk) ve sistem `updatePeriodMillis` (en az 30 dk) yalnızca temel tazelik içindir; gerçek canlılık uygulama ön plandayken anlık push, widget üzerindeki **Yenile** düğmesi ve `Chronometer` geri sayımı ile sağlanmalıdır. `AlarmManager.setExact` ile dakikalık widget uyandırması yapmayın.
4. **Dört odaklı, aynı tasarım dilinde widget ailesi sunun:** (a) **Sabitlenmiş Durak Widget’ı** (4×2 / 4×3 responsive, en yüksek öncelik), (b) **Sıradaki Otobüs** (2×1 kompakt), (c) **Hat Takip Widget’ı** (4×2 yön bazlı), (d) **Favori Duraklar Listesi** (4×3 kaydırılabilir `LazyColumn`). Hepsi `GlanceTheme` + Maraş Ulaşım renk token’ları (`#007B83` teal vurgu, `#102E35` koyu metin, Android 12+ dinamik renk opsiyonu) paylaşmalıdır.
5. **Widget yapılandırmasını sürtünmesiz yapın:** Durak ve Hat widget’larında `widgetFeatures="reconfigurable"` (favori varsa `configuration_optional` ile varsayılan ilk favoriyi hemen yükleme) ve Android 15+ için `GlanceAppWidget.providePreview` + `setWidgetPreviews`, Android 12–14 için `previewLayout` kullanın.
6. **“Sabitlenmiş Durak” kalıcı bildirimini ayrı bir ilk sınıf özellik olarak ekleyin:** Mevcut tekil otobüs uyarısı (`ArrivalAlerts`) yanında, kullanıcının tek dokunuşla bir durağı bildirim çubuğuna sabitleyip sonraki 3–4 otobüsü, geri sayımı ve **Yenile / Durdur** düğmelerini görebileceği canlı durak bildirimi oluşturun.
7. **Android 16 Live Updates’e hazır olun (`compileSdk = 36` + `androidx.core 1.17.0+`):** `POST_PROMOTED_NOTIFICATIONS` izni, `NotificationCompat.ProgressStyle`, `setRequestPromotedOngoing(true)` ve `setShortCriticalText("3 dk")` ile tekil otobüs takibini durum çubuğu çipine ve kilit ekranına terfi ettirin. Özel `RemoteViews` kullanmayın (terfiyi engeller).
8. **Samsung One UI 7/8 “Now Bar” kısıtını baştan kabul edin:** Standart Android 16 `ProgressStyle` / Live Updates uygulandığında teknik olarak Now Bar’a eşlenir; ancak Samsung 3. parti uygulamaları varsayılan olarak kısıtlayabildiğinden (izin listesi veya Geliştirici Seçenekleri ayarı gerekebilir) standart `NotificationCompat` + `VISIBILITY_PUBLIC` deneyiminin tek başına eksiksiz görünmesini garantileyin.
9. **Mevcut `ArrivalTrackingService`’teki pil ve Android 14/15 açıklarını hemen kapatın:** 2 saat boyunca kesintisiz tutulan `PARTIAL_WAKE_LOCK`’u kaldırın; Android 14+ kullanıcı bildirimi kaydırdığında hizmeti durduracak `setDeleteIntent` ekleyin; Android 15’in günlük kümülatif 6 saatlik `dataSync` kotasını takip eden durum/uyarı yönetimi kurun.
10. **Tek bir paylaşılan Durak/Varış Önbelleği ve API Bütçe Yöneticisi yazın:** `https://mithrixa.com/ulasim-api` köprüsünün IP başına 90 istek/dk sınırını aşmamak için widget’lar, harita ve canlı bildirimler aynı durak verisini (15–20 sn TTL + aynı durak için in-flight tekilleştirme) paylaşmalıdır.

---

## 2. Teknoloji Kararı: Jetpack Glance vs. Ham `RemoteViews`

### Karşılaştırma

| Ölçüt | Jetpack Glance 1.2.0 (`glance-appwidget` + `glance-material3`) | Ham `RemoteViews` (XML) |
| :--- | :--- | :--- |
| **Güncel sürüm (2026)** | **1.2.0** (kararlı, 26 Ağustos 2026); güvenlik yamalı 1.1.1 (Ekim 2024) yerine 1.2.0 önerilir | Android Framework yerleşik |
| **`minSdk 23` / `26` uyumu** | Glance 1.2.0 `minSdk = 23` (1.2.0-beta01 ile API 21 → 23’e yükseltildi). Projedeki hem `minSdk 26` hem `-Peski=true` (`minSdk 23`) ile tam uyumlu | Tam uyumlu |
| **Material 3 ve tema paylaşımı** | `glance-material3` ile `GlanceTheme` + `ColorProviders`; Android 12+ dinamik renk (`GlanceTheme.colors`) ve karanlık tema yerleşik. **Not:** Glance ayrı bir Compose ağacıdır; `androidx.compose.material3` bileşenleri doğrudan çağrılamaz, ancak renk paleti/tipografi sabitleri (`ColorScheme`) ortak Kotlin dosyasından paylaşılır | Manuel `values-night`, `values-v31` XML renk/drawable çoğaltması gerektirir |
| **Responsive düzen & listeler** | `SizeMode.Responsive`, `SizeMode.Exact`, `LazyColumn` (Collection widget boilerplate’i ve `RemoteViewsService` olmadan!) | Manuel `RemoteViewsService` + `RemoteViewsFactory` + her boyut için ayrı layout |
| **Android 15+ üretilmiş önizleme & pin** | `providePreview()`, `previewSizeMode`, `GlanceAppWidgetManager.setWidgetPreviews()`, `requestPinGlanceAppWidget()` yerleşik | Manuel `AppWidgetManager.setWidgetPreview()` + XML `RemoteViews` kurulumu |
| **Chronometer / TextClock** | Doğrudan composable yok; **`AndroidRemoteViews` ile XML `Chronometer` gömülerek çözülür** | Doğrudan XML desteği |
| **APK boyut etkisi** | Uygulama zaten Jetpack Compose + `datastore-preferences` içerdiği için ek yük düşüktür (~1–2 MB sıkıştırılmamış, ~300 KB–1 MB APK artışı). *Not: Projede [build.gradle.kts](../../app/build.gradle.kts#L39) içinde `isMinifyEnabled = false` ve `arm64-v8a` için 30 MB paylaşım sınırı notu olduğundan kesin APK farkı bu repo için derlenmeden **doğrulanmadı**.* | 0 KB ek bağımlılık |
| **Test edilebilirlik** | `glance-appwidget-testing` ile UI Automator olmadan birim testi | Zor; çoğunlukla enstrümantasyon testi |

### Öneri ve Gerekçe

**Öneri: Jetpack Glance 1.2.0 + Kritik noktada `AndroidRemoteViews` (Hibrit).**

- **Neden Glance?** Kullanıcı *"çok detaylı, hepsi aynı tasarım dilinde"* birden fazla widget (durak, 2×1, hat, favori durak listesi) istiyor. Ham `RemoteViews` ile 4 farklı responsive widget + kaydırılabilir liste (`RemoteViewsService`) + karanlık/dinamik tema + Android 15 önizlemesi yazmak büyük XML/boilerplate borcu üretir.
- **Neden 1.2.0?** 1.1.1 yalnızca Protobuf güvenlik yamasıdır (CVE-2024-7254). 1.2.0 ise `minSdk 23` desteğini koruyarak `requestPinGlanceAppWidget` (durak detay sayfasına “Ana Ekrana Ekle” butonu koymak için ideal), `providePreview`/`setWidgetPreviews` (Android 15+) ve `widgetBackground` renk rolünü kararlı şekilde getirir.
- **APK boyutu önlemi:** [build.gradle.kts](../../app/build.gradle.kts#L39) dosyasında `release` için `isMinifyEnabled = false` ayarlı. Glance + Protobuf alt bağımlılıkları eklendikten sonra `arm64-v8a` APK’sının 30 MB sınırını geçip geçmediği ölçülmeli; gerekirse R8 (`isMinifyEnabled = true`, `isShrinkResources = true`) açılmalıdır.

---

## 3. Güncelleme Stratejisi, Yerel Geri Sayım ve Pil Etkisi

### Android Platform Kısıtları

| Mekanizma | Minimum Aralık | Doze / Pil Davranışı | Otobüs Widget’ı İçin Uygunluk |
| :--- | :--- | :--- | :--- |
| **`android:updatePeriodMillis`** | **30 dakika** (`1800000` ms; daha küçük değer yok sayılır) | Doze’da bakım penceresine ertelenir | Yalnızca güvenlik ağı / seyrek tazeleme |
| **`WorkManager` (`PeriodicWorkRequest`)** | **15 dakika** | Doze, App Standby Bucket ve pil kısıtlarına uyar; tam dakikalık garanti vermez | Önerilen arka plan eşitlemesi (ör. 15 dk, ağ bağlantısı kısıtı ile) |
| **`AlarmManager.setExact*`** | Teknik olarak kısa olabilir | Doze’u deler (`*AllowWhileIdle`), ağır pil tüketir; Android 12–14’te `SCHEDULE_EXACT_ALARM` kullanıcı izni gerekir, `USE_EXACT_ALARM` yalnızca saat/takvim uygulamalarına açıktır (Play reddi riski) | **Widget için kullanılmamalı** |
| **`ACTION_SCREEN_ON` / `USER_PRESENT`** | Ekran açılışında | Android 8+ (API 26) itibarıyla **manifest’te statik receiver çalışmaz**. Yalnızca canlı bir süreç/FGS içinde dinamik `registerReceiver` ile alınır; Android 14+ önbelleğe alınmış (cached) süreçlerde ertelenir | Yalnızca aktif FGS çalışıyorken (canlı bildirim açıksa) bonus tetikleyici olarak kullanılabilir |
| **Uygulama ön planda / harita yenileme** | Anlık | Ek pil maliyeti yok (veri zaten çekildi) | **Çok uygun** — kullanıcı uygulamadayken widget’lar sessizce güncellenir |
| **Kullanıcı etkileşimi (Yenile düğmesi)** | Anlık (`ActionCallback`) | En düşük pil tüketimi; yalnız bakıldığında ağ isteği atılır | **Birincil canlı tazeleme yöntemi** |

### Otobüs Varış Süresi İçin En İyi Uygulama (Altın Standart)

Dakikalık değişen `remaining_time` verisinde her dakika arka planda ağ isteği atmak hem Android tarafından kısıtlanır hem pili tüketir hem de `mithrixa.com/ulasim-api` (90 istek/dk/IP) köprüsünü boşa zorlar. Önerilen 4 katmanlı strateji:

1. **Son Veri Zamanı + Hedef Varış Zamanı Hesabı:** API’den `remaining_time` (ör. 7 dk / 420 sn) geldiği anda cihazın monotonik saatine göre hedef zaman hesaplanır:
   - `fetchedAtWallMs = System.currentTimeMillis()` (kullanıcıya `"14:22 itibarıyla"` göstermek için)
   - `targetElapsedMs = SystemClock.elapsedRealtime() + remainingSeconds * 1000L` (saat/zaman dilimi değişimlerinden etkilenmez)
2. **Süreç Uyandırmadan Yerel Geri Sayım (`Chronometer`):**
   - **API 24+ (Android 7+):** Glance içinde `AndroidRemoteViews` ile gömülen XML `Chronometer` üzerinde:
     - `setChronometerCountDown(R.id.eta_chrono, true)`
     - `setChronometer(R.id.eta_chrono, targetElapsedMs, "%s", true)`
     Sistem başlatıcısı (Launcher) sayaç tiklerini uygulamanızı hiç uyandırmadan kendi çizer.
   - **Sıfırın altına düşme önlemi:** `Chronometer` hedef zamanı geçince negatif saymaya (`-01:12`) devam eder! Bu bilinen bir Android kısıtıdır. Önlemek için:
     - Veri yaşı **> 10–15 dk** olduğunda (WorkManager veya yenileme ile) `Chronometer` yerine soluk `"Veri eski · Yenile"` rozeti gösterin.
     - Kalan süre **≤ 1 dk** geldiğinde kronometre yerine `"Geliyor"` metni basın.
   - **API 23 (`-Peski=true`):** `RemoteViews.setChronometerCountDown` **API 24’te eklendiği** için API 23’te çağrılırsa `NoSuchMethodError` verir. API 23’te kronometreyi gizleyip `"~7 dk (14:22)"` statik metni gösterin.
   - **Alternatif (`TextClock`):** `TextClock` yalnızca duvar saatini gösterir; geri sayım yapmaz. Kalan süre için uygun değildir.
3. **Dokununca Anlık Yenileme + İyimser Yükleme Durumu:**
   - Her widget başlığında küçük bir **Yenile** ikonu (`ActionCallback` → `RefreshStopWidgetAction`).
   - Basıldığında: (a) 10 saniyelik spam koruması (debounce) uygula, (b) son güncelleme satırında küçük yükleniyor göstergesi/metni (`"Güncelleniyor..."`) bas, (c) `/v1/stops/{stopId}` çağırıp `DataStore` state’ini güncelle ve `update(context, glanceId)` çağır.
4. **Akıllı Arka Plan Tazeleme + API Bütçe Koruması:**
   - **Widget aktifse:** `WorkManager` ile **15 dakikalık** tek bir toplu `WidgetSyncWorker` (tüm aktif widget’lardaki benzersiz durak ID’lerini tekilleştirerek sorgular; aynı durağı gösteren 2 widget için 1 API isteği atar).
   - **Veri paylaşımı:** `MainActivity` haritayı yenilediğinde veya `ArrivalTrackingService` bir durağı sorguladığında sonuç ortak `StopArrivalsCache`’e yazılır; o durağı gösteren widget’lar ek ağ isteği atmadan anında güncellenir.
   - **API kotası hesabı (90 istek/dk/IP):** 15 dk’da bir 4 benzersiz durak = 0.27 istek/dk. Aktif 1 canlı durak bildirimi (30 sn’de bir) = 2 istek/dk. Kullanıcı art arda widget yenilese bile 10 sn debounce ile en fazla 6 istek/dk. Kota içinde son derece güvenli kalınır.
   - **Pil etkisi:** `Chronometer` ~0 pil, 15 dk `WorkManager` ihmal edilebilir (<%0.5/gün, *kesin oran cihaz profiline bağlı olduğundan doğrulanmadı*), manuel yenileme yalnızca kullanıcı baktığında tüketir.

---

## 4. Widget Kataloğu ve Tasarım Sistemi

### Ortak Tasarım Dili ve Android 12+ Uyumluluğu

- **Renkler:** Uygulamanın mevcut kimliği (`#007B83` Ana Teal, `#102E35` Koyu Petrol, `#F7F8FA` Açık Yüzey, `#52676B` İkincil Metin) `ColorProviders` ile `GlanceTheme`’e verilir. Android 12+ cihazlarda varsayılan olarak uygulama paleti veya kullanıcı tercihine göre Material You dinamik renk (`GlanceTheme.colors`) uygulanır; karanlık tema otomatik desteklenir.
- **Yuvarlatılmış köşeler:** Android 12+ için `@android:dimen/system_app_widget_background_radius` (en çok 28dp) ve iç kartlarda `@android:dimen/system_app_widget_inner_radius`; Glance’ta `GlanceModifier.appWidgetBackground()` + `cornerRadius(...)` (API 31+ sistem yarıçapı, API <31 için 16dp shape drawable fallback).
- **Önizleme stratejisi (3 katmanlı):**
  - **Android 15+ (API 35+):** `GlanceAppWidget.providePreview()` + `previewSizeMode = SizeMode.Responsive(...)` + `GlanceAppWidgetManager.setWidgetPreviews()` (uygulama açılışında / favori değişiminde çağrılır; sistem saatte ~2 çağrı ile hız sınırlar).
  - **Android 12–14 (API 31–34):** XML `android:previewLayout` (gerçekçi örnek Kahramanmaraş hat verisiyle: ör. `H1 · 3 dk`, `B14 · 8 dk`).
  - **Android 6–11 (API 23–30):** Statik `android:previewImage` (hafif WebP/PNG).
- **Yapılandırma ekranı:** `StopWidgetConfigureActivity` (Jetpack Compose). `android:widgetFeatures="reconfigurable|configuration_optional"` (favori durak varsa ilk favoriyi otomatik seçip anında gösterir; kullanıcı uzun basıp dişli ikonundan durağı/hat filtresini değiştirebilir).

### Widget Kataloğu

| # | Widget Adı | Boyut (`targetCell` / Responsive) | İçerik | Etkileşim | Güncelleme |
| :--- | :--- | :--- | :--- | :--- | :--- |
| **1** | **Sabitlenmiş Durak** *(Ana Widget)* | Varsayılan **4×2**, esnek **4×2 → 4×4** (`SizeMode.Responsive`: `Small 250×110dp`, `Medium 250×180dp`, `Large 250×260dp`) | **Üst bar:** Durak adı + durak kodu + “Son: 14:22” + Yenile ikonu.<br>**Gövde:** Sıradaki 2 (4×2), 4 (4×3) veya 6 (4×4) yaklaşan otobüs satırı: Hat rozeti (renkli hap), yön/hedef adı, plaka (geniş modda), canlı `Chronometer` geri sayımı (API 24+) / `"X dk"` (API 23).<br>**Alt bar (4×3+):** “Bildirime Sabitle” + “Haritada Aç” kısa aksiyonu. | • Satıra dokun → Uygulamada o durak + o otobüsü aç<br>• Başlığa dokun → Durak detayına git<br>• Yenile ikonu → Anlık API güncelleme<br>• Bildirime Sabitle → Canlı durak bildirimini başlat<br>• Uzun bas → Yeniden yapılandır (durak ve opsiyonel hat filtresi seç) | • 15 dk `WorkManager`<br>• Manuel Yenile (10 sn debounce)<br>• Uygulama ön plandayken anlık push<br>• `Chronometer` saniye/dakika yerel geri sayımı |
| **2** | **Sıradaki Otobüs** *(Kompakt)* | **2×1** (`targetCellWidth="2"`, `targetCellHeight="1"`, `minResizeWidth="110dp"`, `minResizeHeight="40dp"`) | Tek durak (isteğe bağlı tek hat filtresi): Üstte durak kısa adı + Yenile, altta büyük hat rozeti (örn. `H1`) + büyük `Chronometer` geri sayımı (örn. `04:20` / `4 dk`) + varsa 2. araç mini etiketi (`sonraki: 14 dk`). | • Kart gövdesi → Durak detayına derin bağlantı<br>• Sağ üst küçük yenile alanı → Anlık güncelleme<br>• Yeniden yapılandırılabilir (`reconfigurable`) | • 15 dk `WorkManager`<br>• Manuel Yenile<br>• Yerel `Chronometer` |
| **3** | **Hat Takip Widget’ı** | **4×2** (`targetCellWidth="4"`, `targetCellHeight="2"`, `3×2`–`5×3` arası esnek) | Seçilen 1 hat + yön (Gidiş/Dönüş geçiş düğmesi): Hat kodu, güzergâh adı, seçili referans durağına yaklaşan sonraki 3 araç (plaka + kalan dakika) veya hattaki aktif araç sayısı. | • Yön değiştir (`⇄`) butonu → Gidiş/Dönüş arasında widget içinde geçiş<br>• Yenile → Anlık güncelleme<br>• Gövde → Haritada o hattı filtreleyip aç | • 15 dk `WorkManager`<br>• Yön değişimi veya Yenile’de anlık API çağrısı<br>• Yerel `Chronometer` |
| **4** | **Favori Duraklar** *(Mevcut `FavoritesWidget`’ın yerini alır)* | **4×3** (`targetCellWidth="4"`, `targetCellHeight="3"`, `4×2`–`5×4` arası esnek) | Kullanıcının favori duraklarının kaydırılabilir `LazyColumn` listesi. Her satırda: Durak adı + o durağa en yakın 2 otobüsün hat kodu ve kalan dakikası (örn. `H1 · 3 dk`, `B12 · 9 dk`). | • Durak satırına dokun → Uygulamada o durağı aç<br>• Üst Yenile → Tüm favori durakları (en çok ilk 5 favori, kota dostu) yenile<br>• Boşsa “Favori Ekle” CTA’sı | • 15 dk `WorkManager` (en çok 5 durak/döngü)<br>• Manuel Yenile<br>• Uygulamada favori değişince anlık güncelleme |

---

## 5. Bildirim Kataloğu ve Android 16 Live Updates / FGS Stratejisi

### Bildirim Kataloğu

| # | Bildirim Türü | Kanal & Önem | Görünüm ve İçerik | Aksiyonlar | Kilit Ekranı & Ömür |
| :--- | :--- | :--- | :--- | :--- | :--- |
| **1** | **Sabitlenmiş Durak (Canlı Bildirim)** *(Yeni — kullanıcının ana isteği)* | `pinned-stop` (`IMPORTANCE_LOW` / sessiz güncelleme; ilk açılışta `setOnlyAlertOnce(true)`) | **Başlık:** `Durak Adı · Canlı`<br>**Özet / Büyük Metin (`BigTextStyle` veya `InboxStyle`):** Sonraki 3–4 otobüs (`H1 (46 H 0123) · 4 dk`, `B14 · 9 dk`, `H2 · 15 dk`) + `Son kontrol: 14:22`.<br>**Kronometre:** En yakın otobüs için `setUsesChronometer(true)` + `setChronometerCountDown(true)` (API 24+).<br>**Android 16:** `setShortCriticalText("H1 4dk")` + `setRequestPromotedOngoing(true)` (durak terfisi standart şablonla; *özel RemoteViews yok*). | • **Yenile** (anlık API sorgusu)<br>• **Durdur** (FGS’yi kapatır)<br>• **Harita** (durağı haritada açar) | `VISIBILITY_PUBLIC`; kullanıcı durdurana kadar veya en fazla **90 dakika** (sonra otomatik durur + “Süre doldu, tekrar sabitle” aksiyonu). Android 14+ kaydırmada `setDeleteIntent` ile FGS’yi temizce durdurur. |
| **2** | **Tekil Otobüs Varış Takibi** *(Mevcut `ArrivalAlerts`’in yenilenmiş hali)* | `bus-tracking` (`IMPORTANCE_LOW`) + eşik uyarısı `arrival-alerts` (`IMPORTANCE_HIGH` / `DEFAULT`) | **Android 16 (API 36):** **`NotificationCompat.ProgressStyle`**! Kalan durak sayısı biliniyorsa segment + durak noktaları (`Point`) + otobüs takip ikonu (`progressTrackerIcon`), durum çubuğu çipinde `setShortCriticalText("3 dk")` + `setRequestPromotedOngoing(true)`.<br>**Android 6–15:** `BigTextStyle` + `setUsesChronometer(true)` + `setChronometerCountDown(true)` (API 24+) + geçilen/sıradaki duraklar.<br>**Eşik uyarısı:** Otobüs seçilen dakikaya inince tek seferlik sesli/titreşimli uyarı. | • **Durdur** (o otobüs takibini iptal eder)<br>• **Haritada Gör** | `VISIBILITY_PUBLIC`; otobüs durağa varınca veya en fazla **2 saat** sonunda otomatik kapanır. |
| **3** | **Zamanlı Yolculuk Hatırlatması** *(Mevcut `Reminders`’in geliştirilmesi)* | `trip-reminders` (`IMPORTANCE_DEFAULT`) | Hatırlatma saatinde (isteğe bağlı olarak) ilişkili favori durağın anlık verisini çekip `"İşe Gidiş · H1 6 dk sonra Durak X'te"` şeklinde zengin içerik gösterir. | • **Durağı Sabitle** (tek dokunuşla Sabitlenmiş Durak canlı bildirimini başlatır)<br>• **Haritayı Aç** | `VISIBILITY_PUBLIC`; tek seferlik (`setAutoCancel(true)`). |

### Android 16 Live Updates (`ProgressStyle` & `requestPromotedOngoing`)

- **Gerekli altyapı:** `compileSdk = 36` ve `androidx.core:core-ktx:1.17.0+` (mevcut proje `compileSdk = 35`).
- **Manifest izni:** `<uses-permission android:name="android.permission.POST_PROMOTED_NOTIFICATIONS" />` (normal / çalışma zamanı diyaloğu gerektirmeyen izin; kullanıcı Sistem Ayarları’ndan kapatabilir).
- **Terfi şartları (ihlal edilirse sistem sessizce normal bildirime düşürür):**
  - `setOngoing(true)` + `setRequestPromotedOngoing(true)` + `setContentTitle(...)` zorunlu.
  - Yalnızca desteklenen stiller: `ProgressStyle`, `BigTextStyle`, `Standard`, `CallStyle`, `MetricStyle`.
  - **Yasaklar:** Özel `RemoteViews` (`setCustomContentView`), `setColorized(true)`, `setGroupSummary(true)` ve `IMPORTANCE_MIN` kanal **kullanılamaz**!
  - Durum çubuğu çipi için `setShortCriticalText("4 dk")` (~7 karakter sınırı).
  - Çalışma zamanında `NotificationManager.canPostPromotedNotifications()` ve hata ayıklamada `notification.hasPromotableCharacteristics()` ile doğrulama yapılmalıdır.

### Samsung One UI 7 / One UI 8 “Now Bar” ve Live Notifications

- **One UI 7 (Android 15):** Now Bar / Live Notifications 3. parti uygulamalara genel açık API sunmadı; ağırlıklı olarak Samsung sistem uygulamaları ve seçili iş ortaklarıyla sınırlıydı.
- **One UI 8 (Android 16):** Samsung, Now Bar’ı Android 16’nın standart Live Updates (`ProgressStyle` + `POST_PROMOTED_NOTIFICATIONS`) altyapısına bağladı.
- **Kritik 3. parti kısıtı:** Samsung, Android 16 tabanlı One UI 8’de bile 3. parti uygulamaların Now Bar’da otomatik görünmesini kısıtlayabiliyor; kullanıcıların *Geliştirici Seçenekleri → Tüm uygulamalar için canlı bildirimler* ayarını açması veya uygulamanın Samsung geliştirici ekosisteminde izin listesine alınması gerekebiliyor.
- **Strateji:** Samsung’a özel kapalı/özel API kovalamayın; standart Android 16 Live Updates uygulayın. Destekleyen Pixel/AOSP ve izinli One UI 8 cihazlarda çip/Now Bar otomatik çalışır, diğerlerinde `VISIBILITY_PUBLIC` + `Chronometer`’lı zengin kilit ekranı bildirimi görünür.

### Foreground Service (FGS) Türü Seçimi ve Android 14/15 Kısıtları

| FGS Türü | Süre Sınırı | Google Play Politikası | Maraş Ulaşım İçin Değerlendirme |
| :--- | :--- | :--- | :--- |
| **`dataSync`** *(Mevcut)* | **Android 15+:** 24 saatte kümülatif **6 saat** (uygulama ön plana gelince sayaç sıfırlanır). Süre dolunca `onTimeout()` çağrılır; birkaç saniye içinde `stopSelf()` çağrılmazsa `RemoteServiceException` ile çöker. | Veri eşitleme için tanınır; uzun süreli sürekli takip yerine geçici kullanıcı oturumları beklenir | **Kısa/orta vadede en pratik seçenek** (mevcut izin korunur; 90 dk–2 saatlik durak/otobüs oturumları için 6 saatlik kota çoğu kullanıcıya yeter; kota yaklaşınca bildirimle uyarılır) |
| **`shortService`** | **~3 dakika** (aşılırsa ANR) | Ek beyan gerektirmez | **Uygun değil** (otobüs bekleme 5–45 dk sürer) |
| **`specialUse`** | 6 saatlik `dataSync` zaman aşımı yok | Manifest’te `PROPERTY_SPECIAL_USE_FGS_SUBTYPE` zorunlu; Play Console’da sıkı manuel inceleme ve red riski yüksek | Yalnızca Play dışı dağıtımda veya Play’de gerekçeli onay alınacaksa düşünülebilir; şu an gereksiz risk |
| **`location`** | 6 saat sınırı yok | Yalnızca aktif konum takibi gerekiyorsa (GPS açar, pil tüketir) | **Uygun değil** — durak/otobüs verisi sunucudan geliyor, telefon GPS’i gerekmiyor |

**Diğer kritik Android 14/15 FGS kuralları:**
- **Arka plandan FGS başlatma yasağı (Android 12+):** FGS yalnızca kullanıcı etkileşimiyle (uygulama ön plandayken, bildirim aksiyonundan veya widget tıklama `PendingIntent`’inden) başlatılabilir. `WorkManager` veya `BootReceiver` içinden FGS başlatılamaz.
- **Android 14+ kaydırılabilir ongoing bildirimler:** `setOngoing(true)` artık kullanıcıyı bildirimi kaydırarak silmekten alıkoymaz (`MediaStyle`/`CallStyle`/DPC hariç). Bildirim kaydırılınca servis **arka planda çalışmaya devam eder**. Bu yüzden mutlaka `setDeleteIntent(...)` bağlanmalı ve kullanıcı bildirimi kaydırınca durak/otobüs takip servisi temizce kapatılmalıdır.
- **Kilit ekranı görünürlüğü:** `NotificationCompat.VISIBILITY_PUBLIC` açıkça verilmelidir; aksi hâlde güvenli kilit ekranında otobüs saatleri gizlenebilir (hassas kişisel veri içermediği için `VISIBILITY_PUBLIC` güvenlidir).

---

## 6. Benzer Uygulamaların Yaklaşımları (İyi ve Kötü Örnekler)

| Uygulama | Ne Yapıyor? | İyi Örnekler (Alınmalı) | Kötü Örnekler (Kaçınılmalı) |
| :--- | :--- | :--- | :--- |
| **Transit** | Yakındaki hatlar/duraklar widget’ı + “GO” modunda canlı kilit ekranı bildirimi | Temiz tipografi, tek bakışta en yakın 2–3 sefer, yüksek kontrastlı hat renk rozetleri, düşük karmaşıklık | Bazı Android cihazlarda widget’ın arka planda donup dakikalarca eski süreyi “güncel” gibi göstermesi |
| **Citymapper** | Kayıtlı güzergâh (Ev/İş) widget’ları + canlı yolculuk/varış bildirimleri | Kilit ekranından tek bakışta aktarma ve kalan süre okuma; sade aksiyon düğmeleri | Aşırı yoğun metin/ikon kalabalığına kaçıldığında küçük widget boyutlarında okunabilirliğin düşmesi |
| **Moovit** | Canlı GPS varış geri sayımları (“yeşil” canlı veri vurgusu) + inme/binme bildirimleri | Canlı GPS verisi ile tarifeli (tahmini) veriyi renk/ikonla açıkça ayırması | Widget yenileme eksikliği ve agresif bildirim sıklığı nedeniyle kullanıcıların bildirim iznini tamamen kapatması |
| **Google Maps** | Android 16 **Live Updates** öncüsü (durum çubuğu çipi + kilit ekranı + AOD üzerinde kalan süre/adım) + Ev/İş widget’ı | Android 16’da `ProgressStyle` / durum çubuğu çipi ile uygulamaya dönmeden takip; sade hiyerarşi | Tek bir yerel durak için çoklu hat geri sayım panosu sunmaması (daha çok A→B navigasyon odaklı) |
| **İstanbul İETT (Otobüsüm Nerede / eski Mobiett) & 3. parti İETT uygulamaları** | Resmi uygulama canlı durak/otobüs ekranı sunar; 3. parti uygulamalar (örn. *Otobüs Takip İstanbul*) favori durak widget’ı ve yaklaşma bildirimi ile boşluğu doldurur | Durak bazlı hızlı erişim ve yaklaşınca uyarı kurma alışkanlığı | Resmi belediye uygulamalarında zayıf veya hiç olmayan widget desteği, karanlık tema/dinamik renk uyumsuzluğu |
| **İzmir ESHOT Mobil** | Durak bazlı yaklaşan otobüs listesi ve “X dakika kala alarm” bildirimi | Tek dokunuşla dakika eşiği belirleyip bildirim alma | Statik bildirim tasarımı, canlı geri sayım ve ana ekran widget deneyiminin sınırlı kalması |

**Maraş Ulaşım için fark yaratacak tasarım ilkesi:** Veri tazeliğini **asla gizlemeyin**. Her widget ve bildirimde `14:22` zaman damgası + canlı/bayat renk göstergesi olsun; veri >10 dk eskiyse kullanıcıyı yanlış yönlendiren geri sayım yerine açıkça `"Veri eski · Yenile"` gösterilsin.

---

## 7. Mevcut Kod İncelemesi ve Yeniden Yazılacaklar

İncelenen dosyalar: [FavoritesWidget.kt](../../app/src/main/java/com/uzaylikafasi/marasulasim/FavoritesWidget.kt), [ArrivalAlerts.kt](../../app/src/main/java/com/uzaylikafasi/marasulasim/ArrivalAlerts.kt), [Reminders.kt](../../app/src/main/java/com/uzaylikafasi/marasulasim/Reminders.kt), [AndroidManifest.xml](../../app/src/main/AndroidManifest.xml), [favorites_widget.xml (xml)](../../app/src/main/res/xml/favorites_widget.xml), [favorites_widget.xml (layout)](../../app/src/main/res/layout/favorites_widget.xml), [build.gradle.kts](../../app/build.gradle.kts).

### Yeniden Yazılması / Düzeltilmesi Gerekenler

1. **[FavoritesWidget.kt](../../app/src/main/java/com/uzaylikafasi/marasulasim/FavoritesWidget.kt) → Tamamen yeniden yazılmalı (Glance 1.2.0):**
   - Yalnızca favori hat kod/yönünü statik metin olarak basıyor; canlı API verisi, durak sabitleme, yenileme düğmesi, çoklu widget örneği (her widget ID’si için farklı durak) yok.
   - `lastText` süreç-içi `@Volatile` alanda tutuluyor; süreç sonlanınca kaybolur ve çoklu widget ID’lerinde çakışır.
   - `res/layout/favorites_widget.xml` sabit renkler (`#F7F8FA`, `#102E35`) ve düz `Button` kullanıyor; karanlık tema, Android 12+ köşe yarıçapı ve dinamik renk yok.
   - `res/xml/favorites_widget.xml` içinde `targetCellWidth`, `targetCellHeight`, `previewLayout`, `previewImage`, `configure`, `widgetFeatures` eksik.
2. **[ArrivalAlerts.kt](../../app/src/main/java/com/uzaylikafasi/marasulasim/ArrivalAlerts.kt) → Mimari iyileştirme + yeni `PinnedStopService`/birleşik takip motoru:**
   - **Kritik pil hatası:** [ArrivalAlerts.kt](../../app/src/main/java/com/uzaylikafasi/marasulasim/ArrivalAlerts.kt#L126) satırında `PARTIAL_WAKE_LOCK` **2 saat + 1 dakika kesintisiz** tutuluyor (`acquire(ALERT_LIFETIME_MS+60_000)`). Bunun yerine wake lock yalnızca ağ isteği sırasında kısa süreli (ör. 10–15 sn) alınmalı veya hiç kesintisiz tutulmamalıdır.
   - **Android 14+ kaydırma açığı:** `setDeleteIntent` yok; kullanıcı kalıcı bildirimi kaydırsa bile döngü 30 sn sonra `notify(SERVICE_ID, ...)` ile bildirimi zorla geri getiriyor ve servisi boşuna çalıştırıyor.
   - **Eksik bildirim özellikleri:** `setVisibility(VISIBILITY_PUBLIC)`, `setUsesChronometer(true)` / `setChronometerCountDown(true)` (API 24+), `setColor(0xFF007B83)` marka rengi, **Durdur / Yenile** aksiyon butonları ve Android 16 `ProgressStyle` / `requestPromotedOngoing` / `setShortCriticalText` yok.
   - **Kötü depolama & veri paylaşımı:** `SharedPreferences.commit()` (senkron disk kilidi) ile JSON dizisi yazılıyor; widget’larla paylaşılan bir `StopArrivalsCache` yok.
   - **İyi olan ve korunması gereken kısım:** `evaluateAlert` saf iş mantığı (taze ETA kontrolü, 3 eksik veri toleransı, 2 saat üst sınır), `onTimeout(startId, fgsType)` Android 15 zaman aşımı yakalaması ve aynı duraktaki alarmları `groupBy { it.stop.id }` ile tek istekte birleştirmesi çok iyi; bu yaklaşım korunup genişletilmelidir.
3. **[Reminders.kt](../../app/src/main/java/com/uzaylikafasi/marasulasim/Reminders.kt) → Küçük genişletme (yeniden yazım gerekmez):**
   - `setAndAllowWhileIdle` kullanımı exact-alarm izin karmaşasından kaçındığı için doğru.
   - İyileştirme: Hatırlatmaya opsiyonel `stopId` eklenip bildirimde **“Durağı Sabitle”** aksiyonu sunulmalı; `Reminders.channel()` ve `ArrivalAlerts.channels()` tek bir `NotificationChannels.ensureAll(context)` modülünde birleştirilmeli; tüm bildirimler aynı marka rengini (`#007B83`) ve `VISIBILITY_PUBLIC` ilkesini paylaşmalı.
4. **[AndroidManifest.xml](../../app/src/main/AndroidManifest.xml) ve [build.gradle.kts](../../app/build.gradle.kts):**
   - Android 16 Live Updates için `compileSdk = 36`, `androidx.core:core-ktx:1.17.0+` ve `<uses-permission android:name="android.permission.POST_PROMOTED_NOTIFICATIONS" />` eklenmeli.
   - Glance bağımlılıkları (`androidx.glance:glance-appwidget:1.2.0`, `androidx.glance:glance-material3:1.2.0`) eklenmeli; 4 widget receiver’ı ve `WidgetConfigureActivity` manifeste tanımlanmalı.

---

## 8. Android Sürüm Uyumluluk Tablosu (6 / 8 / 12 / 14 / 15 / 16)

| Özellik | Android 6 (API 23, `-Peski=true`) | Android 8 (API 26) | Android 12 (API 31) | Android 14 (API 34) | Android 15 (API 35) | Android 16 (API 36) |
| :--- | :--- | :--- | :--- | :--- | :--- | :--- |
| **Jetpack Glance 1.2.0** | Desteklenir (`minSdk 23`) | Desteklenir | Desteklenir | Desteklenir | Desteklenir | Desteklenir |
| **Widget `Chronometer` geri sayımı** | **Yok** (API 24+); statik `"~X dk"` fallback | `AndroidRemoteViews` + `setChronometerCountDown(true)` | Aynı | Aynı | Aynı | Aynı |
| **Widget köşe yarıçapı & Dinamik Renk** | Sabit 16dp shape + uygulama paleti | Sabit 16dp shape + uygulama paleti | Sistem köşe yarıçapı + Material You dinamik renk | Aynı | Aynı | Aynı |
| **Widget önizlemesi** | `previewImage` (statik görsel) | `previewImage` | `previewLayout` (XML) | `previewLayout` | **Generated Previews** (`providePreview` + `setWidgetPreviews`) | Generated Previews |
| **Widget `reconfigurable` & `targetCell`** | Yok (eski `minWidth`/`minHeight`, sil-ekle) | Yok | **Desteklenir** (`configuration_optional` dahil) | Desteklenir | Desteklenir | Desteklenir |
| **Bildirim kanalları & `POST_NOTIFICATIONS`** | Kanal yok; çalışma zamanı izni yok | Kanal zorunlu; çalışma zamanı izni yok | Kanal zorunlu; çalışma zamanı izni yok (API 33+ izin) | Kanal + `POST_NOTIFICATIONS` zorunlu | Aynı | Aynı + `POST_PROMOTED_NOTIFICATIONS` |
| **Bildirim `Chronometer` geri sayımı** | **Yok** (API 24+); metin fallback | `setUsesChronometer` + `setChronometerCountDown` | Aynı | Aynı | Aynı | Aynı + çipte kısa metin |
| **Ongoing bildirim davranışı** | Kaydırılamaz | Kaydırılamaz | Kaydırılamaz | **Kullanıcı kaydırıp silebilir** (`setDeleteIntent` şart) | Kaydırılabilir | Kaydırılabilir; terfi alırsa **Live Update** |
| **FGS (`dataSync`) kısıtları** | FGS tipi yok; arka plandan serbest | `startForegroundService` zorunlu | Arka plandan FGS başlatma yasak | `FOREGROUND_SERVICE_DATA_SYNC` + manifest tipi zorunlu | **24 saatte kümülatif 6 saat sınırı** + `onTimeout()` zorunlu | 6 saat sınırı devam |
| **Live Updates / `ProgressStyle` / Now Bar** | Yok | Yok | Yok | Yok | Standart bildirim (One UI 7 kapalı) | **Tam destek** (`ProgressStyle`, çip, kilit ekranı; One UI 8’de Samsung kısıtı notuyla) |

---

## 9. Riskler

| Risk | Etki | Olasılık | Azaltma (Mitigasyon) |
| :--- | :--- | :--- | :--- |
| **`Chronometer` negatif sayıya düşmesi veya eski veriyi canlı göstermesi** | Yüksek (kullanıcı otobüsü kaçırır) | Yüksek | `targetElapsedMs <= now` olduğunda `"Geliyor"` / 15 dk WorkManager + veri yaşı >10 dk ise `"Veri eski · Yenile"` durumuna geç |
| **API 23 (`-Peski=true`) üzerinde API 24+ çağrısı (`setChronometerCountDown`)** | Yüksek (widget/bildirim çökmesi) | Orta | Tüm `Chronometer` geri sayım çağrılarını `if (Build.VERSION.SDK_INT >= 24)` koruyucusuyla sarmala; API 23 emülatör/birim testi ekle |
| **APK boyutunun 30 MB paylaşım sınırını aşması (`isMinifyEnabled = false`)** | Orta | Orta | Glance 1.2.0 eklenince `arm64-v8a` APK boyutunu ölç; yaklaşırsa R8 + `isShrinkResources = true` etkinleştir |
| **Android 15 `dataSync` 6 saatlik kümülatif FGS kotasına çarpma** | Yüksek (crash veya sessiz kapanma) | Orta | `onTimeout()` içinde `stopSelf()` + kullanıcıya anlaşılır bildirim (“Günlük takip kotası doldu; uygulamayı açınca yenilenir”), oturum üst sınırını 90 dk–2 saatte tut |
| **`mithrixa.com/ulasim-api` 90 istek/dk/IP sınırına takılma** | Orta | Düşük-Orta | Paylaşılan `StopArrivalsCache` (15–20 sn TTL), in-flight istek tekilleştirme, widget yenilemede 10 sn debounce, Favori Duraklar widget’ında en çok 5 durak/yenileme |
| **OEM agresif pil optimizasyonu (Xiaomi/Samsung/Huawei)** | Yüksek (WorkManager/FGS durması) | Yüksek | Widget’ta her zaman belirgin Yenile düğmesi + son veri saati; canlı bildirim ayarlarında opsiyonel “Pil optimizasyonunu kapat” yönlendirmesi |
| **Android 16 Live Updates terfisinin sessizce reddedilmesi** | Düşük-Orta | Orta | Özel `RemoteViews` ve `setColorized(true)` kullanma; `hasPromotableCharacteristics()` ile debug doğrulaması yap; terfi olmasa bile standart bildirimi eksiksiz tasarla |
| **Glance + `compileSdk 36` yükseltme geçişi** | Düşük | Düşük | `compileSdk = 36` yaparken `targetSdk = 35` korunabilir (ya da 36’ya kontrollü geçilir); mevcut kütüphanelerle derleme uyumluluğu doğrulanır |

---

## 10. Yapılacaklar Listesi (Sıralı, Bitiş Ölçütleriyle)

1. **Altyapı ve bağımlılık hazırlığı**
   - `build.gradle.kts` içinde `compileSdk = 36`, `androidx.core:core-ktx:1.17.0+`, `androidx.glance:glance-appwidget:1.2.0`, `androidx.glance:glance-material3:1.2.0` ve `glance-appwidget-testing` ekle.
   - *Bitiş ölçütü:* Hem normal (`minSdk 26`) hem `-Peski=true` (`minSdk 23`) derlemeleri hatasız geçer; `arm64-v8a` APK boyutu ölçülüp 30 MB altında olduğu doğrulanır.
2. **Paylaşılan `StopArrivalsCache` ve Widget State deposu**
   - `DataStore` tabanlı, widget ID → yapılandırma (`stopId`, `lineFilter`, `direction`) ve `stopId` → son varışlar (`fetchedAtWallMs`, `fetchedAtElapsedMs`, `buses`) önbelleği + 15 sn TTL / in-flight tekilleştirme katmanı yaz.
   - *Bitiş ölçütü:* Aynı durağa bakan 2 widget + 1 canlı bildirim aynı anda yenilendiğinde API’ye yalnızca 1 HTTP isteği gittiği birim testle kanıtlanır.
3. **Ortak Glance Tema ve Hibrit Kronometre bileşeni**
   - Uygulama paletini (`#007B83`, `#102E35`, `#F7F8FA`) `GlanceTheme` + dinamik renk + karanlık tema ile tanımla; API 24+ `AndroidRemoteViews(Chronometer)` ve API 23 statik metin fallback’ini yaz.
   - *Bitiş ölçütü:* Glance birim testleri geçer; API 23, API 26 ve API 35 emülatörlerinde aydınlık/karanlık temada görsel bozulma ve çökme olmaz.
4. **“Sabitlenmiş Durak” ve “Sıradaki Otobüs (2×1)” widget’ları + Yapılandırma Ekranı**
   - Compose tabanlı `WidgetConfigureActivity` (`reconfigurable|configuration_optional`), `PinnedStopWidget` (4×2–4×4 responsive), `NextBusWidget` (2×1) ve uygulama içi durak detayına `requestPinGlanceAppWidget` (“Ana Ekrana Sabitle”) düğmesi ekle.
   - *Bitiş ölçütü:* Kullanıcı durak seçip widget ekleyebilir, uzun basıp durağı değiştirebilir, Yenile tuşu 10 sn debounce ile canlı veriyi getirir ve kronometre süreç uyanmadan geri sayar.
5. **“Hat Takip” ve yeni “Favori Duraklar” widget’ları + Önizlemeler**
   - Eski [FavoritesWidget.kt](../../app/src/main/java/com/uzaylikafasi/marasulasim/FavoritesWidget.kt)’i Glance `FavoriteStopsWidget` ile değiştir; `LineTrackerWidget`’ı ekle; Android 15+ `providePreview` + `setWidgetPreviews`, Android 12–14 `previewLayout` ve eski sürümler için `previewImage` ekle.
   - *Bitiş ölçütü:* Widget seçicide 4 widget da gerçekçi Kahramanmaraş örnek verisiyle görünür; `WorkManager` 15 dk toplu yenileme işçisi çalışır.
6. **Mevcut `ArrivalTrackingService` düzeltmeleri (Pil + Android 14/15)**
   - Kesintisiz 2 saatlik `PARTIAL_WAKE_LOCK`’u kaldır; `setDeleteIntent` ile kaydırmada servisi temizce kapat; `VISIBILITY_PUBLIC`, `#007B83` marka rengi, **Durdur / Yenile** aksiyonları ve API 24+ bildirim `Chronometer` geri sayımı ekle.
   - *Bitiş ölçütü:* Android 14/15 cihazda bildirim kaydırıldığında servis anında durur ve geri gelmez; `onTimeout` testi servisin çökmeden kapandığını doğrular; wake lock yalnızca aktif ağ çağrısında tutulur.
7. **“Sabitlenmiş Durak” Canlı Bildirimi + `Reminders` entegrasyonu**
   - Bir durağa gelecek sonraki 3–4 otobüsü 30 sn aralıkla (en çok 90 dk) gösteren canlı durak bildirimini mevcut takip servisiyle birleşik olarak yaz; [Reminders.kt](../../app/src/main/java/com/uzaylikafasi/marasulasim/Reminders.kt) bildirimine “Durağı Sabitle” aksiyonu ekle; tüm kanalları tek merkezde topla.
   - *Bitiş ölçütü:* Durak detayından veya widget’tan tek dokunuşla sabitlenmiş durak bildirimi başlar; kilit ekranında okunabilir görünür; Durdur ile kapanır.
8. **Android 16 Live Updates (`ProgressStyle` + `requestPromotedOngoing`) entegrasyonu**
   - `POST_PROMOTED_NOTIFICATIONS` iznini ekle; API 36+ cihazlarda tekil otobüs takibini `NotificationCompat.ProgressStyle` (durak noktaları + araç ikonu + `setShortCriticalText`), sabitlenmiş durağı standart şablonla terfi ettir; `hasPromotableCharacteristics()` doğrulaması ekle.
   - *Bitiş ölçütü:* Android 16 emülatörde `hasPromotableCharacteristics() == true` döner; durum çubuğu çipi ve kilit ekranı canlı kartı doğru güncellenir; Android 6–15’te zarif geri dönüş (fallback) çalışır.

---

## 11. Kaynaklar

- Jetpack Glance Genel Bakış ve Sürüm Notları: https://developer.android.com/jetpack/androidx/releases/glance
- Jetpack Glance Geliştirme Kılavuzu (`SizeMode`, `GlanceTheme`, `AndroidRemoteViews`): https://developer.android.com/develop/ui/compose/glance
- Android App Widgets Genel Bakış, `updatePeriodMillis`, `widgetFeatures`, `previewLayout`, Generated Previews (Android 15): https://developer.android.com/develop/ui/views/appwidgets/overview
- Android 16 Live Updates, `ProgressStyle`, `requestPromotedOngoing`, `POST_PROMOTED_NOTIFICATIONS`: https://developer.android.com/develop/ui/views/notifications/live-update
- AndroidX Core Sürüm Notları (`NotificationCompat.ProgressStyle`, `1.17.0+`): https://developer.android.com/jetpack/androidx/releases/core
- Android 15 Foreground Service Zaman Aşımları (`dataSync` 6 saat, `onTimeout`): https://developer.android.com/develop/background-work/services/fgs/timeout
- Foreground Service Türleri (`dataSync`, `shortService`, `specialUse`): https://developer.android.com/develop/background-work/services/fgs/service-types
- Android 14 Davranış Değişiklikleri (Kullanıcı tarafından kaydırılabilir ongoing bildirimler): https://developer.android.com/about/versions/14/behavior-changes-all
- `RemoteViews` Referansı (`setChronometerCountDown` API 24+): https://developer.android.com/reference/android/widget/RemoteViews
- `NotificationCompat.Builder` Referansı (`setChronometerCountDown`, `VISIBILITY_PUBLIC`): https://developer.android.com/reference/androidx/core/app/NotificationCompat.Builder
- WorkManager Periyodik İş Kılavuzu (15 dk sınır ve Doze uyumu): https://developer.android.com/develop/background-work/background-tasks/persistent/getting-started
- Arka Plan Broadcast Kısıtları (`ACTION_SCREEN_ON` / `USER_PRESENT`, Android 8+): https://developer.android.com/develop/background-work/background-tasks/broadcasts/broadcast-exceptions
