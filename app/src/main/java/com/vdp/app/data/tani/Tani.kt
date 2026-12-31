package com.vdp.app.data.tani

import android.content.Context
import android.media.MediaDrm
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.MimeTypes
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import com.chaquo.python.Python
import com.vdp.app.data.db.VdpDb
import com.vdp.app.data.prime.PrimeIndirmeDeposu
import com.vdp.app.data.prime.PrimeKaynak
import com.vdp.app.data.prime.PrimeRepository
import com.vdp.app.data.prime.PrimeSession
import com.vdp.app.data.prime.PrimeSonuc
import com.vdp.app.python.PythonBridge
import com.vdp.app.util.Cdm
import com.vdp.app.util.Ffmpeg
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import org.json.JSONObject
import kotlin.coroutines.resume

// Adım durumu
enum class TaniDurum { Bekliyor, Calisiyor, Gecti, Uyari, Kaldi }

// Adım sonucu
data class TaniSonuc(
    val durum: TaniDurum,
    val mesaj: String,
    val ayrinti: String = ""
)

// Tanılama adımı
data class TaniAdimi(
    val kimlik: String,
    val ad: String,
    val aciklama: String
)

// Aşamalı kendi kendini test; hata olursa kaynağına kadar yazar
object Tani {

    // Zincirde kullanılacak örnek başlık
    @Volatile
    private var ornek: String? = null

    // Kaynak adımında çözülen veri; sonraki adımlar yeniden istemez
    @Volatile
    private var sonKaynak: PrimeKaynak? = null

    // Lisans adımında çıkan anahtarlar
    @Volatile
    private var anahtarlar: List<String> = emptyList()

    val adimlar = listOf(
        TaniAdimi("python", "Python ortamı", "Gömülü Python ve betik modülü yüklenir"),
        TaniAdimi("cdm", "Widevine cihazı", "Cihazın DRM desteği ve güvenlik düzeyi"),
        TaniAdimi("oturum", "Oturum çerezi", "Kayıtlı Prime oturumu denetlenir"),
        TaniAdimi("katalog", "Katalog", "Ana sayfa rafları çekilir"),
        TaniAdimi("detay", "Detay", "Örnek başlığın detayı çekilir"),
        TaniAdimi("kaynak", "Kaynak", "MPD, lisans ve altyazı çözülür"),
        TaniAdimi("lisans", "Lisans", "Widevine anahtarları çıkarılır"),
        TaniAdimi("araclar", "Araçlar", "ffmpeg ve cihaz sertifikası hazırlanır"),
        TaniAdimi("depo", "İndirme deposu", "Önbellek ve veritabanı açılır"),
        TaniAdimi("oynatma", "Oynatma", "Kaynak oynatıcıya verilir, hazır olması beklenir")
    )

    suspend fun calistir(context: Context, kimlik: String): TaniSonuc = when (kimlik) {
        "python" -> python(context)
        "cdm" -> cdm(context)
        "oturum" -> oturum(context)
        "katalog" -> katalog(context)
        "detay" -> detay(context)
        "kaynak" -> kaynak(context)
        "lisans" -> lisans(context)
        "araclar" -> araclar(context)
        "depo" -> depo(context)
        "oynatma" -> oynatma(context)
        else -> TaniSonuc(TaniDurum.Kaldi, "Bilinmeyen adım")
    }

    private suspend fun python(context: Context): TaniSonuc = withContext(Dispatchers.IO) {
        try {
            PythonBridge.baslat(context)
            if (!Python.isStarted()) {
                return@withContext TaniSonuc(TaniDurum.Kaldi, "Python başlatılamadı")
            }
            Python.getInstance().getModule("prime")
            TaniSonuc(TaniDurum.Gecti, "Python hazır, prime modülü yüklendi")
        } catch (hata: Exception) {
            TaniSonuc(
                TaniDurum.Kaldi,
                "Python başlatma hatası",
                "${hata.javaClass.simpleName}: ${hata.message}"
            )
        }
    }

