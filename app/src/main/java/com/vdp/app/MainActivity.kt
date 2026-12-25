package com.vdp.app

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import com.vdp.app.data.model.Platform
import com.vdp.app.ui.nav.VdpRoot
import com.vdp.app.ui.theme.VdpTheme

// Tek activity: tüm ekranlar burada kurulur
class MainActivity : ComponentActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)

        setContent {
            // Seçili platform yeniden başlatmada korunur
            var secili by rememberSaveable { mutableStateOf(Platform.PRIME.name) }
            val platform = Platform.valueOf(secili)

            VdpTheme(vurgu = platform.renk) {
                VdpRoot(
                    platform = platform,
                    onPlatformSec = { secili = it.name }
                )
            }
        }
    }
}
