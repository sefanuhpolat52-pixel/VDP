package com.vdp.app.ui.screens.prime

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.vdp.app.data.prime.PrimeBaslik
import com.vdp.app.data.prime.PrimeRaf
import com.vdp.app.data.prime.PrimeRepository
import com.vdp.app.data.prime.PrimeSession
import com.vdp.app.data.prime.PrimeSonuc
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

// Prime ekranının durumları
sealed interface PrimeDurum {
    data object Giris : PrimeDurum
    data object Yukleniyor : PrimeDurum
    data class Hata(val mesaj: String, val oturumBitti: Boolean = false) : PrimeDurum
    data class Hazir(val raflar: List<PrimeRaf>) : PrimeDurum
}

// Prime ekranının beyni
class PrimeViewModel(uygulama: Application) : AndroidViewModel(uygulama) {

    private val _durum = MutableStateFlow<PrimeDurum>(PrimeDurum.Yukleniyor)
    val durum: StateFlow<PrimeDurum> = _durum.asStateFlow()

    private val _arama = MutableStateFlow<List<PrimeBaslik>>(emptyList())
    val arama: StateFlow<List<PrimeBaslik>> = _arama.asStateFlow()

    private var aramaIsi: Job? = null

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

    // Giriş tamamlandı, katalog yeniden yüklenir
    fun girisBitti() {
        _arama.value = emptyList()
        baslat(true)
    }

    // Oturumu kapatır
    fun cikis() {
        PrimeSession.temizle(getApplication())
        _arama.value = emptyList()
        _durum.value = PrimeDurum.Giris
    }
}