    private fun cdm(context: Context): TaniSonuc {
        return try {
            val destek = MediaDrm.isCryptoSchemeSupported(C.WIDEVINE_UUID)
            if (!destek) {
                return TaniSonuc(TaniDurum.Kaldi, "Cihazda Widevine yok")
            }
            val drm = MediaDrm(C.WIDEVINE_UUID)
            val duzey = try {
                drm.getPropertyString("securityLevel")
            } catch (_: Exception) {
                "bilinmiyor"
            }
            val surum = try {
                drm.getPropertyString("version")
            } catch (_: Exception) {
                "bilinmiyor"
            }
            drm.release()

            val mesaj = "Widevine hazır (düzey $duzey, sürüm $surum)"
            if (duzey == "L3") {
                TaniSonuc(TaniDurum.Uyari, mesaj, "L3 yazılımsal çözüm; 1080p sınırı olabilir")
            } else {
                TaniSonuc(TaniDurum.Gecti, mesaj)
            }
        } catch (hata: Exception) {
            TaniSonuc(TaniDurum.Kaldi, "MediaDrm açılamadı", "${hata.javaClass.simpleName}: ${hata.message}")
        }
    }

    private fun oturum(context: Context): TaniSonuc {
        val cerez = PrimeSession.cerez(context)
        if (cerez.isNullOrBlank()) {
            return TaniSonuc(TaniDurum.Kaldi, "Kayıtlı çerez yok", "Prime sekmesinden giriş yap")
        }
        val harita = PrimeSession.coz(cerez)
        val jeton = harita["session-token"]
        val ana = harita["at-main"]
        val profil = harita["av-profile"]
        val ayrinti = "session-token ${jeton?.length ?: 0} karakter, " +
            "at-main ${ana?.length ?: 0} karakter, profil ${if (profil.isNullOrBlank()) "yok" else "var"}"

        return if (PrimeSession.girisVarMi(cerez)) {
            TaniSonuc(TaniDurum.Gecti, "Oturum çerezi geçerli", ayrinti)
        } else {
            TaniSonuc(TaniDurum.Kaldi, "Anonim çerez var, oturum yok", ayrinti)
        }
    }

    private suspend fun katalog(context: Context): TaniSonuc {
        return when (val sonuc = PrimeRepository.anaRaflar(context)) {
            is PrimeSonuc.Basarili -> {
                val ilk = sonuc.veri.firstOrNull()?.ogeler?.firstOrNull()
                if (ilk?.kimlik != ornek) {
                    ornek = ilk?.kimlik
                    sonKaynak = null
                    anahtarlar = emptyList()
                }
                TaniSonuc(
                    TaniDurum.Gecti,
                    "${sonuc.veri.size} raf, ${sonuc.veri.sumOf { it.ogeler.size }} başlık",
                    "Örnek: ${ilk?.ad ?: "yok"}"
                )
            }

            is PrimeSonuc.Hata -> TaniSonuc(TaniDurum.Kaldi, "Katalog alınamadı", sonuc.mesaj)
            PrimeSonuc.OturumBitti -> TaniSonuc(TaniDurum.Kaldi, "Oturum düştü", "Katalog isteği giriş duvarına düştü")
        }
    }

    private suspend fun detay(context: Context): TaniSonuc {
        val kimlik = ornek ?: return TaniSonuc(TaniDurum.Kaldi, "Örnek başlık yok", "Önce katalog adımı geçmeli")

        return when (val sonuc = PrimeRepository.detay(context, kimlik)) {
            is PrimeSonuc.Basarili -> TaniSonuc(
                TaniDurum.Gecti,
                "Detay okundu: ${sonuc.veri.baslik.ad}",
                "${sonuc.veri.bolumler.size} bölüm bulundu"
            )

            is PrimeSonuc.Hata -> TaniSonuc(TaniDurum.Kaldi, "Detay alınamadı", sonuc.mesaj)
            PrimeSonuc.OturumBitti -> TaniSonuc(TaniDurum.Kaldi, "Oturum düştü", "Detay isteği giriş duvarına düştü")
        }
    }

