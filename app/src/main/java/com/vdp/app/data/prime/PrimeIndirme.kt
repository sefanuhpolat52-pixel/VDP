package com.vdp.app.data.prime

import android.app.Notification
import android.content.Context
import android.net.Uri
import android.os.Handler
import android.os.Looper
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.MimeTypes
import androidx.media3.common.TrackSelectionOverride
import androidx.media3.datasource.DefaultHttpDataSource
import androidx.media3.exoplayer.DefaultRenderersFactory
import androidx.media3.exoplayer.offline.DefaultDownloadIndex
import androidx.media3.exoplayer.offline.Download
import androidx.media3.exoplayer.offline.DownloadHelper
import androidx.media3.exoplayer.offline.DownloadManager
import androidx.media3.exoplayer.offline.DownloadNotificationHelper
import androidx.media3.exoplayer.offline.DownloadRequest
import androidx.media3.exoplayer.offline.DownloadService
import androidx.media3.exoplayer.scheduler.NoOpScheduler
import androidx.media3.exoplayer.scheduler.Scheduler
import androidx.media3.datasource.cache.Cache
import androidx.media3.datasource.cache.NoOpCacheEvictor
import androidx.media3.datasource.cache.SimpleCache
import androidx.media3.database.StandaloneDatabaseProvider
import com.vdp.app.data.db.Indirme
import com.vdp.app.data.db.VdpDb
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import java.io.File
import java.util.concurrent.Executor

// İndirme altyapısı: önbellek, indirme yöneticisi ve kalıcı kayıtlar
object PrimeIndirmeDeposu {

    const val KANAL = "vdp_indirme"
    const val SERVIS_KIMLIK = 4711

    private const val ONBELLEK = "indirmeler"

    @Volatile
    private var hazir = false

    @Volatile
    var yonetici: DownloadManager? = null
        private set

    // Ana iş parçacığında çalıştıran yürütücü
    val anaYurutucu = Executor { islem -> Handler(Looper.getMainLooper()).post(islem) }

    // Önbellek ve yöneticiyi bir kez kurar
    fun hazirla(context: Context) {
        if (hazir) return
        synchronized(this) {
            if (hazir) return

            val uygulama = context.applicationContext
            val veriTabani = StandaloneDatabaseProvider(uygulama)
            val onbellek = SimpleCache(
                File(uygulama.filesDir, ONBELLEK),
                NoOpCacheEvictor(),
                veriTabani
            )
            val indeks = DefaultDownloadIndex(veriTabani)

            yonetici = DownloadManager(
                uygulama,
                veriTabani,
                Cache.Factory { onbellek },
                httpFabrika(uygulama),
                anaYurutucu,
                indeks,
                NoOpScheduler()
            )
            hazir = true
        }
    }

    fun onbellek(): Cache? = yonetici?.cache

    // Prime isteklerinde gereken başlıklar
    fun basliklar(context: Context): Map<String, String> = mapOf(
        "Cookie" to (PrimeSession.cerez(context) ?: ""),
        "User-Agent" to PrimeSession.MASAUSTU_UA,
        "Origin" to "https://www.primevideo.com",
        "Referer" to "https://www.primevideo.com/"
    )

    fun httpFabrika(context: Context): DefaultHttpDataSource.Factory =
        DefaultHttpDataSource.Factory()
            .setUserAgent(PrimeSession.MASAUSTU_UA)
            .setDefaultRequestProperties(basliklar(context))
}

// Ön planda çalışan indirme servisi
class PrimeIndirmeServisi : DownloadService(PrimeIndirmeDeposu.SERVIS_KIMLIK, 1000L) {

    override fun getDownloadManager(): DownloadManager {
        PrimeIndirmeDeposu.hazirla(applicationContext)
        PrimeIndirmeYoneticisi.baglan(applicationContext)
        return PrimeIndirmeDeposu.yonetici!!
    }

    override fun getScheduler(): Scheduler = NoOpScheduler()

    override fun getForegroundNotification(
        indirmeler: MutableList<Download>,
        eksikler: Int
    ): Notification {
        val yardimci = DownloadNotificationHelper(this, PrimeIndirmeDeposu.KANAL)
        return yardimci.buildProgressNotification(
            this,
            android.R.drawable.stat_sys_download,
            null,
            "Bölüm indiriliyor",
            null,
            indirmeler,
            eksikler
        )
    }
}

// Kuyruğu yönetir; durumu veritabanına yazar
object PrimeIndirmeYoneticisi {

    private val kapsam = CoroutineScope(Dispatchers.IO + SupervisorJob())

    @Volatile
    private var bagli = false

