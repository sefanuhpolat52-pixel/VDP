package com.vdp.app.ui.screens.prime

import android.app.Application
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
sealed interface PrimeDurum {
    data object Giris : PrimeDurum
    data object Yukleniyor : PrimeDurum
    data class Hata(val mesaj: String, val oturumBitti: Boolean = false) : PrimeDurum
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

    private val _durum = MutableStateFlow<PrimeDurum>(PrimeDurum.Yukleniyor)
    val durum: StateFlow<PrimeDurum> = _durum.asStateFlow()

    private val _arama = MutableStateFlow<List<PrimeBaslik>>(emptyList())
    val arama: StateFlow<List<PrimeBaslik>> = _arama.asStateFlow()

    private val _detay = MutableStateFlow<PrimeDetayDurum>(PrimeDetayDurum.Yok)
    val detay: StateFlow<PrimeDetayDurum> = _detay.asStateFlow()

    private var aramaIsi: Job? = null
    private var detayIsi: Job? = null

    // Kataloğu yükler; oturum yoksa giriş ekranına düşer
    fun baslat(zorla: Boolean = false) {
        val context = getApplication<Application>()

        if (!PrimeSession.varMi(context)) {
            _durum.value = PrimeDurum.Giris
            return
        }
        if (_durum.value is PrimeDurum.Hazir && !zorla) return

        _durum.value = PrimeDurum.Yukleniyor
        viewModelScope.launch {
            when (val sonuc = PrimeRepository.anaRaflar(context)) {
                is PrimeSonuc.Basarili -> {
                    if (sonuc.veri.isEmpty()) {
                        _durum.value = PrimeDurum.Hata("Katalog boş döndü")
                    } else {
                        _durum.value = PrimeDurum.Hazir(sonuc.veri)
                    }
                }
                is PrimeSonuc.Hata -> _durum.value = PrimeDurum.Hata(sonuc.mesaj)
                PrimeSonuc.OturumBitti -> {
                    PrimeSession.temizle(context)
                    _durum.value = PrimeDurum.Hata("Oturum süresi doldu", oturumBitti = true)
                }
            }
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
                    PrimeSession.temizle(getApplication())
                    _detay.value = PrimeDetayDurum.Yok
                    _durum.value = PrimeDurum.Hata("Oturum süresi doldu", oturumBitti = true)
                }
            }
        }
    }

    // Detay katmanını kapatır
    fun detayKapat() {
        detayIsi?.cancel()
        _detay.value = PrimeDetayDurum.Yok
    }

    // Giriş tamamlandı, katalog yeniden yüklenir
    fun girisBitti() {
        _arama.value = emptyList()
        baslat(true)
    }

    // Oturumu kapatır
    fun cikis() {
        PrimeSession.temizle(getApplication())
        _arama.value = emptyList()
        _detay.value = PrimeDetayDurum.Yok
        _durum.value = PrimeDurum.Giris
    }
}
