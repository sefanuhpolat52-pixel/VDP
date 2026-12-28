package com.vdp.app.data.prime

import android.content.Context
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.MimeTypes

// Katalogdan indirmeden izleme için oynatıcı öğesi hazırlar
// Lisans isteği yerel vekilden geçer, çerez böylece eklenir
object OynatmaHazirlik {

    suspend fun oge(context: Context, kaynak: PrimeKaynak, kimlik: String): MediaItem? {
        if (kaynak.mpd.isBlank() || kaynak.lisans.isBlank()) return null

        VekilSunucu.basla(context) ?: return null
        val lisans = VekilSunucu.lisansAdresi(kaynak.lisans)

        return MediaItem.Builder()
            .setUri(kaynak.mpd)
            .setMimeType(MimeTypes.APPLICATION_MPD)
            .setMediaId(kimlik)
            .setDrmConfiguration(
                MediaItem.DrmConfiguration.Builder(C.WIDEVINE_UUID)
                    .setLicenseUri(lisans)
                    .setLicenseRequestHeaders(mapOf("Content-Type" to "application/octet-stream"))
                    .setMultiSession(false)
                    .build()
            )
            .setCustomCacheKey(kimlik)
            .build()
    }

    // Altyazıları yan yükleme olarak verir
    fun altyazilar(kaynak: PrimeKaynak, secili: List<String>): List<MediaItem.SubtitleConfiguration> =
        kaynak.altyazilar
            .filter { secili.isEmpty() || secili.any { dil -> it.dil.startsWith(dil) } }
            .mapNotNull { alt ->
                if (alt.url.isBlank()) {
                    null
                } else {
                    MediaItem.SubtitleConfiguration.Builder(android.net.Uri.parse(alt.url))
                        .setMimeType(MimeTypes.APPLICATION_TTML)
                        .setLanguage(alt.dil.ifBlank { null })
                        .setLabel(alt.ad)
                        .build()
                }
            }

    fun durdur() = VekilSunucu.durdur()
}
