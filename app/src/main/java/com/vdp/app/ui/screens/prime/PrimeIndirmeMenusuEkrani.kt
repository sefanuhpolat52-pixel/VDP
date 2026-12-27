package com.vdp.app.ui.screens.prime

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
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RadioButton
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
import com.vdp.app.data.indirme.IndirmeIstegi
import com.vdp.app.data.indirme.IndirmeMotoru
import com.vdp.app.data.model.Platform
import com.vdp.app.data.prefs.AyarlarDeposu
import com.vdp.app.data.prime.PrimeKaynak
import com.vdp.app.data.prime.PrimeRepository
import com.vdp.app.data.prime.PrimeSession
import com.vdp.app.data.prime.PrimeSonuc
import com.vdp.app.python.PythonBridge
import com.vdp.app.ui.theme.Aralik
import com.vdp.app.ui.theme.Vdp
import kotlinx.coroutines.suspendCancellableCoroutine
import org.json.JSONObject
import kotlin.coroutines.resume

// Kalite satırı
private data class Kalite(val yukseklik: Int, val bayt: Long)

// Menü seçenekleri
private data class Secenekler(
    val kaliteler: List<Kalite>,
    val sesler: List<Pair<String, String>>,
    val altyazilar: List<Pair<String, String>>
)

// İndirme menüsü: kalite, ses ve altyazı seçimi
@Composable
fun PrimeIndirmeMenusuEkrani(kimlik: String, baslik: String, onGeri: () -> Unit) {
    val context = LocalContext.current

    var kaynak by remember { mutableStateOf<PrimeKaynak?>(null) }
    var secenek by remember { mutableStateOf<Secenekler?>(null) }
    var hata by remember { mutableStateOf<String?>(null) }
    var yukleniyor by remember { mutableStateOf(true) }
    var yukseklik by remember { mutableStateOf(0) }
    var sesSecim by remember { mutableStateOf(setOf<String>()) }
    var altSecim by remember { mutableStateOf(setOf<String>()) }
    var ekleniyor by remember { mutableStateOf(false) }
    var eklenen by remember { mutableStateOf(false) }

    LaunchedEffect(kimlik) {
        yukleniyor = true
        hata = null
        when (val sonuc = PrimeRepository.kaynak(context, kimlik)) {
            is PrimeSonuc.Basarili -> {
                kaynak = sonuc.veri
                val liste = kaliteleriAl(context, sonuc.veri)
                secenek = liste
                if (liste != null && liste.kaliteler.isNotEmpty()) {
                    // Ayardaki kalite tavanı aşılmaz
                    val tavan = AyarlarDeposu.kalite(context)
                    yukseklik = liste.kaliteler.firstOrNull { it.yukseklik <= tavan }?.yukseklik
                        ?: liste.kaliteler.last().yukseklik

                    val sesDili = AyarlarDeposu.varsayilanSes(context)
                    val ses = liste.sesler.firstOrNull { it.first.startsWith(sesDili) }
                        ?: liste.sesler.firstOrNull()
                    sesSecim = setOfNotNull(ses?.first)

                    altSecim = when (AyarlarDeposu.altyazi(context)) {
                        AyarlarDeposu.ALTYAZI_HIC -> emptySet()
                        AyarlarDeposu.ALTYAZI_KAPALI -> emptySet()
                        else -> setOfNotNull(
                            liste.altyazilar.firstOrNull { it.first.startsWith("tr") }?.first
                        )
                    }
                }
            }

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
                        "Kaynak ve seçenekler hazırlanıyor",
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
        val liste = secenek

        if (veri != null && liste != null) {
            item { Baslik("Kalite") }
            items(liste.kaliteler.size) { sira ->
                val kalite = liste.kaliteler[sira]
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { yukseklik = kalite.yukseklik }
                        .padding(horizontal = Aralik.l, vertical = Aralik.xs),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    RadioButton(
                        selected = yukseklik == kalite.yukseklik,
                        onClick = { yukseklik = kalite.yukseklik }
                    )
                    Column(modifier = Modifier.weight(1f)) {
                        Text("${kalite.yukseklik}p", color = Vdp.Metin)
                        Text(
                            if (kalite.bayt > 0) "~${boyutYazi(kalite.bayt)}" else "boyut bilinmiyor",
                            style = MaterialTheme.typography.bodySmall,
                            color = Vdp.Soluk
                        )
                    }
                }
            }

            if (liste.sesler.isNotEmpty()) {
                item { Baslik("Ses dilleri") }
                items(liste.sesler.size) { sira ->
                    val ses = liste.sesler[sira]
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable {
                                sesSecim = if (ses.first in sesSecim) sesSecim - ses.first else sesSecim + ses.first
                            }
                            .padding(horizontal = Aralik.l, vertical = Aralik.xs),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Checkbox(
                            checked = ses.first in sesSecim,
                            onCheckedChange = {
                                sesSecim = if (ses.first in sesSecim) sesSecim - ses.first else sesSecim + ses.first
                            }
                        )
                        Text(ses.second, color = Vdp.Metin)
                    }
                }
            }

            if (liste.altyazilar.isNotEmpty()) {
                item { Baslik("Altyazılar") }
                items(liste.altyazilar.size) { sira ->
                    val alt = liste.altyazilar[sira]
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable {
                                altSecim = if (alt.first in altSecim) altSecim - alt.first else altSecim + alt.first
                            }
                            .padding(horizontal = Aralik.l, vertical = Aralik.xs),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Checkbox(
                            checked = alt.first in altSecim,
                            onCheckedChange = {
                                altSecim = if (alt.first in altSecim) altSecim - alt.first else altSecim + alt.first
                            }
                        )
                        Text(alt.second, color = Vdp.Metin)
                    }
                }
            }

            item {
                Spacer(Modifier.height(Aralik.xl))
                Button(
                    onClick = {
                        if (ekleniyor || yukseklik <= 0) return@Button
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

        val veri = kaynak
        if (veri == null) {
            ekleniyor = false
            return@LaunchedEffect
        }

        val istek = IndirmeIstegi(
            kimlik = kimlik,
            baslik = baslik,
            sezon = sezonNo(baslik),
            bolum = bolumNo(baslik),
            mpd = veri.mpd,
            lisans = veri.lisans,
            pssh = veri.pssh,
            yukseklik = yukseklik,
            sesler = sesSecim.joinToString(","),
            altyazilar = altSecim.joinToString(",")
        )

        try {
            IndirmeMotoru.ekle(context, istek)
            eklenen = true
        } catch (hata2: Exception) {
            hata = "Kuyruğa eklenemedi: ${hata2.message}"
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

// Bölüm başlığı
@Composable
private fun Baslik(metin: String) {
    Text(
        metin,
        style = MaterialTheme.typography.titleSmall,
        color = Vdp.Metin,
        modifier = Modifier.padding(horizontal = Aralik.l, vertical = Aralik.s)
    )
}

// Başlıktan sezon numarası
private fun sezonNo(baslik: String): Int =
    Regex("S(\\d+)").find(baslik)?.groupValues?.get(1)?.toIntOrNull() ?: 1

// Başlıktan bölüm numarası
private fun bolumNo(baslik: String): Int =
    Regex("E(\\d+)").find(baslik)?.groupValues?.get(1)?.toIntOrNull() ?: 1

// Baytı okunur yazar
private fun boyutYazi(bayt: Long): String {
    val mb = bayt / (1024.0 * 1024.0)
    return if (mb >= 1024) String.format("%.1f GB", mb / 1024) else String.format("%.0f MB", mb)
}

// Python'dan kalite ve dil seçeneklerini ister
private suspend fun kaliteleriAl(context: android.content.Context, veri: PrimeKaynak): Secenekler? {
    PythonBridge.baslat(context)
    val argumanlar = mapOf(
        "mpd" to veri.mpd,
        "cerez" to (PrimeSession.cerez(context) ?: ""),
        "ua" to PrimeSession.MASAUSTU_UA
    )

    val json = suspendCancellableCoroutine { islem ->
        PythonBridge.calistir("secenekler", "kaliteler", argumanlar) { satir ->
            val olay = try {
                JSONObject(satir)
            } catch (_: Exception) {
                return@calistir
            }
            when (olay.optString("tur")) {
                "bitti" -> if (islem.isActive) {
                    islem.resume(olay.optJSONObject("veri") ?: JSONObject())
                }

                "hata" -> if (islem.isActive) islem.resume(JSONObject())
                else -> Unit
            }
        }
    }

    val kaliteler = mutableListOf<Kalite>()
    val dizi = json.optJSONArray("video") ?: return null
    for (sira in 0 until dizi.length()) {
        val oge = dizi.optJSONObject(sira) ?: continue
        val yukseklik = oge.optInt("yukseklik")
        if (yukseklik > 0) kaliteler.add(Kalite(yukseklik, oge.optLong("bayt")))
    }
    if (kaliteler.isEmpty()) return null

    fun oku(anahtar: String): List<Pair<String, String>> {
        val sonuc = mutableListOf<Pair<String, String>>()
        val alt = json.optJSONArray(anahtar) ?: return sonuc
        for (sira in 0 until alt.length()) {
            val oge = alt.optJSONObject(sira) ?: continue
            val dil = oge.optString("dil")
            if (dil.isBlank()) continue
            sonuc.add(dil to oge.optString("ad").ifBlank { dil })
        }
        return sonuc
    }

    return Secenekler(kaliteler, oku("sesler"), oku("altyazilar"))
}
