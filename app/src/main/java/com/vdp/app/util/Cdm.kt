package com.vdp.app.util

import android.content.Context
import java.io.File

// Cihaz sertifikası (device.wvd) uygulama dizinine bir kez çıkarılır
// pywidevine bu dosyayı okur; assets doğrudan okunamaz
object Cdm {

    private const val VARSAYILAN = "cdm/device.wvd"
    private const val DOSYA = "device.wvd"

    @Volatile
    private var hazir = false

    fun dosya(context: Context): File = File(context.applicationContext.filesDir, DOSYA)

    fun varMi(context: Context): Boolean = dosya(context).length() > 0

    @Synchronized
    fun yol(context: Context): String {
        val hedef = dosya(context)
        if (hazir && hedef.length() > 0) return hedef.absolutePath

        hedef.parentFile?.mkdirs()
        context.applicationContext.assets.open(VARSAYILAN).use { giris ->
            hedef.outputStream().use { cikis -> giris.copyTo(cikis) }
        }
        hedef.setReadable(true, true)
        hazir = true
        return hedef.absolutePath
    }

    // Ayarlardan yeni .wvd aktarımı için
    @Synchronized
    fun degistir(context: Context, kaynak: File): Boolean {
        return try {
            val hedef = dosya(context)
            kaynak.inputStream().use { giris ->
                hedef.outputStream().use { cikis -> giris.copyTo(cikis) }
            }
            hazir = true
            true
        } catch (_: Exception) {
            false
        }
    }
}
