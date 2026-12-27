package com.vdp.app.data.indirme

import android.content.Context
import com.vdp.app.data.db.VdpDb
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File

// Açılışta sahipsiz geçici klasörleri siler
object IndirmeTemizligi {

    suspend fun temizle(context: Context) = withContext(Dispatchers.IO) {
        try {
            val kok = File(context.filesDir, "indirmeler")
            if (!kok.exists()) return@withContext

            val kayitli = VdpDb.al(context).indirmeDao().hepsi()
                .filter { it.durum == "iniyor" || it.durum == "kuyruk" || it.durum == "duraklatildi" }
                .map { it.kimlik }
                .toSet()

            kok.listFiles()?.forEach { klasor ->
                if (klasor.isDirectory && klasor.name !in kayitli) {
                    klasor.deleteRecursively()
                }
            }
        } catch (_: Exception) {
            Unit
        }
    }
}
