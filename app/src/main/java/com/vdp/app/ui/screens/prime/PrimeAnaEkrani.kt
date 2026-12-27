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
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.FavoriteBorder
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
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
import com.vdp.app.data.prime.KisiselOge
import com.vdp.app.data.prime.PrimeBaslik
import com.vdp.app.data.prime.PrimeRaf
import com.vdp.app.ui.theme.Aralik
import com.vdp.app.ui.theme.Vdp

// Prime ana sayfası: site, katalog, listem ve arama
@Composable
fun PrimeAnaEkrani(
    onBaslikSec: (String) -> Unit,
    onIndir: (String, String) -> Unit,
    onTani: () -> Unit,
    vm: PrimeViewModel = viewModel()
) {
    val durum by vm.durum.collectAsStateWithLifecycle()
    val siteMesaji by vm.siteMesaji.collectAsStateWithLifecycle()
    val aramaSonuc by vm.arama.collectAsStateWithLifecycle()
    val detayDurum by vm.detay.collectAsStateWithLifecycle()
    val liste by vm.liste.collectAsStateWithLifecycle()
    val son by vm.son.collectAsStateWithLifecycle()
    val aramalar by vm.aramalar.collectAsStateWithLifecycle()

    var aramaMetni by rememberSaveable { mutableStateOf("") }
    var sadeceListe by rememberSaveable { mutableStateOf(false) }
    var secilenTur by rememberSaveable { mutableStateOf("") }
    var siralama by rememberSaveable { mutableStateOf(0) }
    var oynatKimlik by remember { mutableStateOf<String?>(null) }
    var oynatAd by remember { mutableStateOf("") }

    LaunchedEffect(Unit) {
        vm.kisiselYukle()
        vm.baslat()
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Vdp.Zemin)
    ) {
        when (val anlik = durum) {

            PrimeDurum.Site -> PrimeSiteEkrani(
                mesaj = siteMesaji,
                onUygulama = { vm.uygulamayaGec() },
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
                Spacer(Modifier.height(Aralik.s))
                TextButton(onClick = { vm.siteyeDon() }) {
                    Text("Siteye dön", color = Vdp.Soluk)
                }
            }

            is PrimeDurum.Hazir -> Katalog(
                raflar = anlik.raflar,
                aramaSonuc = aramaSonuc,
                aramalar = aramalar,
                liste = liste,
                son = son,
                aramaMetni = aramaMetni,
                sadeceListe = sadeceListe,
                secilenTur = secilenTur,
                siralama = siralama,
                onTani = onTani,
                onSite = { vm.siteyeDon() },
                onArama = { metin ->
                    aramaMetni = metin
                    vm.ara(metin)
                },
                onAramaKaydet = { vm.aramaKaydet(it) },
                onAramalariTemizle = { vm.aramalariTemizle() },
                onAramaTemizle = {
                    aramaMetni = ""
                    vm.aramaTemizle()
                },
                onListeSec = { sadeceListe = it; if (it) secilenTur = "" },
                onTurSec = { secilenTur = it; if (it.isNotBlank()) sadeceListe = false },
                onSiralama = { siralama = (siralama + 1) % 2 },
                onSonTemizle = { vm.sonTemizle() },
                onListeDegistir = { kimlik, ad, kapak -> vm.listeDegistir(kimlik, ad, kapak) },
                onSec = { kimlik, ad, kapak ->
                    onBaslikSec(kimlik)
                    vm.detayAc(kimlik, ad, kapak)
                }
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

// Katalog gövdesi
@Composable
private fun Katalog(
    raflar: List<PrimeRaf>,
    aramaSonuc: List<PrimeBaslik>,
    aramalar: List<String>,
    liste: List<KisiselOge>,
    son: List<KisiselOge>,
    aramaMetni: String,
    sadeceListe: Boolean,
    secilenTur: String,
    siralama: Int,
    onTani: () -> Unit,
    onSite: () -> Unit,
    onArama: (String) -> Unit,
    onAramaKaydet: (String) -> Unit,
    onAramalariTemizle: () -> Unit,
    onAramaTemizle: () -> Unit,
    onListeSec: (Boolean) -> Unit,
    onTurSec: (String) -> Unit,
    onSiralama: () -> Unit,
    onSonTemizle: () -> Unit,
    onListeDegistir: (String, String, String) -> Unit,
    onSec: (String, String, String) -> Unit
) {
    val listeKimlikleri = remember(liste) { liste.map { it.kimlik }.toSet() }
    val tumOgeler = remember(raflar) { raflar.flatMap { it.ogeler }.distinctBy { it.kimlik } }
    val turler = remember(tumOgeler) {
        tumOgeler.mapNotNull { oge -> oge.tur.takeIf { it.isNotBlank() } }
            .distinct()
            .take(8)
    }

    val suzulen = when {
        sadeceListe -> liste
        secilenTur.isNotBlank() -> tumOgeler.filter { it.tur == secilenTur }
            .map { KisiselOge(it.kimlik, it.ad, it.kapak) }
        else -> emptyList()
    }

    val sirali = if (siralama == 0) suzulen else suzulen.sortedByDescending { it.ad }

    Column(modifier = Modifier.fillMaxSize()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = Aralik.l, end = Aralik.s, top = Aralik.s),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                "Prime Video",
                style = MaterialTheme.typography.titleSmall,
                color = Vdp.Metin,
                modifier = Modifier.weight(1f)
            )
            TextButton(onClick = onSite) { Text("Site", color = Vdp.Soluk) }
            TextButton(onClick = onTani) { Text("Tanılama", color = Vdp.Soluk) }
        }

        LazyRow(
            contentPadding = PaddingValues(horizontal = Aralik.l),
            horizontalArrangement = Arrangement.spacedBy(Aralik.s)
        ) {
            item {
                FilterChip(
                    selected = sadeceListe,
                    onClick = { onListeSec(!sadeceListe) },
                    label = { Text(if (liste.isEmpty()) "Listem" else "Listem ${liste.size}") }
                )
            }
            items(turler) { tur ->
                FilterChip(
                    selected = secilenTur == tur,
                    onClick = { onTurSec(if (secilenTur == tur) "" else tur) },
                    label = { Text(tur) }
                )
            }
            if (sadeceListe || secilenTur.isNotBlank()) {
                item {
                    FilterChip(
                        selected = siralama == 1,
                        onClick = onSiralama,
                        label = { Text(if (siralama == 0) "A-Z" else "Z-A") }
                    )
                }
            }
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
            keyboardActions = KeyboardActions(onSearch = { onAramaKaydet(aramaMetni) }),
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

        if (aramaMetni.isBlank() && aramalar.isNotEmpty()) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = Aralik.l, end = Aralik.s),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    "Son aramalar",
                    style = MaterialTheme.typography.labelSmall,
                    color = Vdp.Soluk,
                    modifier = Modifier.weight(1f)
                )
                TextButton(onClick = onAramalariTemizle) { Text("Temizle", color = Vdp.Soluk) }
            }
            LazyRow(
                contentPadding = PaddingValues(horizontal = Aralik.l),
                horizontalArrangement = Arrangement.spacedBy(Aralik.s)
            ) {
                items(aramalar) { terim ->
                    FilterChip(
                        selected = false,
                        onClick = {
                            onArama(terim)
                            onAramaKaydet(terim)
                        },
                        label = { Text(terim) }
                    )
                }
            }
        }

        if (aramaMetni.isNotBlank()) {
            if (aramaSonuc.isEmpty()) {
                Text(
                    "Sonuç yok",
                    style = MaterialTheme.typography.bodySmall,
                    color = Vdp.Soluk,
                    modifier = Modifier.padding(Aralik.l)
                )
            } else {
                LazyVerticalGrid(
                    columns = GridCells.Fixed(3),
                    contentPadding = PaddingValues(Aralik.l),
                    horizontalArrangement = Arrangement.spacedBy(Aralik.s),
                    verticalArrangement = Arrangement.spacedBy(Aralik.m)
                ) {
                    items(aramaSonuc) { oge ->
                        Kart(
                            kimlik = oge.kimlik,
                            ad = oge.ad,
                            kapak = oge.kapak,
                            listede = listeKimlikleri.contains(oge.kimlik),
                            onSec = { onSec(oge.kimlik, oge.ad, oge.kapak) },
                            onListe = { onListeDegistir(oge.kimlik, oge.ad, oge.kapak) }
                        )
                    }
                }
            }
            return
        }

        if (sadeceListe || secilenTur.isNotBlank()) {
            if (sirali.isEmpty()) {
                Text(
                    if (sadeceListe) "Listen boş. Kartlardaki kalbi kullan." else "Bu türde başlık yok.",
                    style = MaterialTheme.typography.bodySmall,
                    color = Vdp.Soluk,
                    modifier = Modifier.padding(Aralik.l)
                )
            } else {
                LazyVerticalGrid(
                    columns = GridCells.Fixed(3),
                    contentPadding = PaddingValues(Aralik.l),
                    horizontalArrangement = Arrangement.spacedBy(Aralik.s),
                    verticalArrangement = Arrangement.spacedBy(Aralik.m)
                ) {
                    items(sirali) { oge ->
                        Kart(
                            kimlik = oge.kimlik,
                            ad = oge.ad,
                            kapak = oge.kapak,
                            listede = true,
                            onSec = { onSec(oge.kimlik, oge.ad, oge.kapak) },
                            onListe = { onListeDegistir(oge.kimlik, oge.ad, oge.kapak) }
                        )
                    }
                }
            }
            return
        }

        LazyColumn(modifier = Modifier.fillMaxSize()) {
            if (son.isNotEmpty()) {
                item {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(start = Aralik.l, end = Aralik.s, top = Aralik.l),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            "Son izlediklerin",
                            style = MaterialTheme.typography.titleSmall,
                            color = Vdp.Metin,
                            modifier = Modifier.weight(1f)
                        )
                        TextButton(onClick = onSonTemizle) { Text("Temizle", color = Vdp.Soluk) }
                    }
                }
                item {
                    LazyRow(
                        contentPadding = PaddingValues(horizontal = Aralik.l),
                        horizontalArrangement = Arrangement.spacedBy(Aralik.s)
                    ) {
                        items(son) { oge ->
                            Kart(
                                kimlik = oge.kimlik,
                                ad = oge.ad,
                                kapak = oge.kapak,
                                listede = listeKimlikleri.contains(oge.kimlik),
                                genislik = 130.dp,
                                onSec = { onSec(oge.kimlik, oge.ad, oge.kapak) },
                                onListe = { onListeDegistir(oge.kimlik, oge.ad, oge.kapak) }
                            )
                        }
                    }
                }
            }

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
                        contentPadding = PaddingValues(horizontal = Aralik.l),
                        horizontalArrangement = Arrangement.spacedBy(Aralik.s)
                    ) {
                        items(raf.ogeler) { oge ->
                            Kart(
                                kimlik = oge.kimlik,
                                ad = oge.ad,
                                kapak = oge.kapak,
                                listede = listeKimlikleri.contains(oge.kimlik),
                                genislik = 120.dp,
                                onSec = { onSec(oge.kimlik, oge.ad, oge.kapak) },
                                onListe = { onListeDegistir(oge.kimlik, oge.ad, oge.kapak) }
                            )
                        }
                    }
                }
            }
        }
    }
}

