package com.vdp.app.util

import android.content.Context
import android.net.Uri
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File

// Seçilen .wvd dosyasını uygulama dizinine kopyalar
object CdmIceAktarma {

    suspend fun ice(context: Context, adres: Uri): Boolean = withContext(Dispatchers.IO) {
        try {
            val gecici = File(context.cacheDir, "yeni.wvd")
            context.contentResolver.openInputStream(adres)?.use { giris ->
                gecici.outputStream().use { cikis -> giris.copyTo(cikis) }
            } ?: return@withContext false

            if (gecici.length() < 100) {
                gecici.delete()
                return@withContext false
            }

            val tamam = Cdm.degistir(context, gecici)
            gecici.delete()
            tamam
        } catch (_: Exception) {
            false
        }
    }
}
