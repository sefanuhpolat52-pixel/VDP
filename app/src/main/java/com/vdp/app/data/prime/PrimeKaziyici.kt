package com.vdp.app.data.prime

import android.annotation.SuppressLint
import android.content.Context
import android.os.Handler
import android.os.Looper
import android.view.View
import android.webkit.CookieManager
import android.webkit.WebResourceError
import android.webkit.WebResourceRequest
import android.webkit.WebView
import android.webkit.WebViewClient
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import org.json.JSONArray
import org.json.JSONTokener
import kotlin.coroutines.resume

// Prime sayfaları görünmez bir WebView ile açılır, içerik JS ile okunur
// Böylece bilinmeyen API adreslerine bağımlılık kalmaz
class PrimeKaziyici {

    sealed interface Ham {
        data class Basarili(val json: String) : Ham
        data class Hata(val mesaj: String, val oturum: Boolean = false) : Ham
    }

    companion object {

        // Sayfa açıldıktan sonra ne sıklıkla yoklanacağı
        private const val ARALIK = 500L

        // Tek sayfa için en fazla yoklama süresi
        private const val EN_FAZLA = 12_000L

        // Tek sayfa için üst sınır
        private const val TAM_ZAMAN = 18_000L

        // Tüm adresler için toplam bütçe
        private const val TOPLAM_BUTCE = 30_000L

        // Ana sayfa adresleri
        val ANA = listOf(
            "https://www.primevideo.com/",
            "https://www.primevideo.com/storefront"
        )

        // Sayfada giriş duvarı var mı
        const val GIRIS_BETIGI = """(function(){
  var yol = location.pathname || '';
  if (/\/ap\/(signin|register)|signin/i.test(yol)) return 'yok';
  if (document.querySelector('#ap_email, input[name="email"], form[name="signIn"]')) return 'yok';
  return 'var';
})()"""

        // Sayfadaki başlık bağlantılarını raflara göre toplar
        const val BASLIK_BETIGI = """(function(){
  var gruplar = {};
  var gorulen = {};
  function rafAdi(a){
    var p = a;
    for (var i = 0; i < 9 && p; i++) {
      p = p.parentElement;
      if (!p) break;
      var h = p.querySelector('h2,h3,[data-testid*=header],[class*=header]');
      if (h) {
        var t = (h.textContent || '').trim();
        if (t && t.length < 70) return t;
      }
    }
    return 'Öne çıkanlar';
  }
  var baglar = document.querySelectorAll('a[href*="/detail/"]');
  for (var i = 0; i < baglar.length; i++) {
    var a = baglar[i];
    var m = (a.getAttribute('href') || '').match(/\/detail\/([A-Za-z0-9]{8,})/);
    if (!m) continue;
    var k = m[1];
    if (gorulen[k]) continue;
    var img = a.querySelector('img');
    var ad = (a.getAttribute('aria-label') || '').trim();
    if (!ad && img) ad = (img.getAttribute('alt') || '').trim();
    if (!ad) ad = (a.textContent || '').trim();
    if (!ad) continue;
    gorulen[k] = 1;
    var raf = rafAdi(a);
    if (!gruplar[raf]) gruplar[raf] = { ad: raf, ogeler: [] };
    gruplar[raf].ogeler.push({
      kimlik: k,
      ad: ad.substring(0, 120),
      kapak: img ? (img.getAttribute('src') || img.getAttribute('data-src') || '') : '',
      yil: '',
      tur: ''
    });
  }
  var cikti = [];
  for (var anahtar in gruplar) {
    if (gruplar[anahtar].ogeler.length > 0) cikti.push(gruplar[anahtar]);
  }
  return JSON.stringify(cikti);
})()"""

        // Detay sayfasından başlık, özet ve bölümleri toplar
        const val DETAY_BETIGI = """(function(){
  function metin(secici){
    var d = document.querySelector(secici);
    if (!d) return '';
    return ((d.getAttribute('content') || d.textContent) || '').trim();
  }
  var kimlik = (location.pathname.match(/\/detail\/([A-Za-z0-9]{8,})/) || [])[1] || '';
  var ad = metin('h1');
  if (!ad) ad = metin('meta[property="og:title"]');
  var ozet = metin('meta[name="description"]');
  if (!ozet) ozet = metin('meta[property="og:description"]');
  var kapak = metin('meta[property="og:image"]');

  var bolumler = [];
  var gorulen = {};
  var kapsam = document.querySelectorAll('[data-testid*=episode] a[href*="/detail/"]');
  if (kapsam.length === 0) kapsam = document.querySelectorAll('a[href*="/detail/"]');

  for (var i = 0; i < kapsam.length; i++) {
    var a = kapsam[i];
    var m = (a.getAttribute('href') || '').match(/\/detail\/([A-Za-z0-9]{8,})/);
    if (!m) continue;
    var k = m[1];
    if (k === kimlik || gorulen[k]) continue;
    var etiket = (a.getAttribute('aria-label') || '').trim();
    var yazi = (a.textContent || '').trim();
    var bas = etiket || yazi;
    if (!bas || bas.length > 140) continue;
    gorulen[k] = 1;
    var sezon = 1;
    var no = bolumler.length + 1;
    var desen = bas.match(/(\d+)\s*\.?\s*[Ss]ezon\D{0,4}(\d+)/);
    if (desen) {
      sezon = parseInt(desen[1], 10);
      no = parseInt(desen[2], 10);
    } else {
      var sade = bas.match(/^(\d+)\s*[\.\-]/);
      if (sade) no = parseInt(sade[1], 10);
    }
    bolumler.push({
      kimlik: k,
      sezon: sezon,
      no: no,
      ad: bas.substring(0, 120),
      sure: ''
    });
  }

  if (!ad) return JSON.stringify([]);
  return JSON.stringify([{
    baslik: { kimlik: kimlik, ad: ad.substring(0, 160), kapak: kapak, yil: '', tur: '' },
    ozet: ozet.substring(0, 1500),
    bolumler: bolumler
  }]);
})()"""

        // Hata durumunu ortak sonuca çevirir
        fun hata(ham: Ham.Hata): PrimeSonuc<Nothing> =
            if (ham.oturum) PrimeSonuc.OturumBitti else PrimeSonuc.Hata(ham.mesaj)
    }

