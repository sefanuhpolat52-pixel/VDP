package com.vdp.app.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.vdp.app.data.db.Indirme
import com.vdp.app.data.db.VdpDb
import com.vdp.app.data.prime.PrimeIndirmeYoneticisi
import com.vdp.app.ui.components.BosDurum
import com.vdp.app.ui.theme.Aralik
import com.vdp.app.ui.theme.Vdp
import kotlinx.coroutines.delay

// Süren ve bekleyen indirmeler
@Composable
fun KuyrukEkrani() {
    val context = LocalContext.current
    var ogeler by remember { mutableStateOf<List<Indirme>>(emptyList()) }

    // Kayıtlar kısa aralıkla yenilenir
    LaunchedEffect(Unit) {
        while (true) {
            ogeler = VdpDb.al(context).indirmeDao().kuyruk()
            delay(900)
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(Vdp.Zemin)
    ) {
        Text(
            "Kuyruk",
            style = MaterialTheme.typography.headlineSmall,
            color = Vdp.Metin,
            modifier = Modifier.padding(horizontal = Aralik.l, vertical = Aralik.s)
        )

        if (ogeler.isEmpty()) {
            BosDurum(
                baslik = "Kuyruk boş",
                aciklama = "İndirme menüsünden bir bölüm eklediğinde burada görünür."
            )
            return@Column
        }

        LazyColumn(contentPadding = PaddingValues(bottom = Aralik.xl)) {
            items(ogeler) { oge ->
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = Aralik.l, vertical = Aralik.m)
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                oge.baslik,
                                style = MaterialTheme.typography.bodyMedium,
                                color = Vdp.Metin
                            )
                            Text(
                                oge.durum,
                                style = MaterialTheme.typography.bodySmall,
                                color = Vdp.Soluk
                            )
                        }
                        TextButton(onClick = { PrimeIndirmeYoneticisi.sil(context, oge.kimlik) }) {
                            Text("İptal", color = Vdp.Hata)
                        }
                    }
                    Spacer(Modifier.height(Aralik.s))
                    LinearProgressIndicator(
                        progress = { (oge.ilerleme.coerceIn(0, 100)) / 100f },
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            }
        }
    }
}
