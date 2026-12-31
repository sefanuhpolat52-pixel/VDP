package com.vdp.app.data.prime

import android.annotation.SuppressLint
import android.content.Context
import android.webkit.CookieManager
import android.webkit.JavascriptInterface
import android.webkit.WebView
import android.webkit.WebViewClient
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import org.json.JSONArray
import org.json.JSONObject

// Sayfanın kendi oynatıcısı MPD ve lisans adresini üretir
// Görünmez WebView sayfayı açar, gelen yanıtı okur
object KaynakYakala {

    // fetch ve XHR sarılır; ilgili yanıt köprüye gönderilir
    private const val BETIK = """(function(){
  if (window.__vdpKuruldu) return;
  window.__vdpKuruldu = true;
  function bildir(u, g) {
    try { AndroidKopru.yakala(String(u), String(g || "")); } catch (e) {}
  }
  var ilgi = /GetPlaybackResources|manifest|\.mpd|license/i;
  var of = window.fetch;
  if (of) {
    window.fetch = function () {
      var u = arguments[0];
      var s = of.apply(this, arguments);
      try {
        s.then(function (y) {
          y.clone().text().then(function (t) { if (ilgi.test(String(u))) bildir(u, t); }).catch(function(){});
        });
      } catch (e) {}
      return s;
    };
  }
  var oo = XMLHttpRequest.prototype.open;
  var os = XMLHttpRequest.prototype.send;
  XMLHttpRequest.prototype.open = function (m, u) { this.__u = u; return oo.apply(this, arguments); };
  XMLHttpRequest.prototype.send = function () {
    var x = this;
    x.addEventListener('load', function () {
      try { if (ilgi.test(String(x.__u))) bildir(x.__u, x.responseText); } catch (e) {}
    });
    return os.apply(this, arguments);
  };
})()"""

    private val MANIFEST = listOf("manifest", "manifesturl", "mpd", "mpdurl", "dashmanifest", "playbackurl")
    private val LISANS = listOf("license", "licenseurl", "widevinelicenseurl", "drmlicenseurl")

    private fun adres(deger: Any?): String = when (deger) {
        is String -> if (deger.startsWith("http")) deger else ""
        is JSONObject -> listOf("url", "manifestUrl", "licenseUrl", "value", "src")
            .firstNotNullOfOrNull { adres(deger.opt(it)) } ?: ""

        else -> ""
    }

