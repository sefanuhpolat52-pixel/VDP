package com.vdp.app.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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

// Tamamlanmış indirmeler
@Composable
fun IndirilenlerEkrani(onOynat: (String) -> Unit) {
    val context = LocalContext.current
    var ogeler by remember { mutableStateOf<List<Indirme>>(emptyList()) }

    LaunchedEffect(Unit) {
        while (true) {
            ogeler = VdpDb.al(context).indirmeDao().hepsi().filter { it.durum == "tamam" }
            delay(1200)
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(Vdp.Zemin)
    ) {
        Text(
            "İndirilenler",
            style = MaterialTheme.typography.headlineSmall,
            color = Vdp.Metin,
            modifier = Modifier.padding(horizontal = Aralik.l, vertical = Aralik.s)
        )

        if (ogeler.isEmpty()) {
            BosDurum(
                baslik = "Henüz indirme yok",
                aciklama = "Katalogdan bir bölüm indirdiğinde burada görünür."
            )
            return@Column
        }

        LazyColumn(contentPadding = PaddingValues(bottom = Aralik.xl)) {
            items(ogeler) { oge ->
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { onOynat(oge.kimlik) }
                        .padding(horizontal = Aralik.l, vertical = Aralik.m),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            oge.baslik,
                            style = MaterialTheme.typography.bodyMedium,
                            color = Vdp.Metin
                        )
                        Spacer(Modifier.height(Aralik.xs))
                        Text(
                            "Çevrimdışı oynatılabilir",
                            style = MaterialTheme.typography.bodySmall,
                            color = Vdp.Soluk
                        )
                    }
                    TextButton(onClick = { PrimeIndirmeYoneticisi.sil(context, oge.kimlik) }) {
                        Text("Sil", color = Vdp.Hata)
                    }
                }
            }
        }
    }
}
