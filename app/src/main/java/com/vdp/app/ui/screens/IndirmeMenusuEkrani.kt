package com.vdp.app.ui.screens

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
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.vdp.app.ui.components.BolumBasligi
import com.vdp.app.ui.theme.Aralik
import com.vdp.app.ui.theme.Vdp

// Kalite, ses ve altyazı seçimi
@Composable
fun IndirmeMenusuEkrani(bolumKimlik: String, onGeri: () -> Unit) {
    val kaliteler = listOf(
        "1080p" to "~2,4 GB",
        "720p" to "~1,2 GB",
        "480p" to "~700 MB"
    )
    val sesler = listOf("Türkçe", "İngilizce", "Almanca")
    val altyazilar = listOf("Türkçe", "İngilizce", "Yok")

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
                Text("İndirme", style = MaterialTheme.typography.titleMedium, color = Vdp.Metin)
            }
        }

        item {
            Text(
                "Bölüm $bolumKimlik",
                style = MaterialTheme.typography.bodySmall,
                color = Vdp.Soluk,
                modifier = Modifier.padding(horizontal = Aralik.l)
            )
        }

        item { BolumBasligi("Kalite") }

        items(kaliteler) { (kalite, boyut) ->
            val secili = kalite == "1080p"
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable { }
                    .padding(horizontal = Aralik.l, vertical = Aralik.m),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(kalite, style = MaterialTheme.typography.bodyMedium, color = Vdp.Metin)
                    Text(boyut, style = MaterialTheme.typography.bodySmall, color = Vdp.Soluk)
                }
                if (secili) {
                    Icon(Icons.Filled.Check, "Seçili", tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(20.dp))
                }
            }
        }

        item { BolumBasligi("Ses dilleri") }

        item {
            LazyRow(
                contentPadding = PaddingValues(horizontal = Aralik.l),
                horizontalArrangement = Arrangement.spacedBy(Aralik.s)
            ) {
                items(sesler) { ses ->
                    val secili = ses == "Türkçe"
                    Text(
                        text = ses,
                        style = MaterialTheme.typography.labelLarge,
                        color = if (secili) MaterialTheme.colorScheme.primary else Vdp.Soluk,
                        modifier = Modifier
                            .background(
                                if (secili) MaterialTheme.colorScheme.primary.copy(alpha = 0.15f) else Vdp.Yuzey,
                                MaterialTheme.shapes.small
                            )
                            .clickable { }
                            .padding(horizontal = Aralik.l, vertical = Aralik.s)
                    )
                }
            }
        }

        item { BolumBasligi("Altyazı dilleri") }

        item {
            LazyRow(
                contentPadding = PaddingValues(horizontal = Aralik.l),
                horizontalArrangement = Arrangement.spacedBy(Aralik.s)
            ) {
                items(altyazilar) { altyazi ->
                    val secili = altyazi == "Türkçe"
                    Text(
                        text = altyazi,
                        style = MaterialTheme.typography.labelLarge,
                        color = if (secili) MaterialTheme.colorScheme.primary else Vdp.Soluk,
                        modifier = Modifier
                            .background(
                                if (secili) MaterialTheme.colorScheme.primary.copy(alpha = 0.15f) else Vdp.Yuzey,
                                MaterialTheme.shapes.small
                            )
                            .clickable { }
                            .padding(horizontal = Aralik.l, vertical = Aralik.s)
                    )
                }
            }
        }

        item {
            Spacer(Modifier.height(Aralik.xl))
            Button(
                onClick = { },
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = Aralik.l)
                    .height(52.dp)
            ) {
                Text("Kuyruğa ekle")
            }
        }
    }
}
