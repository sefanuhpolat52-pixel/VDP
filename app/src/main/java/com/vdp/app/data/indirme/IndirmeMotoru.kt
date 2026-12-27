package com.vdp.app.data.indirme

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.Service
import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.Environment
import android.os.IBinder
import android.provider.MediaStore
import com.vdp.app.data.db.Indirme
import com.vdp.app.data.db.VdpDb
import com.vdp.app.data.prime.PrimeSession
import com.vdp.app.python.PythonBridge
import com.vdp.app.util.Cdm
import com.vdp.app.util.Ffmpeg
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.File
import java.io.FileInputStream

// Kuyruğa verilen tek indirme isteği
data class IndirmeIstegi(
    val kimlik: String,
    val baslik: String,
    val dosyaAdi: String,
    val mpd: String,
    val lisans: String,
    val pssh: String,
    val yukseklik: Int,
    val sesler: String,
    val altyazilar: String
)

// Download/VDP altına MediaStore ile yazar; izin istemez
internal object Depolama {

    private const val KLASOR = "VDP/Prime Video"

    fun yaz(context: Context, kaynak: File, ad: String): String? {
        return try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                val degerler = ContentValues().apply {
                    put(MediaStore.Downloads.DISPLAY_NAME, ad)
                    put(MediaStore.Downloads.MIME_TYPE, "video/x-matroska")
                    put(MediaStore.Downloads.RELATIVE_PATH, "Download/$KLASOR")
                    put(MediaStore.Downloads.IS_PENDING, 1)
                }
                val koleksiyon = MediaStore.Downloads.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY)
                val adres = context.contentResolver.insert(koleksiyon, degerler) ?: return null
                context.contentResolver.openOutputStream(adres)?.use { cikis ->
                    FileInputStream(kaynak).use { giris -> giris.copyTo(cikis) }
                } ?: return null
                degerler.clear()
                degerler.put(MediaStore.Downloads.IS_PENDING, 0)
                context.contentResolver.update(adres, degerler, null, null)
                adres.toString()
            } else {
                val hedef = File(
                    Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS),
                    "$KLASOR/$ad"
                )
                hedef.parentFile?.mkdirs()
                kaynak.copyTo(hedef, overwrite = true)
                hedef.absolutePath
            }
        } catch (_: Exception) {
            null
        }
    }
}

// Tek indirmeli kuyruk motoru; Python hattını sürer, durumu veritabanına yazar
object IndirmeMotoru {

    private const val KANAL = "vdp_indirme"
    private const val BILDIRIM = 4711

    private val kapsam = CoroutineScope(Dispatchers.IO + SupervisorJob())

    @Volatile
    private var calisiyor = false

    @Volatile
    private var aktifKimlik: String? = null

    @Volatile
    private var pythonKimlik: String? = null

    @Volatile
    private var iptal = false

    // Kuyruğu işlemeye başlar; zaten çalışıyorsa bir şey yapmaz
    fun baslat(context: Context) {
        if (calisiyor) return
        calisiyor = true
        val uygulama = context.applicationContext
        kapsam.launch { dongu(uygulama) }
    }

    // Kuyruğa yeni iş ekler ve servisi ayağa kaldırır
    suspend fun ekle(context: Context, istek: IndirmeIstegi) {
        val kayit = Indirme(
            kimlik = istek.kimlik,
            platform = "PRIME",
            baslik = istek.baslik,
            bolum = istek.kimlik,
            kalite = "${istek.yukseklik}p",
            durum = "kuyruk",
            olusturma = System.currentTimeMillis(),
            mpd = istek.mpd,
            lisans = istek.lisans,
            anahtar = istek.pssh,
            sesler = istek.sesler,
            altyazilar = istek.altyazilar,
            yukseklik = istek.yukseklik
        )
        withContext(Dispatchers.IO) { VdpDb.al(context).indirmeDao().ekle(kayit) }
        servis(context)
    }

