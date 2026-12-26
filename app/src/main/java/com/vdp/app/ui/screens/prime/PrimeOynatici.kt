package com.vdp.app.ui.screens.prime

import android.annotation.SuppressLint
import android.content.Context
import android.net.Uri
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
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.MimeTypes
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.common.TrackSelectionOverride
import androidx.media3.common.Tracks
import androidx.media3.datasource.DefaultHttpDataSource
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import androidx.media3.ui.PlayerView
import com.vdp.app.data.model.Platform
import com.vdp.app.data.prime.PrimeIndirmeYoneticisi
import com.vdp.app.data.prime.PrimeKaynak
import com.vdp.app.data.prime.PrimeRepository
import com.vdp.app.data.prime.PrimeSession
import com.vdp.app.data.prime.PrimeSonuc
import com.vdp.app.ui.theme.Aralik
import kotlinx.coroutines.launch

// Prime'ın kendi oynatıcısı; kaynak çözülemezse yedek yol olarak kullanılır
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

// Oynatıcının bulunduğu mod
private enum class Mod { Hazirlaniyor, Oynuyor, Hata, Yedek }

// Seçenek penceresi türü
private enum class SecenekTuru { Ses, Altyazi, Kalite }

// Tam ekran oynatıcı katmanı
@Composable
fun PrimeOynaticiEkrani(kimlik: String, baslik: String, onKapat: () -> Unit) {
    val context = LocalContext.current
    val kapsam = rememberCoroutineScope()

    var mod by remember { mutableStateOf(Mod.Hazirlaniyor) }
    var mesaj by remember { mutableStateOf("") }
    var kaynak by remember { mutableStateOf<PrimeKaynak?>(null) }
    var deneme by remember { mutableStateOf(0) }
    var indirmeMesaji by remember { mutableStateOf<String?>(null) }

    LaunchedEffect(kimlik, deneme) {
        mod = Mod.Hazirlaniyor
        mesaj = ""

        when (val sonuc = PrimeRepository.kaynak(context, kimlik)) {
            is PrimeSonuc.Basarili -> {
                kaynak = sonuc.veri
                mod = Mod.Oynuyor
            }

            is PrimeSonuc.Hata -> {
                mesaj = sonuc.mesaj
                mod = Mod.Hata
            }

            PrimeSonuc.OturumBitti -> {
                mesaj = "Oturum doğrulanamadı"
                mod = Mod.Hata
            }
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
            IconButton(onClick = {
                indirmeMesaji = "Kuyruğa ekleniyor"
                kapsam.launch {
                    val sonuc = PrimeIndirmeYoneticisi.ekle(context, kimlik, baslik, null, false)
                    indirmeMesaji = when (sonuc) {
                        is PrimeSonuc.Basarili -> "Kuyruğa eklendi"
                        is PrimeSonuc.Hata -> sonuc.mesaj
                        PrimeSonuc.OturumBitti -> "Oturum doğrulanamadı"
                    }
                }
            }) {
                Icon(Icons.Filled.Download, contentDescription = "İndir", tint = Color.White)
            }
            IconButton(onClick = { deneme++ }) {
                Icon(Icons.Filled.Refresh, contentDescription = "Yeniden dene", tint = Color.White)
            }
        }

        indirmeMesaji?.let { metin ->
            Text(
                metin,
                style = MaterialTheme.typography.labelSmall,
                color = Color.Gray,
                modifier = Modifier.padding(horizontal = Aralik.l)
            )
        }

        Box(modifier = Modifier.fillMaxSize()) {
            when (mod) {
                Mod.Hazirlaniyor -> Column(
                    modifier = Modifier.fillMaxSize(),
                    verticalArrangement = Arrangement.Center,
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    CircularProgressIndicator(color = Platform.PRIME.renk)
                    Spacer(Modifier.size(Aralik.m))
                    Text(
                        "Kaynak çözülüyor",
                        style = MaterialTheme.typography.bodySmall,
                        color = Color.White
                    )
                }

                Mod.Oynuyor -> {
                    val veri = kaynak
                    if (veri == null) {
                        mod = Mod.Hata
                    } else {
                        Oynat(
                            kaynak = veri,
                            onHata = { metin ->
                                mesaj = metin
                                mod = Mod.Hata
                            }
                        )
                    }
                }

                Mod.Hata -> Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(Aralik.xl),
                    verticalArrangement = Arrangement.Center,
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Text(
                        "Oynatma açılamadı",
                        style = MaterialTheme.typography.titleSmall,
                        color = Color.White
                    )
                    Spacer(Modifier.size(Aralik.s))
                    Text(
                        mesaj,
                        style = MaterialTheme.typography.bodySmall,
                        color = Color.Gray
                    )
                    Spacer(Modifier.size(Aralik.l))
                    Row(horizontalArrangement = Arrangement.spacedBy(Aralik.s)) {
                        TextButton(onClick = { deneme++ }) {
                            Text("Yeniden dene", color = Platform.PRIME.renk)
                        }
                        TextButton(onClick = { mod = Mod.Yedek }) {
                            Text("Tarayıcıyla aç", color = Color.White)
                        }
                    }
                }

                Mod.Yedek -> YedekOynatici(kimlik)
            }
        }
    }
}

