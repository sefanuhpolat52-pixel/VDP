package com.vdp.app.data.prime

import android.content.Context
import android.webkit.CookieManager
import com.vdp.app.data.prefs.GuvenliTercihler

// Prime oturum çerezleri şifreli olarak saklanır
object PrimeSession {

    // Sabit masaüstü tarayıcı kimliği
    const val MASAUSTU_UA =
        "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 " +
            "(KHTML, like Gecko) Chrome/126.0.0.0 Safari/537.36"

    // Çerezlerin toplandığı ve yazıldığı adresler
    private val ADRESLER = listOf(
        "https://www.primevideo.com",
        "https://primevideo.com",
        "https://www.amazon.com",
        "https://atv-ps.primevideo.com"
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

    // Gerçek oturum çerezi var mı
    // Anonim ziyaretçide de at-main bulunur; bu yüzden session-token ya da profil çerezi aranır
    fun girisVarMi(metin: String?): Boolean {
        if (metin.isNullOrBlank()) return false
        val harita = coz(metin)

        val jeton = harita["session-token"]
        if (!jeton.isNullOrBlank() && jeton.length > 20) return true

        val ana = harita["at-main"]
        val profil = harita["av-profile"]
        if (!ana.isNullOrBlank() && ana.length > 20 && !profil.isNullOrBlank()) return true

        return false
    }

    fun varMi(context: Context): Boolean = girisVarMi(cerez(context))

    // Oturum katalogla doğrulandı mı
    fun onayli(context: Context): Boolean = GuvenliTercihler.oturumOnayli(context, "prime")

    fun onayla(context: Context) = GuvenliTercihler.oturumOnayla(context, "prime")

    fun onaySil(context: Context) = GuvenliTercihler.oturumOnaySil(context, "prime")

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

    // Sadece kayıtlı kaydı siler, tarayıcı çerezlerine dokunmaz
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
    }
}
