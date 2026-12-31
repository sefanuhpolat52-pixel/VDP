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
// Görünmez WebView sayfayı açar, oynat düğmesine basar, gelen yanıtı okur
object KaynakYakala {

    // fetch ve XHR sarılır; ilgili istek ve yanıt köprüye gönderilir
    private const val BETIK = """(function(){
  if (window.__vdpKuruldu) return;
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
})()"""

    // Oynat düğmesini arar ve basar
    private const val OYNAT_BETIGI = """(function(){
  if (window.__vdpOynat) return "zaten";
  window.__vdpOynat = true;
  var seciciler = [
    '[data-testid="play-button"]',
    '[data-testid*=play] button',
    'button[aria-label*="Oynat"]',
    'button[aria-label*="Play"]',
    'a[href*="/player/"]',
    '.play-btn'
  ];
  var bulundu = false;
  function dene() {
    for (var i = 0; i < seciciler.length; i++) {
      var d = document.querySelector(seciciler[i]);
      if (d) { d.click(); bulundu = true; return; }
    }
  }
  dene();
  var n = 0;
  var t = setInterval(function () {
    if (bulundu || n++ > 24) { clearInterval(t); return; }
    dene();
  }, 500);
  return bulundu ? "basti" : "dugme yok";
})()"""

    private val MANIFEST =
        listOf("manifest", "manifesturl", "mpd", "mpdurl", "dashmanifest", "playbackurl")
    private val LISANS = listOf("license", "licenseurl", "widevinelicenseurl", "drmlicenseurl")
    private val SES_ANAHTAR = listOf("audiotracks", "audiotracklist")
    private val ALT_ANAHTAR = listOf("subtitleurls", "subtitletracks")

    // Teşhis için tutulan kısa liste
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

    // Sayfayı açar, oynatmayı başlatır, ilk uygun yanıtı döndürür
    @SuppressLint("SetJavaScriptEnabled")
    suspend fun al(context: Context, kimlik: String): PrimeSonuc<PrimeKaynak> =
        withContext(Dispatchers.Main) {
            synchronized(gorulen) { gorulen.clear() }

            val sonuc = CompletableDeferred<PrimeSonuc<PrimeKaynak>>()
            val uygulama = context.applicationContext
            var oynatDurumu = "denenmedi"
            var sayfa = ""

            val web = WebView(uygulama)
            try {
                web.settings.javaScriptEnabled = true
                web.settings.domStorageEnabled = true
                web.settings.databaseEnabled = true
                web.settings.mediaPlaybackRequiresUserGesture = false
                web.settings.userAgentString = PrimeSession.MASAUSTU_UA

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

                        // Sayfa yerleşsin, sonra oynat düğmesine bas
                        gorsel.postDelayed({
                            gorsel.evaluateJavascript(BETIK, null)
                            gorsel.evaluateJavascript(OYNAT_BETIGI) { cevap ->
                                oynatDurumu = cevap ?: "cevapsiz"
                            }
                        }, 2500)
                    }
                }

                web.loadUrl("https://www.primevideo.com/detail/$kimlik")

                withTimeoutOrNull(45_000) { sonuc.await() } ?: run {
                    val liste = synchronized(gorulen) { gorulen.joinToString(" | ") }
                    PrimeSonuc.Hata(
                        "yakalanan istek yok (oynat=$oynatDurumu, sayfa=$sayfa, " +
                            "gorulen=${if (liste.isBlank()) "yok" else liste})"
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
