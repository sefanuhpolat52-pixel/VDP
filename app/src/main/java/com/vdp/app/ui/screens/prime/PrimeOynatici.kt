package com.vdp.app.ui.screens.prime

import android.annotation.SuppressLint
import android.content.Context
import android.os.Handler
import android.os.Looper
import android.view.View
import android.view.ViewGroup
import android.webkit.CookieManager
import android.webkit.WebChromeClient
import android.webkit.WebResourceError
import android.webkit.WebResourceRequest
import android.webkit.WebView
import android.webkit.WebViewClient
import android.widget.FrameLayout
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import com.vdp.app.data.model.Platform
import com.vdp.app.data.prime.PrimeSession
import com.vdp.app.ui.theme.Aralik

// Prime'ın kendi oynatıcısını açar; oturum çerezleri taşınır
class PrimeOynatici {

    companion object {

        // Sayfadaki oynat düğmesini sırayla arar
        const val OYNAT_BETIGI = """(function(){
  var adaylar = [
    '[data-testid*=play] button',
    '[data-testid*=Play]',
    'button[aria-label*="Oynat"]',
    'button[aria-label*="Play"]',
    '.play-btn',
    'a[href*="/player/"]'
  ];
  for (var i = 0; i < adaylar.length; i++) {
    var d = document.querySelector(adaylar[i]);
    if (d) { d.click(); return 'ok'; }
  }
  return 'yok';
})()"""

        // Kayıtlı çerezleri WebView kavanozuna yazar
        fun cerezYaz(context: Context, yonetici: CookieManager) {
            val cerez = PrimeSession.cerez(context) ?: return
            yonetici.setAcceptCookie(true)
            for (parca in cerez.split(";")) {
                val temiz = parca.trim()
                if (temiz.isEmpty() || !temiz.contains("=")) continue
                yonetici.setCookie("https://www.primevideo.com", temiz)
            }
            yonetici.flush()
        }
    }
}

// Tam ekran oynatıcı katmanı
@SuppressLint("SetJavaScriptEnabled")
@Composable
fun PrimeOynaticiEkrani(kimlik: String, baslik: String, onKapat: () -> Unit) {
    val context = LocalContext.current
    val kap = remember { FrameLayout(context) }
    var webView by remember { mutableStateOf<WebView?>(null) }
    var yukleniyor by remember { mutableStateOf(true) }
    var hata by remember { mutableStateOf<String?>(null) }

    DisposableEffect(Unit) {
        onDispose {
            webView?.destroy()
            webView = null
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = Aralik.s, vertical = Aralik.s),
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconButton(onClick = onKapat) {
                Icon(Icons.Filled.ArrowBack, contentDescription = "Geri", tint = Color.White)
            }
            Text(
                baslik.ifBlank { "Oynatıcı" },
                style = MaterialTheme.typography.bodyMedium,
                color = Color.White,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f)
            )
            IconButton(onClick = { webView?.evaluateJavascript(PrimeOynatici.OYNAT_BETIGI) { } }) {
                Icon(Icons.Filled.PlayArrow, contentDescription = "Oynat", tint = Platform.PRIME.renk)
            }
        }

        Box(modifier = Modifier.fillMaxSize()) {
            AndroidView(
                modifier = Modifier.fillMaxSize(),
                factory = { baglam ->
                    kap.removeAllViews()

                    val w = WebView(baglam).apply {
                        settings.javaScriptEnabled = true
                        settings.domStorageEnabled = true
                        settings.mediaPlaybackRequiresUserGesture = false
                        settings.userAgentString = PrimeSession.MASAUSTU_UA

                        val yonetici = CookieManager.getInstance()
                        yonetici.setAcceptThirdPartyCookies(this, true)
                        PrimeOynatici.cerezYaz(baglam, yonetici)

                        webChromeClient = object : WebChromeClient() {
                            // Tam ekran video isteği gelirse görünüm kaba eklenir
                            override fun onShowCustomView(gorsel: View, geri: CustomViewCallback) {
                                kap.removeAllViews()
                                kap.addView(
                                    gorsel,
                                    FrameLayout.LayoutParams(
                                        ViewGroup.LayoutParams.MATCH_PARENT,
                                        ViewGroup.LayoutParams.MATCH_PARENT
                                    )
                                )
                            }

                            override fun onHideCustomView() {
                                kap.removeAllViews()
                                webView?.let {
                                    kap.addView(
                                        it,
                                        FrameLayout.LayoutParams(
                                            ViewGroup.LayoutParams.MATCH_PARENT,
                                            ViewGroup.LayoutParams.MATCH_PARENT
                                        )
                                    )
                                }
                            }
                        }

                        webViewClient = object : WebViewClient() {
                            override fun onPageFinished(gorsel: WebView, url: String) {
                                yukleniyor = false
                                // Sayfa oturunca oynatma bir kez denenir
                                Handler(Looper.getMainLooper()).postDelayed({
                                    gorsel.evaluateJavascript(PrimeOynatici.OYNAT_BETIGI) { }
                                }, 1800)
                            }

                            override fun onReceivedError(
                                gorsel: WebView,
                                istek: WebResourceRequest,
                                kusur: WebResourceError
                            ) {
                                if (istek.isForMainFrame) {
                                    hata = "Sayfa açılamadı: ${kusur.description}"
                                    yukleniyor = false
                                }
                            }
                        }

                        webView = this
                        loadUrl("https://www.primevideo.com/detail/$kimlik")
                    }

                    kap.addView(
                        w,
                        FrameLayout.LayoutParams(
                            ViewGroup.LayoutParams.MATCH_PARENT,
                            ViewGroup.LayoutParams.MATCH_PARENT
                        )
                    )
                    kap
                }
            )

            if (yukleniyor) {
                Column(
                    modifier = Modifier.fillMaxSize(),
                    verticalArrangement = Arrangement.Center,
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    CircularProgressIndicator(color = Platform.PRIME.renk)
                    Spacer(Modifier.size(Aralik.m))
                    Text(
                        "Oynatıcı hazırlanıyor",
                        style = MaterialTheme.typography.bodySmall,
                        color = Color.White
                    )
                }
            }

            hata?.let { mesaj ->
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(Aralik.xl),
                    verticalArrangement = Arrangement.Center,
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Text(mesaj, style = MaterialTheme.typography.bodySmall, color = Color.White)
                    Spacer(Modifier.size(Aralik.m))
                    Text(
                        "Sağ üstteki oynat düğmesini dene",
                        style = MaterialTheme.typography.bodySmall,
                        color = Color.Gray
                    )
                    Spacer(Modifier.width(Aralik.s))
                }
            }
        }
    }
}
