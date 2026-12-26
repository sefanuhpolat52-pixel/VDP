package com.vdp.app.data.prime

import android.content.Context
import com.vdp.app.data.prefs.GuvenliTercihler

// Prime oturum çerezleri şifreli olarak saklanır
object PrimeSession {

    // Sabit masaüstü tarayıcı kimliği
    const val MASAUSTU_UA =
        "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 " +
            "(KHTML, like Gecko) Chrome/126.0.0.0 Safari/537.36"

    fun cerez(context: Context): String? = GuvenliTercihler.cerez(context, "prime")

    fun varMi(context: Context): Boolean = !cerez(context).isNullOrBlank()

    // Çerezleri "ad=deger; ad=deger" biçiminde yazar
    fun kaydet(context: Context, harita: Map<String, String>) {
        if (harita.isEmpty()) return
        val metin = harita.entries.joinToString("; ") { "${it.key}=${it.value}" }
        GuvenliTercihler.cerezYaz(context, "prime", metin)
    }

    fun temizle(context: Context) {
        GuvenliTercihler.cerezSil(context, "prime")
    }
}
