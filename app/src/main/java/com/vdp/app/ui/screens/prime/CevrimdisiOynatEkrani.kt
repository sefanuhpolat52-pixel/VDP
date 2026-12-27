package com.vdp.app.ui.screens.prime

import android.util.Base64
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
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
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
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.MimeTypes
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.datasource.cache.CacheDataSource
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import androidx.media3.ui.PlayerView
import com.vdp.app.data.db.Indirme
import com.vdp.app.data.db.VdpDb
import com.vdp.app.data.model.Platform
import com.vdp.app.data.prime.PrimeIndirmeDeposu
import com.vdp.app.ui.theme.Aralik
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

// İndirilmiş bölümü önbellekten oynatır
@Composable
fun CevrimdisiOynatEkrani(kimlik: String, onKapat: () -> Unit) {
    val context = LocalContext.current

    var kayit by remember { mutableStateOf<Indirme?>(null) }
    var hata by remember { mutableStateOf<String?>(null) }
    var oynatici by remember { mutableStateOf<ExoPlayer?>(null) }

    LaunchedEffect(kimlik) {
        kayit = withContext(Dispatchers.IO) { VdpDb.al(context).indirmeDao().tek(kimlik) }
        if (kayit == null) hata = "Kayıt bulunamadı"
    }

    DisposableEffect(kayit) {
        val veri = kayit
        if (veri == null) return@DisposableEffect onDispose { }

        PrimeIndirmeDeposu.hazirla(context)
        val onbellek = PrimeIndirmeDeposu.onbellek()
        if (onbellek == null) {
            hata = "Önbellek açılamadı"
            return@DisposableEffect onDispose { }
        }

        val kaynak = CacheDataSource.Factory()
            .setCache(onbellek)
            .setUpstreamDataSourceFactory(PrimeIndirmeDeposu.httpFabrika(context))
            .setFlags(CacheDataSource.FLAG_IGNORE_CACHE_ON_ERROR)

        val anahtar = veri.anahtar?.let { Base64.decode(it, Base64.NO_WRAP) }
        val adres = veri.mpd ?: ""

        val drmKurucu = MediaItem.DrmConfiguration.Builder(C.WIDEVINE_UUID)
        drmKurucu.setLicenseUri(veri.lisans ?: "")
        drmKurucu.setLicenseRequestHeaders(PrimeIndirmeDeposu.basliklar(context))
        drmKurucu.setMultiSession(false)
        if (anahtar != null) drmKurucu.setKeySetId(anahtar)

        val oge = MediaItem.Builder()
            .setUri(adres)
            .setMimeType(MimeTypes.APPLICATION_MPD)
            .setDrmConfiguration(drmKurucu.build())
            .build()

        val p = ExoPlayer.Builder(context)
            .setMediaSourceFactory(DefaultMediaSourceFactory(kaynak))
            .build()

        p.addListener(object : Player.Listener {
            override fun onPlayerError(kusur: PlaybackException) {
                hata = kusur.errorCodeName + ": " + (kusur.message ?: "")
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
                        player = oynatici
                        useController = true
                    }
                }
            )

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