    // Yanıt gövdesinden kaynak alanları toplanır
    private fun coz(govde: String): PrimeKaynak? {
        val veri = try {
            JSONObject(govde)
        } catch (_: Exception) {
            return null
        }

        var mpd = ""
        var lisans = ""
        var pssh = ""
        val sesler = mutableListOf<PrimeSes>()
        val altyazilar = mutableListOf<PrimeAltyazi>()

        val yigin = ArrayDeque<Any>()
        yigin.addLast(veri)
        var adim = 0

        while (yigin.isNotEmpty() && adim < 20000) {
            adim++
            when (val dugum = yigin.removeLast()) {
                is JSONObject -> {
                    val anahtarlar = dugum.keys()
                    while (anahtarl.hasNext()) {
                        val anahtar = anahtarl.next()
                        val kucuk = anahtar.lowercase()
                        val deger = dugum.opt(anahtar)

                        when {
                            kucuk in MANIFEST -> {
                                val bulunan = adres(deger)
                                if (bulunan.isNotEmpty() && (mpd.isEmpty() || (bulunan.contains(".mpd") && !mpd.contains(".mpd")))) {
                                    mpd = bulunan
                                }
                            }

                            kucuk in LISANS -> {
                                val bulunan = adres(deger)
                                if (bulunan.isNotEmpty() && lisans.isEmpty()) lisans = bulunan
                            }

                            kucuk.contains("pssh") && deger is String && deger.isNotBlank() && pssh.isEmpty() -> {
                                pssh = deger
                            }

                            kucuk in listOf("audiotracks", "audiotracklist") && deger is JSONArray -> {
                                for (sira in 0 until deger.length()) {
                                    val ses = deger.optJSONObject(sira) ?: continue
                                    sesler.add(
                                        PrimeSes(
                                            id = ses.optString("audioTrackId"),
                                            dil = ses.optString("languageCode"),
                                            ad = ses.optString("displayName")
                                        )
                                    )
                                }
                            }

                            kucuk in listOf("subtitleurls", "subtitletracks") && deger is JSONArray -> {
                                for (sira in 0 until deger.length()) {
                                    val alt = deger.optJSONObject(sira) ?: continue
                                    var url = ""
                                    val icler = alt.optJSONArray("timedTextUrls")
                                    if (icler != null) {
                                        for (i in 0 until icler.length()) {
                                            url = adres(icler.opt(i))
                                            if (url.isNotEmpty()) break
                                        }
                                    }
                                    if (url.isEmpty()) url = adres(alt)
                                    altyazilar.add(
                                        PrimeAltyazi(
                                            dil = alt.optString("languageCode"),
                                            ad = alt.optString("displayName"),
                                            url = url
                                        )
                                    )
                                }
                            }
                        }

                        if (deger is JSONObject || deger is JSONArray) yigin.addLast(deger)
                    }
                }

                is JSONArray -> {
                    for (sira in 0 until dugum.length()) {
                        val ic = dugum.opt(sira)
                        if (ic is JSONObject || ic is JSONArray) yigin.addLast(ic)
                    }
                }
            }
        }

        if (mpd.isEmpty()) return null
        return PrimeKaynak(mpd, lisans, pssh, sesler, altyazilar)
    }

    // Sayfayı açar, ilk uygun yanıtı döndürür
    @SuppressLint("SetJavaScriptEnabled")
    suspend fun al(context: Context, kimlik: String): PrimeSonuc<PrimeKaynak> =
        withContext(Dispatchers.Main) {
            val sonuc = CompletableDeferred<PrimeSonuc<PrimeKaynak>>()
            val uygulama = context.applicationContext

            val web = WebView(uygulama).apply {
                settings.javaScriptEnabled = true
                settings.domStorageEnabled = true
                settings.mediaPlaybackRequiresUserGesture = false
                settings.userAgentString = PrimeSession.MASAUSTU_UA

                val cerez = PrimeSession.cerez(uygulama)
                if (!cerez.isNullOrBlank()) {
                    val yonetici = CookieManager.getInstance()
                    yonetici.setAcceptCookie(true)
                    for (parca in cerez.split(";")) {
                        val temiz = parca.trim()
                        if (temiz.contains("=")) yonetici.setCookie("https://www.primevideo.com", temiz)
                    }
                    yonetici.flush()
                }

                addJavascriptInterface(object {
                    @JavascriptInterface
                    fun yakala(url: String, govde: String) {
                        if (sonuc.isCompleted) return
                        val kaynak = coz(govde) ?: return
                        if (kaynak.mpd.isBlank()) return
                        sonuc.complete(PrimeSonuc.Basarili(kaynak))
                    }
                }, "AndroidKopru")

                webViewClient = object : WebViewClient() {
                    override fun onPageStarted(gorsel: WebView, url: String?, favicon: android.graphics.Bitmap?) {
                        gorsel.evaluateJavascript(BETIK, null)
                    }

                    override fun onPageFinished(gorsel: WebView, url: String?) {
                        gorsel.evaluateJavascript(BETIK, null)
                    }
                }

                loadUrl("https://www.primevideo.com/detail/$kimlik")
            }

            try {
                val cevap = withTimeoutOrNull(35_000) { sonuc.await() }
                    ?: PrimeSonuc.Hata("Yakalama zaman aşımı")
                cevap
            } finally {
                try {
                    web.stopLoading()
                    web.destroy()
                } catch (_: Exception) {
                    Unit
                }
            }
        }
}
