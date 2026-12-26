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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Logout
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import coil.compose.AsyncImage
import com.vdp.app.data.model.Platform
import com.vdp.app.data.prime.PrimeBaslik
import com.vdp.app.data.prime.PrimeRaf
import com.vdp.app.ui.theme.Aralik
import com.vdp.app.ui.theme.Vdp

// Prime ana sayfası: giriş kontrolü ve katalog
@Composable
fun PrimeAnaEkrani(onBaslikSec: (String) -> Unit, vm: PrimeViewModel = viewModel()) {
    val durum by vm.durum.collectAsStateWithLifecycle()
    val aramaSonuc by vm.arama.collectAsStateWithLifecycle()
    var aramaMetni by rememberSaveable { mutableStateOf("") }

    LaunchedEffect(Unit) { vm.baslat() }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Vdp.Zemin)
    ) {
        when (val anlik = durum) {

            PrimeDurum.Giris -> PrimeGirisEkrani(onBasarili = { vm.girisBitti() })

            PrimeDurum.Yukleniyor -> Column(
                modifier = Modifier.fillMaxSize(),
                verticalArrangement = Arrangement.Center,
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                CircularProgressIndicator(color = Platform.PRIME.renk)
                Spacer(Modifier.height(Aralik.m))
                Text(
                    "Katalog yükleniyor",
                    style = MaterialTheme.typography.bodySmall,
                    color = Vdp.Soluk
                )
            }

            is PrimeDurum.Hata -> Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(Aralik.xl),
                verticalArrangement = Arrangement.Center,
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Text(
                    anlik.mesaj,
                    style = MaterialTheme.typography.titleSmall,
                    color = Vdp.Metin
                )
                Spacer(Modifier.height(Aralik.m))
                if (anlik.oturumBitti) {
                    TextButton(onClick = { vm.cikis() }) { Text("Yeniden giriş yap") }
                } else {
                    TextButton(onClick = { vm.baslat(true) }) { Text("Yeniden dene") }
                }
            }

            is PrimeDurum.Hazir -> Katalog(
                raflar = anlik.raflar,
                aramaSonuc = aramaSonuc,
                aramaMetni = aramaMetni,
                onAramaDegis = { metin ->
                    aramaMetni = metin
                    vm.ara(metin)
                },
                onBaslikSec = onBaslikSec,
                onCikis = { vm.cikis() }
            )
        }
    }
}

// Katalog gövdesi: arama ve raflar
@Composable
private fun Katalog(
    raflar: List<PrimeRaf>,
    aramaSonuc: List<PrimeBaslik>,
    aramaMetni: String,
    onAramaDegis: (String) -> Unit,
    onBaslikSec: (String) -> Unit,
    onCikis: () -> Unit
) {
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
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
                        "Prime Video",
                        style = MaterialTheme.typography.headlineMedium,
                        color = Vdp.Metin
                    )
                    Text(
                        "Katalog",
                        style = MaterialTheme.typography.bodySmall,
                        color = Vdp.Soluk
                    )
                }
                IconButton(onClick = onCikis) {
                    Icon(Icons.Filled.Logout, "Oturumu kapat", tint = Vdp.Soluk)
                }
            }
        }

        item {
            OutlinedTextField(
                value = aramaMetni,
                onValueChange = onAramaDegis,
                placeholder = { Text("Film veya dizi ara", color = Vdp.Soluk) },
                leadingIcon = { Icon(Icons.Filled.Search, "Ara", tint = Vdp.Soluk) },
                singleLine = true,
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = Aralik.l, vertical = Aralik.s)
            )
        }

        if (aramaMetni.isNotBlank()) {
            if (aramaSonuc.isEmpty()) {
                item {
                    Text(
                        "Sonuç yok",
                        style = MaterialTheme.typography.bodySmall,
                        color = Vdp.Soluk,
                        modifier = Modifier.padding(Aralik.l)
                    )
                }
            } else {
                items(aramaSonuc.chunked(3)) { satir ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = Aralik.l, vertical = Aralik.s),
                        horizontalArrangement = Arrangement.spacedBy(Aralik.m)
                    ) {
                        satir.forEach { baslik ->
                            Kart(
                                baslik = baslik,
                                modifier = Modifier.weight(1f),
                                onTikla = { onBaslikSec(baslik.kimlik) }
                            )
                        }
                        repeat(3 - satir.size) { Spacer(Modifier.weight(1f)) }
                    }
                }
            }
        } else {
            items(raflar) { raf ->
                Column {
                    Text(
                        raf.ad,
                        style = MaterialTheme.typography.titleMedium,
                        color = Vdp.Metin,
                        modifier = Modifier.padding(horizontal = Aralik.l, vertical = Aralik.s)
                    )
                    LazyRow(
                        contentPadding = PaddingValues(horizontal = Aralik.l),
                        horizontalArrangement = Arrangement.spacedBy(Aralik.m)
                    ) {
                        items(raf.ogeler) { baslik ->
                            Kart(
                                baslik = baslik,
                                modifier = Modifier.width(124.dp),
                                onTikla = { onBaslikSec(baslik.kimlik) }
                            )
                        }
                    }
                    Spacer(Modifier.height(Aralik.l))
                }
            }
        }
    }
}

// Kapak kartı
@Composable
private fun Kart(baslik: PrimeBaslik, modifier: Modifier = Modifier, onTikla: () -> Unit) {
    Column(modifier = modifier.clickable { onTikla() }) {
        AsyncImage(
            model = baslik.kapak,
            contentDescription = baslik.ad,
            contentScale = ContentScale.Crop,
            modifier = Modifier
                .fillMaxWidth()
                .height(180.dp)
                .clip(RoundedCornerShape(12.dp))
                .background(Vdp.YuzeyUst)
        )
        Spacer(Modifier.height(Aralik.xs))
        Text(
            baslik.ad,
            style = MaterialTheme.typography.labelSmall,
            color = Vdp.Metin,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis
        )
    }
}
