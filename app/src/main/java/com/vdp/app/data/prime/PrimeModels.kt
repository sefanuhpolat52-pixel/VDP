package com.vdp.app.data.prime

import org.json.JSONObject

// Katalogda listelenen başlık
data class PrimeBaslik(
    val kimlik: String,
    val ad: String,
    val kapak: String,
    val yil: String,
    val tur: String
)

// Ana sayfa rafı
data class PrimeRaf(
    val ad: String,
    val ogeler: List<PrimeBaslik>
)

// Sezon
data class PrimeSezon(
    val no: Int,
    val kimlik: String,
    val ad: String
)

// Bölüm
data class PrimeBolum(
    val kimlik: String,
    val sezon: Int,
    val no: Int,
    val ad: String,
    val sure: String
)

// Ses kanalı
data class PrimeSes(
    val id: String,
    val dil: String,
    val ad: String
)

// Altyazı
data class PrimeAltyazi(
    val dil: String,
    val ad: String,
    val url: String
)

// Detay sayfası verisi
data class PrimeDetay(
    val baslik: PrimeBaslik,
    val ozet: String,
    val sezonlar: List<PrimeSezon>,
    val bolumler: List<PrimeBolum>
)

// Çözülen oynatma kaynağı
data class PrimeKaynak(
    val mpd: String,
    val lisans: String,
    val pssh: String,
    val sesler: List<PrimeSes>,
    val altyazilar: List<PrimeAltyazi>,
    // PSSH'nin nereden geldiği: manifest, init, kuruldu
    val psshKaynak: String = ""
)

// ---- JSON okuma ----

fun JSONObject.baslikOku(): PrimeBaslik? {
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

fun JSONObject.rafOku(): PrimeRaf? {
    val ad = optString("ad").ifBlank { "Öne çıkanlar" }
    val dizi = optJSONArray("ogeler") ?: return null
    val ogeler = mutableListOf<PrimeBaslik>()
    for (i in 0 until dizi.length()) {
        val oge = dizi.optJSONObject(i)?.baslikOku() ?: continue
        ogeler.add(oge)
    }
    if (ogeler.isEmpty()) return null
    return PrimeRaf(ad, ogeler)
}

fun JSONObject.sezonOku(): PrimeSezon? {
    val no = optInt("no", 0)
    if (no <= 0) return null
    return PrimeSezon(
        no = no,
        kimlik = optString("kimlik"),
        ad = optString("ad").ifBlank { "Sezon $no" }
    )
}

fun JSONObject.bolumOku(): PrimeBolum? {
    val kimlik = optString("kimlik")
    val no = optInt("no", 0)
    if (kimlik.isBlank() || no <= 0) return null
    return PrimeBolum(
        kimlik = kimlik,
        sezon = optInt("sezon", 1),
        no = no,
        ad = optString("ad").ifBlank { "Bölüm $no" },
        sure = optString("sure")
    )
}

fun JSONObject.sesOku(): PrimeSes? {
    val id = optString("id")
    if (id.isBlank()) return null
    return PrimeSes(
        id = id,
        dil = optString("dil"),
        ad = optString("ad").ifBlank { optString("dil") }
    )
}

fun JSONObject.altyaziOku(): PrimeAltyazi? {
    val dil = optString("dil")
    if (dil.isBlank()) return null
    return PrimeAltyazi(
        dil = dil,
        ad = optString("ad").ifBlank { dil },
        url = optString("url")
    )
}
