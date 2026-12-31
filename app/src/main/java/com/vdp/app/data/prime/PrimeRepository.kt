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

// Prime kataloğu; önce Python, tutmazsa görünmez WebView kazıması
object PrimeRepository {

    private val kaziyici = PrimeKaziyici()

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

    fun kaynakTemizle() = synchronized(kaynakBellek) { kaynakBellek.clear() }

    private sealed interface PySonuc {
        data class Veri(val json: JSONObject?) : PySonuc
        data class Dizi(val json: JSONArray) : PySonuc
        data object Oturum : PySonuc
        data class Hata(val mesaj: String) : PySonuc
    }

    private const val PY_SINIR = 60_000L
    private const val PY_KISA = 25_000L

    private fun metinListesi(metin: String): JSONArray = try {
        JSONArray(metin)
    } catch (_: Exception) {
        JSONArray()
    }

    private fun <T> JSONArray?.oku(donusum: (JSONObject) -> T?): List<T> {
        val dizi = this ?: return emptyList()
        val sonuc = mutableListOf<T>()
        for (i in 0 until dizi.length()) {
            val oge = dizi.optJSONObject(i) ?: continue
            donusum(oge)?.let { sonuc.add(it) }
        }
        return sonuc
    }

    // Python'a her çağrıda giden ortak alanlar
    private fun ortak(context: Context, cerez: String): MutableMap<String, String> = mutableMapOf(
        "cerez" to cerez,
        "ua" to PrimeSession.MASAUSTU_UA,
        "cihaz" to PrimeTercih.cihazKimlik(context)
    )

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

