package com.vdp.app.ui.screens.prime

import android.app.Application
import android.content.Context
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.vdp.app.data.prime.PrimeBaslik
import com.vdp.app.data.prime.PrimeDetay
import com.vdp.app.data.prime.PrimeRaf
import com.vdp.app.data.prime.PrimeRepository
import com.vdp.app.data.prime.PrimeSession
import com.vdp.app.data.prime.PrimeSonuc
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

// Prime ekranının durumu
// Site varsayılandır; katalog yalnızca istendiğinde denenir
sealed interface PrimeDurum {
    data object Site : PrimeDurum
    data object Yukleniyor : PrimeDurum
    data class Hazir(val raflar: List<PrimeRaf>) : PrimeDurum
}

// Detay katmanının durumu
sealed interface PrimeDetayDurum {
    data object Yok : PrimeDetayDurum
    data object Yukleniyor : PrimeDetayDurum
    data class Hata(val mesaj: String) : PrimeDetayDurum
    data class Hazir(val detay: PrimeDetay) : PrimeDetayDurum
}

class PrimeViewModel(uygulama: Application) : AndroidViewModel(uygulama) {

    // Yalnızca daha önce katalogla doğrulanmış oturum varsa doğrudan yüklemeye geçilir
    // Doğrulanmamış her durumda site açılır; katalog yazısı ekrana basılmaz
    private val _durum = MutableStateFlow<PrimeDurum>(
        if (PrimeSession.onayli(uygulama) && PrimeSession.varMi(uygulama)) {
            PrimeDurum.Yukleniyor
        } else {
            PrimeDurum.Site
        }
    )
    val durum: StateFlow<PrimeDurum> = _durum.asStateFlow()

    // Site ekranında gösterilen tek satırlık sebep
    private val _siteMesaji = MutableStateFlow<String?>(null)
    val siteMesaji: StateFlow<String?> = _siteMesaji.asStateFlow()

    private val _arama = MutableStateFlow<List<PrimeBaslik>>(emptyList())
    val arama: StateFlow<List<PrimeBaslik>> = _arama.asStateFlow()

    private val _detay = MutableStateFlow<PrimeDetayDurum>(PrimeDetayDurum.Yok)
    val detay: StateFlow<PrimeDetayDurum> = _detay.asStateFlow()

    private var aramaIsi: Job? = null
    private var detayIsi: Job? = null
    private var katalogIsi: Job? = null

    // Sadece durum zaten yükleme ise ya da zorlanırsa çalışır
    fun baslat(zorla: Boolean = false) {
        if (!zorla && _durum.value !is PrimeDurum.Yukleniyor) return
        if (katalogIsi?.isActive == true) return

        katalogIsi = viewModelScope.launch { yukle(getApplication()) }
    }

    // "Uygulama görünümü" düğmesi: çerezleri alır ve kataloğu dener
    // Doğrulayıcı tek şey bu denemedir; çerez tahmini kapı değildir
    fun uygulamayaGec() {
        val context = getApplication<Application>()
        val harita = PrimeSession.topla(context)

        if (harita.isEmpty()) {
            _siteMesaji.value = "Önce Prime'a giriş yap, sonra tekrar dene."
            return
        }

        PrimeSession.kaydet(context, harita)
        _siteMesaji.value = null

        katalogIsi?.cancel()
        katalogIsi = viewModelScope.launch { yukle(context) }
    }

    // Siteye dön, sebep gösterme
    fun siteyeDon() {
        katalogIsi?.cancel()
        _siteMesaji.value = null
        _durum.value = PrimeDurum.Site
    }

    // Siteye dön ve sebebi yaz
    private fun siteyeDon(mesaj: String) {
        _siteMesaji.value = mesaj
        _durum.value = PrimeDurum.Site
    }

    // Katalog denemesi; başarısızlıkta oturum silinmez, siteye dönülür
    private suspend fun yukle(context: Context) {
        _durum.value = PrimeDurum.Yukleniyor

        when (val sonuc = PrimeRepository.anaRaflar(context)) {
            is PrimeSonuc.Basarili -> {
                if (sonuc.veri.isEmpty()) {
                    siteyeDon("Katalog boş döndü. Site açık, tekrar dene.")
                } else {
                    PrimeSession.onayla(context)
                    _durum.value = PrimeDurum.Hazir(sonuc.veri)
                }
            }

            is PrimeSonuc.Hata -> siteyeDon(sonuc.mesaj)

            PrimeSonuc.OturumBitti -> siteyeDon(
                "Katalog açılmadı. Site açık, girişini kontrol edip tekrar dene."
            )
        }
    }

    // Arama yapar, önceki aramayı iptal eder
    fun ara(metin: String) {
        val terim = metin.trim()
        aramaIsi?.cancel()

        if (terim.isEmpty()) {
            _arama.value = emptyList()
            return
        }

        aramaIsi = viewModelScope.launch {
            val sonuc = PrimeRepository.ara(getApplication(), terim)
            if (sonuc is PrimeSonuc.Basarili) _arama.value = sonuc.veri
        }
    }

    // Arama sonuçlarını temizler
    fun aramaTemizle() {
        aramaIsi?.cancel()
        _arama.value = emptyList()
    }

    // Detay katmanını açar
    fun detayAc(kimlik: String) {
        if (kimlik.isBlank()) return
        detayIsi?.cancel()

        _detay.value = PrimeDetayDurum.Yukleniyor
        detayIsi = viewModelScope.launch {
            when (val sonuc = PrimeRepository.detay(getApplication(), kimlik)) {
                is PrimeSonuc.Basarili -> _detay.value = PrimeDetayDurum.Hazir(sonuc.veri)
                is PrimeSonuc.Hata -> _detay.value = PrimeDetayDurum.Hata(sonuc.mesaj)
                PrimeSonuc.OturumBitti -> {
                    _detay.value = PrimeDetayDurum.Yok
                    siteyeDon("Oturum doğrulanamadı. Site açık, girişini kontrol et.")
                }
            }
        }
    }

    // Detay katmanını kapatır
    fun detayKapat() {
        detayIsi?.cancel()
        _detay.value = PrimeDetayDurum.Yok
    }

    // Oturumu tamamen kapatır
    fun cikis() {
        katalogIsi?.cancel()
        aramaIsi?.cancel()
        detayIsi?.cancel()

        PrimeSession.temizle(getApplication())
        _arama.value = emptyList()
        _detay.value = PrimeDetayDurum.Yok
        _siteMesaji.value = null
        _durum.value = PrimeDurum.Site
    }
}
