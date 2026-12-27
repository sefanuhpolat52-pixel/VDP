package com.vdp.app.data.indirme

import android.content.Context
import com.vdp.app.data.db.VdpDb
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File

// Önbellek ve artık geçici dosyaları temizler
object OnbellekTemizligi {

    suspend fun temizle(context: Context): Long = withContext(Dispatchers.IO) {
        var kazanilan = 0L

        try {
            context.cacheDir.listFiles()?.forEach { oge ->
                kazanilan += boyut(oge)
                oge.deleteRecursively()
            }
        } catch (_: Exception) {
            Unit
        }

        try {
            val gecici = File(context.filesDir, "indirmeler")
            val kayitli = VdpDb.al(context).indirmeDao().hepsi()
                .filter { it.durum == "iniyor" || it.durum == "kuyruk" || it.durum == "duraklatildi" }
                .map { it.kimlik }
                .toSet()

            gecici.listFiles()?.forEach { klasor ->
                if (klasor.name !in kayitli) {
                    kazanilan += boyut(klasor)
                    klasor.deleteRecursively()
                }
            }
        } catch (_: Exception) {
            Unit
        }

        kazanilan
    }

    // Klasörün toplam boyutu
    fun boyut(dosya: File): Long {
        if (dosya.isFile) return dosya.length()
        return dosya.listFiles()?.sumOf { boyut(it) } ?: 0L
    }
}
