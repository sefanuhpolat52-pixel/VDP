package com.vdp.app.data.prime

import android.annotation.SuppressLint
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.net.Uri
import android.view.View
import android.view.ViewGroup
import android.webkit.CookieManager
import android.webkit.WebChromeClient
import android.webkit.WebResourceError
import android.webkit.WebResourceRequest
import android.webkit.WebView
import android.webkit.WebViewClient
import android.widget.FrameLayout

// Prime sitesi tek bir WebView üzerinde yaşar
// Ekran değişse de sayfa ve girilen bilgiler korunur, dönünce kaldığı yerden devam eder
object PrimeGirisWeb {

    const val ADRES = "https://www.primevideo.com/gp/video/storefront"

    private var kap: FrameLayout? = null
    private var webView: WebView? = null

    // Tam ekran video katmanı
    private var tamEkran: View? = null
    private var tamEkranGeri: WebChromeClient.CustomViewCallback? = null

    private var onDurum: ((String) -> Unit)? = null
    private var onIlerleme: ((Int) -> Unit)? = null

    // Ekran tarafındaki geri çağrıları bağlar
    fun baglan(onDurum: (String) -> Unit, onIlerleme: (Int) -> Unit) {
        this.onDurum = onDurum
        this.onIlerleme = onIlerleme
    }

    // Ekran ayrılırken bağları çözer, sayfa yaşamaya devam eder
    fun cozuldu() {
        onDurum = null
        onIlerleme = null
    }

    fun ekli(): Boolean = webView != null

    fun geriGidebilir(): Boolean = webView?.canGoBack() == true

    fun geri() {
        webView?.goBack()
    }

    // Açık sayfayı sistem tarayıcısında açar; WebView oynatamazsa kaçış yolu
    fun hariciAc(context: Context) {
        val adres = webView?.url ?: ADRES
        try {
            val niyet = Intent(Intent.ACTION_VIEW, Uri.parse(adres))
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            context.startActivity(niyet)
        } catch (_: Exception) {
            // Tarayıcı yoksa sessizce geç
        }
    }

    // Kalıcı görünüm kabı; aynı kap her seferinde geri verilir
    @SuppressLint("SetJavaScriptEnabled")
    fun konteyner(context: Context): FrameLayout {
        val mevcut = kap
        val acik = webView
        if (mevcut != null && acik != null) {
            (mevcut.parent as? ViewGroup)?.removeView(mevcut)
            return mevcut
        }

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
        w.settings.javaScriptCanOpenWindowsAutomatically = true

        val yonetici = CookieManager.getInstance()
        yonetici.setAcceptCookie(true)
        yonetici.setAcceptThirdPartyCookies(w, true)

        w.webChromeClient = object : WebChromeClient() {
            override fun onProgressChanged(gorsel: WebView, ilerleme: Int) {
                onIlerleme?.invoke(ilerleme)
            }

            // Oynatıcı tam ekran katmanı ister; karşılık verilmezse video görünmez
            override fun onShowCustomView(gorsel: View, geri: CustomViewCallback) {
                val k = kap ?: return
                if (tamEkran != null) {
                    geri.onCustomViewHidden()
                    return
                }
                tamEkran = gorsel
                tamEkranGeri = geri
                k.addView(
                    gorsel,
                    FrameLayout.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT,
                        ViewGroup.LayoutParams.MATCH_PARENT
                    )
                )
                webView?.visibility = View.GONE
            }

            override fun onHideCustomView() {
                val k = kap ?: return
                val gorsel = tamEkran ?: return
                k.removeView(gorsel)
                tamEkran = null
                webView?.visibility = View.VISIBLE
                tamEkranGeri?.onCustomViewHidden()
                tamEkranGeri = null
            }
        }

        w.webViewClient = object : WebViewClient() {
            override fun onPageStarted(gorsel: WebView, url: String, ikon: Bitmap?) {
                onDurum?.invoke("basladi")
            }

            override fun onPageFinished(gorsel: WebView, url: String) {
                onDurum?.invoke("bitti")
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

    // Sayfayı yeniden yükler
    fun yenidenYukle() {
        webView?.reload()
    }

    // Görünümü tamamen kapatır
    fun birak() {
        cozuldu()
        tamEkran = null
        tamEkranGeri = null
        kap?.removeAllViews()
        webView?.destroy()
        webView = null
        kap = null
    }
}
