package com.vdp.app.data.prefs

import android.content.Context
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow

// Kullanıcı ayarları; tek yerden okunur ve yazılır
object AyarlarDeposu {

    private const val DOSYA = "vdp_ayarlar"

    const val KALITE = "kalite"
    const val VARSAYILAN_SES = "varsayilan_ses"
    const val ALTYAZI = "altyazi_davranisi"
    const val KLASOR = "indirme_klasoru"
    const val SABLON = "dosya_adi_sablonu"
    const val MOBIL_VERI = "mobil_veri"
    const val ESZAMANLI = "eszamanli_segment"
    const val HATA_AYIKLAMA = "hata_ayiklama"

    const val ALTYAZI_TURKCE = "turkce"
    const val ALTYAZI_KAPALI = "kapali"
    const val ALTYAZI_HIC = "hic"

    private val surum = MutableStateFlow(0L)

    // Ayar değişince ekranlar yeniden okur
    val degisim: StateFlow<Long> = surum

    private fun p(context: Context) =
        context.applicationContext.getSharedPreferences(DOSYA, Context.MODE_PRIVATE)

    private fun yaz(context: Context, anahtar: String, deger: Any) {
        val duzenleyici = p(context).edit()
        when (deger) {
            is Int -> duzenleyici.putInt(anahtar, deger)
            is Boolean -> duzenleyici.putBoolean(anahtar, deger)
            is String -> duzenleyici.putString(anahtar, deger)
        }
        duzenleyici.apply()
        surum.value = surum.value + 1
    }

    // Varsayılan kalite yüksekliği
    fun kalite(context: Context): Int = p(context).getInt(KALITE, 1080)

    fun kaliteAyarla(context: Context, deger: Int) = yaz(context, KALITE, deger)

    // Varsayılan ses dili
    fun varsayilanSes(context: Context): String = p(context).getString(VARSAYILAN_SES, "tr") ?: "tr"

    fun varsayilanSesAyarla(context: Context, deger: String) = yaz(context, VARSAYILAN_SES, deger)

    // Altyazı davranışı: turkce / kapali / hic
    fun altyazi(context: Context): String = p(context).getString(ALTYAZI, ALTYAZI_TURKCE) ?: ALTYAZI_TURKCE

    fun altyaziAyarla(context: Context, deger: String) = yaz(context, ALTYAZI, deger)

    // Dosya adı şablonu
    fun sablon(context: Context): String =
        p(context).getString(SABLON, "<Başlık> - S<Sezon>E<Bölüm> - <Kalite>") ?: "<Başlık> - S<Sezon>E<Bölüm> - <Kalite>"

    fun sablonAyarla(context: Context, deger: String) = yaz(context, SABLON, deger)

    // Mobil veride indirme izni
    fun mobilVeri(context: Context): Boolean = p(context).getBoolean(MOBIL_VERI, false)

    fun mobilVeriAyarla(context: Context, deger: Boolean) = yaz(context, MOBIL_VERI, deger)

    // Eşzamanlı segment sayısı
    fun eszamanli(context: Context): Int = p(context).getInt(ESZAMANLI, 5).coerceIn(1, 8)

    fun eszamanliAyarla(context: Context, deger: Int) = yaz(context, ESZAMANLI, deger.coerceIn(1, 8))

    // Hata ayıklama modu
    fun hataAyiklama(context: Context): Boolean = p(context).getBoolean(HATA_AYIKLAMA, false)

    fun hataAyiklamaAyarla(context: Context, deger: Boolean) = yaz(context, HATA_AYIKLAMA, deger)
}