    private suspend fun kaynak(context: Context): TaniSonuc {
        val kimlik = ornek ?: return TaniSonuc(TaniDurum.Kaldi, "Örnek başlık yok", "Önce katalog adımı geçmeli")

        return when (val sonuc = PrimeRepository.kaynak(context, kimlik)) {
            is PrimeSonuc.Basarili -> {
                sonKaynak = sonuc.veri
                anahtarlar = emptyList()
                val veri = sonuc.veri
                val eksik = when {
                    veri.lisans.isBlank() -> "lisans adresi yok"
                    veri.pssh.isBlank() -> "pssh manifestten okunamadı"
                    else -> ""
                }
                if (eksik.isNotEmpty()) {
                    TaniSonuc(
                        TaniDurum.Uyari,
                        "Kaynak kısmi: $eksik",
                        "mpd ${veri.mpd.length} karakter, ses ${veri.sesler.size}, altyazı ${veri.altyazilar.size}"
                    )
                } else {
                    TaniSonuc(
                        TaniDurum.Gecti,
                        "Kaynak çözüldü",
                        "mpd ${veri.mpd.length} karakter, lisans var, pssh var, " +
                            "ses ${veri.sesler.size}, altyazı ${veri.altyazilar.size}"
                    )
                }
            }

            is PrimeSonuc.Hata -> TaniSonuc(TaniDurum.Kaldi, "Kaynak alınamadı", sonuc.mesaj)
            PrimeSonuc.OturumBitti -> TaniSonuc(TaniDurum.Kaldi, "Oturum düştü", "Kaynak isteği giriş duvarına düştü")
        }
    }

    // Python çağrısının sonucu
    private sealed interface Py {
        data class Veri(val json: JSONObject) : Py
        data class Hata(val mesaj: String) : Py
    }

