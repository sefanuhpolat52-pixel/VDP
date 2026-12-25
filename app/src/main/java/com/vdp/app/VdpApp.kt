package com.vdp.app

import android.app.Application
import com.vdp.app.python.PythonBridge
import com.vdp.app.util.ErrorCollector

// Uygulama açılışında hata toplayıcıyı ve Python ortamını hazırlar
class VdpApp : Application() {

    override fun onCreate() {
        super.onCreate()
        ErrorCollector.kur(this)
        PythonBridge.hazirla(this)
    }
}