    // İndirme olaylarını veritabanına bağlar
    fun baglan(context: Context) {
        if (bagli) return
        PrimeIndirmeDeposu.hazirla(context)

        val uygulama = context.applicationContext
        val yonetici = PrimeIndirmeDeposu.yonetici ?: return

        val dinleyici = object : DownloadManager.Listener {
            override fun onDownloadChanged(indirme: Download, sebep: Int) {
                kapsam.launch {
                    val dao = VdpDb.al(uygulama).indirmeDao()
                    val durum = durumaCevir(indirme.state)
                    dao.durum(indirme.request.id, durum, indirme.percentDownloaded.toInt())

                    val anahtar = indirme.request.drmKeySetId
                    if (anahtar != null && anahtar.isNotEmpty()) {
                        dao.anahtar(indirme.request.id, android.util.Base64.encodeToString(anahtar, android.util.Base64.NO_WRAP))
                    }
                }
            }

            override fun onDownloadRemoved(indirme: Download) {
                kapsam.launch { VdpDb.al(uygulama).indirmeDao().sil(indirme.request.id) }
            }
        }

        yonetici.addListener(dinleyici)
        bagli = true
    }

    private fun durumaCevir(durum: Int): String = when (durum) {
        Download.STATE_COMPLETED -> "tamam"
        Download.STATE_DOWNLOADING -> "iniyor"
        Download.STATE_QUEUED -> "kuyruk"
        Download.STATE_STOPPED -> "duraklatildi"
        Download.STATE_REMOVING -> "siliniyor"
        Download.STATE_RESTARTING -> "kuyruk"
        Download.STATE_FAILED -> "hata"
        else -> "kuyruk"
    }

    // Bölümü kuyruğa ekler
    suspend fun ekle(
        context: Context,
        kimlik: String,
        ad: String,
        sesDili: String?,
        altyaziAcik: Boolean
    ): PrimeSonuc<Unit> = withContext(Dispatchers.Main) {
        PrimeIndirmeDeposu.hazirla(context)
        baglan(context)

        val kaynak = PrimeRepository.kaynak(context, kimlik)
        if (kaynak is PrimeSonuc.Hata) return@withContext PrimeSonuc.Hata(kaynak.mesaj)
        if (kaynak is PrimeSonuc.OturumBitti) return@withContext PrimeSonuc.OturumBitti
        val veri = (kaynak as PrimeSonuc.Basarili).veri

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

        val yardimci = DownloadHelper.forMediaItem(
            context,
            oge,
            DefaultRenderersFactory(context),
            PrimeIndirmeDeposu.httpFabrika(context)
        )

        val hazir = CompletableDeferred<Boolean>()
        yardimci.addListener(object : DownloadHelper.Listener {
            override fun onPrepared() {
                if (!hazir.isCompleted) hazir.complete(true)
            }

            override fun onPrepareError(mediaItem: MediaItem, hata: java.io.IOException) {
                if (!hazir.isCompleted) hazir.complete(false)
            }
        })

        try {
            yardimci.prepare()
            val tamam = withTimeoutOrNull(45_000) { hazir.await() } ?: false
            if (!tamam) return@withContext PrimeSonuc.Hata("Kaynak hazırlanamadı")

            // Ses dili seçilir
            if (!sesDili.isNullOrBlank()) {
                val grup = yardimci.mappedTrackGroups.groups.firstOrNull { grup ->
                    grup.type == C.TRACK_TYPE_AUDIO &&
                        (0 until grup.length).any { grup.getTrackFormat(it).language == sesDili }
                }
                if (grup != null) {
                    val sira = (0 until grup.length).first { grup.getTrackFormat(it).language == sesDili }
                    yardimci.addTrackSelection(TrackSelectionOverride(grup.mediaTrackGroup, sira))
                }
            }

            // Altyazı istenmiyorsa metin grupları dışarıda bırakılır
            if (!altyaziAcik) {
                yardimci.mappedTrackGroups.groups
                    .filter { it.type == C.TRACK_TYPE_TEXT }
                    .forEach { grup ->
                        yardimci.clearTrackSelections { secim ->
                            secim.trackGroup == grup.mediaTrackGroup
                        }
                    }
            }

            val istek = yardimci.downloadRequest(kimlik)
            istek.drmKeySetId

            val kayit = Indirme(
                kimlik = kimlik,
                platform = "PRIME",
                baslik = ad,
                bolum = kimlik,
                kalite = "otomatik",
                durum = "kuyruk",
                olusturma = System.currentTimeMillis(),
                mpd = veri.mpd,
                lisans = veri.lisans
            )

            withContext(Dispatchers.IO) { VdpDb.al(context).indirmeDao().ekle(kayit) }

            DownloadService.sendAddDownload(context, PrimeIndirmeServisi::class.java, istek, true)
            PrimeSonuc.Basarili(Unit)
        } catch (hata: Exception) {
            PrimeSonuc.Hata("Kuyruğa eklenemedi: ${hata.message}")
        } finally {
            yardimci.release()
        }
    }

    // İndirmeyi duraklatır
    fun duraklat(context: Context, kimlik: String) {
        PrimeIndirmeDeposu.hazirla(context)
        val istek = DownloadRequest.Builder(kimlik, Uri.EMPTY).build()
        DownloadService.sendSetStopReason(context, PrimeIndirmeServisi::class.java, kimlik, 1, true)
        istek.toString()
    }

    // İndirmeyi siler
    fun sil(context: Context, kimlik: String) {
        DownloadService.sendRemoveDownload(context, PrimeIndirmeServisi::class.java, kimlik, true)
    }
}
