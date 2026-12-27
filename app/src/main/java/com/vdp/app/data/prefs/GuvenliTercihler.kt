package com.vdp.app.data.prefs

import android.content.Context
import android.content.SharedPreferences
import androidx.security.crypto.EncryptedSharedPreferences
import androidx.security.crypto.MasterKey

// Çerezler ve CDM yolu şifreli saklanır
object GuvenliTercihler {

    private const val DOSYA = "vdp_guvenli"

    private fun depo(context: Context): SharedPreferences {
        val anahtar = MasterKey.Builder(context)
            .setKeyScheme(MasterKey.KeyScheme.AES256_GCM)
            .build()

        return EncryptedSharedPreferences.create(
            context,
            DOSYA,
            anahtar,
            EncryptedSharedPreferences.PrefKeyEncryptionScheme.AES256_SIV,
            EncryptedSharedPreferences.PrefValueEncryptionScheme.AES256_GCM
        )
    }

    fun cerezYaz(context: Context, platform: String, cerez: String) {
        depo(context).edit().putString("cerez_$platform", cerez).apply()
    }

    fun cerez(context: Context, platform: String): String? {
        return depo(context).getString("cerez_$platform", null)
    }

    fun cerezSil(context: Context, platform: String) {
        depo(context).edit().remove("cerez_$platform").apply()
    }

    fun tumCerezleriSil(context: Context) {
        val d = depo(context)
        d.edit().apply {
            d.all.keys.filter { it.startsWith("cerez_") }.forEach { remove(it) }
        }.apply()
    }

    // Oturumun katalogla doğrulandığı bilgisi
    fun oturumOnayla(context: Context, platform: String) {
        depo(context).edit().putBoolean("onay_$platform", true).apply()
    }

    fun oturumOnayli(context: Context, platform: String): Boolean {
        return depo(context).getBoolean("onay_$platform", false)
    }

    fun oturumOnaySil(context: Context, platform: String) {
        depo(context).edit().remove("onay_$platform").apply()
    }

    fun cdmYoluYaz(context: Context, yol: String) {
        depo(context).edit().putString("cdm_yolu", yol).apply()
    }

    fun cdmYolu(context: Context): String? {
        return depo(context).getString("cdm_yolu", null)
    }
}
