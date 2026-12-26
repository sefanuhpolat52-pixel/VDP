package com.vdp.app.ui.screens.prime

import android.annotation.SuppressLint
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
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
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
import com.vdp.app.data.prime.PrimeGirisWeb
import com.vdp.app.ui.theme.Aralik
import com.vdp.app.ui.theme.Vdp

// Amazon hesabıyla giriş ekranı
// WebView kalıcıdır: ekran yeniden çizilse de sayfa yeniden yüklenmez
@SuppressLint("SetJavaScriptEnabled")
@Composable
fun PrimeGirisEkrani(
    mesaj: String?,
    onGiris: () -> Unit,
    onSifirla: () -> Unit
) {
    val context = LocalContext.current
    var sayfaHatasi by remember { mutableStateOf(false) }
    var yukleniyor by remember { mutableStateOf(true) }

    DisposableEffect(Unit) {
        PrimeGirisWeb.baglan(
            onGiris = { onGiris() },
            onDurum = { durum ->
                sayfaHatasi = durum == "hata"
                if (durum == "kontrol") yukleniyor = true
            }
        )
        PrimeGirisWeb.izle()
        onDispose { PrimeGirisWeb.durdur() }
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
                    if (sayfaHatasi) {
                        "Sayfa yüklenemedi, yeniden yüklemeyi dene."
                    } else {
                        "Amazon hesabınla giriş yap. Bitince otomatik devam eder."
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = Vdp.Soluk
                )
            }
            if (yukleniyor) {
                CircularProgressIndicator(
                    modifier = Modifier.size(18.dp),
                    strokeWidth = 2.dp,
                    color = Platform.PRIME.renk
                )
            }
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
                factory = { baglam -> PrimeGirisWeb.konteyner(baglam) },
                onRelease = { yukleniyor = false }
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
                    PrimeGirisWeb.durdur()
                    onSifirla()
                    PrimeGirisWeb.yenidenYukle()
                },
                modifier = Modifier.weight(1f)
            ) {
                Text("Başka hesap")
            }
            OutlinedButton(
                onClick = { PrimeGirisWeb.yenidenYukle() },
                modifier = Modifier.weight(1f)
            ) {
                Text("Yeniden yükle")
            }
        }

        Button(
            onClick = {
                yukleniyor = true
                PrimeGirisWeb.elleDene()
            },
            colors = ButtonDefaults.buttonColors(containerColor = Platform.PRIME.renk),
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = Aralik.l)
                .height(52.dp)
        ) {
            Text("Girişi tamamladım")
        }

        Spacer(Modifier.height(Aralik.m))
    }
}
