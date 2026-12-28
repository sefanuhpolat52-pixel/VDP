package com.vdp.app.ui.components

import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import com.vdp.app.update.GuncellemeAkisi
import kotlinx.coroutines.launch

// Yeni sürüm uyarısı; indirir ve kurulum ekranını açar
@Composable
fun GuncellemeUyarisi(
    surum: String,
    adres: String,
    zorunlu: Boolean = false,
    onKapat: () -> Unit = {}
) {
    val context = LocalContext.current
    val kapsam = rememberCoroutineScope()
    var iniyor by remember { mutableStateOf(false) }
    var yuzde by remember { mutableStateOf(0) }
    var hata by remember { mutableStateOf<String?>(null) }

    AlertDialog(
        onDismissRequest = { if (!zorunlu && !iniyor) onKapat() },
        title = { Text("Yeni sürüm $surum") },
        text = {
            when {
                hata != null -> Text(hata ?: "")
                iniyor -> Text("İndiriliyor: %$yuzde")
                else -> Text("Güncelleme indirilecek ve kurulum ekranı açılacak. İndirmeler duraklatılır, kurulumdan sonra kuyruk korunur.")
            }
        },
        confirmButton = {
            TextButton(
                onClick = {
                    if (iniyor) return@TextButton
                    iniyor = true
                    kapsam.launch {
                        val tamam = GuncellemeAkisi.indirVeKur(context, adres) { yuzde = it }
                        iniyor = false
                        if (tamam) onKapat() else hata = "İndirilemedi"
                    }
                }
            ) { Text("Güncelle") }
        },
        dismissButton = {
            if (!zorunlu) {
                TextButton(onClick = onKapat) { Text("Sonra") }
            }
        }
    )
}
