package com.vdp.app.util

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.content.ContextCompat

// Bildirim izni yardımcıları
object Izinler {

    val BILDIRIM = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
        Manifest.permission.POST_NOTIFICATIONS
    } else {
        null
    }

    fun bildirimVar(context: Context): Boolean {
        val izin = BILDIRIM ?: return true
        return ContextCompat.checkSelfPermission(context, izin) == PackageManager.PERMISSION_GRANTED
    }
}
