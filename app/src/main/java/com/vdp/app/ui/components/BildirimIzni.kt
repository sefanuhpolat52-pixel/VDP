package com.vdp.app.ui.components

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.platform.LocalContext
import com.vdp.app.util.Izinler

// Açılışta bir kez bildirim izni ister; indirme bildirimi için gerekli
@Composable
fun BildirimIzni() {
    val context = LocalContext.current

    val istek = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { }

    LaunchedEffect(Unit) {
        val izin = Izinler.BILDIRIM ?: return@LaunchedEffect
        if (!Izinler.bildirimVar(context)) istek.launch(izin)
    }
}
