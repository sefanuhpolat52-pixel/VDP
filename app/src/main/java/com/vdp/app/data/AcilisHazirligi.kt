package com.vdp.app.data

import android.content.Context
import com.vdp.app.data.db.VdpDb
import com.vdp.app.data.indirme.IndirmeMotoru
import com.vdp.app.data.indirme.IndirmeTemizligi
import com.vdp.app.util.Cdm
import com.vdp.app.util.Ffmpeg
import com.vdp.app.util.HataAyiklama
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

// Açılışta araçları çıkarır, sahipsiz dosyaları temizler, yarım kuyruğu sürdürür
object AcilisHazirligi {

    suspend fun calistir(context: Context) = withContext(Dispatchers.IO) {
        // Araçlar önce hazırlanır; hata olsa da açılış sürer
        try {
            Cdm.yol(context)
        } catch (hata: Exception) {
            HataAyiklama.yaz("cdm", "${hata.javaClass.simpleName}: ${hata.message}")
        }
        try {
            Ffmpeg.yol(context)
        } catch (hata: Exception) {
            HataAyiklama.yaz("ffmpeg", "${hata.javaClass.simpleName}: ${hata.message}")
        }

        IndirmeTemizligi.temizle(context)

        val bekleyen = VdpDb.al(context).indirmeDao().kuyruk()
            .filter { it.durum == "kuyruk" || it.durum == "iniyor" }

        if (bekleyen.isNotEmpty()) {
            bekleyen.filter { it.durum == "iniyor" }.forEach {
                VdpDb.al(context).indirmeDao().durum(it.kimlik, "kuyruk", 0)
            }
            IndirmeMotoru.servis(context)
        }
    }
}
