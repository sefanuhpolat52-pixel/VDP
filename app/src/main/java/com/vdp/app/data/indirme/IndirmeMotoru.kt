package com.vdp.app.data.indirme

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.os.Build
import android.os.Environment
import android.os.IBinder
import android.provider.MediaStore
import com.vdp.app.data.db.Indirme
import com.vdp.app.data.db.VdpDb
import com.vdp.app.data.prefs.AyarlarDeposu
import com.vdp.app.data.prime.PrimeSession
import com.vdp.app.data.prime.PrimeTercih
import com.vdp.app.python.PythonBridge
import com.vdp.app.util.AdSablonu
import com.vdp.app.util.Cdm
import com.vdp.app.util.Ffmpeg
import com.vdp.app.util.HataAyiklama
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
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
    val sezon: Int = 0,
    val bolum: Int = 0,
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
                val kapat = ContentValues().apply { put(MediaStore.Downloads.IS_PENDING, 0) }
                context.contentResolver.update(adres, kapat, null, null)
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
    private const val EN_FAZLA_DENEME = 3

    private val kapsam = CoroutineScope(Dispatchers.IO + SupervisorJob())

    @Volatile
    private var calisiyor = false

    @Volatile
    private var aktifKimlik: String? = null

    @Volatile
    private var pythonKimlik: String? = null

    @Volatile
    private var iptal = false

    fun baslat(context: Context) {
        if (calisiyor) return
        calisiyor = true
        val uygulama = context.applicationContext
        kapsam.launch { dongu(uygulama) }
    }

    // Kuyruğa yeni iş ekler ve servisi ayağa kaldırır
    suspend fun ekle(context: Context, istek: IndirmeIstegi) {
        val dao = VdpDb.al(context).indirmeDao()
        val sira = withContext(Dispatchers.IO) { dao.sonrakiSira() }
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
            yukseklik = istek.yukseklik,
            sira = sira
        )
        withContext(Dispatchers.IO) { dao.ekle(kayit) }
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

    fun duraklat(context: Context, kimlik: String) {
        iptal = true
        pythonKimlik?.let { PythonBridge.iptal(it) }
        kapsam.launch { VdpDb.al(context).indirmeDao().durum(kimlik, "duraklatildi", 0) }
    }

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

    // Wi-Fi yoksa ve mobil veri kapalıysa kuyruk bekler
    private fun agUygun(context: Context): Boolean {
        if (AyarlarDeposu.mobilVeri(context)) return true
        val yonetici = context.getSystemService(ConnectivityManager::class.java) ?: return true
        val ag = yonetici.activeNetwork ?: return false
        val yetenek = yonetici.getNetworkCapabilities(ag) ?: return false
        return yetenek.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) ||
            yetenek.hasTransport(NetworkCapabilities.TRANSPORT_ETHERNET)
    }

    private suspend fun dongu(context: Context) {
        while (true) {
            if (!agUygun(context)) {
                delay(5000)
                continue
            }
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
            } catch (hata: Exception) {
                HataAyiklama.yaz("motor", "${bekleyen.baslik}: ${hata.message}")
                withContext(Dispatchers.IO) {
                    VdpDb.al(context).indirmeDao().hata(bekleyen.kimlik, "hata", hata.message)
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
            dao.hata(kayit.kimlik, "hata", "Oturum yok")
            return
        }
        val cdm = try {
            Cdm.yol(context)
        } catch (hata: Exception) {
            dao.hata(kayit.kimlik, "hata", "CDM açılamadı")
            return
        }
        val ffmpeg = try {
            Ffmpeg.yol(context)
        } catch (hata: Exception) {
            dao.hata(kayit.kimlik, "hata", "ffmpeg yok")
            return
        }

        val gecici = File(context.filesDir, "indirmeler/${kayit.kimlik}")
        gecici.mkdirs()
        val hedef = File(gecici, "cikti.mkv")

        dao.durum(kayit.kimlik, "iniyor", 0)
        bildirim(context, kayit.baslik, 0, kayit.kimlik)

        val argumanlar = mapOf(
            "gorev" to "indir",
            "kimlik" to (kayit.bolum ?: kayit.kimlik),
            "cihaz" to PrimeTercih.cihazKimlik(context),
            "hd" to if (kayit.yukseklik > 600) "1" else "0",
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
            "varsayilan_ses" to AyarlarDeposu.varsayilanSes(context),
            "eszamanli" to AyarlarDeposu.eszamanli(context).toString(),
            "cerez" to cerez,
            "ua" to PrimeSession.MASAUSTU_UA
        )

        var yerYetersiz = false
        var sonHata: String? = null
        var bitti = false

        pythonKimlik = PythonBridge.calistir("indirme", "indir", argumanlar) { satir ->
            val olay = try {
                JSONObject(satir)
            } catch (_: Exception) {
                return@calistir
            }
            when (olay.optString("tur")) {
                "boyut" -> {
                    val gerek = olay.optLong("bayt") * 13 / 10
                    if (gerek > 0 && context.filesDir.usableSpace < gerek) {
                        yerYetersiz = true
                        sonHata = "Yer yetersiz"
                        iptal = true
                        pythonKimlik?.let { PythonBridge.iptal(it) }
                    }
                }

                "ilerleme" -> {
                    val yuzde = olay.optInt("yuzde")
                    kapsam.launch {
                        dao.durum(kayit.kimlik, "iniyor", yuzde)
                        bildirim(context, kayit.baslik, yuzde, kayit.kimlik)
                    }
                }

                "hata" -> sonHata = olay.optString("mesaj").ifBlank { "bilinmeyen hata" }

                "bitti" -> {
                    bitti = true
                    val boyut = olay.optJSONObject("veri")?.optLong("boyut") ?: hedef.length()
                    kapsam.launch {
                        val sablon = AyarlarDeposu.sablon(context)
                        val ad = AdSablonu.uret(sablon, kayit.baslik, sezon(kayit), bolum(kayit), kayit.kalite)
                        val yol = Depolama.yaz(context, hedef, ad)
                        if (yol == null) {
                            dao.hata(kayit.kimlik, "hata", "Dosya yazılamadı")
                        } else {
                            dao.tamamla(kayit.kimlik, yol, boyut)
                            bildirim(context, kayit.baslik, 100, kayit.kimlik)
                        }
                        hedef.delete()
                        gecici.deleteRecursively()
                    }
                }
            }
        }

        var tur = 0
        while (tur < 4000) {
            val durum = withContext(Dispatchers.IO) { dao.tek(kayit.kimlik)?.durum }
            if (durum == "tamam" || durum == "hata" || durum == "duraklatildi") break
            delay(200)
            tur++
        }

        val durum = withContext(Dispatchers.IO) { dao.tek(kayit.kimlik)?.durum }
        if (yerYetersiz) {
            dao.hata(kayit.kimlik, "hata", "Yer yetersiz")
        } else if (!bitti && durum != "tamam" && durum != "duraklatildi") {
            val deneme = (kayit.deneme + 1)
            if (deneme < EN_FAZLA_DENEME && !iptal) {
                dao.hata(kayit.kimlik, "kuyruk", sonHata)
            } else {
                dao.hata(kayit.kimlik, "hata", sonHata ?: "İndirilemedi")
            }
        }
    }

    private fun sezon(kayit: Indirme): Int =
        Regex("S(\\d+)").find(kayit.baslik)?.groupValues?.get(1)?.toIntOrNull() ?: 1

    private fun bolum(kayit: Indirme): Int =
        Regex("E(\\d+)").find(kayit.baslik)?.groupValues?.get(1)?.toIntOrNull() ?: 1

    private fun bildirim(context: Context, baslik: String, yuzde: Int, kimlik: String) {
        val yonetici = context.getSystemService(NotificationManager::class.java) ?: return
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            yonetici.createNotificationChannel(
                NotificationChannel(KANAL, "İndirmeler", NotificationManager.IMPORTANCE_LOW)
            )
        }
        val insa = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            Notification.Builder(context, KANAL)
        } else {
            Notification.Builder(context)
        }
        val niyet = PendingIntent.getService(
            context,
            1,
            Intent(context, IndirmeServisi::class.java).setAction("duraklat_$kimlik"),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val bildirim = insa
            .setContentTitle(if (yuzde >= 100) "İndirme bitti" else "Bölüm indiriliyor")
            .setContentText(baslik)
            .setSmallIcon(android.R.drawable.stat_sys_download)
            .setProgress(100, yuzde, false)
            .setOngoing(yuzde < 100)
            .addAction(android.R.drawable.ic_media_pause, "Duraklat", niyet)
            .build()
        yonetici.notify(BILDIRIM, bildirim)
    }
}

// Ön plan servisi; kuyruk boşalınca kendini kapatır
class IndirmeServisi : Service() {

    override fun onBind(niyet: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        val yonetici = getSystemService(NotificationManager::class.java)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            yonetici.createNotificationChannel(
                NotificationChannel("vdp_indirme", "İndirmeler", NotificationManager.IMPORTANCE_LOW)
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
        val eylem = niyet?.action ?: ""
        if (eylem.startsWith("duraklat_")) {
            IndirmeMotoru.duraklat(applicationContext, eylem.removePrefix("duraklat_"))
        }
        IndirmeMotoru.baslat(applicationContext)
        return START_STICKY
    }
}
