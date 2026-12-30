package com.vdp.app.ui.screens.prime

import android.annotation.SuppressLint
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AccountCircle
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.OpenInBrowser
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import com.vdp.app.data.model.Platform
import com.vdp.app.data.prime.PrimeGirisWeb
import com.vdp.app.ui.theme.Aralik
import com.vdp.app.ui.theme.Vdp

// Prime'ın kendi sitesi, tam ekran
// Üstte tek satır araç çubuğu; altta çubuk yok
@SuppressLint("SetJavaScriptEnabled")
@Composable
fun PrimeSiteEkrani(
    mesaj: String?,
    onUygulama: () -> Unit,
    onSifirla: () -> Unit
) {
    val context = LocalContext.current
    var ilerleme by remember { mutableIntStateOf(0) }
    var yukleniyor by remember { mutableStateOf(false) }
    var sayfaHatasi by remember { mutableStateOf(false) }
    var geriVar by remember { mutableStateOf(false) }

    BackHandler(enabled = geriVar) { PrimeGirisWeb.geri() }

    DisposableEffect(Unit) {
        PrimeGirisWeb.baglan(
            onDurum = { durum ->
                when (durum) {
                    "basladi" -> {
                        yukleniyor = true
                        sayfaHatasi = false
                        ilerleme = 0
                        geriVar = false
                    }

                    "bitti" -> {
                        yukleniyor = false
                        ilerleme = 100
                        geriVar = PrimeGirisWeb.geriGidebilir()
                    }

                    "hata" -> {
                        yukleniyor = false
                        sayfaHatasi = true
                    }
                }
            },
            onIlerleme = { deger ->
                ilerleme = deger
                if (deger >= 100) yukleniyor = false
            }
        )
        onDispose { PrimeGirisWeb.cozuldu() }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(Vdp.Zemin)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = Aralik.l, end = Aralik.xs),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                "Prime Video",
                style = MaterialTheme.typography.titleSmall,
                color = Vdp.Metin,
                modifier = Modifier.weight(1f)
            )
            IconButton(onClick = { PrimeGirisWeb.yenidenYukle() }) {
                Icon(Icons.Filled.Refresh, contentDescription = "Yenile", tint = Vdp.Soluk)
            }
            IconButton(onClick = { PrimeGirisWeb.hariciAc(context) }) {
                Icon(Icons.Filled.OpenInBrowser, contentDescription = "Tarayıcıda aç", tint = Vdp.Soluk)
            }
            IconButton(onClick = {
                onSifirla()
                PrimeGirisWeb.yenidenYukle()
            }) {
                Icon(Icons.Filled.AccountCircle, contentDescription = "Başka hesap", tint = Vdp.Soluk)
            }
            IconButton(onClick = onUygulama) {
                Icon(Icons.Filled.Check, contentDescription = "Uygulama görünümü", tint = Platform.PRIME.renk)
            }
        }

        if (yukleniyor && ilerleme < 100) {
            LinearProgressIndicator(
                progress = { ilerleme.coerceIn(0, 100) / 100f },
                modifier = Modifier
                    .fillMaxWidth()
                    .height(2.dp),
                color = Platform.PRIME.renk
            )
        } else {
            Box(Modifier.height(2.dp))
        }

        if (mesaj != null || sayfaHatasi) {
            Text(
                mesaj ?: "Sayfa açılamadı. Yenile ya da tarayıcıda aç.",
                style = MaterialTheme.typography.bodySmall,
                color = Vdp.Hata,
                modifier = Modifier.padding(horizontal = Aralik.l, vertical = Aralik.xs)
            )
        }

        AndroidView(
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f),
            factory = { baglam -> PrimeGirisWeb.konteyner(baglam) }
        )
    }
}
