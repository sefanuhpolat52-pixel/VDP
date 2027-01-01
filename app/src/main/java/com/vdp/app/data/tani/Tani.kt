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
import com.vdp.app.data.prime.PrimeTercih
import com.vdp.app.python.PythonBridge
import com.vdp.app.util.Cdm
import com.vdp.app.util.Ffmpeg
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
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
        TaniAdimi("cdm", "Cihaz DRM", "Cihazın Widevine desteği ve güvenlik düzeyi"),
        TaniAdimi("cdmsaglik", "Sertifika sağlığı", "Sertifika Widevine test sunucusunda yoklanır"),
        TaniAdimi("oturum", "Oturum çerezi", "Kayıtlı Prime oturumu denetlenir"),
        TaniAdimi("katalog", "Katalog", "Ana sayfa rafları çekilir"),
        TaniAdimi("detay", "Detay", "Örnek başlığın detayı ve bölümleri çekilir"),
        TaniAdimi("kaynak", "Kaynak", "MPD, PSSH ve altyazılar çözülür"),
        TaniAdimi("hd", "HD kaynak", "Manifestte 720p ve üstü var mı"),
        TaniAdimi("lisans", "Lisans", "Widevine anahtarları çıkarılır"),
        TaniAdimi("araclar", "Araçlar", "ffmpeg ve cihaz sertifikası hazırlanır"),
        TaniAdimi("depo", "İndirme deposu", "Önbellek ve veritabanı açılır"),
        TaniAdimi("oynatma", "Oynatma", "Kaynak oynatıcıya verilir, hazır olması beklenir")
    )

    suspend fun calistir(context: Context, kimlik: String): TaniSonuc = when (kimlik) {
        "python" -> python(context)
        "cdm" -> cdm(context)
        "cdmsaglik" -> cdmSaglik(context)
        "oturum" -> oturum(context)
        "katalog" -> katalog(context)
        "detay" -> detay(context)
        "kaynak" -> kaynak(context)
        "hd" -> hd(context)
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
        val sertifikaVar = Cdm.varMi(context)
        return try {
            if (!MediaDrm.isCryptoSchemeSupported(C.WIDEVINE_UUID)) {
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

            val ayrinti = "cihaz düzeyi $duzey, sürüm $surum, sertifika ${if (sertifikaVar) "var" else "yok"}"
            when {
                !sertifikaVar -> TaniSonuc(
                    TaniDurum.Kaldi,
                    "Cihaz sertifikası çıkarılamadı",
                    "${Cdm.sonHata ?: "assets/cdm/device.wvd yok"} · $ayrinti"
                )

                duzey == "L1" -> TaniSonuc(
                    TaniDurum.Gecti,
                    "Cihaz L1",
                    "$ayrinti · indirme yazılımsal CDM ile yapılır, HD için HD adımına bak"
                )

                else -> TaniSonuc(
                    TaniDurum.Uyari,
                    "Cihaz $duzey",
                    "$ayrinti · indirme SD kalır"
                )
            }
        } catch (hata: Exception) {
            TaniSonuc(TaniDurum.Kaldi, "MediaDrm açılamadı", "${hata.javaClass.simpleName}: ${hata.message}")
        }
    }

    // Sertifika gerçekten kullanılabilir mi; Amazon'a hiç bulaşmadan sınanır
    private suspend fun cdmSaglik(context: Context): TaniSonuc {
        val cdmYolu = try {
            Cdm.yol(context)
        } catch (hata: Exception) {
            return TaniSonuc(
                TaniDurum.Kaldi,
                "Sertifika çıkarılamadı",
                "${hata.javaClass.simpleName}: ${hata.message}"
            )
        }

        val sonuc = withTimeoutOrNull(40_000) {
            pyCagir("cdm_saglik", mapOf("cdm" to cdmYolu))
        } ?: return TaniSonuc(TaniDurum.Kaldi, "Test zaman aşımı", "40 saniyede yanıt yok")

        return when (sonuc) {
            is Py.Hata -> TaniSonuc(TaniDurum.Kaldi, "Test yapılamadı", sonuc.mesaj)
            is Py.Veri -> {
                val kod = sonuc.json.optInt("kod", 0)
                val boyut = sonuc.json.optInt("boyut", 0)
                val duzey = sonuc.json.optString("duzey").ifBlank { "bilinmiyor" }
                val vmp = if (sonuc.json.optBoolean("vmp", false)) "var" else "yok"
                val metin = sonuc.json.optString("metin")
                val ayrinti = "düzey $duzey, vmp $vmp, kod $kod, $boyut bayt" +
                    if (metin.isBlank()) "" else " · ${metin.take(120).replace("\n", " ")}"
                if (kod == 200 && boyut > 0) {
                    TaniSonuc(TaniDurum.Gecti, "Sertifika sağlam", ayrinti)
                } else if (kod == 0) {
                    TaniSonuc(TaniDurum.Uyari, "Test sunucusuna ulaşılamadı", ayrinti)
                } else {
                    TaniSonuc(TaniDurum.Kaldi, "Sertifika reddedildi (kod $kod)", ayrinti)
                }
            }
        }
    }

    private fun oturum(context: Context): TaniSonuc {
        val cerez = PrimeSession.cerez(context)
        if (cerez.isNullOrBlank()) {
            return TaniSonuc(TaniDurum.Kaldi, "Kayıtlı çerez yok", "Prime sekmesinden giriş yap")
        }
        val harita = PrimeSession.coz(cerez)
        val jeton = harita["session-token"]
        val kimlik = harita["at-main-av"] ?: harita["at-main"] ?: harita["x-main-av"] ?: ""
        val profil = harita["av-profile"]
        val ayrinti = "session-token ${jeton?.length ?: 0} karakter, " +
            "kimlik çerezi ${kimlik.length} karakter, profil ${if (profil.isNullOrBlank()) "yok" else "var"}"

        if (!PrimeSession.girisVarMi(cerez)) {
            return TaniSonuc(TaniDurum.Kaldi, "Anonim çerez var, oturum yok", ayrinti)
        }
        // primevideo.com at-main değil at-main-av yazar; ikisi de yoksa uçlar 400'e yatkın
        return if (kimlik.isBlank()) {
            TaniSonuc(TaniDurum.Uyari, "Kimlik çerezi yok", "$ayrinti · Prime sekmesinde sayfayı yenile")
        } else {
            TaniSonuc(TaniDurum.Gecti, "Oturum çerezi geçerli", ayrinti)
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
            is PrimeSonuc.Basarili -> {
                val tur = sonuc.veri.baslik.tur.lowercase()
                val dizi = sonuc.veri.sezonlar.isNotEmpty() ||
                    tur.contains("tv") || tur.contains("season") || tur.contains("series")
                val ayrinti = "${sonuc.veri.bolumler.size} bölüm, ${sonuc.veri.sezonlar.size} sezon, " +
                    "tür ${tur.ifBlank { "bilinmiyor" }}, özet ${sonuc.veri.ozet.length} karakter"
                when {
                    sonuc.veri.bolumler.isNotEmpty() ->
                        TaniSonuc(TaniDurum.Gecti, "Detay okundu: ${sonuc.veri.baslik.ad}", ayrinti)

                    // Film bölüm içermez; bu bir eksik değil
                    !dizi -> TaniSonuc(TaniDurum.Gecti, "Film detayı okundu: ${sonuc.veri.baslik.ad}", ayrinti)

                    else -> TaniSonuc(TaniDurum.Uyari, "Dizi ama bölüm yok", ayrinti)
                }
            }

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
                    veri.pssh.isBlank() -> "pssh bulunamadı"
                    else -> ""
                }
                val ayrinti = "ses ${veri.sesler.size}, altyazı ${veri.altyazilar.size}, " +
                    "mpd ${veri.mpd.length} karakter, pssh ${veri.psshKaynak.ifBlank { "?" }}"
                if (eksik.isNotEmpty()) {
                    TaniSonuc(TaniDurum.Uyari, "Kaynak kısmi: $eksik", ayrinti)
                } else {
                    TaniSonuc(TaniDurum.Gecti, "Kaynak çözüldü", ayrinti)
                }
            }

            is PrimeSonuc.Hata -> TaniSonuc(TaniDurum.Kaldi, "Kaynak alınamadı", sonuc.mesaj)
            PrimeSonuc.OturumBitti -> TaniSonuc(TaniDurum.Kaldi, "Oturum düştü", "Kaynak isteği giriş duvarına düştü")
        }
    }

    // Manifestteki en yüksek çözünürlük; HD'nin gerçekten verilip verilmediğini söyler
    private fun enYuksek(adres: String, cerez: String): Int = try {
        val baglanti = (URL(adres).openConnection() as HttpURLConnection).apply {
            connectTimeout = 12000
            readTimeout = 15000
            setRequestProperty("User-Agent", PrimeSession.MASAUSTU_UA)
            setRequestProperty("Cookie", cerez)
            setRequestProperty("Origin", "https://www.primevideo.com")
            setRequestProperty("Referer", "https://www.primevideo.com/")
        }
        baglanti.connect()
        if (baglanti.responseCode != 200) {
            0
        } else {
            val metin = baglanti.inputStream.bufferedReader().use { it.readText() }
            Regex("height=\"(\\d+)\"").findAll(metin)
                .mapNotNull { it.groupValues[1].toIntOrNull() }
                .maxOrNull() ?: 0
        }
    } catch (_: Exception) {
        0
    }

    private suspend fun hd(context: Context): TaniSonuc {
        val kimlik = ornek ?: return TaniSonuc(TaniDurum.Kaldi, "Örnek başlık yok", "Önce katalog adımı geçmeli")
        val cerez = PrimeSession.cerez(context) ?: return TaniSonuc(TaniDurum.Kaldi, "Çerez yok")

        val eski = PrimeTercih.hdDene(context)
        PrimeTercih.hdDeneYaz(context, true)
        PrimeRepository.kaynakTemizle()

        val sonuc = try {
            PrimeRepository.kaynak(context, kimlik)
        } finally {
            PrimeTercih.hdDeneYaz(context, eski)
            PrimeRepository.kaynakTemizle()
        }

        return when (sonuc) {
            is PrimeSonuc.Basarili -> {
                val yukseklik = withContext(Dispatchers.IO) { enYuksek(sonuc.veri.mpd, cerez) }
                when {
                    yukseklik >= 720 -> TaniSonuc(
                        TaniDurum.Gecti,
                        "HD kaynak var ($yukseklik p)",
                        "HD anahtarını açabilirsin"
                    )

                    yukseklik > 0 -> TaniSonuc(
                        TaniDurum.Uyari,
                        "Yalnızca SD var ($yukseklik p)",
                        "Sertifika yazılımsal olabilir; HD anahtarı kapalı kalsın"
                    )

                    else -> TaniSonuc(TaniDurum.Uyari, "Manifest okunamadı", "Çözünürlük belirlenemedi")
                }
            }

            is PrimeSonuc.Hata -> TaniSonuc(TaniDurum.Uyari, "HD kaynak alınamadı", sonuc.mesaj)
            PrimeSonuc.OturumBitti -> TaniSonuc(TaniDurum.Kaldi, "Oturum düştü")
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

        val sonuc = withTimeoutOrNull(60_000) {
            pyCagir(
                "lisans",
                mapOf(
                    "pssh" to veri.pssh,
                    "pssh_kaynak" to veri.psshKaynak,
                    "lisans" to veri.lisans,
                    "cdm" to cdmYolu,
                    "kimlik" to (ornek ?: ""),
                    "cihaz" to PrimeTercih.cihazKimlik(context),
                    "cerez" to cerez,
                    "ua" to PrimeSession.MASAUSTU_UA
                )
            )
        } ?: return TaniSonuc(TaniDurum.Kaldi, "Lisans zaman aşımı", "60 saniyede yanıt yok")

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
                // SD'ye inilerek alındıysa kaynak tazelenir
                val yeni = sonuc.json.optJSONObject("kaynak")
                if (yeni != null) {
                    sonKaynak = PrimeKaynak(
                        mpd = yeni.optString("mpd"),
                        lisans = yeni.optString("lisans"),
                        pssh = yeni.optString("pssh"),
                        sesler = veri.sesler,
                        altyazilar = veri.altyazilar,
                        psshKaynak = yeni.optString("pssh_kaynak")
                    )
                }
                when {
                    bulunan.isEmpty() -> TaniSonuc(TaniDurum.Kaldi, "Anahtar dönmedi")
                    yeni != null -> TaniSonuc(
                        TaniDurum.Uyari,
                        "${bulunan.size} anahtar, SD'ye inildi",
                        "HD lisansı boş döndü; indirme SD sürer"
                    )

                    else -> TaniSonuc(TaniDurum.Gecti, "${bulunan.size} anahtar çıkarıldı", "KID ve anahtarlar bellekte")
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
