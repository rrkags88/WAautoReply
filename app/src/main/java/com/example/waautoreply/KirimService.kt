package com.example.waautoreply

import android.accessibilityservice.AccessibilityService
import android.os.Handler
import android.os.Looper
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityNodeInfo

class KirimService : AccessibilityService() {

    private val utama = Handler(Looper.getMainLooper())
    private var sibuk = false
    private var percobaan = 0

    private val pekerja = Runnable { kerjakan() }

    override fun onServiceConnected() {
        super.onServiceConnected()
        AKTIF = true
        WaListener.catat("Layanan akses aktif")
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {
        if (event == null) return
        if (TARGET == null) return
        if (sibuk) return
        if (event.packageName != PAKET_WA && event.packageName != PAKET_WABIZ) return
        if (event.eventType != AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED &&
            event.eventType != AccessibilityEvent.TYPE_WINDOW_CONTENT_CHANGED) return

        utama.removeCallbacks(pekerja)
        utama.postDelayed(pekerja, 1500)
    }

    private fun kerjakan() {
        val target = TARGET
        if (target == null || sibuk) return
        sibuk = true

        val akar = rootInActiveWindow
        if (akar == null) {
            sibuk = false
            ulangi()
            return
        }

        val kotak = cariKotakPesan(akar)
        if (kotak == null) {
            WaListener.catat("Kotak pesan belum ketemu")
            sibuk = false
            ul
