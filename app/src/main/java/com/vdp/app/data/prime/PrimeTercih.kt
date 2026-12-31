package com.vdp.app.data.prime

import android.content.Context
import java.security.SecureRandom

// Prime hattının kalıcı tercihleri
// Cihaz kimliği bir kez üretilir ve saklanır; her istekte aynı kimlik gider
// Aksi hâlde manifest bir cihazdan, lisans başkasından istenir ve Amazon reddeder
object PrimeTercih {

    private const val DOSYA = "prime_tercih"
    private const val CIHAZ = "cihaz_kimlik"
    private const val HD = "hd_dene"

    private val kilit = Any()

    private fun p(context: Context) =
        context.applicationContext.getSharedPreferences(DOSYA, Context.MODE_PRIVATE)

    // 56 haneli onaltılık cihaz kimliği; yoksa üretilip yazılır
    fun cihazKimlik(context: Context): String = synchronized(kilit) {
        val depo = p(context)
        val kayitli = depo.getString(CIHAZ, null)
        if (!kayitli.isNullOrBlank() && kayitli.length >= 40) return kayitli

        val rastgele = SecureRandom()
        val harfler = "0123456789abcdef"
        val uretilen = buildString(56) {
            repeat(56) { append(harfler[rastgele.nextInt(16)]) }
        }
        depo.edit().putString(CIHAZ, uretilen).apply()
        uretilen
    }

    // HD denenir mi; yazılımsal CDM'e Amazon HD lisansı vermiyor, varsayılan SD
    fun hdDene(context: Context): Boolean = p(context).getBoolean(HD, false)

    fun hdDeneYaz(context: Context, deger: Boolean) {
        p(context).edit().putBoolean(HD, deger).apply()
    }

    // Oturum sıfırlanınca cihaz kimliği de yenilenir
    fun sifirla(context: Context) {
        p(context).edit().remove(CIHAZ).apply()
    }
}