    fun servis(context: Context) {
        val niyet = Intent(context, IndirmeServisi::class.java)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            context.startForegroundService(niyet)
        } else {
            context.startService(niyet)
        }
    }

    // Aktif indirmeyi duraklatır
    fun duraklat(context: Context, kimlik: String) {
        iptal = true
        pythonKimlik?.let { PythonBridge.iptal(it) }
        kapsam.launch {
            VdpDb.al(context).indirmeDao().durum(kimlik, "duraklatildi", 0)
        }
    }

    // Öğeyi kuyruktan çıkarır, geçici dosyaları siler
    fun sil(context: Context, kimlik: String) {
        if (aktifKimlik == kimlik) {
            iptal = true
            pythonKimlik?.let { PythonBridge.iptal(it) }
        }
        kapsam.launch {
            withContext(Dispatchers.IO) {
                VdpDb.al(context).indirmeDao().sil(kimlik)
                File(context.filesDir, "indirmeler/$kimlik").deleteRecursively()
            }
        }
    }

    private suspend fun dongu(context: Context) {
        while (true) {
            val bekleyen = withContext(Dispatchers.IO) {
                VdpDb.al(context).indirmeDao().kuyruk().firstOrNull { it.durum == "kuyruk" }
            }
            if (bekleyen == null) {
                calisiyor = false
                return
            }
            aktifKimlik = bekleyen.kimlik
            iptal = false
            try {
                tek(context, bekleyen)
            } catch (_: Exception) {
                withContext(Dispatchers.IO) {
                    VdpDb.al(context).indirmeDao().durum(bekleyen.kimlik, "hata", 0)
                }
            }
            aktifKimlik = null
            pythonKimlik = null
            delay(400)
        }
    }

    private suspend fun tek(context: Context, kayit: Indirme) {
        val dao = VdpDb.al(context).indirmeDao()
        val cerez = PrimeSession.cerez(context)
        if (cerez.isNullOrBlank()) {
            dao.durum(kayit.kimlik, "hata", 0)
            return
        }
        val cdm = try {
            Cdm.yol(context)
        } catch (_: Exception) {
            dao.durum(kayit.kimlik, "hata", 0)
            return
        }
        val ffmpeg = try {
            Ffmpeg.yol(context)
        } catch (_: Exception) {
            dao.durum(kayit.kimlik, "hata", 0)
            return
        }

        val gecici = File(context.filesDir, "indirmeler/${kayit.kimlik}")
        gecici.mkdirs()
        val hedef = File(gecici, "cikti.mkv")

        dao.durum(kayit.kimlik, "iniyor", 0)
        bildirim(context, kayit.baslik, 0)

        val argumanlar = mapOf(
            "mpd" to (kayit.mpd ?: ""),
            "lisans" to (kayit.lisans ?: ""),
            "pssh" to (kayit.anahtar ?: ""),
            "cdm" to cdm,
            "ffmpeg" to ffmpeg,
            "gecici" to gecici.absolutePath,
            "hedef" to hedef.absolutePath,
            "yukseklik" to kayit.yukseklik.toString(),
            "sesler" to (kayit.sesler ?: ""),
            "altyazilar" to (kayit.altyazilar ?: ""),
            "cerez" to cerez,
            "ua" to PrimeSession.MASAUSTU_UA
        )

        var yerYetersiz = false
        pythonKimlik = PythonBridge.calistir("indirme", "indir", argumanlar) { satir ->
            val olay = try {
                JSONObject(satir)
            } catch (_: Exception) {
                return@calistir
            }
            when (olay.optString("tur")) {
                "boyut" -> {
                    val gerek = (olay.optLong("bayt") * 13 / 10)
                    if (context.filesDir.usableSpace < gerek) {
                        yerYetersiz = true
                        iptal = true
                        pythonKimlik?.let { PythonBridge.iptal(it) }
                    }
                }

                "ilerleme" -> {
                    val yuzde = olay.optInt("yuzde")
                    kapsam.launch {
                        dao.durum(kayit.kimlik, "iniyor", yuzde)
                        bildirim(context, kayit.baslik, yuzde)
                    }
                }

                "hata" -> kapsam.launch {
                    dao.durum(kayit.kimlik, "hata", 0)
                }

                "bitti" -> kapsam.launch {
                    val yol = Depolama.yaz(context, hedef, kayit.kalite.let { ad(kayit.baslik, it) })
                    if (yol == null) {
                        dao.durum(kayit.kimlik, "hata", 0)
                    } else {
                        dao.tamamla(kayit.kimlik, yol, hedef.length())
                        bildirim(context, kayit.baslik, 100)
                    }
                    hedef.delete()
                }
            }
        }

        // Python dönene kadar bekle
        var tur = 0
        while (tur < 1000) {
            val durum = dao.tek(kayit.kimlik)?.durum
            if (durum == "tamam" || durum == "hata") break
            if (!calisiyor) break
            if (tur > 20 && durum == "duraklatildi") break
            delay(300)
            tur++
        }

        if (yerYetersiz) dao.durum(kayit.kimlik, "hata", 0)
    }

    private fun ad(baslik: String, kalite: String): String {
        val temiz = baslik.replace(Regex("[\\\\/:*?\"<>|]"), " ").trim()
        return "$temiz - $kalite.mkv"
    }

    private fun bildirim(context: Context, baslik: String, yuzde: Int) {
        val yonetici = context.getSystemService(NotificationManager::class.java) ?: return
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val kanal = NotificationChannel(KANAL, "İndirmeler", NotificationManager.IMPORTANCE_LOW)
            yonetici.createNotificationChannel(kanal)
        }
        val insa = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            Notification.Builder(context, KANAL)
        } else {
            Notification.Builder(context)
        }
        val bildirim = insa
            .setContentTitle(if (yuzde >= 100) "İndirme bitti" else "Bölüm indiriliyor")
            .setContentText(baslik)
            .setSmallIcon(android.R.drawable.stat_sys_download)
            .setProgress(100, yuzde, false)
            .setOngoing(yuzde < 100)
            .build()
        yonetici.notify(BILDIRIM, bildirim)
    }
}

// Ön plan servisi; kuyruk boşalınca kendini kapatır
class IndirmeServisi : Service() {

    private val kapsam = CoroutineScope(Dispatchers.IO + SupervisorJob())

    override fun onBind(niyet: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        val yonetici = getSystemService(NotificationManager::class.java)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            yonetici.createNotificationChannel(
                NotificationChannel(
                    "vdp_indirme",
                    "İndirmeler",
                    NotificationManager.IMPORTANCE_LOW
                )
            )
        }
        val bildirim = Notification.Builder(this, "vdp_indirme")
            .setContentTitle("İndirme kuyruğu")
            .setSmallIcon(android.R.drawable.stat_sys_download)
            .build()
        startForeground(4711, bildirim)
        IndirmeMotoru.baslat(applicationContext)
    }

    override fun onStartCommand(niyet: Intent?, bayraklar: Int, baslangic: Int): Int {
        IndirmeMotoru.baslat(applicationContext)
        return START_STICKY
    }

    override fun onDestroy() {
        kapsam.cancel()
        super.onDestroy()
    }
}
