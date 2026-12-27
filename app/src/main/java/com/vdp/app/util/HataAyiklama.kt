package com.vdp.app.util

import android.content.Context
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

// Hata ayıklama modu açıkken tutulan kısa kayıt; çerez ve CDM gizlenir
object HataAyiklama {

    private const val SINIR = 200
    private val satirlar = ArrayDeque<String>()
    private val bicim = SimpleDateFormat("HH:mm:ss", Locale.getDefault())

    @Synchronized
    fun yaz(etiket: String, metin: String) {
        val temiz = gizle(metin)
        satirlar.addLast("${bicim.format(Date())} [$etiket] $temiz")
        while (satirlar.size > SINIR) satirlar.removeFirst()
    }

    @Synchronized
    fun hepsi(): String = satirlar.joinToString("\n")

    @Synchronized
    fun temizle() = satirlar.clear()

    // Çerez, anahtar ve sertifika yollarını maskeler
    fun gizle(metin: String): String {
        var sonuc = metin
        sonuc = sonuc.replace(Regex("(session-token=)[^;\\s]+"), "$1***")
        sonuc = sonuc.replace(Regex("(at-main=)[^;\\s]+"), "$1***")
        sonuc = sonuc.replace(Regex("(av-profile=)[^;\\s]+"), "$1***")
        sonuc = sonuc.replace(Regex("([0-9a-fA-F]{32}):([0-9a-fA-F]{32})"), "$1:***")
        sonuc = sonuc.replace(Regex("/data/user/0/[^\\s]+/(device\\.wvd|ffmpeg)"), "$1")
        return sonuc
    }

    // Ayar açıksa yazar
    fun yaz(context: Context, etiket: String, metin: String) {
        if (com.vdp.app.data.prefs.AyarlarDeposu.hataAyiklama(context)) yaz(etiket, metin)
    }
}
