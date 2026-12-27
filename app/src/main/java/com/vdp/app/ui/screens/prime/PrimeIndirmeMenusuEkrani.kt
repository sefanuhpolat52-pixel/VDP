package com.vdp.app.ui.screens.prime

import androidx.compose.foundation.background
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
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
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
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.vdp.app.data.model.Platform
import com.vdp.app.data.prime.PrimeIndirmeYoneticisi
import com.vdp.app.data.prime.PrimeKaynak
import com.vdp.app.data.prime.PrimeRepository
import com.vdp.app.data.prime.PrimeSonuc
import com.vdp.app.ui.theme.Aralik
import com.vdp.app.ui.theme.Vdp

// İndirme menüsü: kaynak bilgisi ve kuyruğa ekleme
@Composable
fun PrimeIndirmeMenusuEkrani(kimlik: String, baslik: String, onGeri: () -> Unit) {
    val context = LocalContext.current

    var kaynak by remember { mutableStateOf<PrimeKaynak?>(null) }
    var hata by remember { mutableStateOf<String?>(null) }
    var yukleniyor by remember { mutableStateOf(true) }
    var ekleniyor by remember { mutableStateOf(false) }
    var eklenen by remember { mutableStateOf(false) }

    LaunchedEffect(kimlik) {
        yukleniyor = true
        when (val sonuc = PrimeRepository.kaynak(context, kimlik)) {
            is PrimeSonuc.Basarili -> kaynak = sonuc.veri
            is PrimeSonuc.Hata -> hata = sonuc.mesaj
            PrimeSonuc.OturumBitti -> hata = "Oturum doğrulanamadı"
        }
        yukleniyor = false
    }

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
                    .padding(horizontal = Aralik.s, vertical = Aralik.s),
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButton(onClick = onGeri) {
                    Icon(Icons.AutoMirrored.Filled.ArrowBack, "Geri", tint = Vdp.Metin)
                }
                Column(modifier = Modifier.weight(1f)) {
                    Text("İndirme", style = MaterialTheme.typography.titleMedium, color = Vdp.Metin)
                    Text(
                        baslik,
                        style = MaterialTheme.typography.bodySmall,
                        color = Vdp.Soluk,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }

        if (yukleniyor) {
            item {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(Aralik.l),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(18.dp),
                        strokeWidth = 2.dp,
                        color = Platform.PRIME.renk
                    )
                    Spacer(Modifier.size(Aralik.s))
                    Text(
                        "Kaynak çözülüyor",
                        style = MaterialTheme.typography.bodySmall,
                        color = Vdp.Soluk
                    )
                }
            }
        }

        hata?.let { metin ->
            item {
                Text(
                    metin,
                    style = MaterialTheme.typography.bodySmall,
                    color = Vdp.Hata,
                    modifier = Modifier.padding(Aralik.l)
                )
            }
        }

        val veri = kaynak
        if (veri != null) {
            item {
                Text(
                    "En iyi uygun video ve varsayılan ses parçası indirilir.",
                    style = MaterialTheme.typography.bodySmall,
                    color = Vdp.Soluk,
                    modifier = Modifier.padding(horizontal = Aralik.l, vertical = Aralik.s)
                )
            }

            item {
                Bilgi(
                    baslik = "Ses dilleri",
                    deger = if (veri.sesler.isEmpty()) "Bilgi yok" else veri.sesler.joinToString(", ") { it.ad }
                )
            }

            item {
                Bilgi(
                    baslik = "Altyazılar",
                    deger = if (veri.altyazilar.isEmpty()) "Bilgi yok" else veri.altyazilar.joinToString(", ") { it.ad }
                )
            }

            item {
                Spacer(Modifier.height(Aralik.xl))
                Button(
                    onClick = {
                        if (ekleniyor) return@Button
                        ekleniyor = true
                        hata = null
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = Platform.PRIME.renk),
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = Aralik.l)
                        .height(52.dp)
                ) {
                    Text(if (ekleniyor) "Ekleniyor" else "İndirmeye ekle")
                }
            }
        }
    }

    // Ekleme işi ayrı yürür ki ekran donmasın
    LaunchedEffect(ekleniyor) {
        if (!ekleniyor) return@LaunchedEffect

        when (val sonuc = PrimeIndirmeYoneticisi.ekle(context, kimlik, baslik)) {
            is PrimeSonuc.Hata -> hata = sonuc.mesaj
            PrimeSonuc.OturumBitti -> hata = "Oturum doğrulanamadı"
            is PrimeSonuc.Basarili -> eklenen = true
        }
        ekleniyor = false
    }

    if (eklenen) {
        AlertDialog(
            onDismissRequest = { eklenen = false; onGeri() },
            title = { Text("Kuyruğa eklendi") },
            text = { Text("İndirme arka planda sürer, Kuyruk ekranından izleyebilirsin.") },
            confirmButton = {
                TextButton(onClick = { eklenen = false; onGeri() }) { Text("Tamam") }
            }
        )
    }
}

// Bilgi satırı
@Composable
private fun Bilgi(baslik: String, deger: String) {
    Column(modifier = Modifier.padding(horizontal = Aralik.l, vertical = Aralik.s)) {
        Text(baslik, style = MaterialTheme.typography.titleSmall, color = Vdp.Metin)
        Text(deger, style = MaterialTheme.typography.bodySmall, color = Vdp.Soluk)
    }
}
