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
sealed interface PrimeDurum {
    data class Giris(val mesaj: String? = null) : PrimeDurum
    data object Yukleniyor : PrimeDurum
    data class Hata(val mesaj: String) : PrimeDurum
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

    // Onaylı oturum varsa doğrudan yüklemeye geçilir, yoksa giriş ekranı açılır
    private val _durum = MutableStateFlow<PrimeDurum>(
        if (PrimeSession.varMi(uygulama) && PrimeSession.onayli(uygulama)) {
            PrimeDurum.Yukleniyor
        } else {
            PrimeDurum.Giris()
        }
    )
    val durum: StateFlow<PrimeDurum> = _durum.asStateFlow()

    private val _arama = MutableStateFlow<List<PrimeBaslik>>(emptyList())
    val arama: StateFlow<List<PrimeBaslik>> = _arama.asStateFlow()

    private val _detay = MutableStateFlow<PrimeDetayDurum>(PrimeDetayDurum.Yok)
    val detay: StateFlow<PrimeDetayDurum> = _detay.asStateFlow()

    private var aramaIsi: Job? = null
    private var detayIsi: Job? = null
    private var katalogIsi: Job? = null

    // Katalog yüklemesini başlatır
    // Yalnızca ilk açılışta ya da zorlanınca çalışır; giriş ekranında kendiliğinden yükleme olmaz
    fun baslat(zorla: Boolean = false) {
        val context = getApplication<Application>()

        if (!zorla && _durum.value !is PrimeDurum.Yukleniyor) return

        if (!PrimeSession.varMi(context) || !PrimeSession.onayli(context)) {
            _durum.value = PrimeDurum.Giris()
            return
        }
        if (katalogIsi?.isActive == true) return

        katalogIsi = viewModelScope.launch { yukle(context) }
    }

    // Girişi doğrular; katalog açılmadan katalog ekranına geçilmez
    fun girisDogrula() {
        val context = getApplication<Application>()
        val harita = PrimeSession.topla(context)
        val metin = harita.entries.joinToString("; ") { "${it.key}=${it.value}" }

        if (!PrimeSession.girisVarMi(metin)) {
            _durum.value = PrimeDurum.Giris(
                "Giriş henüz algılanmadı. Hesabına girdikten sonra tekrar dene."
            )
            return
        }

        PrimeSession.kaydet(context, harita)
        katalogIsi?.cancel()
        katalogIsi = viewModelScope.launch { yukle(context) }
    }

    // Katalog yükleme işi; başarısızlıkta oturum silinmez
    private suspend fun yukle(context: Context) {
        _durum.value = PrimeDurum.Yukleniyor

        when (val sonuc = PrimeRepository.anaRaflar(context)) {
            is PrimeSonuc.Basarili -> {
                if (sonuc.veri.isEmpty()) {
                    _durum.value = PrimeDurum.Giris("Katalog boş döndü. Tekrar dene.")
                } else {
                    PrimeSession.onayla(context)
                    _durum.value = PrimeDurum.Hazir(sonuc.veri)
                }
            }

            is PrimeSonuc.Hata -> _durum.value = PrimeDurum.Hata(sonuc.mesaj)

            PrimeSonuc.OturumBitti -> {
                // Tarayıcı çerezleri korunur, sadece kayıt ve onay düşürülür
                PrimeSession.kaydiSil(context)
                _durum.value = PrimeDurum.Giris("Oturum doğrulanamadı, yeniden giriş yap.")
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
                    PrimeSession.kaydiSil(getApplication())
                    _detay.value = PrimeDetayDurum.Yok
                    _durum.value = PrimeDurum.Giris("Oturum doğrulanamadı, yeniden giriş yap.")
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
        _durum.value = PrimeDurum.Giris()
    }
}
