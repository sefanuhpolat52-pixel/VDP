package com.vdp.app.ui.components

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import com.vdp.app.data.AcilisHazirligi
import com.vdp.app.update.Guncelleme
import com.vdp.app.update.GuncellemeKontrolu

// Açılış işleri: bildirim izni, sahipsiz dosya temizliği, yarım kuyruk ve güncelleme
@Composable
fun AcilisKancasi() {
    val context = LocalContext.current
    var guncelleme by remember { mutableStateOf<Guncelleme?>(null) }

    BildirimIzni()

    LaunchedEffect(Unit) {
        AcilisHazirligi.calistir(context)
        guncelleme = GuncellemeKontrolu.kontrol(context)
    }

    guncelleme?.let { veri ->
        GuncellemeUyarisi(
            surum = veri.surum,
            adres = veri.adres,
            onKapat = { guncelleme = null }
        )
    }
}
