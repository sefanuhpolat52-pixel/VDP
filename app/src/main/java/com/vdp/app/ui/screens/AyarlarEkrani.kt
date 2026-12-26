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
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.vdp.app.ui.theme.Aralik
import com.vdp.app.ui.theme.Vdp

// Ayarlar ekranı
@Composable
fun AyarlarEkrani(onHatalar: () -> Unit) {
    var mobilVeri by remember { mutableStateOf(false) }
    var hataAyiklama by remember { mutableStateOf(false) }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .background(Vdp.Zemin),
        contentPadding = PaddingValues(bottom = Aralik.xxl)
    ) {
        item {
            Text(
                text = "Ayarlar",
                style = MaterialTheme.typography.headlineSmall,
                color = Vdp.Metin,
                modifier = Modifier.padding(horizontal = Aralik.l, vertical = Aralik.s)
            )
        }

        item { Baslik("İndirme") }
        item { DegerSatiri("Varsayılan kalite", "En yüksek") }
        item { DegerSatiri("Varsayılan ses dili", "Türkçe") }
        item { DegerSatiri("Altyazı davranışı", "Türkçe açık") }
        item { DegerSatiri("İndirme klasörü", "Download/VDP") }
        item { DegerSatiri("Dosya adı şablonu", "%Başlık% - %SxxExx% - %Kalite%") }
        item { DegerSatiri("Eşzamanlı segment", "6") }
        item {
            AnahtarSatiri(
                baslik = "Mobil veride indir",
                aciklama = "Kapalıyken mobil veride kuyruk bekler",
                acik = mobilVeri,
                onDegis = { mobilVeri = it }
            )
        }

        item { Baslik("Sistem") }
        item {
            TiklanirSatiri(baslik = "CDM değiştir", aciklama = ".wvd dosyası içe aktar", onTikla = { })
        }
        item { TiklanirSatiri(baslik = "Oturumları temizle", aciklama = "Tüm platform çerezleri silinir", onTikla = { }) }
        item { TiklanirSatiri(baslik = "Güncelleme kontrolü", aciklama = "Elle kontrol et", onTikla = { }) }
        item { TiklanirSatiri(baslik = "Hatalar", aciklama = "Derleme ve çalışma zamanı hataları", onTikla = onHatalar) }
        item {
            AnahtarSatiri(
                baslik = "Hata ayıklama",
                aciklama = "Ekstra log ve ham bilgi gösterimi",
                acik = hataAyiklama,
                onDegis = { hataAyiklama = it }
            )
        }
        item { DegerSatiri("Sürüm", "0.1.0") }
    }
}

@Composable
private fun Baslik(metin: String) {
    Text(
        text = metin,
        style = MaterialTheme.typography.titleSmall,
        color = MaterialTheme.colorScheme.primary,
        modifier = Modifier.padding(horizontal = Aralik.l, vertical = Aralik.s)
    )
}

@Composable
private fun DegerSatiri(baslik: String, deger: String) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = Aralik.l, vertical = Aralik.m),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(baslik, style = MaterialTheme.typography.bodyMedium, color = Vdp.Metin, modifier = Modifier.weight(1f))
        Text(deger, style = MaterialTheme.typography.bodySmall, color = Vdp.Soluk)
    }
    HorizontalDivider(color = Vdp.Cizgi)
}

@Composable
private fun TiklanirSatiri(baslik: String, aciklama: String, onTikla: () -> Unit) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clickable { onTikla() }
            .padding(horizontal = Aralik.l, vertical = Aralik.m)
    ) {
        Text(baslik, style = MaterialTheme.typography.bodyMedium, color = Vdp.Metin)
        Text(aciklama, style = MaterialTheme.typography.bodySmall, color = Vdp.Soluk)
    }
    HorizontalDivider(color = Vdp.Cizgi)
}

@Composable
private fun AnahtarSatiri(baslik: String, aciklama: String, acik: Boolean, onDegis: (Boolean) -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = Aralik.l, vertical = Aralik.m),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(baslik, style = MaterialTheme.typography.bodyMedium, color = Vdp.Metin)
            Text(aciklama, style = MaterialTheme.typography.bodySmall, color = Vdp.Soluk)
        }
        Spacer(Modifier.height(Aralik.s))
        Switch(
            checked = acik,
            onCheckedChange = onDegis,
            colors = SwitchDefaults.colors(
                checkedThumbColor = MaterialTheme.colorScheme.onPrimary,
                checkedTrackColor = MaterialTheme.colorScheme.primary
            )
        )
    }
    HorizontalDivider(color = Vdp.Cizgi)
}
