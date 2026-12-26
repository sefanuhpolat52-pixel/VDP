package com.vdp.app.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

// Sabit renkler
object Vdp {
    val Zemin = Color(0xFF0B0B0F)
    val Yuzey = Color(0xFF14141B)
    val YuzeyUst = Color(0xFF1D1D26)
    val Cizgi = Color(0xFF2A2A36)
    val Metin = Color(0xFFF2F2F5)
    val Soluk = Color(0xFF9A9AAB)
    val Vurgu = Color(0xFF00A8E1)
    val Hata = Color(0xFFFF4D5E)
}

// Boşluk sistemi
object Aralik {
    val xs = 4.dp
    val s = 8.dp
    val m = 12.dp
    val l = 16.dp
    val xl = 24.dp
    val xxl = 32.dp
}

// Köşe yuvarlatma sistemi
val VdpSekil = Shapes(
    extraSmall = RoundedCornerShape(6.dp),
    small = RoundedCornerShape(10.dp),
    medium = RoundedCornerShape(14.dp),
    large = RoundedCornerShape(20.dp),
    extraLarge = RoundedCornerShape(28.dp)
)

// Tipografi
val VdpTipografi = Typography(
    headlineMedium = TextStyle(fontSize = 26.sp, fontWeight = FontWeight.SemiBold, letterSpacing = (-0.3).sp),
    headlineSmall = TextStyle(fontSize = 21.sp, fontWeight = FontWeight.SemiBold),
    titleMedium = TextStyle(fontSize = 16.sp, fontWeight = FontWeight.Medium),
    titleSmall = TextStyle(fontSize = 14.sp, fontWeight = FontWeight.Medium),
    bodyMedium = TextStyle(fontSize = 14.sp, lineHeight = 20.sp),
    bodySmall = TextStyle(fontSize = 12.sp, lineHeight = 16.sp),
    labelLarge = TextStyle(fontSize = 13.sp, fontWeight = FontWeight.Medium),
    labelSmall = TextStyle(fontSize = 11.sp)
)

@Composable
fun VdpTheme(
    vurgu: Color = Vdp.Vurgu,
    icerik: @Composable () -> Unit
) {
    // Koyu tema sabit; vurgu rengi aktif platforma göre değişir
    val sema = darkColorScheme(
        primary = vurgu,
        onPrimary = Color.Black,
        background = Vdp.Zemin,
        onBackground = Vdp.Metin,
        surface = Vdp.Yuzey,
        onSurface = Vdp.Metin,
        surfaceVariant = Vdp.YuzeyUst,
        onSurfaceVariant = Vdp.Soluk,
        outline = Vdp.Cizgi,
        error = Vdp.Hata
    )

    MaterialTheme(
        colorScheme = sema,
        typography = VdpTipografi,
        shapes = VdpSekil,
        content = icerik
    )
}
