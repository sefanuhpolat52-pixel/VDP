package com.vdp.app.ui.screens.prime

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
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowBack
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
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import androidx.media3.ui.PlayerView
import com.vdp.app.data.db.Indirme
import com.vdp.app.data.db.VdpDb
import com.vdp.app.data.indirme.OynatmaBaglantisi
import com.vdp.app.data.indirme.OynatmaKayitTutucu
import com.vdp.app.data.model.Platform
import com.vdp.app.ui.theme.Aralik
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

// İndirilmiş dosyayı yerel oynatıcıda açar, kaldığı yerden sürer
@Composable
fun CevrimdisiOynatEkrani(kimlik: String, onKapat: () -> Unit) {
    val context = LocalContext.current
    val kapsam = rememberCoroutineScope()

    var kayit by remember { mutableStateOf<Indirme?>(null) }
    var oynatici by remember { mutableStateOf<ExoPlayer?>(null) }
    var hata by remember { mutableStateOf<String?>(null) }
    var tutucu by remember { mutableStateOf<OynatmaKayitTutucu?>(null) }

    LaunchedEffect(kimlik) {
        val bulunan = withContext(Dispatchers.IO) { VdpDb.al(context).indirmeDao().tek(kimlik) }
        if (bulunan == null) {
            hata = "Kayıt bulunamadı"
            return@LaunchedEffect
        }
        kayit = bulunan

        val oge = OynatmaBaglantisi.oge(context, bulunan)
        if (oge == null) {
            hata = "Dosya bulunamadı, silinmiş olabilir"
            return@LaunchedEffect
        }

        val p = ExoPlayer.Builder(context)
            .setMediaSourceFactory(DefaultMediaSourceFactory(context))
            .build()

        val t = OynatmaKayitTutucu(context, bulunan)

        p.addListener(object : Player.Listener {
            override fun onPlayerError(kusur: PlaybackException) {
                hata = kusur.errorCodeName + ": " + (kusur.message ?: "")
            }

            override fun onPlaybackStateChanged(durum: Int) {
                if (durum == Player.STATE_ENDED) {
                    kapsam.launch { t.gecmise() }
                }
            }
        })

        t.baglan(p)
        p.setMediaItem(oge)
        p.prepare()
        p.playWhenReady = true
        t.basla(p)

        oynatici = p
        tutucu = t
    }

    DisposableEffect(Unit) {
        onDispose {
            val p = oynatici
            val t = tutucu
            if (p != null && t != null) t.birak(p)
            p?.release()
            oynatici = null
            tutucu = null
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
                Icon(Icons.Filled.ArrowBack, "Geri", tint = Color.White)
            }
            Text(
                kayit?.baslik ?: "Çevrimdışı",
                style = MaterialTheme.typography.bodyMedium,
                color = Color.White,
                modifier = Modifier.weight(1f),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }

        Box(modifier = Modifier.fillMaxSize()) {
            AndroidView(
                modifier = Modifier.fillMaxSize(),
                factory = { baglam ->
                    PlayerView(baglam).apply {
                        useController = true
                        setShowBuffering(PlayerView.SHOW_BUFFERING_ALWAYS)
                        setKeepContentOnPlayerReset(true)
                    }
                },
                update = { gorunum -> gorunum.player = oynatici }
            )

            val p = oynatici
            if (p != null) {
                Row(
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .fillMaxWidth()
                        .padding(horizontal = Aralik.l, vertical = Aralik.xxl),
                    horizontalArrangement = Arrangement.spacedBy(Aralik.xs)
                ) {
                    listOf(0.5f, 1f, 1.5f, 2f).forEach { hiz ->
                        TextButton(onClick = { p.setPlaybackSpeed(hiz) }) {
                            Text("${hiz}x", color = Color.White)
                        }
                    }
                    Spacer(Modifier.weight(1f))
                    TextButton(onClick = { p.seekTo(p.currentPosition + 10_000) }) {
                        Text("+10", color = Color.White)
                    }
                    TextButton(onClick = { p.seekTo((p.currentPosition - 10_000).coerceAtLeast(0)) }) {
                        Text("-10", color = Color.White)
                    }
                }
            }

            if (kayit == null && hata == null) {
                Column(
                    modifier = Modifier.fillMaxSize(),
                    verticalArrangement = Arrangement.Center,
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    CircularProgressIndicator(color = Platform.PRIME.renk)
                    Spacer(Modifier.size(Aralik.m))
                }
            }

            hata?.let { metin ->
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(Aralik.xl),
                    verticalArrangement = Arrangement.Center,
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Text(metin, style = MaterialTheme.typography.bodySmall, color = Color.White)
                }
            }
        }
    }
}
