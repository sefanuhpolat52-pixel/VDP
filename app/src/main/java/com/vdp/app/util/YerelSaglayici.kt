package com.vdp.app.util

import android.content.Context
import android.net.Uri
import androidx.core.content.FileProvider
import java.io.File

// Eski sürümlerde kalan dosya yollarını içerik adresine çevirir
object YerelSaglayici {

    fun adres(context: Context, dosya: File): Uri? {
        return try {
            FileProvider.getUriForFile(context, "${context.packageName}.dosya", dosya)
        } catch (_: Exception) {
            null
        }
    }
}
