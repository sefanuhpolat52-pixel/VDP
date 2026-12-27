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
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Share
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.vdp.app.data.db.Indirme
import com.vdp.app.data.db.VdpDb
import com.vdp.app.data.indirme.SilmeIslemi
import com.vdp.app.ui.theme.Aralik
import com.vdp.app.ui.theme.Vdp
import com.vdp.app.util.DisariAktarma
import kotlinx.coroutines.launch

// İndirilenler: platforma göre filtre, oynatma, paylaşma ve silme
@Composable
fun IndirilenlerEkrani(onOynat: (Indirme) -> Unit = {}) {
    val context = LocalContext.current
    val kapsam = rememberCoroutineScope()

    var hepsi by remember { mutableStateOf<List<Indirme>>(emptyList()) }
    var filtre by remember { mutableStateOf<String?>(null) }
    var silinecek by remember { mutableStateOf<Indirme?>(null) }
    var tazele by remember { mutableStateOf(0) }

    LaunchedEffect(tazele) {
        hepsi = try {
            VdpDb.al(context).indirmeDao().tamamlananlar()
        } catch (_: Exception) {
            emptyList()
        }
    }

    val liste = hepsi.filter { filtre == null || it.platform == filtre }
    val platformlar = hepsi.map { it.platform }.distinct()
    val toplam = liste.sumOf { it.boyut }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .background(Vdp.Zemin),
        contentPadding = PaddingValues(bottom = Aralik.xxl)
    ) {
        item {
            Column(modifier = Modifier.padding(horizontal = Aralik.l, vertical = Aralik.m)) {
                Text("İndirilenler", style = MaterialTheme.typography.titleLarge, color = Vdp.Metin)
                Text(
                    "${liste.size} dosya · ${boyut(toplam)}",
                    style = MaterialTheme.typography.bodySmall,
                    color = Vdp.Soluk
                )
            }
        }

        if (platformlar.size > 1) {
            item {
                LazyRow(contentPadding = PaddingValues(horizontal = Aralik.l)) {
                    item {
                        Etiket("Tümü", filtre == null) { filtre = null }
                    }
                    items(platformlar.size) { sira ->
                        val platform = platformlar[sira]
                        Etiket(platform, filtre == platform) { filtre = platform }
                    }
                }
            }
        }

        if (liste.isEmpty()) {
            item {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(Aralik.xxl),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(Aralik.s)
                ) {
                    Text("İndirilen dosya yok", color = Vdp.Metin)
                    Text(
                        "Katalogdan bir bölüm indirdiğinde burada listelenir.",
                        style = MaterialTheme.typography.bodySmall,
                        color = Vdp.Soluk
                    )
                }
            }
        }

        items(liste.size) { sira ->
            val kayit = liste[sira]
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable { onOynat(kayit) }
                    .padding(horizontal = Aralik.l, vertical = Aralik.s),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(
                    Icons.Filled.PlayArrow,
                    "Oynat",
                    tint = Vdp.Vurgu,
                    modifier = Modifier.size(26.dp)
                )
                Spacer(Modifier.size(Aralik.m))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        kayit.baslik,
                        style = MaterialTheme.typography.bodyMedium,
                        color = Vdp.Metin,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        "${kayit.kalite} · ${boyut(kayit.boyut)}",
                        style = MaterialTheme.typography.bodySmall,
                        color = Vdp.Soluk
                    )
                }
                IconButton(onClick = { DisariAktarma.paylas(context, kayit) }) {
                    Icon(Icons.Filled.Share, "Paylaş", tint = Vdp.Soluk, modifier = Modifier.size(18.dp))
                }
                IconButton(onClick = { silinecek = kayit }) {
                    Icon(Icons.Filled.Delete, "Sil", tint = Vdp.Hata, modifier = Modifier.size(18.dp))
                }
            }
        }

        if (hepsi.isNotEmpty()) {
            item {
                Spacer(Modifier.height(Aralik.m))
                TextButton(
                    onClick = {
                        kapsam.launch {
                            SilmeIslemi.bitenleriTemizle(context)
                            tazele++
                        }
                    },
                    modifier = Modifier.padding(horizontal = Aralik.s)
                ) {
                    Text("Listeden temizle", color = Vdp.Vurgu)
                }
            }
        }
    }

    silinecek?.let { kayit ->
        AlertDialog(
            onDismissRequest = { silinecek = null },
            title = { Text("Silinsin mi?") },
            text = { Text("${kayit.baslik} dosyası cihazdan silinecek.") },
            confirmButton = {
                TextButton(onClick = {
                    val hedef = kayit
                    silinecek = null
                    kapsam.launch {
                        SilmeIslemi.sil(context, hedef)
                        tazele++
                    }
                }) { Text("Sil") }
            },
            dismissButton = {
                TextButton(onClick = { silinecek = null }) { Text("Vazgeç") }
            }
        )
    }
}

// Filtre etiketi
@Composable
private fun Etiket(metin: String, secili: Boolean, tikla: () -> Unit) {
    Text(
        metin,
        color = if (secili) Vdp.Zemin else Vdp.Metin,
        style = MaterialTheme.typography.bodySmall,
        modifier = Modifier
            .padding(end = Aralik.s)
            .background(if (secili) Vdp.Vurgu else Vdp.Soluk.copy(alpha = 0.25f))
            .clickable { tikla() }
            .padding(horizontal = Aralik.m, vertical = Aralik.xs)
    )
}

// Baytı okunur yazar
private fun boyut(bayt: Long): String {
    val mb = bayt / (1024.0 * 1024.0)
    return if (mb >= 1024) String.format("%.1f GB", mb / 1024) else String.format("%.0f MB", mb)
}