// Tek başlık kartı; kalp düğmesi listeme ekler
@Composable
private fun Kart(
    kimlik: String,
    ad: String,
    kapak: String,
    listede: Boolean,
    onSec: () -> Unit,
    onListe: () -> Unit,
    genislik: androidx.compose.ui.unit.Dp? = null
) {
    Column(
        modifier = Modifier
            .then(if (genislik != null) Modifier.width(genislik) else Modifier.fillMaxWidth())
            .clickable { onSec() }
            .padding(vertical = Aralik.s)
    ) {
        Box {
            AsyncImage(
                model = kapak,
                contentDescription = ad,
                contentScale = ContentScale.Crop,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(if (genislik != null) 180.dp else 165.dp)
                    .clip(RoundedCornerShape(8.dp))
                    .background(MaterialTheme.colorScheme.surfaceVariant)
            )
            IconButton(
                onClick = onListe,
                modifier = Modifier.align(Alignment.TopEnd)
            ) {
                Icon(
                    if (listede) Icons.Filled.Favorite else Icons.Filled.FavoriteBorder,
                    contentDescription = if (listede) "Listemden çıkar" else "Listeme ekle",
                    tint = if (listede) Platform.PRIME.renk else Vdp.Metin
                )
            }
        }
        Spacer(Modifier.height(Aralik.s))
        Text(
            ad,
            style = MaterialTheme.typography.bodySmall,
            color = Vdp.Metin,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis
        )
    }
}
