package com.vdp.app.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.List
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.navigation.NavHostController
import androidx.navigation.compose.currentBackStackEntryAsState
import com.vdp.app.data.model.Platform
import com.vdp.app.ui.theme.Aralik
import com.vdp.app.ui.theme.Vdp

// Üstteki platform şeridi
@Composable
fun PlatformSeridi(secili: Platform, onSec: (Platform) -> Unit) {
    LazyRow(
        modifier = Modifier
            .fillMaxWidth()
            .background(Vdp.Zemin)
            .statusBarsPadding(),
        contentPadding = PaddingValues(horizontal = Aralik.l, vertical = Aralik.s),
        horizontalArrangement = Arrangement.spacedBy(Aralik.s)
    ) {
        items(Platform.entries.toList(), key = { it.name }) { p ->
            val aktif = p == secili
            Column(
                modifier = Modifier
                    .clip(RoundedCornerShape(14.dp))
                    .background(if (aktif) p.renk.copy(alpha = 0.16f) else Color.Transparent)
                    .clickable { onSec(p) }
                    .padding(horizontal = Aralik.m, vertical = Aralik.s),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Icon(
                    imageVector = p.ikon,
                    contentDescription = p.ad,
                    tint = if (aktif) p.renk else Vdp.Soluk,
                    modifier = Modifier.size(22.dp)
                )
                Spacer(Modifier.height(Aralik.xs))
                Text(
                    text = p.ad,
                    style = MaterialTheme.typography.labelSmall,
                    color = if (aktif) p.renk else Vdp.Soluk,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}

// Alttaki gezinme çubuğu
@Composable
fun AltGezinme(nav: NavHostController) {
    val giris by nav.currentBackStackEntryAsState()
    val rota = giris?.destination?.route

    val ogeler: List<Triple<String, String, ImageVector>> = listOf(
        Triple("ana", "Ana Sayfa", Icons.Filled.Home),
        Triple("indirilenler", "İndirilenler", Icons.Filled.Download),
        Triple("kuyruk", "Kuyruk", Icons.Filled.List),
        Triple("ayarlar", "Ayarlar", Icons.Filled.Settings)
    )

    NavigationBar(containerColor = Vdp.Yuzey, tonalElevation = 0.dp) {
        ogeler.forEach { oge ->
            NavigationBarItem(
                selected = rota == oge.first,
                onClick = {
                    nav.navigate(oge.first) {
                        launchSingleTop = true
                        popUpTo(nav.graph.startDestinationId) { saveState = true }
                        restoreState = true
                    }
                },
                icon = { Icon(oge.third, oge.second) },
                label = { Text(oge.second, style = MaterialTheme.typography.labelSmall) },
                colors = NavigationBarItemDefaults.colors(
                    selectedIconColor = MaterialTheme.colorScheme.primary,
                    selectedTextColor = MaterialTheme.colorScheme.primary,
                    indicatorColor = MaterialTheme.colorScheme.primary.copy(alpha = 0.15f),
                    unselectedIconColor = Vdp.Soluk,
                    unselectedTextColor = Vdp.Soluk
                )
            )
        }
    }
}

// Bölüm başlığı
@Composable
fun BolumBasligi(metin: String, modifier: Modifier = Modifier) {
    Text(
        text = metin,
        style = MaterialTheme.typography.headlineSmall,
        color = Vdp.Metin,
        modifier = modifier.padding(horizontal = Aralik.l, vertical = Aralik.s)
    )
}

// Boş durum
@Composable
fun BosDurum(baslik: String, aciklama: String, modifier: Modifier = Modifier) {
    Column(
        modifier = modifier
            .fillMaxSize()
            .padding(Aralik.xxl),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Text(
            text = baslik,
            style = MaterialTheme.typography.titleMedium,
            color = Vdp.Metin,
            textAlign = TextAlign.Center
        )
        Spacer(Modifier.height(Aralik.s))
        Text(
            text = aciklama,
            style = MaterialTheme.typography.bodySmall,
            color = Vdp.Soluk,
            textAlign = TextAlign.Center
        )
    }
}

// İçerik gelene kadar duran gri kutu
@Composable
fun YerTutucu(yukseklik: Int, modifier: Modifier = Modifier) {
    Box(
        modifier = modifier
            .fillMaxWidth()
            .height(yukseklik.dp)
            .clip(MaterialTheme.shapes.medium)
            .background(Vdp.YuzeyUst)
    )
}
