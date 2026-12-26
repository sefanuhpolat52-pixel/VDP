package com.vdp.app.data.model

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.LiveTv
import androidx.compose.material.icons.filled.Movie
import androidx.compose.material.icons.filled.MusicVideo
import androidx.compose.material.icons.filled.PhotoCamera
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.SmartDisplay
import androidx.compose.material.icons.filled.Tv
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector

// Her platformun kendi rengi ve ikonu vardır
enum class Platform(
    val anahtar: String,
    val ad: String,
    val renk: Color,
    val ikon: ImageVector
) {
    PRIME("prime", "Prime Video", Color(0xFF00A8E1), Icons.Filled.SmartDisplay),
    YOUTUBE("youtube", "YouTube", Color(0xFFFF0033), Icons.Filled.PlayArrow),
    INSTAGRAM("instagram", "Instagram", Color(0xFFE1306C), Icons.Filled.PhotoCamera),
    TIKTOK("tiktok", "TikTok", Color(0xFF25F4EE), Icons.Filled.MusicVideo),
    NETFLIX("netflix", "Netflix", Color(0xFFE50914), Icons.Filled.Movie),
    DISNEY("disney", "Disney+", Color(0xFF1F5AFF), Icons.Filled.AutoAwesome),
    HBO("hbo", "HBO Max", Color(0xFF8A2BE2), Icons.Filled.Tv),
    EXXEN("exxen", "Exxen", Color(0xFFFFB300), Icons.Filled.LiveTv);

    companion object {
        fun bul(anahtar: String): Platform = entries.firstOrNull { it.anahtar == anahtar } ?: PRIME
    }
}
