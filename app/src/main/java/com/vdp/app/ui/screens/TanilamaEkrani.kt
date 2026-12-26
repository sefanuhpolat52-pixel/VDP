package com.vdp.app.ui.screens

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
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
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Error
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.vdp.app.data.tani.Tani
import com.vdp.app.data.tani.TaniDurum
import com.vdp.app.data.tani.TaniSonuc
import com.vdp.app.ui.theme.Aralik
import com.vdp.app.ui.theme.Vdp
import kotlinx.coroutines.launch

// Aşama aşama kendi kendini test ekranı
@Composable
fun TanilamaEkrani(onGeri: () -> Unit) {
    val context = LocalContext.current
    val kapsam = rememberCoroutineScope()

    val sonuclar = remember { mutableStateMapOf<String, TaniSonuc>() }
    var calisiyor by remember { mutableStateOf(false) }
    var sira by remember { mutableStateOf<String?>(null) }

    fun tek(kimlik: String) {
        if (calisiyor) return
        kapsam.launch {
            calisiyor = true
            sonuclar[kimlik] = TaniSonuc(TaniDurum.Calisiyor, "Çalışıyor")
            sonuclar[kimlik] = Tani.calistir(context, kimlik)
            calisiyor = false
        }
    }

    fun hepsi() {
        if (calisiyor) return
        kapsam.launch {
            calisiyor = true
            for (adim in Tani.adimlar) {
                sira = adim.kimlik
                sonuclar[adim.kimlik] = TaniSonuc(TaniDurum.Calisiyor, "Çalışıyor")
                sonuclar[adim.kimlik] = Tani.calistir(context, adim.kimlik)
            }
            sira = null
            calisiyor = false
        }
    }

    fun kopyala() {
        val metin = buildString {
            Tani.adimlar.forEach { adim ->
                val sonuc = sonuclar[adim.kimlik] ?: return@forEach
                append(adim.ad).append(": ").append(sonuc.durum.name).append(" - ").append(sonuc.mesaj)
                if (sonuc.ayrinti.isNotBlank()) append(" | ").append(sonuc.ayrinti)
                append('\n')
            }
        }
        val pano = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
        pano.setPrimaryClip(ClipData.newPlainText("tanilama", metin))
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(Vdp.Zemin)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = Aralik.s, vertical = Aralik.s),
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconButton(onClick = onGeri) {
                Icon(Icons.AutoMirrored.Filled.ArrowBack, "Geri", tint = Vdp.Metin)
            }
            Text("Tanılama", style = MaterialTheme.typography.titleMedium, color = Vdp.Metin)
        }

        Text(
            "Aşamalar sırayla çalışır. Kalan adımın kaynağı ayrıntıda yazar.",
            style = MaterialTheme.typography.bodySmall,
            color = Vdp.Soluk,
            modifier = Modifier.padding(horizontal = Aralik.l)
        )

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = Aralik.l, vertical = Aralik.s),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Button(
                onClick = { hepsi() },
                enabled = !calisiyor,
                colors = ButtonDefaults.buttonColors(containerColor = Vdp.Vurgu)
            ) {
                Text("Hepsini çalıştır")
            }
            Spacer(Modifier.size(Aralik.s))
            TextButton(onClick = { kopyala() }, enabled = sonuclar.isNotEmpty()) {
                Text("Kopyala")
            }
        }

        LazyColumn(contentPadding = PaddingValues(bottom = Aralik.xl)) {
            items(Tani.adimlar) { adim ->
                val sonuc = sonuclar[adim.kimlik]

                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { tek(adim.kimlik) }
                        .padding(horizontal = Aralik.l, vertical = Aralik.m)
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            imageVector = when (sonuc?.durum) {
                                TaniDurum.Gecti -> Icons.Filled.CheckCircle
                                TaniDurum.Uyari -> Icons.Filled.Warning
                                TaniDurum.Kaldi -> Icons.Filled.Error
                                else -> Icons.Filled.CheckCircle
                            },
                            contentDescription = null,
                            tint = when (sonuc?.durum) {
                                TaniDurum.Gecti -> Color(0xFF3DD68C)
                                TaniDurum.Uyari -> Color(0xFFFFB020)
                                TaniDurum.Kaldi -> Vdp.Hata
                                else -> Vdp.Cizgi
                            },
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(Modifier.size(Aralik.s))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(adim.ad, style = MaterialTheme.typography.bodyMedium, color = Vdp.Metin)
                            Text(adim.aciklama, style = MaterialTheme.typography.bodySmall, color = Vdp.Soluk)
                        }
                        if (sonuc?.durum == TaniDurum.Calisiyor) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(16.dp),
                                strokeWidth = 2.dp,
                                color = Vdp.Vurgu
                            )
                        }
                    }

                    if (sonuc != null && sonuc.durum != TaniDurum.Bekliyor) {
                        Spacer(Modifier.height(Aralik.xs))
                        Text(
                            sonuc.mesaj,
                            style = MaterialTheme.typography.bodySmall,
                            color = when (sonuc.durum) {
                                TaniDurum.Kaldi -> Vdp.Hata
                                TaniDurum.Uyari -> Color(0xFFFFB020)
                                else -> Vdp.Metin
                            }
                        )
                        if (sonuc.ayrinti.isNotBlank()) {
                            Text(
                                sonuc.ayrinti,
                                style = MaterialTheme.typography.labelSmall,
                                color = Vdp.Soluk
                            )
                        }
                    }
                }
            }
        }
    }
}
