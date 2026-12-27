package com.vdp.app.ui.screens

import androidx.compose.foundation.background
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
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowDownward
import androidx.compose.material.icons.filled.ArrowUpward
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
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
import com.vdp.app.data.indirme.IndirmeKuyrugu
import com.vdp.app.data.indirme.IndirmeMotoru
import com.vdp.app.ui.theme.Aralik
import com.vdp.app.ui.theme.Vdp
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

// Kuyruk: tek indirme kuralı, sıralama, duraklatma ve iptal
@Composable
fun KuyrukEkrani() {
    val context = LocalContext.current
    val kapsam = rememberCoroutineScope()
    var ogeler by remember { mutableStateOf<List<Indirme>>(emptyList()) }

    // Liste her saniye tazelenir
    LaunchedEffect(Unit) {
        while (true) {
            ogeler = try {
                VdpDb.al(context).indirmeDao().kuyruk()
            } catch (_: Exception) {
                emptyList()
            }
            delay(1000)
        }
    }

    val aktif = ogeler.firstOrNull { it.durum == "iniyor" }
    val bekleyen = ogeler.filter { it.durum != "iniyor" }
    val hataliVar = ogeler.any { it.durum == "hata" }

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
                    .padding(horizontal = Aralik.l, vertical = Aralik.m),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    "Kuyruk",
                    style = MaterialTheme.typography.titleLarge,
                    color = Vdp.Metin,
                    modifier = Modifier.weight(1f)
                )
                if (ogeler.any { it.durum == "duraklatildi" }) {
                    TextButton(onClick = { IndirmeMotoru.servis(context) }) {
                        Text("Devam et")
                    }
                }
            }
        }

        if (hataliVar) {
            item {
                TextButton(
                    onClick = { kapsam.launch { IndirmeKuyrugu.hatlilariTekrarDene(context) } },
                    modifier = Modifier.padding(horizontal = Aralik.s)
                ) {
                    Text("Hatalıları tekrar dene", color = Vdp.Vurgu)
                }
            }
        }

        if (ogeler.isEmpty()) {
            item {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(Aralik.xxl),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(Aralik.s)
                ) {
                    Text("Kuyruk boş", color = Vdp.Metin)
                    Text(
                        "Bir bölüm seçip indirmeye eklediğinde burada görünür.",
                        style = MaterialTheme.typography.bodySmall,
                        color = Vdp.Soluk
                    )
                }
            }
        }

        aktif?.let { kayit ->
            item { Baslik("İndiriliyor") }
            item { Oge(kayit, aktif = true, kapsam = kapsam) }
        }

        if (bekleyen.isNotEmpty()) {
            item { Baslik("Sırada") }
            items(bekleyen.size) { sira ->
                Oge(bekleyen[sira], aktif = false, kapsam = kapsam)
            }
        }
    }
}

// Tek kuyruk satırı
@Composable
private fun Oge(
    kayit: Indirme,
    aktif: Boolean,
    kapsam: kotlinx.coroutines.CoroutineScope
) {
    val context = LocalContext.current

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = Aralik.l, vertical = Aralik.s)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    kayit.baslik,
                    style = MaterialTheme.typography.bodyMedium,
                    color = Vdp.Metin,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    buildString {
                        append(kayit.kalite)
                        if (kayit.durum == "duraklatildi") append(" · duraklatıldı")
                        if (kayit.durum == "hata") append(" · hata")
                        if (kayit.deneme > 0) append(" · deneme ${kayit.deneme}")
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = if (kayit.durum == "hata") Vdp.Hata else Vdp.Soluk
                )
            }

            if (!aktif && kayit.durum != "hata") {
                IconButton(onClick = { kapsam.launch { IndirmeKuyrugu.yukari(context, kayit.kimlik) } }) {
                    Icon(Icons.Filled.ArrowUpward, "Yukarı", tint = Vdp.Soluk, modifier = Modifier.size(18.dp))
                }
                IconButton(onClick = { kapsam.launch { IndirmeKuyrugu.asagi(context, kayit.kimlik) } }) {
                    Icon(Icons.Filled.ArrowDownward, "Aşağı", tint = Vdp.Soluk, modifier = Modifier.size(18.dp))
                }
            }

            if (aktif) {
                IconButton(onClick = { IndirmeMotoru.duraklat(context, kayit.kimlik) }) {
                    Icon(Icons.Filled.Pause, "Duraklat", tint = Vdp.Metin, modifier = Modifier.size(20.dp))
                }
            } else if (kayit.durum == "duraklatildi" || kayit.durum == "hata") {
                IconButton(onClick = { kapsam.launch { IndirmeKuyrugu.devam(context, kayit.kimlik) } }) {
                    Icon(Icons.Filled.PlayArrow, "Devam", tint = Vdp.Metin, modifier = Modifier.size(20.dp))
                }
            }

            IconButton(onClick = { kapsam.launch { IndirmeKuyrugu.iptal(context, kayit.kimlik) } }) {
                Icon(Icons.Filled.Close, "İptal", tint = Vdp.Hata, modifier = Modifier.size(20.dp))
            }
        }

        if (aktif) {
            Spacer(Modifier.height(Aralik.xs))
            LinearProgressIndicator(
                progress = { kayit.ilerleme / 100f },
                modifier = Modifier.fillMaxWidth(),
                color = Vdp.Vurgu
            )
            Text(
                "%${kayit.ilerleme}",
                style = MaterialTheme.typography.bodySmall,
                color = Vdp.Soluk
            )
        }

        kayit.hata?.takeIf { kayit.durum == "hata" }?.let { metin ->
            Text(
                metin,
                style = MaterialTheme.typography.bodySmall,
                color = Vdp.Hata,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

// Bölüm başlığı
@Composable
private fun Baslik(metin: String) {
    Text(
        metin,
        style = MaterialTheme.typography.titleSmall,
        color = Vdp.Soluk,
        modifier = Modifier.padding(horizontal = Aralik.l, vertical = Aralik.xs)
    )
}
