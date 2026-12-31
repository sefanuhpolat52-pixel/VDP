package com.vdp.app.data.prime

import android.annotation.SuppressLint
import android.content.Context
import android.view.View
import android.webkit.CookieManager
import android.webkit.JavascriptInterface
import android.webkit.WebChromeClient
import android.webkit.WebView
import android.webkit.WebViewClient
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import org.json.JSONArray
import org.json.JSONObject

// Sayfanın kendi oynatıcısı MPD ve lisans adresini üretir
// Görünmez WebView sayfayı açar, oynatmayı zorlar, gelen yanıtı okur
object KaynakYakala {

    private const val BETIK = """(function(){
  if (window.__vdpKuruldu) return "kurulu";
  window.__vdpKuruldu = true;
  function bildir(u, g, tur) {
    try { AndroidKopru.yakala(String(u), String(g || ""), String(tur)); } catch (e) {}
  }
  var ilgi = /GetPlaybackResources|manifest|\.mpd|license/i;
  var of = window.fetch;
  if (of) {
    window.fetch = function () {
      var u = arguments[0];
      if (ilgi.test(String(u))) bildir(u, "", "istek");
      var s = of.apply(this, arguments);
      try {
        s.then(function (y) {
          y.clone().text().then(function (t) {
            if (ilgi.test(String(u))) bildir(u, t, "yanit");
          }).catch(function(){});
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
    if (ilgi.test(String(x.__u))) bildir(x.__u, "", "istek");
    x.addEventListener('load', function () {
      try { if (ilgi.test(String(x.__u))) bildir(x.__u, x.responseText, "yanit"); } catch (e) {}
    });
    return os.apply(this, arguments);
  };
  return "kuruldu";
})()"""

    // Oynat düğmesini önce seçiciyle, olmazsa metinle arar
    private const val OYNAT_BETIGI = """(function(){
  function tik(d) { try { d.click(); return true; } catch (e) { return false; } }
  var seciciler = [
    '[data-testid="play-button"]',
    'button[aria-label*="Oynat"]',
    'button[aria-label*="Play"]',
    '[data-testid*=play] button',
    'a[href*="/player/"]',
    '.play-btn'
  ];
  for (var i = 0; i < seciciler.length; i++) {
    var d = document.querySelector(seciciler[i]);
    if (d && tik(d)) return "basti";
  }
  var dugmeler = document.querySelectorAll('button, a, div[role="button"]');
  for (var j = 0; j < dugmeler.length && j < 400; j++) {
    var t = (dugmeler[j].innerText || "").toLowerCase();
    if (t.indexOf("oynat") >= 0 || t.indexOf("play") >= 0) {
      if (tik(dugmeler[j])) return "basti";
    }
  }
  return "yok";
})()"""

    private val MANIFEST =
        listOf("manifest", "manifesturl", "mpd", "mpdurl", "dashmanifest", "playbackurl")
    private val LISANS = listOf("license", "licenseurl", "widevinelicenseurl", "drmlicenseurl")
    private val SES_ANAHTAR = listOf("audiotracks", "audiotracklist")
    private val ALT_ANAHTAR = listOf("subtitleurls", "subtitletracks")

    private val gorulen = ArrayDeque<String>()

    private fun kaydet(metin: String) {
        synchronized(gorulen) {
            gorulen.addLast(metin.take(120))
            while (gorulen.size > 12) gorulen.removeFirst()
        }
    }

    private fun adres(deger: Any?): String {
        if (deger is String) return if (deger.startsWith("http")) deger else ""
        if (deger is JSONObject) {
            for (anahtar in listOf("url", "manifestUrl", "licenseUrl", "value", "src")) {
                val bulunan = adres(deger.opt(anahtar))
                if (bulunan.isNotEmpty()) return bulunan
            }
        }
        return ""
    }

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
            val dugum = yigin.removeLast()

            if (dugum is JSONObject) {
                val anahtarlar = dugum.keys()
                while (anahtarlar.hasNext()) {
                    val anahtar = anahtarlar.next()
                    val kucuk = anahtar.lowercase()
                    val deger = dugum.opt(anahtar)

                    if (kucuk in MANIFEST) {
                        val bulunan = adres(deger)
                        if (bulunan.isNotEmpty()) {
                            if (mpd.isEmpty() || (bulunan.contains(".mpd") && !mpd.contains(".mpd"))) {
                                mpd = bulunan
                            }
                        }
                    } else if (kucuk in LISANS) {
                        val bulunan = adres(deger)
                        if (bulunan.isNotEmpty() && lisans.isEmpty()) lisans = bulunan
                    } else if (kucuk.contains("pssh") && deger is String && deger.isNotBlank()) {
                        if (pssh.isEmpty()) pssh = deger
                    } else if (kucuk in SES_ANAHTAR && deger is JSONArray) {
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
                    } else if (kucuk in ALT_ANAHTAR && deger is JSONArray) {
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

                    if (deger is JSONObject || deger is JSONArray) yigin.addLast(deger)
                }
                continue
            }

            if (dugum is JSONArray) {
                for (sira in 0 until dugum.length()) {
                    val ic = dugum.opt(sira)
                    if (ic is JSONObject || ic is JSONArray) yigin.addLast(ic)
                }
            }
        }

