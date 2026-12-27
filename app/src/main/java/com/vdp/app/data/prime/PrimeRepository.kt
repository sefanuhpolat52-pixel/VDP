package com.vdp.app.data.prime

import android.content.Context
import com.vdp.app.python.PythonBridge
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withTimeoutOrNull
import org.json.JSONArray
import org.json.JSONObject
import kotlin.coroutines.resume

// Prime çağrısının sonucu
sealed interface PrimeSonuc<out T> {
    data class Basarili<T>(val veri: T) : PrimeSonuc<T>
    data object OturumBitti : PrimeSonuc<Nothing>
    data class Hata(val mesaj: String) : PrimeSonuc<Nothing>
}

// Prime kataloğu; sayfalar görünmez WebView ile kazınır
// Oynatma kaynağı Python tarafından çözülür
object PrimeRepository {

    private val kaziyici = PrimeKaziyici()

    // Aynı başlığın kaynağı 10 dakika yeniden kullanılır
    // Böylece oynatıcı ve indirme ayrı ayrı istek atmaz
    private const val KAYNAK_TTL = 10 * 60_000L
    private const val KAYNAK_SINIR = 12
    private val kaynakBellek = LinkedHashMap<String, Pair<Long, PrimeKaynak>>()

    private fun kaynakOku(anahtar: String): PrimeKaynak? = synchronized(kaynakBellek) {
        val kayit = kaynakBellek[anahtar] ?: return null
        if (System.currentTimeMillis() - kayit.first > KAYNAK_TTL) {
            kaynakBellek.remove(anahtar)
            return null
        }
        kayit.second
    }

    private fun kaynakYaz(anahtar: String, kaynak: PrimeKaynak) = synchronized(kaynakBellek) {
        kaynakBellek.remove(anahtar)
        kaynakBellek[anahtar] = System.currentTimeMillis() to kaynak
        while (kaynakBellek.size > KAYNAK_SINIR) {
            val ilk = kaynakBellek.keys.firstOrNull() ?: break
            kaynakBellek.remove(ilk)
        }
    }

    // Önbelleği elle boşaltır
    fun kaynakTemizle() = synchronized(kaynakBellek) { kaynakBellek.clear() }

    // Python çağrısının sonucu
    private sealed interface PySonuc {
        data class Veri(val json: JSONObject?) : PySonuc
        data object Oturum : PySonuc
        data class Hata(val mesaj: String) : PySonuc
    }

    // Python görevi en fazla bu kadar sürer
    private const val PY_SINIR = 45_000L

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

    // Oynatma kaynağı: MPD, lisans adresi, ses ve altyazılar
    // tur: Feature ya da Episode; ses: istenen ses kimliği (all = hepsi)
    suspend fun kaynak(
        context: Context,
        kimlik: String,
        tur: String = "",
        ses: String = "all"
    ): PrimeSonuc<PrimeKaynak> {
        if (kimlik.isBlank()) return PrimeSonuc.Hata("Kimlik boş")
        if (!PrimeSession.varMi(context)) return PrimeSonuc.OturumBitti

        val anahtar = if (ses == "all" || ses.isBlank()) kimlik else "$kimlik|$ses"
        kaynakOku(anahtar)?.let { return PrimeSonuc.Basarili(it) }

        val cerez = PrimeSession.cerez(context) ?: return PrimeSonuc.OturumBitti
        PythonBridge.baslat(context)

        val argumanlar = buildMap {
            put("kimlik", kimlik)
            put("cerez", cerez)
            put("ua", PrimeSession.MASAUSTU_UA)
            if (tur.isNotBlank()) put("tur", tur)
            if (ses.isNotBlank()) put("ses", ses)
        }

        val sonuc = withTimeoutOrNull(PY_SINIR) { pyCagir("kaynak", argumanlar) }
            ?: return PrimeSonuc.Hata("Kaynak isteği zaman aşımına uğradı")

        return when (sonuc) {
            PySonuc.Oturum -> PrimeSonuc.OturumBitti
            is PySonuc.Hata -> PrimeSonuc.Hata(sonuc.mesaj)
            is PySonuc.Veri -> {
                val veri = sonuc.json ?: return PrimeSonuc.Hata("Kaynak boş döndü")
                val mpd = veri.optString("mpd")
                if (mpd.isBlank()) return PrimeSonuc.Hata("MPD adresi yanıtta yok")

                val cozulen = PrimeKaynak(
                    mpd = mpd,
                    lisans = veri.optString("lisans"),
                    pssh = veri.optString("pssh"),
                    sesler = veri.optJSONArray("sesler").oku { it.sesOku() },
                    altyazilar = veri.optJSONArray("altyazilar").oku { it.altyaziOku() }
                )
                kaynakYaz(anahtar, cozulen)
                PrimeSonuc.Basarili(cozulen)
            }
        }
    }

    // Python görevini çalıştırır, ilk sonuç olayında döner
    private suspend fun pyCagir(gorev: String, argumanlar: Map<String, String>): PySonuc =
        suspendCancellableCoroutine { islem ->
            var kimlik: String? = null

            kimlik = PythonBridge.calistir("prime", gorev, argumanlar) { satir ->
                val olay = try {
                    JSONObject(satir)
                } catch (_: Exception) {
                    return@calistir
                }

                when (olay.optString("tur")) {
                    "bitti" -> if (islem.isActive) {
                        islem.resume(PySonuc.Veri(olay.optJSONObject("veri")))
                    }

                    "oturum_bitti" -> if (islem.isActive) islem.resume(PySonuc.Oturum)

                    "hata" -> if (islem.isActive) {
                        islem.resume(PySonuc.Hata(olay.optString("mesaj").ifBlank { "Bilinmeyen hata" }))
                    }

                    else -> Unit
                }
            }

            islem.invokeOnCancellation { kimlik?.let { PythonBridge.iptal(it) } }
        }
}
