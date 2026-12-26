package com.vdp.app.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import com.vdp.app.data.model.Platform
import com.vdp.app.ui.components.BosDurum
import com.vdp.app.ui.theme.Aralik
import com.vdp.app.ui.theme.Vdp

// Tüm platformların indirilenleri tek listede
@Composable
fun IndirilenlerEkrani(onOynat: (String) -> Unit) {
    val filtreler = listOf("Tümü") + Platform.entries.map { it.ad }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(Vdp.Zemin)
    ) {
        Text(
            text = "İndirilenler",
            style = MaterialTheme.typography.headlineSmall,
            color = Vdp.Metin,
            modifier = Modifier.padding(horizontal = Aralik.l, vertical = Aralik.s)
        )

        LazyRow(
            contentPadding = PaddingValues(horizontal = Aralik.l),
            horizontalArrangement = Arrangement.spacedBy(Aralik.s)
        ) {
            items(filtreler) { filtre ->
                val secili = filtre == "Tümü"
                Text(
                    text = filtre,
                    style = MaterialTheme.typography.labelLarge,
                    color = if (secili) MaterialTheme.colorScheme.primary else Vdp.Soluk,
                    modifier = Modifier
                        .background(
                            if (secili) MaterialTheme.colorScheme.primary.copy(alpha = 0.15f) else Vdp.Yuzey,
                            MaterialTheme.shapes.small
                        )
                        .clickable { }
                        .padding(horizontal = Aralik.l, vertical = Aralik.s)
                )
            }
        }

        LazyColumn(modifier = Modifier.fillMaxSize()) {
            item {
                BosDurum(
                    baslik = "Henüz indirme yok",
                    aciklama = "Katalogdan bir bölüm seçip kuyruğa eklediğinde burada görünür."
                )
            }
        }
    }
}