// Yerel oynatıcı; DASH + Widevine
@Composable
private fun Oynat(kaynak: PrimeKaynak, onHata: (String) -> Unit) {
    val context = LocalContext.current
    var oynatici by remember { mutableStateOf<ExoPlayer?>(null) }
    var secenek by remember { mutableStateOf<SecenekTuru?>(null) }

    DisposableEffect(kaynak) {
        val basliklar = mapOf(
            "Cookie" to (PrimeSession.cerez(context) ?: ""),
            "User-Agent" to PrimeSession.MASAUSTU_UA,
            "Origin" to "https://www.primevideo.com",
            "Referer" to "https://www.primevideo.com/"
        )

        val veri = DefaultHttpDataSource.Factory()
            .setUserAgent(PrimeSession.MASAUSTU_UA)
            .setDefaultRequestProperties(basliklar)

        val drm = MediaItem.DrmConfiguration.Builder(C.WIDEVINE_UUID)
            .setLicenseUri(kaynak.lisans)
            .setLicenseRequestHeaders(basliklar)
            .setMultiSession(false)
            .build()

        val altyazilar = kaynak.altyazilar.mapNotNull { alt ->
            if (alt.url.isBlank()) return@mapNotNull null
            MediaItem.SubtitleConfiguration.Builder(Uri.parse(alt.url))
                .setMimeType(MimeTypes.APPLICATION_TTML)
                .setLanguage(alt.dil.ifBlank { null })
                .setLabel(alt.ad)
                .build()
        }

        val oge = MediaItem.Builder()
            .setUri(kaynak.mpd)
            .setMimeType(MimeTypes.APPLICATION_MPD)
            .setDrmConfiguration(drm)
            .setSubtitleConfigurations(altyazilar)
            .build()

        val p = ExoPlayer.Builder(context)
            .setMediaSourceFactory(DefaultMediaSourceFactory(veri))
            .build()

        p.addListener(object : Player.Listener {
            override fun onPlayerError(hata: PlaybackException) {
                onHata(hata.errorCodeName + ": " + (hata.message ?: "bilinmeyen"))
            }
        })

        p.setMediaItem(oge)
        p.prepare()
        p.playWhenReady = true
        oynatici = p

        onDispose {
            p.release()
            oynatici = null
        }
    }

    Box(modifier = Modifier.fillMaxSize()) {
        AndroidView(
            modifier = Modifier.fillMaxSize(),
            factory = { baglam ->
                PlayerView(baglam).apply {
                    player = oynatici
                    useController = true
                    setShowBuffering(PlayerView.SHOW_BUFFERING_ALWAYS)
                    setKeepContentOnPlayerReset(true)
                }
            }
        )

        Row(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
                .padding(horizontal = Aralik.l, vertical = Aralik.xl),
            horizontalArrangement = Arrangement.spacedBy(Aralik.s)
        ) {
            TextButton(onClick = { secenek = SecenekTuru.Ses }) {
                Text("Ses", color = Color.White)
            }
            TextButton(onClick = { secenek = SecenekTuru.Altyazi }) {
                Text("Altyazı", color = Color.White)
            }
            TextButton(onClick = { secenek = SecenekTuru.Kalite }) {
                Text("Kalite", color = Color.White)
            }
        }

        val p = oynatici
        val tur = secenek
        if (p != null && tur != null) {
            SecenekPenceresi(p, tur) { secenek = null }
        }
    }
}

