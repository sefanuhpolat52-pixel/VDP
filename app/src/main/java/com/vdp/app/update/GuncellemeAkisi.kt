package com.vdp.app.update

import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.core.content.FileProvider
import com.vdp.app.data.db.VdpDb
import com.vdp.app.data.indirme.IndirmeMotoru
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.net.HttpURLConnection
import java.net.URL

// Yeni APK'yı indirir, çalışan indirmeleri duraklatır ve kurulum ekranını açar
object GuncellemeAkisi {

    suspend fun indirVeKur(context: Context, adres: String, ilerleme: (Int) -> Unit = {}): Boolean =
        withContext(Dispatchers.IO) {
            val dosya = File(context.cacheDir, "guncelleme.apk")
            try {
                // Kuyruk kurulumdan sonra bozulmasın diye duraklatılır
                VdpDb.al(context).indirmeDao().kuyruk().forEach {
                    if (it.durum == "iniyor") IndirmeMotoru.duraklat(context, it.kimlik)
                }

                val baglanti = (URL(adres).openConnection() as HttpURLConnection).apply {
                    connectTimeout = 20000
                    readTimeout = 30000
                    instanceFollowRedirects = true
                }
                baglanti.connect()

                if (baglanti.responseCode != 200) return@withContext false
                val toplam = baglanti.contentLength.toLong()

                baglanti.inputStream.use { giris ->
                    dosya.outputStream().use { cikis ->
                        val tampon = ByteArray(65536)
                        var okunan = 0L
                        while (true) {
                            val adet = giris.read(tampon)
                            if (adet <= 0) break
                            cikis.write(tampon, 0, adet)
                            okunan += adet
                            if (toplam > 0) ilerleme(((okunan * 100) / toplam).toInt())
                        }
                    }
                }

                if (dosya.length() < 1000) return@withContext false

                val uri: Uri = FileProvider.getUriForFile(context, "${context.packageName}.dosya", dosya)
                val niyet = Intent(Intent.ACTION_VIEW).apply {
                    setDataAndType(uri, "application/vnd.android.package-archive")
                    addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                }
                context.startActivity(niyet)
                true
            } catch (_: Exception) {
                false
            }
        }
}
