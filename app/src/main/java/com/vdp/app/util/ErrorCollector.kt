package com.vdp.app.util

import android.content.Context
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

// Çalışma zamanı hatalarını dosyaya yazar
object ErrorCollector {

    private const val DOSYA = "calisma_hatalari.txt"
    private const val SINIR = 200

    fun kur(context: Context) {
        val onceki = Thread.getDefaultUncaughtExceptionHandler()
        Thread.setDefaultUncaughtExceptionHandler { parcacik, hata ->
            kaydet(
                context,
                "${hata.javaClass.simpleName}: ${hata.message}\n${hata.stackTraceToString()}"
            )
            onceki?.uncaughtException(parcacik, hata)
        }
    }

    fun kaydet(context: Context, metin: String) {
        try {
            val dosya = File(context.filesDir, DOSYA)
            val zaman = SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.getDefault()).format(Date())
            dosya.appendText("\n[$zaman] $metin\n")
            satirlariKis(dosya)
        } catch (e: Exception) {
            // Dosya yazılamazsa sessiz geç
        }
    }

    fun liste(context: Context): List<String> {
        return try {
            val dosya = File(context.filesDir, DOSYA)
            if (!dosya.exists()) return emptyList()
            dosya.readText().split("\n\n").filter { it.isNotBlank() }.reversed()
        } catch (e: Exception) {
            emptyList()
        }
    }

    fun temizle(context: Context) {
        try {
            File(context.filesDir, DOSYA).delete()
        } catch (e: Exception) {
            // yoksay
        }
    }

    // Çerez ve CDM satırlarını gizler
    fun maskele(metin: String): String {
        return metin
            .replace(Regex("(?i)(cookie[^\\n]{0,2000})"), "Cookie: ***")
            .replace(Regex("[A-Za-z0-9+/]{80,}={0,2}"), "***")
    }

    private fun satirlariKis(dosya: File) {
        val satirlar = dosya.readLines()
        if (satirlar.size > SINIR) {
            dosya.writeText(satirlar.takeLast(SINIR).joinToString("\n"))
        }
    }
}
