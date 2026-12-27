package com.vdp.app.data.indirme

import android.content.Context
import androidx.media3.common.Player
import com.vdp.app.data.db.Indirme

// Oynatıcıya bağlanır; konumu ve geçmişi kendiliğinden yazar
class OynatmaKayitTutucu(
    private val context: Context,
    private val kayit: Indirme
) : Player.Listener {

    private var sonKonum = 0L

    // Oynatıcı hazır olunca kaldığı yerden sürer
    fun basla(player: Player) {
        val konum = OynatmaBaglantisi.baslangic(context, kayit)
        if (konum > 0) player.seekTo(konum)
        player.addListener(this)
    }

    override fun onPlaybackStateChanged(durum: Int) {
        if (durum == Player.STATE_READY) {
            sonKonum = playerKonum()
        }
    }

    override fun onIsPlayingChanged(oynatiliyor: Boolean) {
        if (!oynatiliyor) yaz()
    }

    // Konumu kaydeder
    fun yaz() {
        val konum = playerKonum()
        if (konum <= 0) return
        val toplam = toplam()
        OynatmaBaglantisi.kaydet(context, kayit, konum, toplam)
    }

    // Geçmişe düşer
    suspend fun gecmise() {
        val konum = playerKonum()
        if (konum <= 0) return
        OynatmaGecmisi.kaydet(context, kayit.baslik, kayit.kimlik, konum / 1000, toplam() / 1000)
    }

    fun birak(player: Player) {
        yaz()
        player.removeListener(this)
    }

    private var oynatici: Player? = null

    fun baglan(player: Player) {
        oynatici = player
    }

    private fun playerKonum(): Long = oynatici?.currentPosition ?: sonKonum

    private fun toplam(): Long {
        val sure = oynatici?.duration ?: 0L
        return if (sure > 0) sure else 0L
    }
}
