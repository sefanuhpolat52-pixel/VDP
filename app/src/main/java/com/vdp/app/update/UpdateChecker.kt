package com.vdp.app.update

import android.content.Context
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL

// GitHub sürümlerini kontrol eder
object UpdateChecker {

    private const val ADRES = "https://api.github.com/repos/sefanuhpolat52-pixel/VDP/releases/latest"

    data class Surum(val etiket: String, val apkAdresi: String)

    // Yeni sürüm varsa döner, yoksa null
    suspend fun kontrol(context: Context): Surum? = withContext(Dispatchers.IO) {
        try {
            val baglanti = URL(ADRES).openConnection() as HttpURLConnection
            baglanti.setRequestProperty("Accept", "application/vnd.github+json")
            baglanti.connectTimeout = 10000
            baglanti.readTimeout = 10000
            if (baglanti.responseCode != 200) return@withContext null

            val govde = baglanti.inputStream.bufferedReader().use { it.readText() }
            val json = JSONObject(govde)
            val etiket = json.optString("tag_name").removePrefix("v")
            val apk = json.optJSONArray("assets")
                ?.let { dizi ->
                    (0 until dizi.length())
                        .map { dizi.getJSONObject(it) }
                        .firstOrNull { it.optString("name").endsWith(".apk") }
                        ?.optString("browser_download_url")
                } ?: return@withContext null

            if (etiket.isBlank()) return@withContext null
            if (dahaYeniMi(etiket, kuruluSurum(context))) Surum(etiket, apk) else null
        } catch (e: Exception) {
            null
        }
    }

    private fun kuruluSurum(context: Context): String {
        return try {
            context.packageManager.getPackageInfo(context.packageName, 0).versionName ?: "0"
        } catch (e: Exception) {
            "0"
        }
    }

    // Nokta ayrılmış sürümleri sayısal karşılaştırır
    private fun dahaYeniMi(yeni: String, mevcut: String): Boolean {
        val a = yeni.split(".").mapNotNull { it.toIntOrNull() }
        val b = mevcut.split(".").mapNotNull { it.toIntOrNull() }
        for (i in 0 until maxOf(a.size, b.size)) {
            val x = a.getOrElse(i) { 0 }
            val y = b.getOrElse(i) { 0 }
            if (x > y) return true
            if (x < y) return false
        }
        return false
    }
}
