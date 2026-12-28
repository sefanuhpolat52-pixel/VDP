package com.vdp.app.ui.components

import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.vdp.app.data.model.Platform
import com.vdp.app.data.prime.PrimeBolum
import com.vdp.app.data.prime.PrimeSezon
import com.vdp.app.ui.theme.Aralik

// Seçili sezonu topluca indirme düğmesi; kendi penceresini açar
@Composable
fun SezonDugmesi(
    diziAdi: String,
    sezon: PrimeSezon?,
    bolumler: List<PrimeBolum>
) {
    if (sezon == null) return

    var acik by remember { mutableStateOf(false) }

    OutlinedButton(
        onClick = { acik = true },
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = Aralik.l, vertical = Aralik.s)
    ) {
        Text("Sezonu indir (${bolumler.size} bölüm)", color = Platform.PRIME.renk)
    }

    if (acik) {
        SezonIndirmeMenusu(
            diziAdi = diziAdi,
            sezon = sezon,
            bolumler = bolumler,
            onKapat = { acik = false }
        )
    }
}
