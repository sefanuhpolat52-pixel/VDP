# Python köprüsü korunur
-keep class com.chaquo.python.** { *; }
-keep class com.vdp.app.python.** { *; }

# Room üretilen sınıflar
-keep class * extends androidx.room.RoomDatabase { *; }
-keep @androidx.room.Entity class * { *; }

# Media3
-dontwarn androidx.media3.**

# Uyarıları sustur
-dontwarn org.conscrypt.**
-dontwarn org.bouncycastle.**
