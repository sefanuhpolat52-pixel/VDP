package com.vdp.app.util

import android.content.Context
import java.io.File

// Depolama alanı bilgisi ve okunur biçimlendirme
object YerBilgisi {

    // Uygulamanın kullanabildiği boş alan
    fun bos(context: Context): Long = context.filesDir.usableSpace

    // Uygulamanın kullandığı alan
    fun kullanilan(context: Context): Long =
        OnbellekTemizligiBoyut(context.filesDir)

    private fun OnbellekTemizligiBoyut(dosya: File): Long {
        if (dosya.isFile) return dosya.length()
        return dosya.listFiles()?.sumOf { OnbellekTemizligiBoyut(it) } ?: 0L
    }

    // İndirmelerin kapladığı alan
    fun indirmeler(context: Context): Long {
        val kok = File(context.filesDir, "indirmeler")
        if (kok.isFile) return kok.length()
        return kok.listFiles()?.sumOf { OnbellekTemizligiBoyut(it) } ?: 0L
    }

    // Baytı okunur yazar
    fun yazi(bayt: Long): String {
        val mb = bayt / (1024.0 * 1024.0)
        return when {
            mb >= 1024 -> String.format("%.1f GB", mb / 1024)
            mb >= 1 -> String.format("%.0f MB", mb)
            else -> String.format("%.0f KB", bayt / 1024.0)
        }
    }
}
