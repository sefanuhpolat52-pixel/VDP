package com.vdp.app.data

import android.content.Context
import com.vdp.app.data.db.VdpDb
import com.vdp.app.data.indirme.IndirmeMotoru
import com.vdp.app.data.indirme.IndirmeTemizligi
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

// Açılışta sahipsiz dosyaları temizler, yarım kalan kuyruğu sürdürür
object AcilisHazirligi {

    suspend fun calistir(context: Context) = withContext(Dispatchers.IO) {
        IndirmeTemizligi.temizle(context)

        val bekleyen = VdpDb.al(context).indirmeDao().kuyruk()
            .filter { it.durum == "kuyruk" || it.durum == "iniyor" }

        if (bekleyen.isNotEmpty()) {
            // "iniyor" kalanlar açılışta kuyruğa döner
            bekleyen.filter { it.durum == "iniyor" }.forEach {
                VdpDb.al(context).indirmeDao().durum(it.kimlik, "kuyruk", 0)
            }
            IndirmeMotoru.servis(context)
        }
    }
}
