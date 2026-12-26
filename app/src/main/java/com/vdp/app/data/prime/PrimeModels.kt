package com.vdp.app.data.prime

import org.json.JSONObject

// Katalogdaki tek bir başlık
data class PrimeBaslik(
    val kimlik: String,
    val ad: String,
    val kapak: String,
    val yil: String,
    val tur: String
)

// Ana sayfadaki bir raf
data class PrimeRaf(
    val ad: String,
    val ogeler: List<PrimeBaslik>
)

// Dizi bölümü
data class PrimeBolum(
    val kimlik: String,
    val sezon: Int,
    val no: Int,
    val ad: String,
    val sure: String
)

// Dizinin bir sezonu
data class PrimeSezon(
    val no: Int,
    val kimlik: String,
    val ad: String
)

// Başlık detayı
data class PrimeDetay(
    val baslik: PrimeBaslik,
    val ozet: String,
    val sezonlar: List<PrimeSezon>,
    val bolumler: List<PrimeBolum>
)

// JSON'dan başlık okur
internal fun JSONObject.baslikOku(): PrimeBaslik? {
    val kimlik = optString("kimlik")
    val ad = optString("ad")
    if (kimlik.isBlank() || ad.isBlank()) return null
    return PrimeBaslik(
        kimlik = kimlik,
        ad = ad,
        kapak = optString("kapak"),
        yil = optString("yil"),
        tur = optString("tur")
    )
}

// JSON'dan raf okur
internal fun JSONObject.rafOku(): PrimeRaf? {
    val ad = optString("ad").ifBlank { "Öne çıkanlar" }
    val dizi = optJSONArray("ogeler") ?: return null
    val ogeler = (0 until dizi.length()).mapNotNull { dizi.optJSONObject(it)?.baslikOku() }
    if (ogeler.isEmpty()) return null
    return PrimeRaf(ad = ad, ogeler = ogeler)
}

// JSON'dan bölüm okur
internal fun JSONObject.bolumOku(): PrimeBolum? {
    val kimlik = optString("kimlik")
    if (kimlik.isBlank()) return null
    val numara = optInt("no", 0)
    return PrimeBolum(
        kimlik = kimlik,
        sezon = optInt("sezon", 1),
        no = numara,
        ad = optString("ad").ifBlank { "Bölüm $numara" },
        sure = optString("sure")
    )
}