    private suspend fun pyCagir(gorev: String, argumanlar: Map<String, String>): Py =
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
                        islem.resume(Py.Veri(olay.optJSONObject("veri") ?: JSONObject()))
                    }

                    "hata" -> if (islem.isActive) {
                        islem.resume(Py.Hata(olay.optString("mesaj").ifBlank { "Bilinmeyen hata" }))
                    }

                    "oturum_bitti" -> if (islem.isActive) islem.resume(Py.Hata("Oturum düştü"))

                    else -> Unit
                }
            }

            islem.invokeOnCancellation { kimlik?.let { PythonBridge.iptal(it) } }
        }

    private suspend fun lisans(context: Context): TaniSonuc {
        val veri = sonKaynak
            ?: return TaniSonuc(TaniDurum.Kaldi, "Kaynak yok", "Önce kaynak adımı geçmeli")
        if (veri.pssh.isBlank()) {
            return TaniSonuc(TaniDurum.Kaldi, "PSSH yok", "Lisans isteği kurulamaz, kaynak adımını tekrar çalıştır")
        }
        if (veri.lisans.isBlank()) {
            return TaniSonuc(TaniDurum.Kaldi, "Lisans adresi yok", "Kaynak adımı eksik döndü")
        }

        val cdmYolu = try {
            Cdm.yol(context)
        } catch (hata: Exception) {
            return TaniSonuc(
                TaniDurum.Kaldi,
                "Cihaz sertifikası çıkarılamadı",
                "${hata.javaClass.simpleName}: ${hata.message}"
            )
        }

        val cerez = PrimeSession.cerez(context)
            ?: return TaniSonuc(TaniDurum.Kaldi, "Çerez yok")

        val sonuc = withTimeoutOrNull(40_000) {
            pyCagir(
                "lisans",
                mapOf(
                    "pssh" to veri.pssh,
                    "lisans" to veri.lisans,
                    "cdm" to cdmYolu,
                    "cerez" to cerez,
                    "ua" to PrimeSession.MASAUSTU_UA
                )
            )
        } ?: return TaniSonuc(TaniDurum.Kaldi, "Lisans zaman aşımı", "40 saniyede yanıt yok")

        return when (sonuc) {
            is Py.Hata -> TaniSonuc(TaniDurum.Kaldi, "Lisans alınamadı", sonuc.mesaj)
            is Py.Veri -> {
                val dizi = sonuc.json.optJSONArray("anahtarlar")
                val bulunan = mutableListOf<String>()
                if (dizi != null) {
                    for (i in 0 until dizi.length()) {
                        val oge = dizi.optJSONObject(i) ?: continue
                        val anahtar = oge.optString("anahtar")
                        if (anahtar.isNotBlank()) bulunan.add(anahtar)
                    }
                }
                anahtarlar = bulunan
                if (bulunan.isEmpty()) {
                    TaniSonuc(TaniDurum.Kaldi, "Anahtar dönmedi")
                } else {
                    TaniSonuc(TaniDurum.Gecti, "${bulunan.size} anahtar çıkarıldı", "KID ve anahtarlar bellekte")
                }
            }
        }
    }

    private fun araclar(context: Context): TaniSonuc {
        val cdmVar = Cdm.varMi(context)
        val ffmpegVar = Ffmpeg.varMi(context)

        val paketliCdm = try {
            context.assets.list("cdm")?.toList() ?: emptyList()
        } catch (_: Exception) {
            emptyList()
        }
        val paketliBin = try {
            context.assets.list("bin")?.toList() ?: emptyList()
        } catch (_: Exception) {
            emptyList()
        }

        val ayrinti = "assets/cdm=${paketliCdm.joinToString(",").ifBlank { "yok" }} · " +
            "assets/bin=${paketliBin.joinToString(",").ifBlank { "yok" }} · " +
            "cdm hata=${Cdm.sonHata ?: "-"} · ffmpeg hata=${Ffmpeg.sonHata ?: "-"}"

        return when {
            cdmVar && ffmpegVar -> TaniSonuc(
                TaniDurum.Gecti,
                "Araçlar hazır",
                "ffmpeg ${Ffmpeg.dosya(context).length()} bayt, cdm ${Cdm.dosya(context).length()} bayt"
            )

            else -> TaniSonuc(TaniDurum.Kaldi, "Araçlar hazırlanamadı", ayrinti)
        }
    }

    private suspend fun depo(context: Context): TaniSonuc = withContext(Dispatchers.IO) {
        try {
            PrimeIndirmeDeposu.hazirla(context)
            if (PrimeIndirmeDeposu.yonetici == null) {
                return@withContext TaniSonuc(TaniDurum.Kaldi, "İndirme yöneticisi açılamadı")
            }
            if (PrimeIndirmeDeposu.onbellek() == null) {
                return@withContext TaniSonuc(TaniDurum.Kaldi, "Önbellek açılamadı")
            }
            val sayi = VdpDb.al(context).indirmeDao().sayi()
            TaniSonuc(TaniDurum.Gecti, "Depo ve veritabanı açık", "Kayıtlı indirme: $sayi")
        } catch (hata: Exception) {
            TaniSonuc(TaniDurum.Kaldi, "Depo açılamadı", "${hata.javaClass.simpleName}: ${hata.message}")
        }
    }

    private suspend fun oynatma(context: Context): TaniSonuc {
        if (ornek == null) {
            return TaniSonuc(TaniDurum.Kaldi, "Örnek başlık yok", "Önce katalog adımı geçmeli")
        }

        val veri = sonKaynak
            ?: return TaniSonuc(TaniDurum.Kaldi, "Kaynak yok", "Önce kaynak adımı geçmeli")

        if (veri.lisans.isBlank()) {
            return TaniSonuc(TaniDurum.Kaldi, "Lisans adresi yok", "DRM çözülemez, kaynak adımını tekrar çalıştır")
        }

        return withContext(Dispatchers.Main) {
            val oge = MediaItem.Builder()
                .setUri(veri.mpd)
                .setMimeType(MimeTypes.APPLICATION_MPD)
                .setDrmConfiguration(
                    MediaItem.DrmConfiguration.Builder(C.WIDEVINE_UUID)
                        .setLicenseUri(veri.lisans)
                        .setLicenseRequestHeaders(PrimeIndirmeDeposu.basliklar(context))
                        .setMultiSession(false)
                        .build()
                )
                .build()

            val oynatici = ExoPlayer.Builder(context)
                .setMediaSourceFactory(DefaultMediaSourceFactory(PrimeIndirmeDeposu.httpFabrika(context)))
                .build()

            val hazir = CompletableDeferred<TaniSonuc>()
            oynatici.addListener(object : Player.Listener {
                override fun onPlaybackStateChanged(durum: Int) {
                    if (durum == Player.STATE_READY && !hazir.isCompleted) {
                        val konum = oynatici.currentPosition
                        hazir.complete(TaniSonuc(TaniDurum.Gecti, "Oynatma hazır", "Konum $konum ms"))
                    }
                }

                override fun onPlayerError(kusur: PlaybackException) {
                    if (!hazir.isCompleted) {
                        hazir.complete(
                            TaniSonuc(TaniDurum.Kaldi, "Oynatıcı hatası: ${kusur.errorCodeName}", kusur.message ?: "")
                        )
                    }
                }
            })

            oynatici.setMediaItem(oge)
            oynatici.prepare()
            oynatici.playWhenReady = true

            val sonuc = withTimeoutOrNull(25_000) { hazir.await() }
                ?: TaniSonuc(TaniDurum.Kaldi, "Oynatma zaman aşımı", "25 saniyede hazır olmadı")

            oynatici.release()
            sonuc
        }
    }
}