        if (mpd.isEmpty()) return null
        return PrimeKaynak(mpd, lisans, pssh, sesler, altyazilar)
    }

    @SuppressLint("SetJavaScriptEnabled")
    suspend fun al(context: Context, kimlik: String): PrimeSonuc<PrimeKaynak> =
        withContext(Dispatchers.Main) {
            synchronized(gorulen) { gorulen.clear() }

            val sonuc = CompletableDeferred<PrimeSonuc<PrimeKaynak>>()
            val uygulama = context.applicationContext
            var tiklama = "denenmedi"
            var ilerleme = 0
            var sayfa = ""

            val web = WebView(uygulama)
            val zamanlayici = CoroutineScope(Dispatchers.Main)

            try {
                web.settings.javaScriptEnabled = true
                web.settings.domStorageEnabled = true
                web.settings.databaseEnabled = true
                web.settings.mediaPlaybackRequiresUserGesture = false
                web.settings.userAgentString = PrimeSession.MASAUSTU_UA

                // Ekrana bağlı olmadığı için ölçü elle verilir
                web.measure(
                    View.MeasureSpec.makeMeasureSpec(1080, View.MeasureSpec.EXACTLY),
                    View.MeasureSpec.makeMeasureSpec(1920, View.MeasureSpec.EXACTLY)
                )
                web.layout(0, 0, 1080, 1920)

                val cerez = PrimeSession.cerez(uygulama)
                if (!cerez.isNullOrBlank()) {
                    val yonetici = CookieManager.getInstance()
                    yonetici.setAcceptCookie(true)
                    for (parca in cerez.split(";")) {
                        val temiz = parca.trim()
                        if (temiz.contains("=")) {
                            yonetici.setCookie("https://www.primevideo.com", temiz)
                        }
                    }
                    yonetici.flush()
                }

                web.addJavascriptInterface(object {
                    @JavascriptInterface
                    fun yakala(url: String, govde: String, tur: String) {
                        kaydet("$tur: $url")
                        if (tur != "yanit" || govde.isBlank()) return
                        if (sonuc.isCompleted) return

                        val kaynak = coz(govde) ?: return
                        if (kaynak.mpd.isBlank()) return
                        sonuc.complete(PrimeSonuc.Basarili(kaynak))
                    }
                }, "AndroidKopru")

                web.webChromeClient = object : WebChromeClient() {
                    override fun onProgressChanged(gorsel: WebView?, yeni: Int) {
                        ilerleme = yeni
                    }
                }

                web.webViewClient = object : WebViewClient() {
                    override fun onPageStarted(
                        gorsel: WebView,
                        url: String?,
                        favicon: android.graphics.Bitmap?
                    ) {
                        sayfa = url ?: ""
                        gorsel.evaluateJavascript(BETIK, null)
                    }

                    override fun onPageFinished(gorsel: WebView, url: String?) {
                        sayfa = url ?: ""
                        gorsel.evaluateJavascript(BETIK, null)
                    }
                }

                // Kanca ve tıklama, sayfa bitmese de düzenli denenir
                zamanlayici.launch {
                    repeat(26) {
                        delay(1500)
                        if (sonuc.isCompleted) return@launch
                        web.evaluateJavascript(BETIK, null)
                        web.evaluateJavascript(OYNAT_BETIGI) { cevap ->
                            if (cevap != null && cevap.contains("basti")) tiklama = "basti"
                        }
                    }
                }

                web.loadUrl("https://www.primevideo.com/detail/$kimlik")

                withTimeoutOrNull(42_000) { sonuc.await() } ?: run {
                    val liste = synchronized(gorulen) { gorulen.joinToString(" | ") }
                    PrimeSonuc.Hata(
                        "yakalanan istek yok (tiklama=$tiklama, ilerleme=$ilerleme, " +
                            "sayfa=$sayfa, gorulen=${if (liste.isBlank()) "yok" else liste})"
                    )
                }
            } catch (hata: Exception) {
                PrimeSonuc.Hata("yakalama hatası: ${hata.javaClass.simpleName}: ${hata.message}")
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
