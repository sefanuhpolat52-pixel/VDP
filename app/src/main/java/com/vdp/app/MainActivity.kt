package com.vdp.app

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import com.vdp.app.ui.components.AcilisKancasi
import com.vdp.app.ui.nav.Nav
import com.vdp.app.ui.theme.VdpTheme

// Tek aktivite; bütün ekranlar Compose gezinmesinde
class MainActivity : ComponentActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            VdpTheme {
                AcilisKancasi()
                Nav()
            }
        }
    }
}