    // Adresler sırayla denenir, ilk dolu sonuç döner
    suspend fun cek(context: Context, adresler: List<String>, betik: String): Ham {
        val baslangic = System.currentTimeMillis()
        var son: Ham = Ham.Hata("Sayfa açılamadı")

        for (adres in adresler) {
            if (System.currentTimeMillis() - baslangic > TOPLAM_BUTCE) break
            val sonuc = tek(context, adres, betik)
            if (sonuc is Ham.Basarili && doluMu(sonuc.json)) return sonuc
            son = sonuc
            if (sonuc is Ham.Hata && sonuc.oturum) return sonuc
        }
        return son
    }

    private fun doluMu(json: String): Boolean = try {
        JSONArray(json).length() > 0
    } catch (_: Exception) {
        false
    }

    // Kayıtlı çerezler tarayıcı kavanozuna yazılır
    private fun cerezYaz(context: Context) {
        CookieManager.getInstance().setAcceptCookie(true)
        PrimeSession.kavanozaYaz(context)
    }

    // evaluateJavascript sonucu JSON metnine çevrilir
    private fun coz(ham: String?): String? {
        if (ham == null || ham == "null") return null
        return try {
            JSONTokener(ham).nextValue() as? String
        } catch (_: Exception) {
            null
        }
    }

    // Giriş duvarına düşüldü mü
    private fun girisDuvarinda(url: String): Boolean =
        url.contains("/ap/signin") || url.contains("/ap/register") || url.contains("signin")

    @SuppressLint("SetJavaScriptEnabled")
    private suspend fun tek(context: Context, adres: String, betik: String): Ham =
        withContext(Dispatchers.Main) {
            cerezYaz(context)
            var webView: WebView? = null
            try {
                val sonuc = withTimeoutOrNull<Ham>(TAM_ZAMAN) {
                    suspendCancellableCoroutine<Ham> { islem ->
                        val w = WebView(context.applicationContext)
                        webView = w

                        w.settings.javaScriptEnabled = true
                        w.settings.domStorageEnabled = true
                        w.settings.userAgentString = PrimeSession.MASAUSTU_UA
                        w.settings.loadWithOverviewMode = true
                        w.settings.useWideViewPort = true

                        CookieManager.getInstance().setAcceptThirdPartyCookies(w, true)

                        // Görünmez WebView'in ölçüsü verilir ki sayfa normal yerleşsin
                        val genislik = View.MeasureSpec.makeMeasureSpec(1080, View.MeasureSpec.EXACTLY)
                        val yukseklik = View.MeasureSpec.makeMeasureSpec(1920, View.MeasureSpec.EXACTLY)
                        w.measure(genislik, yukseklik)
                        w.layout(0, 0, 1080, 1920)

                        val isleyici = Handler(Looper.getMainLooper())
                        var adim = 0
                        var durdu = false

                        fun bitir(deger: Ham) {
                            if (durdu) return
                            durdu = true
                            isleyici.removeCallbacksAndMessages(null)
                            if (!islem.isCompleted) islem.resume(deger)
                        }

                        // Başlık bulunamadıysa önce giriş duvarına bakılır
                        fun bosSayfa() {
                            w.evaluateJavascript(GIRIS_BETIGI) { ham ->
                                if (coz(ham) == "yok") {
                                    bitir(Ham.Hata("Oturum geçersiz", oturum = true))
                                } else {
                                    bitir(Ham.Hata("Sayfada başlık bulunamadı"))
                                }
                            }
                        }

                        val yokla = object : Runnable {
                            override fun run() {
                                if (durdu) return
                                adim++
                                w.evaluateJavascript(betik) { ham ->
                                    val metin = coz(ham)
                                    if (metin != null && doluMu(metin)) {
                                        bitir(Ham.Basarili(metin))
                                    } else if (adim * ARALIK >= EN_FAZLA) {
                                        bosSayfa()
                                    } else {
                                        isleyici.postDelayed(this, ARALIK)
                                    }
                                }
                            }
                        }

                        w.webViewClient = object : WebViewClient() {
                            override fun onPageFinished(gorsel: WebView, url: String) {
                                if (girisDuvarinda(url)) {
                                    bitir(Ham.Hata("Oturum geçersiz", oturum = true))
                                    return
                                }
                                isleyici.postDelayed(yokla, 1500)
                            }

                            override fun onReceivedError(
                                gorsel: WebView,
                                istek: WebResourceRequest,
                                hata: WebResourceError
                            ) {
                                if (istek.isForMainFrame) {
                                    bitir(Ham.Hata("Sayfa yüklenemedi: ${hata.description}"))
                                }
                            }
                        }

                        islem.invokeOnCancellation { isleyici.removeCallbacksAndMessages(null) }
                        w.loadUrl(adres)
                    }
                }
                sonuc ?: Ham.Hata("Zaman aşımı")
            } catch (hata: Exception) {
                Ham.Hata("Kazıma hatası: ${hata.message}")
            } finally {
                webView?.destroy()
            }
        }
}
