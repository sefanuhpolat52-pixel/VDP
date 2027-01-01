package com.vdp.app.data.prime

import android.content.Context
import android.webkit.CookieManager
import com.vdp.app.data.prefs.GuvenliTercihler

// Prime oturum çerezleri şifreli olarak saklanır
object PrimeSession {

    // Sabit masaüstü tarayıcı kimliği
    const val MASAUSTU_UA =
        "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 " +
            " (KHTML, like Gecko) Chrome/138.0.0.0 Safari/537.36"

    // Onay anahtarı; şema değişince sürüm artırılır
    private const val ONAY = "prime_v3"

    // Çerezlerin toplandığı ve yazıldığı adresler
    // Kimlik çerezleri amazon tarafında da durur, ikisi birlikte toplanır
    private val ADRESLER = listOf(
        "https://www.primevideo.com",
        "https://primevideo.com",
        "https://atv-ps.primevideo.com",
        "https://atv-ps-eu.primevideo.com",
        "https://www.amazon.com.tr",
        "https://www.amazon.com"
    )

    // Kimlik belirten çerez adları; hepsi tek tek aranır
    private val KIMLIK_CEREZLERI = listOf(
        "at-main", "at-main-av", "sess-at-main-av", "x-main-av", "session-token"
    )

    fun cerez(context: Context): String? = GuvenliTercihler.cerez(context, "prime")

    // Çerez metnini haritaya çevirir
    fun coz(metin: String): Map<String, String> {
        val harita = LinkedHashMap<String, String>()
        metin.split(";").forEach { parca ->
            val temiz = parca.trim()
            val ayrac = temiz.indexOf('=')
            if (ayrac > 0) {
                val anahtar = temiz.substring(0, ayrac).trim()
                if (anahtar.isNotEmpty()) harita[anahtar] = temiz.substring(ayrac + 1).trim()
            }
        }
        return harita
    }

    // Giriş izlenimi verir; kapı değil, yalnızca bilgi
    fun girisVarMi(metin: String?): Boolean {
        if (metin.isNullOrBlank()) return false
        val harita = coz(metin)

        if (!harita["av-profile"].isNullOrBlank()) return true

        val jeton = harita["session-token"]
        if (jeton.isNullOrBlank() || jeton.length <= 40) return false

        // Kimlik çerezlerinden biri varsa oturum tamdır
        return KIMLIK_CEREZLERI.any { !harita[it].isNullOrBlank() }
    }

    fun varMi(context: Context): Boolean = girisVarMi(cerez(context))

    // Oturum katalogla doğrulandı mı
    fun onayli(context: Context): Boolean = GuvenliTercihler.oturumOnayli(context, ONAY)

    fun onayla(context: Context) = GuvenliTercihler.oturumOnayla(context, ONAY)

    fun onaySil(context: Context) = GuvenliTercihler.oturumOnaySil(context, ONAY)

    // Tarayıcı kavanozundaki bütün çerezleri toplar
    fun topla(context: Context): Map<String, String> {
        val yonetici = CookieManager.getInstance()
        val harita = LinkedHashMap<String, String>()

        ADRESLER.forEach { adres ->
            yonetici.getCookie(adres)?.split(";")?.forEach { parca ->
                val temiz = parca.trim()
                val ayrac = temiz.indexOf('=')
                if (ayrac > 0) {
                    val anahtar = temiz.substring(0, ayrac).trim()
                    if (anahtar.isNotEmpty()) harita[anahtar] = temiz.substring(ayrac + 1).trim()
                }
            }
        }
        return harita
    }

    // Çerezleri "ad=deger; ad=deger" biçiminde saklar
    fun kaydet(context: Context, harita: Map<String, String>) {
        if (harita.isEmpty()) return
        val metin = harita.entries.joinToString("; ") { "${it.key}=${it.value}" }
        GuvenliTercihler.cerezYaz(context, "prime", metin)
    }

    // Saklanan çerezleri tarayıcı kavanozuna geri yazar
    fun kavanozaYaz(context: Context) {
        val cerez = cerez(context) ?: return
        val yonetici = CookieManager.getInstance()
        yonetici.setAcceptCookie(true)

        val harita = coz(cerez)
        ADRESLER.forEach { adres ->
            harita.forEach { (ad, deger) ->
                yonetici.setCookie(adres, "$ad=$deger")
            }
        }
        yonetici.flush()
    }

    // Sadece kaydı ve onayı siler, tarayıcı çerezlerine dokunmaz
    fun kaydiSil(context: Context) {
        GuvenliTercihler.cerezSil(context, "prime")
        onaySil(context)
    }

    // Kaydı ve tarayıcı çerezlerini birlikte siler
    fun temizle(context: Context) {
        val eski = cerez(context)
        kaydiSil(context)

        val yonetici = CookieManager.getInstance()
        if (!eski.isNullOrBlank()) {
            val adlar = coz(eski).keys.toList()
            ADRESLER.forEach { adres ->
                adlar.forEach { ad ->
                    yonetici.setCookie(adres, "$ad=; Max-Age=0; Path=/")
                }
            }
        }
        yonetici.flush()
        PrimeTercih.sifirla(context)
    }
}
