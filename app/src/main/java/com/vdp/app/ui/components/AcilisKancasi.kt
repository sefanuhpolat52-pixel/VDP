package com.vdp.app.ui.components

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.platform.LocalContext
import com.vdp.app.data.AcilisHazirligi

// Açılış işleri: bildirim izni, sahipsiz dosya temizliği, yarım kalan kuyruk
// Güncelleme kontrolü bilerek burada değil; Ayarlar'dan istenir
@Composable
fun AcilisKancasi() {
    val context = LocalContext.current

    BildirimIzni()

    LaunchedEffect(Unit) {
        AcilisHazirligi.calistir(context)
    }
}
