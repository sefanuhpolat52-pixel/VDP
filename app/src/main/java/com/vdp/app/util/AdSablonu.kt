package com.vdp.app.util

// Dosya adı şablonunu doldurur ve yasak karakterleri temizler
object AdSablonu {

    private val YASAK = Regex("[\\\\/:*?\"<>|]")

    fun uret(sablon: String, baslik: String, sezon: Int, bolum: Int, kalite: String): String {
        val dolu = sablon
            .replace("<Başlık>", baslik)
            .replace("<Sezon>", sezon.toString().padStart(2, '0'))
            .replace("<Bölüm>", bolum.toString().padStart(2, '0'))
            .replace("<Kalite>", kalite)

        val temiz = dolu.replace(YASAK, " ").replace(Regex("\\s+"), " ").trim().trimEnd('.')
        val ad = if (temiz.isBlank()) "$baslik - $kalite" else temiz
        return "$ad.mkv"
    }
}
