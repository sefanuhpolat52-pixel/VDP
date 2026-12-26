package com.vdp.app.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import com.vdp.app.ui.components.BosDurum
import com.vdp.app.ui.theme.Aralik
import com.vdp.app.ui.theme.Vdp

// İndirme kuyruğu: aynı anda tek indirme
@Composable
fun KuyrukEkrani() {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(Vdp.Zemin)
    ) {
        Text(
            text = "Kuyruk",
            style = MaterialTheme.typography.headlineSmall,
            color = Vdp.Metin,
            modifier = Modifier.padding(horizontal = Aralik.l, vertical = Aralik.s)
        )
        BosDurum(
            baslik = "Kuyruk boş",
            aciklama = "Eklediğin bölümler sırayla indirilir. Aynı anda tek indirme çalışır."
        )
    }
}
