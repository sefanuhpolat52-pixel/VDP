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
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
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
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.input.ImeAction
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
fun PrimeAnaEkrani(
    onBaslikSec: (String) -> Unit,
    onIndir: (String, String) -> Unit,
    onTani: () -> Unit,
    vm: PrimeViewModel = viewModel()
) {
    val durum by vm.durum.collectAsStateWithLifecycle()
    val aramaSonuc by vm.arama.collectAsStateWithLifecycle()
    val detayDurum by vm.detay.collectAsStateWithLifecycle()
    var aramaMetni by rememberSaveable { mutableStateOf("") }
    var oynatKimlik by remember { mutableStateOf<String?>(null) }
    var oynatAd by remember { mutableStateOf("") }

    LaunchedEffect(Unit) { vm.baslat() }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Vdp.Zemin)
    ) {
        when (val anlik = durum) {

            is PrimeDurum.Giris -> PrimeGirisEkrani(
                mesaj = anlik.mesaj,
                onGiris = { vm.girisDogrula() },
                onSifirla = { vm.cikis() }
            )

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
                TextButton(onClick = { vm.baslat(true) }) {
                    Text("Yeniden dene", color = Platform.PRIME.renk)
                }
            }

            is PrimeDurum.Hazir -> Katalog(
                raflar = anlik.raflar,
                aramaSonuc = aramaSonuc,
                aramaMetni = aramaMetni,
                onTani = onTani,
                onArama = { metin ->
                    aramaMetni = metin
                    vm.ara(metin)
                },
                onAramaTemizle = {
                    aramaMetni = ""
                    vm.aramaTemizle()
                },
                onSec = { kimlik -> vm.detayAc(kimlik) }
            )
        }

        if (detayDurum !is PrimeDetayDurum.Yok) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Vdp.Zemin)
            ) {
                PrimeDetayEkrani(
                    durum = detayDurum,
                    onKapat = { vm.detayKapat() },
                    onOynat = { kimlik, ad ->
                        oynatAd = ad
                        oynatKimlik = kimlik
                    },
                    onIndir = { kimlik, ad -> onIndir(kimlik, ad) }
                )
            }
        }

        val kimlik = oynatKimlik
        if (kimlik != null) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Vdp.Zemin)
            ) {
                PrimeOynaticiEkrani(
                    kimlik = kimlik,
                    baslik = oynatAd,
                    onKapat = { oynatKimlik = null }
                )
            }
        }
    }
}

// Katalog gövdesi: başlık, arama kutusu, raflar veya arama sonuçları
@Composable
private fun Katalog(
    raflar: List<PrimeRaf>,
    aramaSonuc: List<PrimeBaslik>,
    aramaMetni: String,
    onTani: () -> Unit,
    onArama: (String) -> Unit,
    onAramaTemizle: () -> Unit,
    onSec: (String) -> Unit
) {
    Column(modifier = Modifier.fillMaxSize()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = Aralik.l, top = Aralik.s),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                "Prime Video",
                style = MaterialTheme.typography.titleSmall,
                color = Vdp.Metin,
                modifier = Modifier.weight(1f)
            )
            TextButton(onClick = onTani) { Text("Tanılama", color = Vdp.Soluk) }
        }

        OutlinedTextField(
            value = aramaMetni,
            onValueChange = onArama,
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = Aralik.l, vertical = Aralik.s),
            singleLine = true,
            placeholder = { Text("Prime Video'da ara", style = MaterialTheme.typography.bodySmall) },
            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
            keyboardActions = KeyboardActions(onSearch = { onArama(aramaMetni) }),
            trailingIcon = {
                if (aramaMetni.isBlank()) {
                    Icon(Icons.Filled.Search, contentDescription = "Ara", tint = Vdp.Soluk)
                } else {
                    IconButton(onClick = onAramaTemizle) {
                        Icon(Icons.Filled.Close, contentDescription = "Temizle", tint = Vdp.Soluk)
                    }
                }
            }
        )

        if (aramaMetni.isNotBlank()) {
            LazyColumn(modifier = Modifier.fillMaxSize()) {
                items(aramaSonuc) { oge ->
                    Kart(oge, onSec, Modifier.fillMaxWidth())
                }
                if (aramaSonuc.isEmpty()) {
                    item {
                        Text(
                            "Sonuç yok",
                            style = MaterialTheme.typography.bodySmall,
                            color = Vdp.Soluk,
                            modifier = Modifier.padding(Aralik.l)
                        )
                    }
                }
            }
            return
        }

        LazyColumn(modifier = Modifier.fillMaxSize()) {
            raflar.forEach { raf ->
                item {
                    Text(
                        raf.ad,
                        style = MaterialTheme.typography.titleSmall,
                        color = Vdp.Metin,
                        modifier = Modifier.padding(
                            start = Aralik.l,
                            end = Aralik.l,
                            top = Aralik.l,
                            bottom = Aralik.s
                        )
                    )
                }
                item {
                    LazyRow(
                        contentPadding = PaddingValues(start = Aralik.l, end = Aralik.l),
                        horizontalArrangement = Arrangement.spacedBy(Aralik.s)
                    ) {
                        items(raf.ogeler) { oge ->
                            Kart(oge, onSec, Modifier.width(120.dp))
                        }
                    }
                }
            }
        }
    }
}

// Tek başlık kartı
@Composable
private fun Kart(oge: PrimeBaslik, onSec: (String) -> Unit, modifier: Modifier) {
    Column(
        modifier = modifier
            .clickable { onSec(oge.kimlik) }
            .padding(vertical = Aralik.s)
    ) {
        AsyncImage(
            model = oge.kapak,
            contentDescription = oge.ad,
            contentScale = ContentScale.Crop,
            modifier = Modifier
                .fillMaxWidth()
                .height(170.dp)
                .clip(RoundedCornerShape(8.dp))
                .background(MaterialTheme.colorScheme.surfaceVariant)
        )
        Spacer(Modifier.height(Aralik.s))
        Text(
            oge.ad,
            style = MaterialTheme.typography.bodySmall,
            color = Vdp.Metin,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis
        )
    }
}
