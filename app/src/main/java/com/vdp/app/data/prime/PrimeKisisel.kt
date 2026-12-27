package com.vdp.app.data.prime

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject

// Kullanıcıya ait küçük listeler: Listem, son izlenenler, son aramalar
// Veritabanı şemasına dokunmamak için kendi tercih dosyasında tutulur
data class KisiselOge(
    val kimlik: String,
    val ad: String,
    val kapak: String
)

object PrimeKisisel {

    private const val DOSYA = "prime_kisisel"
    private const val LISTE = "liste"
    private const val SON = "son"
    private const val ARAMA = "arama"

    private const val LISTE_SINIR = 200
    private const val SON_SINIR = 30
    private const val ARAMA_SINIR = 12

    private fun tercihler(context: Context) =
        context.applicationContext.getSharedPreferences(DOSYA, Context.MODE_PRIVATE)

    private fun oku(context: Context, anahtar: String): MutableList<KisiselOge> {
        val ham = tercihler(context).getString(anahtar, null) ?: return mutableListOf()
        val dizi = try {
            JSONArray(ham)
        } catch (_: Exception) {
            return mutableListOf()
        }
        val sonuc = mutableListOf<KisiselOge>()
        for (i in 0 until dizi.length()) {
            val oge = dizi.optJSONObject(i) ?: continue
            val kimlik = oge.optString("k")
            if (kimlik.isBlank()) continue
            sonuc.add(KisiselOge(kimlik, oge.optString("a"), oge.optString("p")))
        }
        return sonuc
    }

    private fun yaz(context: Context, anahtar: String, liste: List<KisiselOge>) {
        val dizi = JSONArray()
        liste.forEach { oge ->
            dizi.put(JSONObject().put("k", oge.kimlik).put("a", oge.ad).put("p", oge.kapak))
        }
        tercihler(context).edit().putString(anahtar, dizi.toString()).apply()
    }

    fun liste(context: Context): List<KisiselOge> = oku(context, LISTE)

    fun listede(context: Context, kimlik: String): Boolean =
        oku(context, LISTE).any { it.kimlik == kimlik }

    // Ekler ya da çıkarır; yeni durumu döndürür
    fun listeDegistir(context: Context, oge: KisiselOge): Boolean {
        val mevcut = oku(context, LISTE)
        val varMi = mevcut.any { it.kimlik == oge.kimlik }

        if (varMi) {
            mevcut.removeAll { it.kimlik == oge.kimlik }
        } else {
            mevcut.add(0, oge)
            while (mevcut.size > LISTE_SINIR) mevcut.removeAt(mevcut.lastIndex)
        }

        yaz(context, LISTE, mevcut)
        return !varMi
    }

    fun son(context: Context): List<KisiselOge> = oku(context, SON)

    fun sonEkle(context: Context, oge: KisiselOge) {
        if (oge.kimlik.isBlank()) return
        val mevcut = oku(context, SON)
        mevcut.removeAll { it.kimlik == oge.kimlik }
        mevcut.add(0, oge)
        while (mevcut.size > SON_SINIR) mevcut.removeAt(mevcut.lastIndex)
        yaz(context, SON, mevcut)
    }

    fun sonTemizle(context: Context) = yaz(context, SON, emptyList())

    fun aramalar(context: Context): List<String> {
        val ham = tercihler(context).getString(ARAMA, null) ?: return emptyList()
        val dizi = try {
            JSONArray(ham)
        } catch (_: Exception) {
            return emptyList()
        }
        val sonuc = mutableListOf<String>()
        for (i in 0 until dizi.length()) {
            val terim = dizi.optString(i)
            if (terim.isNotBlank()) sonuc.add(terim)
        }
        return sonuc
    }

    fun aramaEkle(context: Context, terim: String) {
        val temiz = terim.trim()
        if (temiz.length < 2) return

        val mevcut = aramalar(context).toMutableList()
        mevcut.removeAll { it.equals(temiz, ignoreCase = true) }
        mevcut.add(0, temiz)
        while (mevcut.size > ARAMA_SINIR) mevcut.removeAt(mevcut.lastIndex)

        val dizi = JSONArray()
        mevcut.forEach { dizi.put(it) }
        tercihler(context).edit().putString(ARAMA, dizi.toString()).apply()
    }

    fun aramaTemizle(context: Context) {
        tercihler(context).edit().remove(ARAMA).apply()
    }
}
