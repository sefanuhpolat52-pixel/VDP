package com.vdp.app.data.indirme

import android.content.Context
import com.vdp.app.data.db.GecmisKaydi
import com.vdp.app.data.db.VdpDb
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

// Kaldığı yerden devam ve izleme geçmişi
object OynatmaGecmisi {

    private const val DOSYA = "vdp_konum"

    // Son konumu bayt cinsinden saklar
    fun konum(context: Context, kimlik: String): Long =
        context.applicationContext
            .getSharedPreferences(DOSYA, Context.MODE_PRIVATE)
            .getLong(kimlik, 0L)

    fun konumYaz(context: Context, kimlik: String, ms: Long) {
        context.applicationContext
            .getSharedPreferences(DOSYA, Context.MODE_PRIVATE)
            .edit()
            .putLong(kimlik, ms)
            .apply()
    }

    fun konumSil(context: Context, kimlik: String) {
        context.applicationContext
            .getSharedPreferences(DOSYA, Context.MODE_PRIVATE)
            .edit()
            .remove(kimlik)
            .apply()
    }

    // Geçmişe kayıt düşer
    suspend fun kaydet(context: Context, baslik: String, bolum: String, saniye: Long, toplam: Long) =
        withContext(Dispatchers.IO) {
            VdpDb.al(context).gecmisDao().ekle(
                GecmisKaydi(
                    platform = "PRIME",
                    baslik = baslik,
                    bolum = bolum,
                    saniye = saniye,
                    toplamSaniye = toplam,
                    zaman = System.currentTimeMillis()
                )
            )
        }
}
