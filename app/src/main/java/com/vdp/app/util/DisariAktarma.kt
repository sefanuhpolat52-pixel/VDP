package com.vdp.app.util

import android.content.Context
import android.content.Intent
import android.net.Uri
import com.vdp.app.data.db.Indirme
import java.io.File

// Dosyayı harici oynatıcıda açar ya da paylaşır
object DisariAktarma {

    private fun adres(context: Context, kayit: Indirme): Uri? {
        val yol = kayit.dosyaYolu ?: return null
        return if (yol.startsWith("content://")) {
            Uri.parse(yol)
        } else {
            val dosya = File(yol)
            if (!dosya.exists()) null else YerelSaglayici.adres(context, dosya)
        }
    }

    fun ac(context: Context, kayit: Indirme) {
        val adres = adres(context, kayit) ?: return
        val niyet = Intent(Intent.ACTION_VIEW).apply {
            setDataAndType(adres, "video/x-matroska")
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        try {
            context.startActivity(Intent.createChooser(niyet, "Birlikte aç"))
        } catch (_: Exception) {
            Unit
        }
    }

    fun paylas(context: Context, kayit: Indirme) {
        val adres = adres(context, kayit) ?: return
        val niyet = Intent(Intent.ACTION_SEND).apply {
            type = "video/x-matroska"
            putExtra(Intent.EXTRA_STREAM, adres)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        try {
            context.startActivity(Intent.createChooser(niyet, "Paylaş"))
        } catch (_: Exception) {
            Unit
        }
    }
}
