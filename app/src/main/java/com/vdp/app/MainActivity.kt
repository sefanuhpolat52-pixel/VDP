package com.vdp.app

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import com.vdp.app.data.model.Platform
import com.vdp.app.ui.components.AcilisKancasi
import com.vdp.app.ui.nav.VdpRoot
import com.vdp.app.ui.theme.VdpTheme

// Tek aktivite; aktif platform vurgu rengini belirler
class MainActivity : ComponentActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            var platform by remember { mutableStateOf(Platform.PRIME) }
            VdpTheme(vurgu = platform.renk) {
                AcilisKancasi()
                VdpRoot(platform = platform, onPlatformSec = { platform = it })
            }
        }
    }
}
