package com.vdp.app.data.prime

import android.annotation.SuppressLint
import android.content.Context
import android.os.Handler
import android.os.Looper
import android.view.ViewGroup
import android.webkit.CookieManager
import android.webkit.WebResourceError
import android.webkit.WebResourceRequest
import android.webkit.WebView
import android.webkit.WebViewClient
import android.widget.FrameLayout

// Giriş sayfası tek bir WebView üzerinde yaşar
// Ekran yeniden çizilse de sayfa ve girilen bilgiler korunur
object PrimeGirisWeb {

    const val ADRES = "https://www.primevideo.com/gp/video/storefront"

    // Sayfanın giriş durumunu okur: yok / hazir / giris
    // Çerez tek başına yetmez; önce sayfanın kendi başlık alanına bakılır
    const val DURUM_BETIGI = """(function(){
  var yol = location.pathname || '';
  if (/\/ap\/(signin|register)|signin/i.test(yol)) return 'yok';
  if (document.querySelector('#ap_email, input[name="email"], form[name="signIn"]')) return 'yok';

  var kapsam = document.querySelector('header, nav, #navbar, #nav-belt');
  var basliklar = kapsam ? (kapsam.innerText || '').slice(0, 800) : '';
  if (/Oturum aç|Giriş yap|Sign in/i.test(basliklar)) return 'yok';

  var profil = document.querySelector(
    '[data-testid*="account" i], [data-testid*="profile" i], ' +
    '[aria-label*="Profil" i], [aria-label*="Profile" i], ' +
    'a[href*="/profile"], img[alt*="Profil" i], img[alt*="Profile" i]'
  );
  if (profil) return 'giris';

  // Son çare: yalnızca girişte yazılan çerez
  if (/session-token=[^;]{20,}/.test(document.cookie || '')) return 'giris';

  return 'hazir';
})()"""

    // Yoklama sıklığı ve üst sınırı
    private const val ARALIK = 800L
    private const val EN_FAZLA = 30_000L

    private var kap: FrameLayout? = null
    private var webView: WebView? = null
    private val isleyici = Handler(Looper.getMainLooper())

    private var onGiris: (() -> Unit)? = null
    private var onDurum: ((String) -> Unit)? = null

    private var yoklama = false
    private var onay = 0
    private var bildirildi = false
    private var baslama = 0L

    // Ekran tarafındaki geri çağrıları bağlar
    fun baglan(onGiris: () -> Unit, onDurum: (String) -> Unit) {
        this.onGiris = onGiris
        this.onDurum = onDurum
    }

    // Giriş görünümü hazır mı
    fun ekli(): Boolean = webView != null

    // Kalıcı görünüm kabı; aynı kap her seferinde geri verilir
    @SuppressLint("SetJavaScriptEnabled")
    fun konteyner(context: Context): FrameLayout {
        val mevcut = kap
        if (mevcut != null && webView != null) return mevcut

        val uygulama = context.applicationContext
        val kutu = FrameLayout(uygulama)
        val w = WebView(uygulama)

        w.settings.javaScriptEnabled = true
        w.settings.domStorageEnabled = true
        w.settings.databaseEnabled = true
        w.settings.userAgentString = PrimeSession.MASAUSTU_UA
        w.settings.loadWithOverviewMode = true
        w.settings.useWideViewPort = true
        w.settings.setSupportZoom(false)
        w.settings.mediaPlaybackRequiresUserGesture = false

        val yonetici = CookieManager.getInstance()
        yonetici.setAcceptCookie(true)
        yonetici.setAcceptThirdPartyCookies(w, true)

        w.webViewClient = object : WebViewClient() {
            override fun onPageFinished(gorsel: WebView, url: String) {
                // Yeni sayfa geldi, tespit yeniden kurulur
                bildirildi = false
                onDurum?.invoke("kontrol")
                basla(gorsel)
            }

            override fun onReceivedError(
                gorsel: WebView,
                istek: WebResourceRequest,
                kusur: WebResourceError
            ) {
                if (istek.isForMainFrame) onDurum?.invoke("hata")
            }
        }

        kutu.addView(
            w,
            FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT
            )
        )

        kap = kutu
        webView = w

        // Kayıtlı çerez varsa tarayıcıya geri yazılır, sonra sayfa açılır
        PrimeSession.kavanozaYaz(uygulama)
        w.loadUrl(ADRES)

        return kutu
    }

    // Açık sayfayı yoklamaya alır
    fun izle() {
        val w = webView ?: return
        if (yoklama) return
        basla(w)
    }

    // Sayfayı yeniden yükler
    fun yenidenYukle() {
        durdur()
        bildirildi = false
        onay = 0
        webView?.reload()
    }

    // Elle doğrulama isteği
    fun elleDene() {
        onGiris?.invoke()
    }

    // Yoklamayı durdurur
    fun durdur() {
        yoklama = false
        isleyici.removeCallbacksAndMessages(null)
    }

    // Görünümü tamamen kapatır
    fun birak() {
        durdur()
        bildirildi = false
        onay = 0
        kap?.removeAllViews()
        webView?.destroy()
        webView = null
        kap = null
    }

    private fun basla(w: WebView) {
        durdur()
        yoklama = true
        onay = 0
        baslama = System.currentTimeMillis()
        isleyici.postDelayed(yokla, 1200)
    }

    private val yokla = object : Runnable {
        override fun run() {
            if (!yoklama) return
            val w = webView ?: return

            if (System.currentTimeMillis() - baslama > EN_FAZLA) {
                durdur()
                return
            }

            w.evaluateJavascript(DURUM_BETIGI) { ham ->
                if (!yoklama) return@evaluateJavascript

                when (ham?.trim()?.trim('"') ?: "") {
                    "giris" -> {
                        onay++
                        // İki kez üst üste doğrulanmadan harekete geçilmez
                        if (onay >= 2) {
                            durdur()
                            if (!bildirildi) {
                                bildirildi = true
                                onGiris?.invoke()
                            }
                            return@evaluateJavascript
                        }
                    }

                    "yok" -> onay = 0

                    else -> {
                        // Sayfa hâlâ hazırlanıyor, bekle
                    }
                }

                isleyici.postDelayed(this, ARALIK)
            }
        }
    }
}
