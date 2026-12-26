package com.vdp.app.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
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
import androidx.compose.material.icons.filled.Download
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.unit.dp
import com.vdp.app.data.model.Platform
import com.vdp.app.ui.components.YerTutucu
import com.vdp.app.ui.theme.Aralik
import com.vdp.app.ui.theme.Vdp

// Başlık detayı: sezon ve bölüm listesi
@Composable
fun DetayEkrani(
    platform: Platform,
    baslikKimlik: String,
    onGeri: () -> Unit,
    onBolumSec: (String) -> Unit
) {
    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .background(Vdp.Zemin),
        contentPadding = PaddingValues(bottom = Aralik.xxl)
    ) {
        item {
            Box(modifier = Modifier.fillMaxWidth()) {
                YerTutucu(yukseklik = 240)
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(240.dp)
                        .background(
                            Brush.verticalGradient(
                                listOf(Vdp.Zemin.copy(alpha = 0.2f), Vdp.Zemin)
                            )
                        )
                )
                IconButton(onClick = onGeri, modifier = Modifier.padding(Aralik.s)) {
                    Icon(Icons.AutoMirrored.Filled.ArrowBack, "Geri", tint = Vdp.Metin)
                }
            }
        }

        item {
            Column(modifier = Modifier.padding(horizontal = Aralik.l)) {
                Text("Başlık $baslikKimlik", style = MaterialTheme.typography.headlineSmall, color = Vdp.Metin)
                Spacer(Modifier.height(Aralik.xs))
                Text("2025 · 1 sezon · Dizi", style = MaterialTheme.typography.bodySmall, color = Vdp.Soluk)
                Spacer(Modifier.height(Aralik.s))
                Text(
                    "Özet burada görünecek. Katalog bağlanınca gerçek metin gelecek.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = Vdp.Soluk
                )
            }
        }

        item {
            Spacer(Modifier.height(Aralik.l))
            LazyRow(
                contentPadding = PaddingValues(horizontal = Aralik.l),
                horizontalArrangement = Arrangement.spacedBy(Aralik.s)
            ) {
                items((1..3).toList()) { sezon ->
                    val secili = sezon == 1
                    Box(
                        modifier = Modifier
                            .background(
                                if (secili) platform.renk.copy(alpha = 0.2f) else Vdp.Yuzey,
                                MaterialTheme.shapes.small
                            )
                            .clickable { }
                            .padding(horizontal = Aralik.l, vertical = Aralik.s)
                    ) {
                        Text(
                            "Sezon $sezon",
                            style = MaterialTheme.typography.labelLarge,
                            color = if (secili) platform.renk else Vdp.Soluk
                        )
                    }
                }
            }
        }

        item {
            Spacer(Modifier.height(Aralik.l))
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = Aralik.l),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("Bölümler", style = MaterialTheme.typography.titleMedium, color = Vdp.Metin)
                Spacer(Modifier.weight(1f))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Filled.Download, "Sezonu indir", tint = platform.renk, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.size(Aralik.xs))
                    Text("Sezonu indir", style = MaterialTheme.typography.labelLarge, color = platform.renk)
                }
            }
        }

        items((1..6).toList()) { bolum ->
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable { onBolumSec("$baslikKimlik-$bolum") }
                    .padding(horizontal = Aralik.l, vertical = Aralik.m),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    "$bolum",
                    style = MaterialTheme.typography.titleSmall,
                    color = Vdp.Soluk,
                    modifier = Modifier.size(28.dp)
                )
                Column(modifier = Modifier.weight(1f)) {
                    Text("Bölüm $bolum", style = MaterialTheme.typography.bodyMedium, color = Vdp.Metin)
                    Text("42 dk", style = MaterialTheme.typography.bodySmall, color = Vdp.Soluk)
                }
                Icon(Icons.Filled.Download, "İndir", tint = Vdp.Soluk, modifier = Modifier.size(20.dp))
            }
        }
    }
}
