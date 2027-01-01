# Chaquopy köprüsü reflection ile çağrılır; küçültme bunları silmemeli
-keep class com.chaquo.python.** { *; }
-keep class * extends com.chaquo.python.PyObject { *; }
-dontwarn com.chaquo.python.**

# Python'a verilen sınıflar ve köprü nesneleri
-keep class com.vdp.app.python.** { *; }
-keepclassmembers class * {
    @com.chaquo.python.PyObject <methods>;
}

# JNI arayüzleri
-keepclasseswithmembernames class * {
    native <methods>;
}

# Room varlıkları
-keep class com.vdp.app.data.db.** { *; }
-keepclassmembers class com.vdp.app.data.db.** { *; }

# Media3 ve DASH demuxer reflection
-keep class androidx.media3.** { *; }
-dontwarn androidx.media3.**

# Compose çalışma zamanı
-dontwarn androidx.compose.**

# Coroutines
-dontwarn kotlinx.coroutines.**

# Ad çözümlemesi hata ayıklaması için korunur
-keepnames class com.vdp.app.data.** { *; }
-keepnames class com.vdp.app.util.** { *; }
