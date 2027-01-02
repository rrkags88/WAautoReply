package com.example.waautoreply

import android.accessibilityservice.AccessibilityService
import android.content.Intent
import android.os.Handler
import android.os.Looper
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityNodeInfo

class KirimService : AccessibilityService() {

    private val handler = Handler(Looper.getMainLooper())
    private var sudahDicoba = false

    override fun onServiceConnected() {
        super.onServiceConnected()
        AKTIF = true
        WaListener.catat("Layanan akses aktif")
    }

    override fun onUnbind(intent: Intent?): Boolean {
        AKTIF = false
        WaListener.catat("Layanan akses mati")
        return super.onUnbind(intent)
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {
        if (event == null) return
        if (!menungguKirim) return
        if (event.packageName != PAKET_WA && event.packageName != PAKET_WABIZ) return

        val jenis = event.eventType
        if (jenis != AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED &&
            jenis != AccessibilityEvent.TYPE_WINDOW_CONTENT_CHANGED) return

        if (sudahDicoba) return
        sudahDicoba = true
        handler.postDelayed({ cobaKirim() }, 3000)
    }

    private fun cobaKirim() {
        try {
            val akar = rootInActiveWindow
            if (akar == null) {
                gagal("Jendela WhatsApp belum siap")
                return
            }

            val tombol = cariTombol(akar, arrayOf("Kirim", "Send", "Send message", "Kirim pesan"))
            if (tombol == null) {
                gagal("Tombol kirim tidak ditemukan")
                return
            }

            val berhasil = tombol.performAction(AccessibilityNodeInfo.ACTION_CLICK)
            tombol.recycle()

            if (berhasil) {
                handler.postDelayed({
                    menungguKirim = false
                    sudahDicoba = false
                }, 5000)
                WaListener.catat("Balasan terkirim otomatis ✓")
            } else {
                gagal("Klik tombol kirim gagal")
            }
        } catch (_: Exception) {
            gagal("Error saat mengirim")
        }
    }

    private fun cariTombol(node: AccessibilityNodeInfo?, nama: Array<String>): AccessibilityNodeInfo? {
        if (node == null) return null
        val desk = node.contentDescription?.toString() ?: ""
        if (desk.isNotBlank() && nama.any { desk.contains(it, ignoreCase = true) }) {
            return node
        }
        for (i in 0 until node.childCount) {
            val hasil = cariTombol(node.getChild(i), nama)
            if (hasil != null) return hasil
        }
        return null
    }

    private fun gagal(sebab: String) {
        WaListener.catat("Kirim otomatis gagal: $sebab — kirim manual")
        menungguKirim = false
        sudahDicoba = false
    }

    override fun onInterrupt() {}

    companion object {
        private const val PAKET_WA = "com.whatsapp"
        private const val PAKET_WABIZ = "com.whatsapp.w4b"

        @Volatile
        var AKTIF = false

        @Volatile
        var menungguKirim = false
    }
}
