package com.vdp.app.util

import android.content.Context
import java.io.File

// Statik ffmpeg ikilisi assets'ten çıkarılır, çalıştırılabilir yapılır ve koşturulur
object Ffmpeg {

    private const val VARSAYILAN = "bin/ffmpeg"
    private const val DOSYA = "ffmpeg"

    @Volatile
    private var hazir = false

    // Son çıkarma hatası; tanılamada gösterilir
    @Volatile
    var sonHata: String? = null

    fun dosya(context: Context): File = File(context.applicationContext.filesDir, DOSYA)

    // Gerekirse çıkarır, sonucu söyler
    fun varMi(context: Context): Boolean = try {
        yol(context).isNotEmpty()
    } catch (hata: Exception) {
        sonHata = "${hata.javaClass.simpleName}: ${hata.message}"
        false
    }

    @Synchronized
    fun yol(context: Context): String {
        val hedef = dosya(context)
        if (hazir && hedef.length() > 0) return hedef.absolutePath

        hedef.parentFile?.mkdirs()
        context.applicationContext.assets.open(VARSAYILAN).use { giris ->
            hedef.outputStream().use { cikis -> giris.copyTo(cikis) }
        }
        if (hedef.length() <= 0) throw IllegalStateException("ffmpeg boş çıktı")

        hedef.setExecutable(true, true)
        hazir = true
        sonHata = null
        return hedef.absolutePath
    }

    fun calistir(context: Context, argumanlar: List<String>): Pair<Int, String> {
        return try {
            val komut = mutableListOf(yol(context))
            komut.addAll(argumanlar)

            val islem = ProcessBuilder(komut)
                .redirectErrorStream(true)
                .start()
            val cikti = islem.inputStream.bufferedReader().use { it.readText() }
            val kod = islem.waitFor()
            kod to cikti.takeLast(4000)
        } catch (hata: Exception) {
            -1 to "${hata.javaClass.simpleName}: ${hata.message}"
        }
    }

    // Segment listesini tek dosyaya çözer
    fun birlestir(
        context: Context,
        listeDosyasi: File,
        cikti: File,
        anahtarlar: List<String>
    ): Boolean {
        val argumanlar = mutableListOf(
            "-y",
            "-allowed_extensions", "ALL",
            "-protocol_whitelist", "file,crypto,data",
            "-i", listeDosyasi.absolutePath
        )
        if (anahtarlar.isNotEmpty()) {
            argumanlar.add("-decryption_key")
            argumanlar.add(anahtarlar.first())
        }
        argumanlar.addAll(listOf("-c", "copy", "-f", "mp4", cikti.absolutePath))

        val (kod, _) = calistir(context, argumanlar)
        return kod == 0 && cikti.length() > 0
    }

    // Video, sesler ve altyazıları tek mkv içine koyar
    fun muxle(
        context: Context,
        video: File,
        sesler: List<Pair<File, String>>,
        altyazilar: List<Pair<File, String>>,
        cikti: File,
        varsayilanSesDili: String
    ): Boolean {
        val argumanlar = mutableListOf("-y", "-i", video.absolutePath)
        sesler.forEach { argumanlar.addAll(listOf("-i", it.first.absolutePath)) }
        altyazilar.forEach { argumanlar.addAll(listOf("-i", it.first.absolutePath)) }

        argumanlar.addAll(listOf("-map", "0:v"))

        sesler.forEachIndexed { sira, _ ->
            argumanlar.addAll(listOf("-map", "${sira + 1}:a"))
        }
        altyazilar.forEachIndexed { sira, _ ->
            argumanlar.addAll(listOf("-map", "${sesler.size + sira + 1}:s"))
        }

        sesler.forEachIndexed { sira, ses ->
            argumanlar.addAll(listOf("-metadata:s:a:$sira", "language=${ses.second}"))
            argumanlar.addAll(
                listOf("-disposition:a:$sira", if (ses.second == varsayilanSesDili) "default" else "0")
            )
        }
        altyazilar.forEachIndexed { sira, alt ->
            argumanlar.addAll(listOf("-metadata:s:s:$sira", "language=${alt.second}"))
            argumanlar.addAll(listOf("-disposition:s:$sira", "0"))
        }

        argumanlar.addAll(listOf("-c", "copy", "-f", "matroska", cikti.absolutePath))

        val (kod, _) = calistir(context, argumanlar)
        return kod == 0 && cikti.length() > 0
    }
}
