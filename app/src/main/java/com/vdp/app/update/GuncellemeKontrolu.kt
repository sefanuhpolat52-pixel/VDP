package com.vdp.app.update

import android.content.Context
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL

// Sürüm bilgisi
data class Guncelleme(val surum: String, val adres: String)

// Depodaki son sürümü okur, kuruludan yüksekse bildirir
object GuncellemeKontrolu {

    private const val KAYNAK =
        "https://api.github.com/repos/sefanuhpolat52-pixel/VDP/releases/latest"

    // Sürüm adını sayı listesine çevirir
    private fun sayilar(metin: String): List<Int> =
        metin.removePrefix("v").split(".").map { it.toIntOrNull() ?: 0 }

    // Kurulu sürüm
    private fun kurulu(context: Context): List<Int> {
        val ad = try {
            context.packageManager.getPackageInfo(context.packageName, 0).versionName ?: "0"
        } catch (_: Exception) {
            "0"
        }
        return sayilar(ad)
    }

    // Uzak sürüm kuruludan büyükse true
    private fun dahaYeni(uzak: List<Int>, yerel: List<Int>): Boolean {
        val adet = maxOf(uzak.size, yerel.size)
        for (sira in 0 until adet) {
            val u = uzak.getOrElse(sira) { 0 }
            val y = yerel.getOrElse(sira) { 0 }
            if (u > y) return true
            if (u < y) return false
        }
        return false
    }

    // Yeni sürüm varsa döner, yoksa null
    suspend fun kontrol(context: Context): Guncelleme? = withContext(Dispatchers.IO) {
        try {
            val baglanti = (URL(KAYNAK).openConnection() as HttpURLConnection).apply {
                connectTimeout = 15000
                readTimeout = 15000
                setRequestProperty("Accept", "application/vnd.github+json")
                setRequestProperty("User-Agent", "VDP")
            }
            baglanti.connect()
            if (baglanti.responseCode != 200) return@withContext null

            val govde = baglanti.inputStream.bufferedReader().use { it.readText() }
            val veri = JSONObject(govde)

            val etiket = veri.optString("tag_name")
            if (etiket.isBlank()) return@withContext null
            if (!dahaYeni(sayilar(etiket), kurulu(context))) return@withContext null

            val dosyalar = veri.optJSONArray("assets") ?: return@withContext null
            var adres = ""
            for (sira in 0 until dosyalar.length()) {
                val oge = dosyalar.optJSONObject(sira) ?: continue
                if (oge.optString("name").endsWith(".apk")) {
                    adres = oge.optString("browser_download_url")
                    break
                }
            }
            if (adres.isBlank()) return@withContext null

            Guncelleme(etiket.removePrefix("v"), adres)
        } catch (_: Exception) {
            null
        }
    }
}
