package com.vdp.app.data.indirme

import android.content.Context
import android.net.Uri
import com.vdp.app.data.db.Indirme
import com.vdp.app.data.db.VdpDb
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File

// Dosyayı cihazdan ve kayıttan siler
object SilmeIslemi {

    suspend fun sil(context: Context, kayit: Indirme) = withContext(Dispatchers.IO) {
        try {
            val yol = kayit.dosyaYolu
            if (!yol.isNullOrBlank()) {
                if (yol.startsWith("content://")) {
                    context.contentResolver.delete(Uri.parse(yol), null, null)
                } else {
                    File(yol).delete()
                }
            }
            File(context.filesDir, "indirmeler/${kayit.kimlik}").deleteRecursively()
            OynatmaGecmisi.konumSil(context, kayit.kimlik)
            VdpDb.al(context).indirmeDao().sil(kayit.kimlik)
        } catch (_: Exception) {
            VdpDb.al(context).indirmeDao().sil(kayit.kimlik)
        }
    }

    // Kayıtları düşürür, dosyalara dokunmaz
    suspend fun bitenleriTemizle(context: Context) = withContext(Dispatchers.IO) {
        VdpDb.al(context).indirmeDao().bitenleriSil()
    }
}
