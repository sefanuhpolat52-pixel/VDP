package com.vdp.app.data.prime

import android.content.Context
import com.vdp.app.python.PythonBridge
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.withTimeoutOrNull
import org.json.JSONArray
import org.json.JSONObject

// Python çağrısının sonucu
sealed interface PrimeSonuc<out T> {
    data class Basarili<T>(val veri: T) : PrimeSonuc<T>
    data object OturumBitti : PrimeSonuc<Nothing>
    data class Hata(val mesaj: String) : PrimeSonuc<Nothing>
}

// Prime katalog çağrıları
object PrimeRepository {

    private const val ZAMAN_ASIMI = 60_000L

    // JSON dizisini listeye çevirir
    private fun <T> JSONArray?.oku(donusum: (JSONObject) -> T?): List<T> {
        if (this == null) return emptyList()
        val sonuc = mutableListOf<T>()
        for (i in 0 until length()) {
            val oge = optJSONObject(i) ?: continue
            donusum(oge)?.let { sonuc.add(it) }
        }
        return sonuc
    }

    // Oturum geçerli mi
    suspend fun dogrula(context: Context): Boolean {
        return when (val sonuc = calistir(context, "dogrula")) {
            is PrimeSonuc.Basarili -> sonuc.veri.optBoolean("gecerli", false)
            else -> false
        }
    }

    // Ana sayfa rafları
    suspend fun anaRaflar(context: Context): PrimeSonuc<List<PrimeRaf>> {
        return when (val sonuc = calistir(context, "ana_raflar")) {
            is PrimeSonuc.Hata -> PrimeSonuc.Hata(sonuc.mesaj)
            PrimeSonuc.OturumBitti -> PrimeSonuc.OturumBitti
            is PrimeSonuc.Basarili ->
                PrimeSonuc.Basarili(sonuc.veri.optJSONArray("veri").oku { it.rafOku() })
        }
    }

    // Arama
    suspend fun ara(context: Context, terim: String): PrimeSonuc<List<PrimeBaslik>> {
        return when (val sonuc = calistir(context, "ara", mapOf("terim" to terim))) {
            is PrimeSonuc.Hata -> PrimeSonuc.Hata(sonuc.mesaj)
            PrimeSonuc.OturumBitti -> PrimeSonuc.OturumBitti
            is PrimeSonuc.Basarili ->
                PrimeSonuc.Basarili(sonuc.veri.optJSONArray("veri").oku { it.baslikOku() })
        }
    }

    // Başlık detayı, sezonlar ve bölümler
    suspend fun detay(context: Context, kimlik: String): PrimeSonuc<PrimeDetay> {
        return when (val sonuc = calistir(context, "detay", mapOf("kimlik" to kimlik))) {
            is PrimeSonuc.Hata -> PrimeSonuc.Hata(sonuc.mesaj)
            PrimeSonuc.OturumBitti -> PrimeSonuc.OturumBitti
            is PrimeSonuc.Basarili -> {
                val govde = sonuc.veri.optJSONObject("veri")
                val baslik = govde?.optJSONObject("baslik")?.baslikOku()
                if (govde == null || baslik == null) {
                    PrimeSonuc.Hata("Detay okunamadı")
                } else {
                    val sezonlar = govde.optJSONArray("sezonlar").oku { oge ->
                        PrimeSezon(oge.optInt("no", 1), oge.optString("kimlik"), oge.optString("ad"))
                    }
                    val bolumler = govde.optJSONArray("bolumler").oku { it.bolumOku() }
                    PrimeSonuc.Basarili(
                        PrimeDetay(
                            baslik = baslik,
                            ozet = govde.optString("ozet"),
                            sezonlar = sezonlar,
                            bolumler = bolumler
                        )
                    )
                }
            }
        }
    }

    // Python betiğini çalıştırır, ilk sonuç olayını bekler
    private suspend fun calistir(
        context: Context,
        gorev: String,
        ek: Map<String, String> = emptyMap()
    ): PrimeSonuc<JSONObject> {
        val cerez = PrimeSession.cerez(context)
        if (cerez.isNullOrBlank()) return PrimeSonuc.OturumBitti

        val argumanlar = mutableMapOf("cerez" to cerez, "ua" to PrimeSession.MASAUSTU_UA)
        argumanlar.putAll(ek)

        val sonuc = CompletableDeferred<JSONObject>()
        PythonBridge.calistir("prime", gorev, argumanlar) { satir ->
            try {
                val olay = JSONObject(satir)
                val tur = olay.optString("tur")
                if (tur == "bitti" || tur == "hata" || tur == "oturum_bitti") {
                    sonuc.complete(olay)
                }
            } catch (e: Exception) {
                // Bozuk satır yoksayılır
            }
        }

        val olay = withTimeoutOrNull(ZAMAN_ASIMI) { sonuc.await() }
            ?: return PrimeSonuc.Hata("Zaman aşımı")

        return when (olay.optString("tur")) {
            "oturum_bitti" -> PrimeSonuc.OturumBitti
            "hata" -> PrimeSonuc.Hata(olay.optString("mesaj", "Bilinmeyen hata"))
            else -> PrimeSonuc.Basarili(olay)
        }
    }
}
