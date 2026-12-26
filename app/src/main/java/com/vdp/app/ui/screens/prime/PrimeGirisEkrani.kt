package com.vdp.app.ui.screens.prime

import android.annotation.SuppressLint
import android.content.Context
import android.webkit.CookieManager
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.CircularProgressIndicator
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import com.vdp.app.data.model.Platform
import com.vdp.app.data.prime.PrimeSession
import com.vdp.app.ui.theme.Aralik
import com.vdp.app.ui.theme.Vdp

// Amazon hesabıyla giriş ekranı
@SuppressLint("SetJavaScriptEnabled")
@Composable
fun PrimeGirisEkrani(onBasarili: () -> Unit) {
    val context = LocalContext.current

    var yukleniyor by remember { mutableStateOf(true) }
    var bitti by remember { mutableStateOf(false) }
    var webView by remember { mutableStateOf<WebView?>(null) }

    DisposableEffect(Unit) {
        onDispose {
            webView?.destroy()
            webView = null
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(Vdp.Zemin)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = Aralik.l, vertical = Aralik.m),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    "Prime Video girişi",
                    style = MaterialTheme.typography.titleMedium,
                    color = Vdp.Metin
                )
                Text(
                    "Amazon hesabınla giriş yap, bitince otomatik devam eder.",
                    style = MaterialTheme.typography.bodySmall,
                    color = Vdp.Soluk
                )
            }
            if (yukleniyor || bitti) {
                CircularProgressIndicator(
                    modifier = Modifier.size(18.dp),
                    strokeWidth = 2.dp,
                    color = Platform.PRIME.renk
                )
            }
        }

        AndroidView(
            modifier = Modifier.fillMaxSize(),
            factory = { baglam ->
                WebView(baglam).apply {
                    settings.javaScriptEnabled = true
                    settings.domStorageEnabled = true
                    settings.userAgentString = PrimeSession.MASAUSTU_UA
                    settings.loadWithOverviewMode = true
                    settings.useWideViewPort = true
                    settings.setSupportZoom(false)

                    CookieManager.getInstance().setAcceptCookie(true)
                    CookieManager.getInstance().setAcceptThirdPartyCookies(this, true)

                    webViewClient = object : WebViewClient() {
                        override fun onPageFinished(view: WebView, adres: String) {
                            yukleniyor = false
                            if (bitti) return

                            val cerez = CookieManager.getInstance()
                                .getCookie("https://www.primevideo.com")

                            if (girisTamam(adres, cerez)) {
                                bitti = true
                                cerezleriTopla(baglam) { onBasarili() }
                            }
                        }
                    }

                    loadUrl("https://www.primevideo.com/gp/video/storefront")
                    webView = this
                }
            }
        )
    }
}

// Giriş tamamlandı mı
private fun girisTamam(adres: String, cerez: String?): Boolean {
    if (!adres.contains("primevideo.com")) return false
    if (adres.contains("signin") || adres.contains("/ap/")) return false
    return cerez?.contains("at-main") == true || cerez?.contains("session-token") == true
}

// Tüm çerezleri toplayıp şifreli olarak saklar
private fun cerezleriTopla(context: Context, onBitti: () -> Unit) {
    val yonetici = CookieManager.getInstance()
    val harita = LinkedHashMap<String, String>()

    listOf(
        "https://www.primevideo.com",
        "https://www.amazon.com",
        "https://atv-ps.primevideo.com"
    ).forEach { adres ->
        yonetici.getCookie(adres)?.split(";")?.forEach { parca ->
            val ayrac = parca.indexOf('=')
            if (ayrac > 0) {
                val anahtar = parca.substring(0, ayrac).trim()
                val deger = parca.substring(ayrac + 1).trim()
                if (anahtar.isNotEmpty()) harita[anahtar] = deger
            }
        }
    }

    PrimeSession.kaydet(context, harita)
    onBitti()
}
