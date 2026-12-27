package com.vdp.app.data.indirme

import android.content.Context
import com.vdp.app.data.prefs.AyarlarDeposu
import com.vdp.app.data.prime.PrimeBolum
import com.vdp.app.data.prime.PrimeRepository
import com.vdp.app.data.prime.PrimeSonuc
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

// Bir sezonun bütün bölümlerini sırayla kuyruğa ekler
object SezonIndirme {

    suspend fun ekle(
        context: Context,
        diziAdi: String,
        bolumler: List<PrimeBolum>,
        yukseklik: Int,
        sesler: String,
        altyazilar: String,
        ilerleme: (Int, Int) -> Unit = { _, _ -> }
    ): Int = withContext(Dispatchers.IO) {
        var eklenen = 0
        for ((sira, bolum) in bolumler.withIndex()) {
            val kaynak = PrimeRepository.kaynak(context, bolum.kimlik)
            if (kaynak !is PrimeSonuc.Basarili) continue

            val ad = "%s S%02dE%02d - %s".format(diziAdi, bolum.sezon, bolum.no, bolum.ad)
            IndirmeMotoru.ekle(
                context,
                IndirmeIstegi(
                    kimlik = bolum.kimlik,
                    baslik = ad,
                    sezon = bolum.sezon,
                    bolum = bolum.no,
                    mpd = kaynak.veri.mpd,
                    lisans = kaynak.veri.lisans,
                    pssh = kaynak.veri.pssh,
                    yukseklik = if (yukseklik > 0) yukseklik else AyarlarDeposu.kalite(context),
                    sesler = sesler,
                    altyazilar = altyazilar
                )
            )
            eklenen++
            ilerleme(sira + 1, bolumler.size)
        }
        eklenen
    }
}
