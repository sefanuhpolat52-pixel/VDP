package com.vdp.app.ui.screens.prime

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Check
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.vdp.app.data.model.Platform
import com.vdp.app.data.prime.PrimeAltyazi
import com.vdp.app.data.prime.PrimeIndirmeYoneticisi
import com.vdp.app.data.prime.PrimeKaynak
import com.vdp.app.data.prime.PrimeRepository
import com.vdp.app.data.prime.PrimeSes
import com.vdp.app.data.prime.PrimeSonuc
import com.vdp.app.ui.theme.Aralik
import com.vdp.app.ui.theme.Vdp

// Kalite, ses ve altyazı seçimi; gerçek kaynak bilgisinden beslenir
@Composable
fun PrimeIndirmeMenusuEkrani(kimlik: String, baslik: String, onGeri: () -> Unit) {
    val context = LocalContext.current

    var kaynak by remember { mutableStateOf<PrimeKaynak?>(null) }
    var hata by remember { mutableStateOf<String?>(null) }
    var yukleniyor by remember { mutableStateOf(true) }
    var ekleniyor by remember { mutableStateOf(false) }
    var eklenen by remember { mutableStateOf(false) }

    var seciliSes by remember { mutableStateOf<String?>(null) }
    var seciliAltyazi by remember { mutableStateOf<PrimeAltyazi?>(null) }

    LaunchedEffect(kimlik) {
        yukleniyor = true
        when (val sonuc = PrimeRepository.kaynak(context, kimlik)) {
            is PrimeSonuc.Basarili -> {
                kaynak = sonuc.veri
                seciliSes = sonuc.veri.sesler.firstOrNull()?.dil
            }

            is PrimeSonuc.Hata -> hata = sonuc.mesaj
            PrimeSonuc.OturumBitti -> hata = "Oturum doğrulanamadı"
        }
        yukleniyor = false
    }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .background(Vdp.Zemin),
        contentPadding = PaddingValues(bottom = Aralik.xxl)
    ) {
        item {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = Aralik.s, vertical = Aralik.s),
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButton(onClick = onGeri) {
                    Icon(Icons.AutoMirrored.Filled.ArrowBack, "Geri", tint = Vdp.Metin)
                }
                Column(modifier = Modifier.weight(1f)) {
                    Text("İndirme", style = MaterialTheme.typography.titleMedium, color = Vdp.Metin)
                    Text(
                        baslik,
                        style = MaterialTheme.typography.bodySmall,
                        color = Vdp.Soluk,
                        maxLines = 1
                    )
                }
            }
        }

        if (yukleniyor) {
            item {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(Aralik.l),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(18.dp),
                        strokeWidth = 2.dp,
                        color = Platform.PRIME.renk
                    )
                    Spacer(Modifier.size(Aralik.s))
                    Text(
                        "Kaynak çözülüyor",
                        style = MaterialTheme.typography.bodySmall,
                        color = Vdp.Soluk
                    )
                }
            }
        }

        hata?.let { metin ->
            item {
                Text(
                    metin,
                    style = MaterialTheme.typography.bodySmall,
                    color = Vdp.Hata,
                    modifier = Modifier.padding(Aralik.l)
                )
            }
        }

        val veri = kaynak
        if (veri != null) {
            item {
                Text(
                    "Video kalitesi otomatik seçilir (en iyi uygun akış).",
                    style = MaterialTheme.typography.bodySmall,
                    color = Vdp.Soluk,
                    modifier = Modifier.padding(horizontal = Aralik.l, vertical = Aralik.s)
                )
            }

            item {
                Text(
                    "Ses dili",
                    style = MaterialTheme.typography.titleSmall,
                    color = Vdp.Metin,
                    modifier = Modifier.padding(horizontal = Aralik.l, vertical = Aralik.s)
                )
            }

            item {
                Secenekler(
                    etiketler = if (veri.sesler.isEmpty()) listOf("Varsayılan") else veri.sesler.map { it.ad },
                    secili = if (veri.sesler.isEmpty()) "Varsayılan" else veri.sesler.firstOrNull { it.dil == seciliSes }?.ad,
                    onSec = { ad ->
                        seciliSes = veri.sesler.firstOrNull { it.ad == ad }?.dil
                    }
                )
            }

            item {
                Text(
                    "Altyazı",
                    style = MaterialTheme.typography.titleSmall,
                    color = Vdp.Metin,
                    modifier = Modifier.padding(horizontal = Aralik.l, vertical = Aralik.s)
                )
            }

            item {
                Secenekler(
                    etiketler = listOf("Yok") + veri.altyazilar.map { it.ad },
                    secili = seciliAltyazi?.ad ?: "Yok",
                    onSec = { ad ->
                        seciliAltyazi = veri.altyazilar.firstOrNull { it.ad == ad }
                    }
                )
            }

            item {
                Spacer(Modifier.height(Aralik.xl))
                Button(
                    onClick = {
                        if (ekleniyor) return@Button
                        ekleniyor = true
                        hata = null
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = Platform.PRIME.renk),
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = Aralik.l)
                        .height(52.dp)
                ) {
                    Text(if (ekleniyor) "Ekleniyor" else "İndirmeye ekle")
                }
            }
        }
    }

    // Ekleme işi ayrı yürür ki ekran donmasın
    LaunchedEffect(ekleniyor) {
        if (!ekleniyor) return@LaunchedEffect

        when (val sonuc = PrimeIndirmeYoneticisi.ekle(
            context = context,
            kimlik = kimlik,
            ad = baslik,
            sesDili = seciliSes,
            altyaziAcik = seciliAltyazi != null
        )) {
            is PrimeSonuc.Hata -> hata = sonuc.mesaj
            PrimeSonuc.OturumBitti -> hata = "Oturum doğrulanamadı"
            is PrimeSonuc.Basarili -> eklenen = true
        }
        ekleniyor = false
    }

    if (eklenen) {
        androidx.compose.material3.AlertDialog(
            onDismissRequest = { eklenen = false; onGeri() },
            title = { Text("Kuyruğa eklendi") },
            text = { Text("İndirme arka planda sürer, Kuyruk ekranından izleyebilirsin.") },
            confirmButton = {
                androidx.compose.material3.TextButton(onClick = { eklenen = false; onGeri() }) {
                    Text("Tamam")
                }
            }
        )
    }
}

// Tek seçim satırı topluluğu
@Composable
private fun Secenekler(
    etiketler: List<String>,
    secili: String?,
    onSec: (String) -> Unit
) {
    LazyRow(
        contentPadding = PaddingValues(horizontal = Aralik.l),
        horizontalArrangement = Arrangement.spacedBy(Aralik.s)
    ) {
        items(etiketler) { etiket ->
            val aktif = etiket == secili
            Row(
                modifier = Modifier
                    .background(
                        if (aktif) MaterialTheme.colorScheme.primary.copy(alpha = 0.15f) else Vdp.Yuzey,
                        MaterialTheme.shapes.small
                    )
                    .clickable { onSec(etiket) }
                    .padding(horizontal = Aralik.l, vertical = Aralik.s),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    etiket,
                    style = MaterialTheme.typography.labelLarge,
                    color = if (aktif) MaterialTheme.colorScheme.primary else Vdp.Soluk
                )
                if (aktif) {
                    Spacer(Modifier.size(Aralik.xs))
                    Icon(
                        Icons.Filled.Check,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(14.dp)
                    )
                }
            }
        }
    }
}
