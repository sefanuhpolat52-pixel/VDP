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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.unit.dp
import com.vdp.app.data.model.Platform
import com.vdp.app.ui.components.BolumBasligi
import com.vdp.app.ui.components.YerTutucu
import com.vdp.app.ui.theme.Aralik
import com.vdp.app.ui.theme.Vdp

// Platform kataloğu: raflar ve arama
@Composable
fun PlatformAnaEkrani(platform: Platform, onBaslikSec: (String) -> Unit) {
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
                    .padding(horizontal = Aralik.l, vertical = Aralik.s),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = platform.ad,
                        style = MaterialTheme.typography.headlineMedium,
                        color = Vdp.Metin
                    )
                    Text(
                        text = "Katalog",
                        style = MaterialTheme.typography.bodySmall,
                        color = Vdp.Soluk
                    )
                }
                Icon(
                    imageVector = Icons.Filled.Search,
                    contentDescription = "Ara",
                    tint = platform.renk,
                    modifier = Modifier.size(24.dp)
                )
            }
        }

        item {
            OutlinedTextField(
                value = "",
                onValueChange = {},
                placeholder = { Text("Ara", color = Vdp.Soluk) },
                singleLine = true,
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = Aralik.l, vertical = Aralik.s)
            )
        }

        // Raflar
        repeat(2) { raf ->
            item {
                BolumBasligi(if (raf == 0) "Öne çıkanlar" else "Yeni eklenenler")
                LazyRow(
                    contentPadding = PaddingValues(horizontal = Aralik.l),
                    horizontalArrangement = Arrangement.spacedBy(Aralik.m)
                ) {
                    items((1..8).toList()) { i ->
                        Column(
                            modifier = Modifier
                                .width(124.dp)
                                .clickable { onBaslikSec("$i") }
                        ) {
                            YerTutucu(yukseklik = 180, modifier = Modifier.clip(RoundedCornerShape(14.dp)))
                            Spacer(Modifier.height(Aralik.s))
                            Text(
                                text = "Başlık $i",
                                style = MaterialTheme.typography.bodySmall,
                                color = Vdp.Metin,
                                maxLines = 1
                            )
                        }
                    }
                }
            }
        }

        item {
            BolumBasligi("Tümü")
        }

        // Izgara
        items((1..12).chunked(3).toList()) { satir ->
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = Aralik.l, vertical = Aralik.s),
                horizontalArrangement = Arrangement.spacedBy(Aralik.m)
            ) {
                satir.forEach { i ->
                    Column(modifier = Modifier.weight(1f)) {
                        YerTutucu(yukseklik = 150)
                        Spacer(Modifier.height(Aralik.xs))
                        Text(
                            text = "Başlık $i",
                            style = MaterialTheme.typography.labelSmall,
                            color = Vdp.Metin,
                            maxLines = 1
                        )
                    }
                }
            }
        }
    }
}
