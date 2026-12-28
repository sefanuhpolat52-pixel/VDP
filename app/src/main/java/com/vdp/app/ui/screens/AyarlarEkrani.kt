package com.vdp.app.ui.screens

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import com.vdp.app.data.indirme.OnbellekTemizligi
import com.vdp.app.data.prefs.AyarlarDeposu
import com.vdp.app.ui.components.GuncellemeUyarisi
import com.vdp.app.ui.theme.Aralik
import com.vdp.app.ui.theme.Vdp
import com.vdp.app.update.Guncelleme
import com.vdp.app.update.GuncellemeKontrolu
import com.vdp.app.util.CdmIceAktarma
import com.vdp.app.util.YerBilgisi
import kotlinx.coroutines.launch

// Ayarlar: indirme davranışı, altyazı, depolama, CDM, güncelleme, hata ayıklama
@Composable
fun AyarlarEkrani(onHatalar: () -> Unit = {}) {
    val context = LocalContext.current
    val kapsam = rememberCoroutineScope()

    var kalite by remember { mutableStateOf(AyarlarDeposu.kalite(context)) }
    var ses by remember { mutableStateOf(AyarlarDeposu.varsayilanSes(context)) }
    var altyazi by remember { mutableStateOf(AyarlarDeposu.altyazi(context)) }
    var eszamanli by remember { mutableStateOf(AyarlarDeposu.eszamanli(context)) }
    var mobil by remember { mutableStateOf(AyarlarDeposu.mobilVeri(context)) }
    var ayiklama by remember { mutableStateOf(AyarlarDeposu.hataAyiklama(context)) }
    var sablon by remember { mutableStateOf(AyarlarDeposu.sablon(context)) }
    var cdmMesaj by remember { mutableStateOf<String?>(null) }
    var bosAlan by remember { mutableStateOf(0L) }
    var onbellekMesaj by remember { mutableStateOf<String?>(null) }
    var guncellemeMesaj by remember { mutableStateOf<String?>(null) }
    var guncelleme by remember { mutableStateOf<Guncelleme?>(null) }
    var bakiliyor by remember { mutableStateOf(false) }

    LaunchedEffect(Unit) {
        bosAlan = YerBilgisi.bos(context)
    }

    val surum = remember {
        try {
            context.packageManager.getPackageInfo(context.packageName, 0).versionName ?: "-"
        } catch (_: Exception) {
            "-"
        }
    }

    val secici = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { adres ->
        if (adres == null) return@rememberLauncherForActivityResult
        kapsam.launch {
            cdmMesaj = if (CdmIceAktarma.ice(context, adres)) {
                "Cihaz sertifikası değiştirildi"
            } else {
                "Sertifika okunamadı"
            }
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(Vdp.Zemin)
            .verticalScroll(rememberScrollState())
            .padding(horizontal = Aralik.l)
    ) {
        Text(
            "Ayarlar",
            style = MaterialTheme.typography.titleLarge,
            color = Vdp.Metin,
            modifier = Modifier.padding(vertical = Aralik.m)
        )

        Baslik("Varsayılan kalite")
        Secenekler(
            degerler = listOf(1080, 720, 480, 360),
            secili = kalite,
            yazi = { "${it}p" },
            sec = { kalite = it; AyarlarDeposu.kaliteAyarla(context, it) }
        )

        Baslik("Varsayılan ses dili")
        Secenekler(
            degerler = listOf("tr", "en"),
            secili = ses,
            yazi = { if (it == "tr") "Türkçe" else "İngilizce" },
            sec = { ses = it; AyarlarDeposu.varsayilanSesAyarla(context, it) }
        )

        Baslik("Altyazı davranışı")
        Secenekler(
            degerler = listOf(
                AyarlarDeposu.ALTYAZI_TURKCE,
                AyarlarDeposu.ALTYAZI_KAPALI,
                AyarlarDeposu.ALTYAZI_HIC
            ),
            secili = altyazi,
            yazi = {
                when (it) {
                    AyarlarDeposu.ALTYAZI_TURKCE -> "Türkçe seçili gelsin"
                    AyarlarDeposu.ALTYAZI_KAPALI -> "Seçili gelmesin"
                    else -> "Hiç indirilmesin"
                }
            },
            sec = { altyazi = it; AyarlarDeposu.altyaziAyarla(context, it) }
        )

        Baslik("Eşzamanlı segment")
        Secenekler(
            degerler = listOf(2, 4, 5, 6, 8),
            secili = eszamanli,
            yazi = { "$it istek" },
            sec = { eszamanli = it; AyarlarDeposu.eszamanliAyarla(context, it) }
        )

        Baslik("Dosya adı şablonu")
        Secenekler(
            degerler = listOf(
                "<Başlık> - S<Sezon>E<Bölüm> - <Kalite>",
                "<Başlık> - <Kalite>",
                "S<Sezon>E<Bölüm> - <Başlık>"
            ),
            secili = sablon,
            yazi = { it },
            sec = { sablon = it; AyarlarDeposu.sablonAyarla(context, it) }
        )

        Baslik("Bağlantı")
        Anahtar(
            "Mobil veride indir",
            "Kapalıyken kuyruk Wi-Fi bekler",
            mobil
        ) { mobil = it; AyarlarDeposu.mobilVeriAyarla(context, it) }

        Baslik("Depolama")
        Text(
            "Boş alan: ${YerBilgisi.yazi(bosAlan)}",
            style = MaterialTheme.typography.bodySmall,
            color = Vdp.Soluk
        )
        Satir("Önbelleği temizle") {
            kapsam.launch {
                val kazanilan = OnbellekTemizligi.temizle(context)
                onbellekMesaj = "${YerBilgisi.yazi(kazanilan)} temizlendi"
                bosAlan = YerBilgisi.bos(context)
            }
        }
        onbellekMesaj?.let { metin ->
            Text(metin, style = MaterialTheme.typography.bodySmall, color = Vdp.Soluk)
        }

        Baslik("Cihaz sertifikası")
        Satir("Yeni .wvd içe aktar") { secici.launch(arrayOf("*/*")) }
        cdmMesaj?.let { metin ->
            Text(metin, style = MaterialTheme.typography.bodySmall, color = Vdp.Soluk)
        }

        Baslik("Güncelleme")
        if (bakiliyor) {
            Text("Kontrol ediliyor", style = MaterialTheme.typography.bodySmall, color = Vdp.Soluk)
        } else {
            Satir("Güncelleme kontrol et") {
                bakiliyor = true
                guncellemeMesaj = null
                kapsam.launch {
                    val bulunan = GuncellemeKontrolu.kontrol(context)
                    bakiliyor = false
                    if (bulunan == null) {
                        guncellemeMesaj = "Yeni sürüm yok, sürüm $surum güncel"
                    } else {
                        guncelleme = bulunan
                    }
                }
            }
        }
        guncellemeMesaj?.let { metin ->
            Text(metin, style = MaterialTheme.typography.bodySmall, color = Vdp.Soluk)
        }

        Baslik("Hata ayıklama")
        Anahtar(
            "Hata ayıklama modu",
            "Ekstra kayıt tutulur, çerezler gizlenir",
            ayiklama
        ) { ayiklama = it; AyarlarDeposu.hataAyiklamaAyarla(context, it) }
        Satir("Hatalar") { onHatalar() }

        Text(
            "Sürüm $surum",
            style = MaterialTheme.typography.bodySmall,
            color = Vdp.Soluk,
            modifier = Modifier.padding(vertical = Aralik.xl)
        )
    }

    guncelleme?.let { veri ->
        GuncellemeUyarisi(
            surum = veri.surum,
            adres = veri.adres,
            onKapat = {
                guncelleme = null
                guncellemeMesaj = "Güncelleme atlandı"
            }
        )
    }
}

// Seçenek başlığı
@Composable
private fun Baslik(metin: String) {
    Text(
        metin,
        style = MaterialTheme.typography.titleSmall,
        color = Vdp.Metin,
        modifier = Modifier.padding(top = Aralik.l, bottom = Aralik.xs)
    )
}

// Tek seçimli satır listesi
@Composable
private fun <T> Secenekler(
    degerler: List<T>,
    secili: T,
    yazi: (T) -> String,
    sec: (T) -> Unit
) {
    degerler.forEach { deger ->
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clickable { sec(deger) }
                .padding(vertical = Aralik.s),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                yazi(deger),
                color = if (deger == secili) Vdp.Vurgu else Vdp.Soluk,
                style = MaterialTheme.typography.bodyMedium,
                modifier = Modifier.weight(1f)
            )
            if (deger == secili) {
                Text("seçili", style = MaterialTheme.typography.bodySmall, color = Vdp.Vurgu)
            }
        }
    }
}

// Açma kapama satırı
@Composable
private fun Anahtar(baslik: String, aciklama: String, acik: Boolean, degistir: (Boolean) -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = Aralik.s),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(baslik, color = Vdp.Metin, style = MaterialTheme.typography.bodyMedium)
            Text(aciklama, color = Vdp.Soluk, style = MaterialTheme.typography.bodySmall)
        }
        Switch(checked = acik, onCheckedChange = degistir)
    }
}

// Dokunulabilir satır
@Composable
private fun Satir(metin: String, tikla: () -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable { tikla() }
            .padding(vertical = Aralik.m),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(metin, color = Vdp.Vurgu, style = MaterialTheme.typography.bodyMedium)
    }
}
