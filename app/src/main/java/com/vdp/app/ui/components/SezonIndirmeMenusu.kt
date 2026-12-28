package com.vdp.app.ui.components

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Checkbox
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Row
import com.vdp.app.data.indirme.SezonIndirme
import com.vdp.app.data.prefs.AyarlarDeposu
import com.vdp.app.data.prime.PrimeBolum
import com.vdp.app.data.prime.PrimeSezon
import com.vdp.app.ui.theme.Aralik
import com.vdp.app.ui.theme.Vdp
import kotlinx.coroutines.launch

// Bir sezonun bütün bölümlerini kuyruğa ekler
@Composable
fun SezonIndirmeMenusu(
    diziAdi: String,
    sezon: PrimeSezon,
    bolumler: List<PrimeBolum>,
    onKapat: () -> Unit
) {
    val context = LocalContext.current
    val kapsam = rememberCoroutineScope()

    var kalite by remember { mutableStateOf(AyarlarDeposu.kalite(context)) }
    var ses by remember { mutableStateOf(AyarlarDeposu.varsayilanSes(context)) }
    var altyazi by remember { mutableStateOf(AyarlarDeposu.altyazi(context)) }
    var calisiyor by remember { mutableStateOf(false) }
    var durum by remember { mutableStateOf<String?>(null) }

    AlertDialog(
        onDismissRequest = { if (!calisiyor) onKapat() },
        title = { Text("${sezon.ad} · ${bolumler.size} bölüm") },
        text = {
            Column(modifier = Modifier.heightIn(max = 420.dp).verticalScroll(rememberScrollState())) {
                Text("Kalite", style = MaterialTheme.typography.titleSmall, color = Vdp.Metin)
                listOf(1080, 720, 480).forEach { deger ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { kalite = deger }
                            .padding(vertical = Aralik.xs),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        RadioButton(selected = kalite == deger, onClick = { kalite = deger })
                        Text("${deger}p", color = Vdp.Metin)
                    }
                }

                Spacer(Modifier.height(Aralik.m))
                Text("Ses", style = MaterialTheme.typography.titleSmall, color = Vdp.Metin)
                listOf("tr" to "Türkçe", "en" to "İngilizce").forEach { ikili ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { ses = ikili.first }
                            .padding(vertical = Aralik.xs),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Checkbox(checked = ses == ikili.first, onCheckedChange = { ses = ikili.first })
                        Text(ikili.second, color = Vdp.Metin)
                    }
                }

                Spacer(Modifier.height(Aralik.m))
                Text("Altyazı", style = MaterialTheme.typography.titleSmall, color = Vdp.Metin)
                listOf(
                    AyarlarDeposu.ALTYAZI_TURKCE to "Türkçe",
                    AyarlarDeposu.ALTYAZI_HIC to "Hiçbiri"
                ).forEach { ikili ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { altyazi = ikili.first }
                            .padding(vertical = Aralik.xs),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Checkbox(checked = altyazi == ikili.first, onCheckedChange = { altyazi = ikili.first })
                        Text(ikili.second, color = Vdp.Metin)
                    }
                }

                durum?.let { metin ->
                    Spacer(Modifier.height(Aralik.m))
                    Text(metin, style = MaterialTheme.typography.bodySmall, color = Vdp.Soluk)
                }
            }
        },
        confirmButton = {
            TextButton(
                onClick = {
                    if (calisiyor) return@TextButton
                    calisiyor = true
                    kapsam.launch {
                        val adet = SezonIndirme.ekle(
                            context = context,
                            diziAdi = diziAdi,
                            bolumler = bolumler,
                            yukseklik = kalite,
                            sesler = ses,
                            altyazilar = if (altyazi == AyarlarDeposu.ALTYAZI_HIC) "" else altyazi,
                            ilerleme = { sira, toplam ->
                                durum = "$sira / $toplam eklendi"
                            }
                        )
                        calisiyor = false
                        durum = "$adet bölüm kuyruğa eklendi"
                        if (adet > 0) onKapat()
                    }
                }
            ) { Text(if (calisiyor) "Ekleniyor" else "Sezonu indir") }
        },
        dismissButton = {
            TextButton(onClick = onKapat) { Text("Kapat") }
        }
    )
}
