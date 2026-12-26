package com.vdp.app.data.prime

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject

// Prime çağrısının sonucu
sealed interface PrimeSonuc<out T> {
    data class Basarili<T>(val veri: T) : PrimeSonuc<T>
    data object OturumBitti : PrimeSonuc<Nothing>
    data class Hata(val mesaj: String) : PrimeSonuc<Nothing>
}

// Prime kataloğu; sayfalar görünmez WebView ile kazınır
object PrimeRepository {

    private val kaziyici = PrimeKaziyici()

    // Metni güvenli biçimde JSON dizisine çevirir
    private fun metinListesi(metin: String): JSONArray = try {
        JSONArray(metin)
    } catch (_: Exception) {
        JSONArray()
    }

    // Dizideki her öğe dönüştürülür, boşlar atlanır
    private fun <T> JSONArray?.oku(donusum: (JSONObject) -> T?): List<T> {
        val dizi = this ?: return emptyList()
        val sonuc = mutableListOf<T>()
        for (i in 0 until dizi.length()) {
            val oge = dizi.optJSONObject(i) ?: continue
            donusum(oge)?.let { sonuc.add(it) }
        }
        return sonuc
    }

    // Oturum çerezi duruyor mu
    suspend fun dogrula(context: Context): Boolean = PrimeSession.varMi(context)

    // Ana sayfa rafları
    suspend fun anaRaflar(context: Context): PrimeSonuc<List<PrimeRaf>> {
        if (!PrimeSession.varMi(context)) return PrimeSonuc.OturumBitti

        val ham = kaziyici.cek(context, PrimeKaziyici.ANA, PrimeKaziyici.BASLIK_BETIGI)
        if (ham is PrimeKaziyici.Ham.Hata) return PrimeKaziyici.hata(ham)

        val raflar = metinListesi((ham as PrimeKaziyici.Ham.Basarili).json).oku { it.rafOku() }
        return if (raflar.isEmpty()) {
            PrimeSonuc.Hata("Katalog boş döndü")
        } else {
            PrimeSonuc.Basarili(raflar)
        }
    }

    // Arama sonuçları
    suspend fun ara(context: Context, terim: String): PrimeSonuc<List<PrimeBaslik>> {
        if (!PrimeSession.varMi(context)) return PrimeSonuc.OturumBitti

        val kodlu = java.net.URLEncoder.encode(terim, "UTF-8")
        val adresler = listOf(
            "https://www.primevideo.com/search?phrase=$kodlu",
            "https://www.primevideo.com/gp/video/search?phrase=$kodlu"
        )

        val ham = kaziyici.cek(context, adresler, PrimeKaziyici.BASLIK_BETIGI)
        if (ham is PrimeKaziyici.Ham.Hata) return PrimeKaziyici.hata(ham)

        val ogeler = mutableListOf<PrimeBaslik>()
        val gorulen = mutableSetOf<String>()
        for (raf in metinListesi((ham as PrimeKaziyici.Ham.Basarili).json).oku { it.rafOku() }) {
            for (oge in raf.ogeler) {
                if (gorulen.add(oge.kimlik)) ogeler.add(oge)
            }
        }
        return if (ogeler.isEmpty()) PrimeSonuc.Hata("Sonuç bulunamadı") else PrimeSonuc.Basarili(ogeler)
    }

    // Başlık detayı: özet ve bölümler
    suspend fun detay(context: Context, kimlik: String): PrimeSonuc<PrimeDetay> {
        if (!PrimeSession.varMi(context)) return PrimeSonuc.OturumBitti

        val adresler = listOf("https://www.primevideo.com/detail/$kimlik")
        val ham = kaziyici.cek(context, adresler, PrimeKaziyici.DETAY_BETIGI)
        if (ham is PrimeKaziyici.Ham.Hata) return PrimeKaziyici.hata(ham)

        val govde = metinListesi((ham as PrimeKaziyici.Ham.Basarili).json).optJSONObject(0)
            ?: return PrimeSonuc.Hata("Detay okunamadı")
        val baslik = govde.optJSONObject("baslik")?.baslikOku()
            ?: return PrimeSonuc.Hata("Başlık bilgisi bulunamadı")

        val bolumler = govde.optJSONArray("bolumler").oku { it.bolumOku() }
        return PrimeSonuc.Basarili(PrimeDetay(baslik, govde.optString("ozet"), emptyList(), bolumler))
    }
}
