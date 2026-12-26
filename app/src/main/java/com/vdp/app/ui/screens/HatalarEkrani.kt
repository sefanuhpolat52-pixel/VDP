package com.vdp.app.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRow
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
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.unit.dp
import com.vdp.app.ui.components.BosDurum
import com.vdp.app.ui.theme.Aralik
import com.vdp.app.ui.theme.Vdp
import com.vdp.app.util.ErrorCollector
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.net.HttpURLConnection
import java.net.URL

private const val DERLEME_ADRESI =
    "https://raw.githubusercontent.com/sefanuhpolat52-pixel/VDP/logs/last-error.txt"

// Hata ekranı: derleme ve çalışma zamanı sekmeleri
@Composable
fun HatalarEkrani(onGeri: () -> Unit) {
    val context = LocalContext.current
    val pano = LocalClipboardManager.current
    var sekme by remember { mutableStateOf(0) }
    var derlemeHatasi by remember { mutableStateOf<String?>(null) }
    var calismaHatalari by remember { mutableStateOf(ErrorCollector.liste(context)) }

    LaunchedEffect(sekme) {
        if (sekme == 0 && derlemeHatasi == null) {
            derlemeHatasi = withContext(Dispatchers.IO) { derlemeHatasiniCek() } ?: ""
        }
        if (sekme == 1) {
            calismaHatalari = ErrorCollector.liste(context)
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(Vdp.Zemin)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = Aralik.s),
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconButton(onClick = onGeri) {
                Icon(Icons.AutoMirrored.Filled.ArrowBack, "Geri", tint = Vdp.Metin)
            }
            Text("Hatalar", style = MaterialTheme.typography.titleMedium, color = Vdp.Metin)
        }

        TabRow(
            selectedTabIndex = sekme,
            containerColor = Vdp.Zemin,
            contentColor = MaterialTheme.colorScheme.primary,
            divider = { HorizontalDivider(color = Vdp.Cizgi) }
        ) {
            Tab(selected = sekme == 0, onClick = { sekme = 0 }, text = { Text("Derleme") })
            Tab(selected = sekme == 1, onClick = { sekme = 1 }, text = { Text("Çalışma") })
        }

        if (sekme == 0) {
            val metin = derlemeHatasi
            if (metin == null) {
                BosDurum("Yükleniyor", "Son derleme hatası getiriliyor.")
            } else if (metin.isEmpty()) {
                BosDurum("Derleme hatası yok", "Son derleme başarılı görünüyor.")
            } else {
                LazyColumn(contentPadding = PaddingValues(Aralik.l)) {
                    item {
                        Row {
                            TextButton(onClick = { pano.setText(AnnotatedString(metin)) }) { Text("Kopyala") }
                            TextButton(onClick = { derlemeHatasi = null }) { Text("Yenile") }
                        }
                    }
                    item {
                        Text(
                            text = ErrorCollector.maskele(metin),
                            style = MaterialTheme.typography.bodySmall,
                            color = Vdp.Soluk
                        )
                    }
                }
            }
        } else {
            if (calismaHatalari.isEmpty()) {
                BosDurum("Kayıt yok", "Uygulama içinde bir hata oluşursa burada listelenir.")
            } else {
                LazyColumn(contentPadding = PaddingValues(Aralik.l)) {
                    item {
                        TextButton(onClick = {
                            ErrorCollector.temizle(context)
                            calismaHatalari = emptyList()
                        }) { Text("Temizle") }
                    }
                    items(calismaHatalari) { kayit ->
                        Column(modifier = Modifier.padding(vertical = Aralik.s)) {
                            Text(
                                text = ErrorCollector.maskele(kayit),
                                style = MaterialTheme.typography.bodySmall,
                                color = Vdp.Soluk
                            )
                            Spacer(Modifier.padding(top = Aralik.xs))
                        }
                    }
                }
            }
        }
    }
}

// logs dalındaki son hata dosyasını indirir
private fun derlemeHatasiniCek(): String? {
    return try {
        val baglanti = URL(DERLEME_ADRESI).openConnection() as HttpURLConnection
        baglanti.connectTimeout = 8000
        baglanti.readTimeout = 8000
        if (baglanti.responseCode != 200) return null
        baglanti.inputStream.bufferedReader().use { it.readText() }
    } catch (e: Exception) {
        null
    }
}
