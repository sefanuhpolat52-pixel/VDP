package com.vdp.app.ui.nav

import android.net.Uri
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import com.vdp.app.data.model.Platform
import com.vdp.app.ui.components.AltGezinme
import com.vdp.app.ui.components.PlatformSeridi
import com.vdp.app.ui.screens.AyarlarEkrani
import com.vdp.app.ui.screens.DetayEkrani
import com.vdp.app.ui.screens.HatalarEkrani
import com.vdp.app.ui.screens.IndirilenlerEkrani
import com.vdp.app.ui.screens.IndirmeMenusuEkrani
import com.vdp.app.ui.screens.KuyrukEkrani
import com.vdp.app.ui.screens.OynaticiEkrani
import com.vdp.app.ui.screens.PlatformAnaEkrani
import com.vdp.app.ui.screens.TanilamaEkrani
import com.vdp.app.ui.screens.prime.CevrimdisiOynatEkrani
import com.vdp.app.ui.screens.prime.PrimeAnaEkrani
import com.vdp.app.ui.screens.prime.PrimeIndirmeMenusuEkrani

// Uygulamanın kök yerleşimi
@Composable
fun VdpRoot(platform: Platform, onPlatformSec: (Platform) -> Unit) {
    val nav = rememberNavController()

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        topBar = { PlatformSeridi(secili = platform, onSec = onPlatformSec) },
        bottomBar = { AltGezinme(nav) }
    ) { dolgu ->
        NavHost(
            navController = nav,
            startDestination = "ana",
            modifier = Modifier.padding(dolgu)
        ) {
            composable("ana") {
                if (platform == Platform.PRIME) {
                    PrimeAnaEkrani(
                        onBaslikSec = { kimlik -> nav.navigate("detay/$kimlik") },
                        onIndir = { kimlik, ad -> nav.navigate("pindir/$kimlik/${Uri.encode(ad)}") },
                        onTani = { nav.navigate("tanilama") }
                    )
                } else {
                    PlatformAnaEkrani(
                        platform = platform,
                        onBaslikSec = { kimlik -> nav.navigate("detay/$kimlik") }
                    )
                }
            }
            composable(
                route = "detay/{kimlik}",
                arguments = listOf(navArgument("kimlik") { type = NavType.StringType })
            ) { giris ->
                DetayEkrani(
                    platform = platform,
                    baslikKimlik = giris.arguments?.getString("kimlik") ?: "",
                    onGeri = { nav.popBackStack() },
                    onBolumSec = { bolum -> nav.navigate("indirme/$bolum") }
                )
            }
            composable(
                route = "indirme/{bolum}",
                arguments = listOf(navArgument("bolum") { type = NavType.StringType })
            ) { giris ->
                IndirmeMenusuEkrani(
                    bolumKimlik = giris.arguments?.getString("bolum") ?: "",
                    onGeri = { nav.popBackStack() }
                )
            }
            composable(
                route = "pindir/{kimlik}/{ad}",
                arguments = listOf(
                    navArgument("kimlik") { type = NavType.StringType },
                    navArgument("ad") { type = NavType.StringType }
                )
            ) { giris ->
                PrimeIndirmeMenusuEkrani(
                    kimlik = giris.arguments?.getString("kimlik") ?: "",
                    baslik = giris.arguments?.getString("ad") ?: "",
                    onGeri = { nav.popBackStack() }
                )
            }
            composable(
                route = "cevrimdisi/{kimlik}",
                arguments = listOf(navArgument("kimlik") { type = NavType.StringType })
            ) { giris ->
                CevrimdisiOynatEkrani(
                    kimlik = giris.arguments?.getString("kimlik") ?: "",
                    onKapat = { nav.popBackStack() }
                )
            }
            composable("indirilenler") {
                IndirilenlerEkrani(onOynat = { kimlik -> nav.navigate("cevrimdisi/$kimlik") })
            }
            composable("kuyruk") { KuyrukEkrani() }
            composable("ayarlar") {
                AyarlarEkrani(onHatalar = { nav.navigate("hatalar") })
            }
            composable("hatalar") { HatalarEkrani(onGeri = { nav.popBackStack() }) }
            composable("tanilama") { TanilamaEkrani(onGeri = { nav.popBackStack() }) }
            composable(
                route = "oynatici/{kimlik}",
                arguments = listOf(navArgument("kimlik") { type = NavType.StringType })
            ) { giris ->
                OynaticiEkrani(
                    kimlik = giris.arguments?.getString("kimlik") ?: "",
                    onGeri = { nav.popBackStack() }
                )
            }
        }
    }
}