    // Arama: Python, sonra sayfa kazıması
    suspend fun ara(context: Context, terim: String): PrimeSonuc<List<PrimeBaslik>> {
        if (!PrimeSession.varMi(context)) return PrimeSonuc.OturumBitti

        val cerez = PrimeSession.cerez(context) ?: return PrimeSonuc.OturumBitti
        PythonBridge.baslat(context)

        val argumanlar = ortak(context, cerez).apply { put("terim", terim) }
        val py = withTimeoutOrNull(PY_KISA) { pyCagir("ara", argumanlar) }
        if (py is PySonuc.Dizi) {
            val ogeler = py.json.oku { it.baslikOku() }
            if (ogeler.isNotEmpty()) return PrimeSonuc.Basarili(ogeler)
        }
        if (py is PySonuc.Oturum) return PrimeSonuc.OturumBitti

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

    // Detay: Python, sonra kazıma, o da olmazsa boş kabuk
    suspend fun detay(
        context: Context,
        kimlik: String,
        ad: String = "",
        kapak: String = ""
    ): PrimeSonuc<PrimeDetay> {
        if (!PrimeSession.varMi(context)) return PrimeSonuc.OturumBitti

        val cerez = PrimeSession.cerez(context) ?: return PrimeSonuc.OturumBitti
        PythonBridge.baslat(context)

        val argumanlar = ortak(context, cerez).apply { put("kimlik", kimlik) }
        val py = withTimeoutOrNull(PY_KISA) { pyCagir("detay", argumanlar) }

        if (py is PySonuc.Veri) {
            val veri = py.json
            val baslik = veri?.optJSONObject("baslik")?.baslikOku()
            if (veri != null && baslik != null) {
                val bolumler = veri.optJSONArray("bolumler").oku { it.bolumOku() }
                val sezonlar = veri.optJSONArray("sezonlar").oku { it.sezonOku() }
                if (bolumler.isNotEmpty() || sezonlar.isNotEmpty()) {
                    return PrimeSonuc.Basarili(
                        PrimeDetay(baslik, veri.optString("ozet"), sezonlar, bolumler)
                    )
                }
            }
        }
        if (py is PySonuc.Oturum) return PrimeSonuc.OturumBitti

        val ham = kaziyici.cek(
            context,
            listOf("https://www.primevideo.com/detail/$kimlik"),
            PrimeKaziyici.DETAY_BETIGI
        )
        if (ham is PrimeKaziyici.Ham.Basarili) {
            val govde = metinListesi(ham.json).optJSONObject(0)
            val baslik = govde?.optJSONObject("baslik")?.baslikOku()
            if (govde != null && baslik != null) {
                val bolumler = govde.optJSONArray("bolumler").oku { it.bolumOku() }
                if (bolumler.isNotEmpty()) {
                    return PrimeSonuc.Basarili(
                        PrimeDetay(baslik, govde.optString("ozet"), emptyList(), bolumler)
                    )
                }
            }
        }

        return PrimeSonuc.Basarili(
            PrimeDetay(
                baslik = PrimeBaslik(kimlik, ad.ifBlank { kimlik }, kapak, "", ""),
                ozet = "",
                sezonlar = emptyList(),
                bolumler = emptyList()
            )
        )
    }

    // Oynatma kaynağı: önce Python, olmazsa sayfadan yakalama
    suspend fun kaynak(
        context: Context,
        kimlik: String,
        tur: String = "",
        ses: String = "all"
    ): PrimeSonuc<PrimeKaynak> {
        if (kimlik.isBlank()) return PrimeSonuc.Hata("Kimlik boş")
        if (!PrimeSession.varMi(context)) return PrimeSonuc.OturumBitti

        val hd = PrimeTercih.hdDene(context)
        val anahtar = listOf(kimlik, tur, if (hd) "hd" else "sd", ses).joinToString("|")
        kaynakOku(anahtar)?.let { return PrimeSonuc.Basarili(it) }

        val cerez = PrimeSession.cerez(context) ?: return PrimeSonuc.OturumBitti
        PythonBridge.baslat(context)

        val argumanlar = ortak(context, cerez).apply {
            put("kimlik", kimlik)
            put("hd", if (hd) "1" else "0")
            if (tur.isNotBlank()) put("tur", tur)
            if (ses.isNotBlank()) put("ses", ses)
        }

        val py = withTimeoutOrNull(PY_SINIR) { pyCagir("kaynak", argumanlar) }
        if (py is PySonuc.Oturum) return PrimeSonuc.OturumBitti

        var pyHata = "Python yanıt vermedi"

        if (py is PySonuc.Veri) {
            val veri = py.json
            val mpd = veri?.optString("mpd") ?: ""
            if (veri != null && mpd.isNotBlank()) {
                val cozulen = PrimeKaynak(
                    mpd = mpd,
                    lisans = veri.optString("lisans"),
                    pssh = veri.optString("pssh"),
                    sesler = veri.optJSONArray("sesler").oku { it.sesOku() },
                    altyazilar = veri.optJSONArray("altyazilar").oku { it.altyaziOku() }
                )
                kaynakYaz(anahtar, cozulen)
                return PrimeSonuc.Basarili(cozulen)
            }
            pyHata = "MPD adresi yanıtta yok"
        } else if (py is PySonuc.Hata) {
            pyHata = py.mesaj
        }

        // Python tutmadı; sayfanın kendi isteği yakalanır
        val yakalanan = KaynakYakala.al(context, kimlik)
        return when (yakalanan) {
            is PrimeSonuc.Basarili -> {
                kaynakYaz(anahtar, yakalanan.veri)
                yakalanan
            }

            PrimeSonuc.OturumBitti -> PrimeSonuc.OturumBitti
            is PrimeSonuc.Hata -> PrimeSonuc.Hata("$pyHata · yakalama: ${yakalanan.mesaj}")
        }
    }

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
                        val dizi = olay.optJSONArray("veri")
                        if (dizi != null) {
                            islem.resume(PySonuc.Dizi(dizi))
                        } else {
                            islem.resume(PySonuc.Veri(olay.optJSONObject("veri")))
                        }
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
