package com.vdp.app.ui.screens.prime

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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.vdp.app.data.model.Platform
import com.vdp.app.data.prime.PrimeBolum
import com.vdp.app.data.prime.PrimeDetay
import com.vdp.app.data.prime.PrimeSezon
import com.vdp.app.ui.components.SezonDugmesi
import com.vdp.app.ui.theme.Aralik
import com.vdp.app.ui.theme.Vdp

// Başlık detayı: özet, sezonlar ve bölümler
@Composable
fun PrimeDetayEkrani(
    durum: PrimeDetayDurum,
    onKapat: () -> Unit,
    onOynat: (String, String) -> Unit,
    onIndir: (String, String) -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(Vdp.Zemin)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = Aralik.s, vertical = Aralik.s),
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconButton(onClick = onKapat) {
                Icon(Icons.Filled.ArrowBack, contentDescription = "Geri", tint = Vdp.Metin)
            }
            Text("Detay", style = MaterialTheme.typography.titleMedium, color = Vdp.Metin)
        }

        when (durum) {
            PrimeDetayDurum.Yok -> Box(Modifier.fillMaxSize())

            PrimeDetayDurum.Yukleniyor -> Column(
                modifier = Modifier.fillMaxSize(),
                verticalArrangement = Arrangement.Center,
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                CircularProgressIndicator(color = Platform.PRIME.renk)
                Spacer(Modifier.height(Aralik.m))
                Text("Başlık yükleniyor", style = MaterialTheme.typography.bodySmall, color = Vdp.Soluk)
            }

            is PrimeDetayDurum.Hata -> Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(Aralik.xl),
                verticalArrangement = Arrangement.Center,
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Text(durum.mesaj, style = MaterialTheme.typography.titleSmall, color = Vdp.Metin)
            }

            is PrimeDetayDurum.Hazir -> Icerik(durum.detay, onOynat, onIndir)
        }
    }
}

// Detay gövdesi
@Composable
private fun Icerik(
    detay: PrimeDetay,
    onOynat: (String, String) -> Unit,
    onIndir: (String, String) -> Unit
) {
    // Sezonlar bölümlerden türetilir; sunucudan gelen liste de eklenir
    val sezonlar: List<PrimeSezon> = remember(detay) {
        val turet = detay.bolumler.map { it.sezon }.distinct().sorted()
            .map { PrimeSezon(it, "", "Sezon $it") }
        (detay.sezonlar + turet).distinctBy { it.no }.sortedBy { it.no }
    }

    var secili by remember(detay) { mutableStateOf(sezonlar.firstOrNull()?.no ?: 1) }
    val bolumler = detay.bolumler.filter { it.sezon == secili }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = Aralik.l, end = Aralik.l, bottom = Aralik.xl)
    ) {
        item {
            Row(modifier = Modifier.fillMaxWidth()) {
                AsyncImage(
                    model = detay.baslik.kapak,
                    contentDescription = detay.baslik.ad,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier
                        .width(110.dp)
                        .height(160.dp)
                        .clip(RoundedCornerShape(8.dp))
                        .background(MaterialTheme.colorScheme.surfaceVariant)
                )
                Spacer(Modifier.width(Aralik.m))
                Column(modifier = Modifier.fillMaxWidth()) {
                    Text(
                        detay.baslik.ad,
                        style = MaterialTheme.typography.titleMedium,
                        color = Vdp.Metin
                    )
                    if (detay.baslik.yil.isNotBlank()) {
                        Spacer(Modifier.height(Aralik.s))
                        Text(detay.baslik.yil, style = MaterialTheme.typography.bodySmall, color = Vdp.Soluk)
                    }
                    Spacer(Modifier.height(Aralik.m))
                    Row(horizontalArrangement = Arrangement.spacedBy(Aralik.s)) {
                        Button(
                            onClick = { onOynat(detay.baslik.kimlik, detay.baslik.ad) },
                            colors = ButtonDefaults.buttonColors(containerColor = Platform.PRIME.renk)
                        ) {
                            Icon(Icons.Filled.PlayArrow, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(Aralik.s))
                            Text("Oynat")
                        }
                        IconButton(onClick = { onIndir(detay.baslik.kimlik, detay.baslik.ad) }) {
                            Icon(Icons.Filled.Download, contentDescription = "İndir", tint = Vdp.Metin)
                        }
                    }
                }
            }
        }

        if (detay.ozet.isNotBlank()) {
            item {
                Spacer(Modifier.height(Aralik.l))
                Text(detay.ozet, style = MaterialTheme.typography.bodySmall, color = Vdp.Soluk)
            }
        }

        if (sezonlar.size > 1) {
            item {
                Spacer(Modifier.height(Aralik.m))
                LazyRow(horizontalArrangement = Arrangement.spacedBy(Aralik.s)) {
                    items(sezonlar) { sezon ->
                        FilterChip(
                            selected = secili == sezon.no,
                            onClick = { secili = sezon.no },
                            label = { Text(sezon.ad) }
                        )
                    }
                }
            }
        }

        if (bolumler.isNotEmpty()) {
            item {
                Spacer(Modifier.height(Aralik.m))
                SezonDugmesi(
                    diziAdi = detay.baslik.ad,
                    sezon = sezonlar.firstOrNull { it.no == secili },
                    bolumler = bolumler
                )
            }

            items(bolumler) { bolum ->
                Satir(bolum, onOynat, onIndir)
            }
        } else {
            item {
                Spacer(Modifier.height(Aralik.l))
                Text(
                    "Bölüm listesi yok. Yukarıdaki Oynat ile açabilirsin.",
                    style = MaterialTheme.typography.bodySmall,
                    color = Vdp.Soluk
                )
            }
        }
    }
}

// Tek bölüm satırı
@Composable
private fun Satir(
    bolum: PrimeBolum,
    onOynat: (String, String) -> Unit,
    onIndir: (String, String) -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable { onOynat(bolum.kimlik, bolum.ad) }
            .padding(vertical = Aralik.m),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            modifier = Modifier
                .size(34.dp)
                .clip(RoundedCornerShape(6.dp))
                .background(MaterialTheme.colorScheme.surfaceVariant),
            contentAlignment = Alignment.Center
        ) {
            Text(bolum.no.toString(), style = MaterialTheme.typography.bodySmall, color = Vdp.Metin)
        }
        Spacer(Modifier.width(Aralik.m))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                bolum.ad,
                style = MaterialTheme.typography.bodyMedium,
                color = Vdp.Metin,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
            if (bolum.sure.isNotBlank()) {
                Text(bolum.sure, style = MaterialTheme.typography.bodySmall, color = Vdp.Soluk)
            }
        }
        IconButton(onClick = { onIndir(bolum.kimlik, bolum.ad) }) {
            Icon(Icons.Filled.Download, contentDescription = "İndir", tint = Vdp.Soluk, modifier = Modifier.size(18.dp))
        }
    }
}
