package com.vdp.app.data.indirme

import android.content.Context
import android.net.Uri
import androidx.media3.common.MediaItem
import androidx.media3.common.MimeTypes
import com.vdp.app.data.db.Indirme
import java.io.File

// Yerel dosyayı oynatıcı öğesine çevirir, kaldığı yeri verir
object OynatmaBaglantisi {

    private const val ESIK = 5000L

    // Dosya adresi; içerik ya da dosya yolu olabilir
    fun adres(context: Context, kayit: Indirme): Uri? {
        val yol = kayit.dosyaYolu ?: return null
        if (yol.startsWith("content://")) return Uri.parse(yol)
        val dosya = File(yol)
        if (!dosya.exists()) return null
        return Uri.fromFile(dosya)
    }

    // Oynatıcı öğesi; gömülü altyazı ve ses parçaları okuyucudan gelir
    fun oge(context: Context, kayit: Indirme): MediaItem? {
        val adres = adres(context, kayit) ?: return null
        return MediaItem.Builder()
            .setUri(adres)
            .setMimeType(MimeTypes.VIDEO_MATROSKA)
            .setMediaId(kayit.kimlik)
            .setTag(kayit)
            .build()
    }

    // Son konum; baştan başlaması gerekiyorsa 0 döner
    fun baslangic(context: Context, kayit: Indirme): Long {
        val konum = OynatmaGecmisi.konum(context, kayit.kimlik)
        return if (konum < ESIK) 0L else konum
    }

    // Konumu yazar; bitişe yakınsa sıfırlar
    fun kaydet(context: Context, kayit: Indirme, konum: Long, toplam: Long) {
        if (toplam > 0 && konum > toplam - ESIK) {
            OynatmaGecmisi.konumSil(context, kayit.kimlik)
        } else {
            OynatmaGecmisi.konumYaz(context, kayit.kimlik, konum)
        }
    }
}
