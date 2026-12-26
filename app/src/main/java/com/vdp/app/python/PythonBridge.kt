package com.vdp.app.python

import android.content.Context
import com.chaquo.python.PyObject
import com.chaquo.python.Python
import com.chaquo.python.android.AndroidPlatform
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap

// Python betiklerini çalıştırır, olayları satır satır geri akıtır
object PythonBridge {

    private val kapsam = CoroutineScope(Dispatchers.IO + SupervisorJob())
    private val bayraklar = ConcurrentHashMap<String, IptalBayragi>()
    private val baslatmaKilidi = Mutex()

    @Volatile
    private var baslatildi = false

    // Python ortamını garanti eder; bitene kadar bekler
    suspend fun baslat(context: Context) {
        if (baslatildi || Python.isStarted()) return

        baslatmaKilidi.withLock {
            if (baslatildi || Python.isStarted()) return

            withContext(Dispatchers.IO) {
                try {
                    Python.start(AndroidPlatform(context.applicationContext))
                    baslatildi = true
                } catch (e: Exception) {
                    // Başlatma hatası çağıran tarafta ele alınır
                }
            }
        }
    }

    // Python ortamını arka planda başlatır
    fun hazirla(context: Context) {
        if (baslatildi || Python.isStarted()) return
        kapsam.launch {
            try {
                Python.start(AndroidPlatform(context.applicationContext))
                baslatildi = true
            } catch (e: Exception) {
                // Sessiz geçilir, baslat() yeniden dener
            }
        }
    }

    // Betiği çalıştırır; kimlik döner, iptal için kullanılır
    fun calistir(
        betik: String,
        gorev: String,
        argumanlar: Map<String, String>,
        onOlay: (String) -> Unit
    ): String {
        val kimlik = UUID.randomUUID().toString()
        val bayrak = IptalBayragi()
        bayraklar[kimlik] = bayrak

        val isi: Job = kapsam.launch {
            try {
                val modul = Python.getInstance().getModule(betik)
                val yazici = OlayYazici(onOlay)
                val json = JSONObject(argumanlar).put("gorev", gorev).toString()
                modul.callAttr("run", PyObject.fromJava(yazici), PyObject.fromJava(bayrak), json)
            } catch (e: Exception) {
                onOlay("""{"tur":"hata","mesaj":${JSONObject.quote(e.message ?: "bilinmeyen")}}""")
            } finally {
                bayraklar.remove(kimlik)
            }
        }

        bayrak.baglanti = isi
        return kimlik
    }

    // Çalışan betiği iptal eder
    fun iptal(kimlik: String) {
        bayraklar[kimlik]?.durdur()
        bayraklar.remove(kimlik)
    }

    // Python'dan Kotlin'e satır taşıyıcı
    class OlayYazici(private val onSatir: (String) -> Unit) {
        fun yaz(satir: String) {
            onSatir(satir)
        }
    }

    // İptal bayrağı; Python tarafı düzenli aralıklarla sorar
    class IptalBayragi {
        @Volatile
        private var durdu = false

        var baglanti: Job? = null

        fun durdur() {
            durdu = true
            baglanti?.cancel()
        }

        fun durduruldu(): Boolean = durdu
    }
}
