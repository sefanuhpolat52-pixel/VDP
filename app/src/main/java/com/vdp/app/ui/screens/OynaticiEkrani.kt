package com.vdp.app.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.viewinterop.AndroidView
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.ui.PlayerView
import com.vdp.app.ui.theme.Aralik
import com.vdp.app.ui.theme.Vdp

// Uygulama içi oynatıcı
@Composable
fun OynaticiEkrani(kimlik: String, onGeri: () -> Unit) {
    val context = LocalContext.current

    val oynatici = remember {
        ExoPlayer.Builder(context).build()
    }

    DisposableEffect(Unit) {
        onDispose { oynatici.release() }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black)
    ) {
        AndroidView(
            factory = { baglam ->
                PlayerView(baglam).apply {
                    player = oynatici
                    useController = true
                }
            },
            modifier = Modifier.fillMaxSize()
        )

        IconButton(
            onClick = onGeri,
            modifier = Modifier
                .align(Alignment.TopStart)
                .padding(Aralik.s)
        ) {
            Icon(Icons.AutoMirrored.Filled.ArrowBack, "Geri", tint = Vdp.Metin)
        }

        Text(
            text = "Oynatıcı hazır · $kimlik",
            color = Vdp.Soluk,
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .padding(Aralik.l)
        )
    }
}
