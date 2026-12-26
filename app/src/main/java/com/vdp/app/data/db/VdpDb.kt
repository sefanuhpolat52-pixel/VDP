package com.vdp.app.data.db

import androidx.room.Dao
import androidx.room.Database
import androidx.room.Entity
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.PrimaryKey
import androidx.room.Query
import androidx.room.RoomDatabase
import androidx.room.Update

// İndirilen dosya kaydı
@Entity(tableName = "indirmeler")
data class Indirme(
    @PrimaryKey val kimlik: String,
    val platform: String,
    val baslik: String,
    val bolum: String,
    val kalite: String,
    val dosyaYolu: String?,
    val boyut: Long,
    val durum: String,
    val olusturma: Long
)

// Kuyruk öğesi
@Entity(tableName = "kuyruk")
data class KuyrukOgesi(
    @PrimaryKey val kimlik: String,
    val platform: String,
    val baslik: String,
    val bolum: String,
    val kalite: String,
    val sesDili: String,
    val altyaziDili: String,
    val sira: Int,
    val durum: String,
    val ilerleme: Int
)

// İzleme geçmişi
@Entity(tableName = "gecmis")
data class GecmisKaydi(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val platform: String,
    val baslik: String,
    val bolum: String,
    val saniye: Long,
    val toplamSaniye: Long,
    val zaman: Long
)

// Platform oturum kaydı
@Entity(tableName = "oturumlar")
data class Oturum(
    @PrimaryKey val platform: String,
    val guncelleme: Long
)

@Dao
interface IndirmeDao {
    @Query("SELECT * FROM indirmeler ORDER BY olusturma DESC")
    suspend fun hepsi(): List<Indirme>

    @Query("SELECT * FROM indirmeler WHERE platform = :platform ORDER BY olusturma DESC")
    suspend fun platformaGore(platform: String): List<Indirme>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun ekle(kayit: Indirme)

    @Query("DELETE FROM indirmeler WHERE kimlik = :kimlik")
    suspend fun sil(kimlik: String)
}

@Dao
interface KuyrukDao {
    @Query("SELECT * FROM kuyruk ORDER BY sira ASC")
    suspend fun hepsi(): List<KuyrukOgesi>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun ekle(oge: KuyrukOgesi)

    @Update
    suspend fun guncelle(oge: KuyrukOgesi)

    @Query("DELETE FROM kuyruk WHERE kimlik = :kimlik")
    suspend fun sil(kimlik: String)

    @Query("SELECT COUNT(*) FROM kuyruk")
    suspend fun sayi(): Int
}

@Dao
interface GecmisDao {
    @Query("SELECT * FROM gecmis ORDER BY zaman DESC")
    suspend fun hepsi(): List<GecmisKaydi>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun ekle(kayit: GecmisKaydi)

    @Query("SELECT * FROM gecmis WHERE bolum = :bolum LIMIT 1")
    suspend fun bolumKaydi(bolum: String): GecmisKaydi?
}

@Dao
interface OturumDao {
    @Query("SELECT * FROM oturumlar")
    suspend fun hepsi(): List<Oturum>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun ekle(kayit: Oturum)

    @Query("DELETE FROM oturumlar")
    suspend fun temizle()
}

@Database(
    entities = [Indirme::class, KuyrukOgesi::class, GecmisKaydi::class, Oturum::class],
    version = 1,
    exportSchema = false
)
abstract class VdpDb : RoomDatabase() {
    abstract fun indirmeDao(): IndirmeDao
    abstract fun kuyrukDao(): KuyrukDao
    abstract fun gecmisDao(): GecmisDao
    abstract fun oturumDao(): OturumDao

    companion object {
        private const val AD = "vdp.db"

        @Volatile
        private var ornek: VdpDb? = null

        fun al(context: android.content.Context): VdpDb {
            return ornek ?: synchronized(this) {
                ornek ?: androidx.room.Room.databaseBuilder(
                    context.applicationContext,
                    VdpDb::class.java,
                    AD
                ).build().also { ornek = it }
            }
        }
    }
}
