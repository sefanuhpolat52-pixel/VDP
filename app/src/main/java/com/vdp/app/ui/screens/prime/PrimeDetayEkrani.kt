package com.vdp.app.ui.screens.prime

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.item
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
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
import com.vdp.app.ui.theme.Aralik
import com.vdp.app.ui.theme.Vdp

// Başlık detayı: özet, sezonlar ve bölümler
@Composable
fun PrimeDetayEkrani(
    durum: PrimeDetayDurum,
    onKapat: () -> Unit,
    onBolumSec: (String) -> Unit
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
                Icon(Icons.Filled.ArrowBack, içerikDescription = "Geri", tint = Vdp.Metin)
            }
            Text(
                "Detay",
                style = MaterialTheme.typography.titleMedium,
                color = Vdp.Metin
            )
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
                Text(
                    "Başlık yükleniyor",
                    style = MaterialTheme.typography.bodySmall,
                    color = Vdp.Soluk
                )
            }

            is PrimeDetayDurum.Hata -> Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(Aralik.xl),
                verticalArrangement = Arrangement.Center,
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Text(
                    durum.mesaj,
                    style = MaterialTheme.typography.titleSmall,
                    color = Vdp.Metin
                )
            }

            is PrimeDetayDurum.Hazir -> Icerik(durum.detay, onBolumSec)
        }
    }
}

// Detay gövdesi
@Composable
private fun Icerik(detay: PrimeDetay, onBolumSec: (String) -> Unit) {
    val sezonlar = detay.bolumler.groupBy { it.sezon }.toSortedMap()

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = androidx.compose.foundation.layout.PaddingValues(
            start = Aralik.l,
            end = Aralik.l,
            bottom = Aralik.xl
        )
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
                        .background(Vdp.Kart)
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
                        Text(
                            detay.baslik.yil,
                            style = MaterialTheme.typography.bodySmall,
                            color = Vdp.Soluk
                        )
                    }
                }
            }
        }

        if (detay.ozet.isNotBlank()) {
            item {
                Spacer(Modifier.height(Aralik.l))
                Text(
                    detay.ozet,
                    style = MaterialTheme.typography.bodySmall,
                    color = Vdp.Soluk
                )
            }
        }

        if (sezonlar.isEmpty()) {
            item {
                Spacer(Modifier.height(Aralik.l))
                Text(
                    "Bölüm bilgisi yok",
                    style = MaterialTheme.typography.bodySmall,
                    color = Vdp.Soluk
                )
            }
        }

        for ((sezon, bolumler) in sezonlar) {
            item {
                Spacer(Modifier.height(Aralik.l))
                Text(
                    "Sezon $sezon",
                    style = MaterialTheme.typography.titleSmall,
                    color = Vdp.Metin
                )
            }
            items(bolumler) { bolum ->
                Satir(bolum, onBolumSec)
            }
        }
    }
}

// Tek bölüm satırı
@Composable
private fun Satir(bolum: PrimeBolum, onBolumSec: (String) -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable { onBolumSec(bolum.kimlik) }
            .padding(vertical = Aralik.m),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            modifier = Modifier
                .size(34.dp)
                .clip(RoundedCornerShape(6.dp))
                .background(Vdp.Kart),
            contentAlignment = Alignment.Center
        ) {
            Text(
                bolum.no.toString(),
                style = MaterialTheme.typography.bodySmall,
                color = Vdp.Metin
            )
        }
        Spacer(Modifier.width(Aralik.m))
        Column(modifier = Modifier.fillMaxWidth()) {
            Text(
                bolum.ad,
                style = MaterialTheme.typography.bodyMedium,
                color = Vdp.Metin,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
            if (bolum.sure.isNotBlank()) {
                Text(
                    bolum.sure,
                    style = MaterialTheme.typography.bodySmall,
                    color = Vdp.Soluk
                )
            }
        }
    }
}
