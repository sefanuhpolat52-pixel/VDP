package com.vdp.app.data.prime

import android.content.Context
import com.vdp.app.python.PythonBridge
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withTimeoutOrNull
import org.json.JSONObject
import kotlin.coroutines.resume

// Lisans isteklerini çerezle ileten yerel vekil; katalogdan izlemede kullanılır
object VekilSunucu {

    @Volatile
    private var port: Int = 0

    @Volatile
    private var kimlik: String? = null

    // Çalışıyorsa hazır adresi döner, değilse başlatır
    suspend fun basla(context: Context): String? {
        port.takeIf { it > 0 }?.let { return adres(it) }
        val cerez = PrimeSession.cerez(context) ?: return null

        PythonBridge.baslat(context)
        val bulunan = suspendCancellableCoroutine<Int> { islem ->
            val id = PythonBridge.calistir(
                "vekil",
                "basla",
                mapOf("cerez" to cerez, "ua" to PrimeSession.MASAUSTU_UA)
            ) { satir ->
                val olay = try {
                    JSONObject(satir)
                } catch (_: Exception) {
                    return@calistir
                }
                when (olay.optString("tur")) {
                    "hazir" -> if (islem.isActive) islem.resume(olay.optInt("port"))
                    "hata" -> if (islem.isActive) islem.resume(0)
                    else -> Unit
                }
            }
            kimlik = id
        }

        if (bulunan <= 0) return null
        port = bulunan
        return adres(bulunan)
    }

    // Oynatıcıya verilecek lisans adresi
    fun lisansAdresi(hedef: String): String {
        val yerel = port
        return "http://127.0.0.1:$yerel/lisans?hedef=" + android.net.Uri.encode(hedef)
    }

    fun durdur() {
        kimlik?.let { PythonBridge.iptal(it) }
        kimlik = null
        port = 0
    }

    private fun adres(port: Int) = "http://127.0.0.1:$port"
}
