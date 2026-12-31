package com.example.waautoreply

import android.app.Activity
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.view.WindowManager

class LayarActivity : Activity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        setTheme(android.R.style.Theme_Translucent_NoTitleBar)
        super.onCreate(savedInstanceState)

        window.addFlags(WindowManager.LayoutParams.FLAG_TURN_SCREEN_ON)
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        window.addFlags(WindowManager.LayoutParams.FLAG_SHOW_WHEN_LOCKED)
        window.addFlags(WindowManager.LayoutParams.FLAG_DISMISS_KEYGUARD)

        @Suppress("DEPRECATION")
        val pesan = intent.getParcelableExtra<Pesan>("pesan")

        if (pesan == null) {
            WaListener.catat("LayarActivity: tidak ada pesan")
            finish()
            return
        }

        SUDAH_JALAN = true
        KirimService.TARGET = pesan
        WaListener.catat("Layar dibangunkan untuk ${pesan.nama}")

        try {
            pesan.buka?.send(this, 0, null)
        } catch (_: Exception) {
            WaListener.catat("LayarActivity: gagal membuka chat")
        }

        Handler(Looper.getMainLooper()).postDelayed({ finish() }, 700)
    }

    override fun onDestroy() {
        WaListener.catat("LayarActivity selesai")
        super.onDestroy()
    }

    companion object {
        @Volatile
        var SUDAH_JALAN = false
    }
}
