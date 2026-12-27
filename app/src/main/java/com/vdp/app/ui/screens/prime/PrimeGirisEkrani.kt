package com.vdp.app.ui.screens.prime

import android.annotation.SuppressLint
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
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
// Giriş de gezinme de burada yapılır; uygulama araya girmez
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

    // Site içinde geri gezinme; geçmiş yoksa sistem geri tuşu serbest kalır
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
                .padding(start = Aralik.l, end = Aralik.s, top = Aralik.s),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    "Prime Video",
                    style = MaterialTheme.typography.titleSmall,
                    color = Vdp.Metin
                )
                Text(
                    if (sayfaHatasi) {
                        "Sayfa açılamadı. Yenile, tarayıcıda aç veya uygulama görünümünü dene."
                    } else {
                        "Prime'da gez, giriş yap. Hazır olunca uygulama görünümüne geç."
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = if (sayfaHatasi) Vdp.Hata else Vdp.Soluk
                )
            }
            IconButton(onClick = { PrimeGirisWeb.yenidenYukle() }) {
                Icon(Icons.Filled.Refresh, contentDescription = "Yenile", tint = Vdp.Soluk)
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
            Spacer(Modifier.height(2.dp))
        }

        mesaj?.let { metin ->
            Text(
                metin,
                style = MaterialTheme.typography.bodySmall,
                color = Vdp.Hata,
                modifier = Modifier.padding(horizontal = Aralik.l, vertical = Aralik.s)
            )
        }

        Box(modifier = Modifier.weight(1f)) {
            AndroidView(
                modifier = Modifier.fillMaxSize(),
                factory = { baglam -> PrimeGirisWeb.konteyner(baglam) }
            )
        }

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = Aralik.l, vertical = Aralik.s),
            horizontalArrangement = Arrangement.spacedBy(Aralik.s)
        ) {
            OutlinedButton(
                onClick = {
                    onSifirla()
                    PrimeGirisWeb.yenidenYukle()
                },
                modifier = Modifier.weight(1f)
            ) {
                Text("Başka hesap", maxLines = 1)
            }
            OutlinedButton(
                onClick = { PrimeGirisWeb.yenidenYukle() },
                modifier = Modifier.weight(1f)
            ) {
                Text("Yenile", maxLines = 1)
            }
            OutlinedButton(
                onClick = { PrimeGirisWeb.hariciAc(context) },
                modifier = Modifier.weight(1f)
            ) {
                Text("Tarayıcı", maxLines = 1)
            }
        }

        Button(
            onClick = onUygulama,
            colors = ButtonDefaults.buttonColors(containerColor = Platform.PRIME.renk),
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = Aralik.l)
                .height(52.dp)
        ) {
            Text("Uygulama görünümü")
        }

        Spacer(Modifier.size(Aralik.m))
    }
}
