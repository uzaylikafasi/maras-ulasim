package com.uzaylikafasi.marasulasim.data

/**
 * 2.0: çevrimdışı mod seçimi (Düğme/Otomatik/Kapalı) kalktı. Her istek önce ağa gider; yanıt [SOFT_TIMEOUT_MS] içinde
 * gelmezse kayıtlı kopya, o da yoksa çevrimdışı tahmin hemen gösterilir ve canlı yanıt gelince yerine geçer.
 * Ağ tamamen düşerse aynı sıra son yanıt olur. Anahtar ve hız sınırı hataları tahminle gizlenmez.
 */
object OfflinePolicy {
    const val SOFT_TIMEOUT_MS = 3_000L

    /** Hata sonrası yedeğe düşülür mü: bağlantı/servis kesintisinde evet, anahtar/hız sınırı/bilinmeyen hatada hayır. */
    fun fallbackOn(kind: FailureKind?) = kind?.offlineEligible == true
}
