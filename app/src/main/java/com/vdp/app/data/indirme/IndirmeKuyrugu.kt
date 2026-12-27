package com.vdp.app.data.indirme

import android.content.Context
import com.vdp.app.data.db.VdpDb
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

// Kuyruk işlemleri: sıralama, duraklatma, devam, iptal, temizlik
object IndirmeKuyrugu {

    // Kuyruğu verilen sıraya göre yazar
    suspend fun sirala(context: Context, kimlikler: List<String>) = withContext(Dispatchers.IO) {
        val dao = VdpDb.al(context).indirmeDao()
        kimlikler.forEachIndexed { sira, kimlik -> dao.sira(kimlik, sira) }
    }

    // Öğeyi bir basamak yukarı taşır
    suspend fun yukari(context: Context, kimlik: String) = withContext(Dispatchers.IO) {
        val dao = VdpDb.al(context).indirmeDao()
        val liste = dao.kuyruk().filter { it.durum == "kuyruk" }.toMutableList()
        val yer = liste.indexOfFirst { it.kimlik == kimlik }
        if (yer > 0) {
            val ust = liste[yer - 1]
            val alt = liste[yer]
            dao.sira(ust.kimlik, yer)
            dao.sira(alt.kimlik, yer - 1)
        }
    }

    // Öğeyi bir basamak aşağı taşır
    suspend fun asagi(context: Context, kimlik: String) = withContext(Dispatchers.IO) {
        val dao = VdpDb.al(context).indirmeDao()
        val liste = dao.kuyruk().filter { it.durum == "kuyruk" }.toMutableList()
        val yer = liste.indexOfFirst { it.kimlik == kimlik }
        if (yer >= 0 && yer < liste.size - 1) {
            val alt = liste[yer + 1]
            val ust = liste[yer]
            dao.sira(ust.kimlik, yer + 1)
            dao.sira(alt.kimlik, yer)
        }
    }

    // Duraklatılanı kuyruğa geri alır
    suspend fun devam(context: Context, kimlik: String) = withContext(Dispatchers.IO) {
        VdpDb.al(context).indirmeDao().durum(kimlik, "kuyruk", 0)
        IndirmeMotoru.servis(context)
    }

    // İptal eder ve geçici dosyaları siler
    suspend fun iptal(context: Context, kimlik: String) = withContext(Dispatchers.IO) {
        IndirmeMotoru.sil(context, kimlik)
    }

    // Tamamlanmış kayıtları listeden düşürür, dosyalara dokunmaz
    suspend fun bitenleriTemizle(context: Context) = withContext(Dispatchers.IO) {
        VdpDb.al(context).indirmeDao().bitenleriSil()
    }

    // Hatalıları yeniden kuyruğa alır
    suspend fun hatlilariTekrarDene(context: Context) = withContext(Dispatchers.IO) {
        VdpDb.al(context).indirmeDao().hatalilariKuyrukla()
        IndirmeMotoru.servis(context)
    }
}
