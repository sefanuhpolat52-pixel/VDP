package com.vdp.app.ui.screens.prime

import android.app.Application
import android.content.Context
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.vdp.app.data.prime.KisiselOge
import com.vdp.app.data.prime.PrimeBaslik
import com.vdp.app.data.prime.PrimeDetay
import com.vdp.app.data.prime.PrimeKisisel
import com.vdp.app.data.prime.PrimeRaf
import com.vdp.app.data.prime.PrimeRepository
import com.vdp.app.data.prime.PrimeSession
import com.vdp.app.data.prime.PrimeSonuc
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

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

    // Listem
    private val _liste = MutableStateFlow<List<KisiselOge>>(emptyList())
    val liste: StateFlow<List<KisiselOge>> = _liste.asStateFlow()

    // Son izlenenler
    private val _son = MutableStateFlow<List<KisiselOge>>(emptyList())
    val son: StateFlow<List<KisiselOge>> = _son.asStateFlow()

    // Son aramalar
    private val _aramalar = MutableStateFlow<List<String>>(emptyList())
    val aramalar: StateFlow<List<String>> = _aramalar.asStateFlow()

    private var aramaIsi: Job? = null
    private var detayIsi: Job? = null
    private var katalogIsi: Job? = null

    // Sadece durum zaten yükleme ise ya da zorlanırsa çalışır
    fun baslat(zorla: Boolean = false) {
        if (!zorla && _durum.value !is PrimeDurum.Yukleniyor) return
        if (katalogIsi?.isActive == true) return

        katalogIsi = viewModelScope.launch { yukle(getApplication()) }
    }

    // Listem, son izlenenler ve son aramalar disketten okunur
    fun kisiselYukle() {
        viewModelScope.launch {
            val context = getApplication<Application>()
            val uc = withContext(Dispatchers.IO) {
                Triple(
                    PrimeKisisel.liste(context),
                    PrimeKisisel.son(context),
                    PrimeKisisel.aramalar(context)
                )
            }
            _liste.value = uc.first
            _son.value = uc.second
            _aramalar.value = uc.third
        }
    }

    // Listeme ekle / çıkar
    fun listeDegistir(kimlik: String, ad: String, kapak: String) {
        if (kimlik.isBlank()) return
        viewModelScope.launch {
            val context = getApplication<Application>()
            withContext(Dispatchers.IO) {
                PrimeKisisel.listeDegistir(context, KisiselOge(kimlik, ad, kapak))
            }
            _liste.value = withContext(Dispatchers.IO) { PrimeKisisel.liste(context) }
        }
    }

    // Son izlenenlere yazar
    private fun sonEkle(kimlik: String, ad: String, kapak: String) {
        viewModelScope.launch {
            val context = getApplication<Application>()
            withContext(Dispatchers.IO) { PrimeKisisel.sonEkle(context, KisiselOge(kimlik, ad, kapak)) }
            _son.value = withContext(Dispatchers.IO) { PrimeKisisel.son(context) }
        }
    }

    fun sonTemizle() {
        viewModelScope.launch {
            withContext(Dispatchers.IO) { PrimeKisisel.sonTemizle(getApplication()) }
            _son.value = emptyList()
        }
    }

    // Arama terimini geçmişe yazar
    fun aramaKaydet(terim: String) {
        viewModelScope.launch {
            val context = getApplication<Application>()
            withContext(Dispatchers.IO) { PrimeKisisel.aramaEkle(context, terim) }
            _aramalar.value = withContext(Dispatchers.IO) { PrimeKisisel.aramalar(context) }
        }
    }

    fun aramalariTemizle() {
        viewModelScope.launch {
            withContext(Dispatchers.IO) { PrimeKisisel.aramaTemizle(getApplication()) }
            _aramalar.value = emptyList()
        }
    }

    // "Uygulama görünümü" düğmesi: çerezleri alır ve kataloğu dener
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

    // Arama yapar; her tuşta istek atılmaz, 350 ms beklenir
    fun ara(metin: String) {
        val terim = metin.trim()
        aramaIsi?.cancel()

        if (terim.isEmpty()) {
            _arama.value = emptyList()
            return
        }

        aramaIsi = viewModelScope.launch {
            delay(350)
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
    fun detayAc(kimlik: String, ad: String, kapak: String) {
        if (kimlik.isBlank()) return
        detayIsi?.cancel()
        sonEkle(kimlik, ad, kapak)

        _detay.value = PrimeDetayDurum.Yukleniyor
        detayIsi = viewModelScope.launch {
            when (val sonuc = PrimeRepository.detay(getApplication(), kimlik, ad, kapak)) {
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