// Ses, altyazı ve kalite seçimi
@Composable
private fun SecenekPenceresi(oynatici: ExoPlayer, tur: SecenekTuru, onKapat: () -> Unit) {
    val satirlar = mutableListOf<Pair<String, () -> Unit>>()

    if (tur != SecenekTuru.Altyazi) {
        satirlar.add("Otomatik" to { uygula(oynatici, tur, null, false); onKapat() })
    } else {
        satirlar.add("Kapalı" to { uygula(oynatici, tur, null, true); onKapat() })
        satirlar.add("Otomatik" to { uygula(oynatici, tur, null, false); onKapat() })
    }

    val tip = when (tur) {
        SecenekTuru.Ses -> C.TRACK_TYPE_AUDIO
        SecenekTuru.Kalite -> C.TRACK_TYPE_VIDEO
        SecenekTuru.Altyazi -> C.TRACK_TYPE_TEXT
    }

    val gruplar = oynatici.currentTracks.groups.filter { it.type == tip && it.length > 0 }

    gruplar.forEachIndexed { sira, grup ->
        val bicim = grup.getTrackFormat(0)
        val etiket = when (tur) {
            SecenekTuru.Kalite -> bicim.height.takeIf { it > 0 }?.let { "${it}p" }
                ?: (bicim.label ?: "Parça ${sira + 1}")

            else -> bicim.label ?: bicim.language ?: "Parça ${sira + 1}"
        }
        satirlar.add(etiket to { uygula(oynatici, tur, grup, false); onKapat() })
    }

    AlertDialog(
        onDismissRequest = onKapat,
        title = {
            Text(
                when (tur) {
                    SecenekTuru.Ses -> "Ses"
                    SecenekTuru.Altyazi -> "Altyazı"
                    SecenekTuru.Kalite -> "Kalite"
                }
            )
        },
        text = {
            Column(
                modifier = Modifier
                    .heightIn(max = 360.dp)
                    .verticalScroll(rememberScrollState())
            ) {
                satirlar.forEach { (etiket, islem) ->
                    TextButton(onClick = islem, modifier = Modifier.fillMaxWidth()) {
                        Text(etiket, modifier = Modifier.fillMaxWidth())
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onKapat) { Text("Kapat") }
        }
    )
}

// Seçimi oynatıcıya uygular
private fun uygula(oynatici: ExoPlayer, tur: SecenekTuru, grup: Tracks.Group?, kapali: Boolean) {
    val parametreler = oynatici.trackSelectionParameters.buildUpon()

    when (tur) {
        SecenekTuru.Ses -> {
            parametreler.clearOverridesOfType(C.TRACK_TYPE_AUDIO)
            if (grup != null) parametreler.addOverride(TrackSelectionOverride(grup.mediaTrackGroup, 0))
        }

        SecenekTuru.Kalite -> {
            parametreler.clearOverridesOfType(C.TRACK_TYPE_VIDEO)
            if (grup != null) parametreler.addOverride(TrackSelectionOverride(grup.mediaTrackGroup, 0))
        }

        SecenekTuru.Altyazi -> {
            parametreler.clearOverridesOfType(C.TRACK_TYPE_TEXT)
            if (kapali) {
                parametreler.setTrackTypeDisabled(C.TRACK_TYPE_TEXT, true)
            } else {
                parametreler.setTrackTypeDisabled(C.TRACK_TYPE_TEXT, false)
                if (grup != null) parametreler.addOverride(TrackSelectionOverride(grup.mediaTrackGroup, 0))
            }
        }
    }

    oynatici.trackSelectionParameters = parametreler.build()
}

// Yedek yol: Prime'ın kendi sayfası WebView'de açılır
@SuppressLint("SetJavaScriptEnabled")
@Composable
private fun YedekOynatici(kimlik: String) {
    val context = LocalContext.current
    val kap = remember { FrameLayout(context) }
    var webView by remember { mutableStateOf<WebView?>(null) }
    var yukleniyor by remember { mutableStateOf(true) }

    DisposableEffect(Unit) {
        onDispose {
            webView?.destroy()
            webView = null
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
                            Handler(Looper.getMainLooper()).postDelayed({
                                gorsel.evaluateJavascript(PrimeOynatici.OYNAT_BETIGI) { }
                            }, 1800)
                        }

                        override fun onReceivedError(
                            gorsel: WebView,
                            istek: WebResourceRequest,
                            kusur: WebResourceError
                        ) {
                            if (istek.isForMainFrame) yukleniyor = false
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
                    "Tarayıcı oynatıcısı hazırlanıyor",
                    style = MaterialTheme.typography.bodySmall,
                    color = Color.White
                )
            }
        }
    }
}
