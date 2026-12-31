package com.example.waautoreply

import android.accessibilityservice.AccessibilityService
import android.os.Bundle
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
            ulangi()
            return
        }

        val arg = Bundle()
        arg.putCharSequence(
            AccessibilityNodeInfo.ACTION_ARGUMENT_SET_TEXT_CHARSEQUENCE,
            Prefs.pesan(applicationContext)
        )

        if (!kotak.performAction(AccessibilityNodeInfo.ACTION_SET_TEXT, arg)) {
            WaListener.catat("Gagal mengisi balasan")
            TARGET = null
            sibuk = false
            percobaan = 0
            return
        }

        utama.postDelayed({ tekanKirim(target) }, 900)
    }

    private fun tekanKirim(target: Pesan) {
        val akar = rootInActiveWindow
        val tombol = akar?.let { cariTombolKirim(it) }
        if (tombol != null && tombol.performAction(AccessibilityNodeInfo.ACTION_CLICK)) {
            WaListener.catat("Terkirim otomatis ke ${target.nama}")
        } else {
            WaListener.catat("Balasan terisi, tombol kirim tidak ketemu")
        }
        TARGET = null
        sibuk = false
        percobaan = 0
    }

    private fun ulangi() {
        if (percobaan >= 5) {
            WaListener.catat("Batal: chat tidak terbuka")
            TARGET = null
            sibuk = false
            percobaan = 0
            return
        }
        percobaan++
        utama.removeCallbacks(pekerja)
        utama.postDelayed(pekerja, 1500)
    }

    private fun cariKotakPesan(akar: AccessibilityNodeInfo): AccessibilityNodeInfo? {
        val tumpukan = ArrayList<AccessibilityNodeInfo>()
        tumpukan.add(akar)
        var cadangan: AccessibilityNodeInfo? = null

        while (tumpukan.isNotEmpty()) {
            val node = tumpukan.removeAt(tumpukan.size - 1)
            if (node.className == "android.widget.EditText" && node.isEditable) {
                val id = node.viewIdResourceName?.lowercase() ?: ""
                val desc = node.contentDescription?.toString()?.lowercase() ?: ""
                val hint = node.hintText?.toString()?.lowercase() ?: ""
                if (id.contains("entry") || id.contains("compose") || id.contains("message") ||
                    desc.contains("pesan") || desc.contains("message") ||
                    hint.contains("pesan") || hint.contains("message")
                ) {
                    return node
                }
                if (cadangan == null) cadangan = node
            }
            for (i in 0 until node.childCount) {
                node.getChild(i)?.let { tumpukan.add(it) }
            }
        }
        return cadangan
    }

    private fun cariTombolKirim(akar: AccessibilityNodeInfo): AccessibilityNodeInfo? {
        val tumpukan = ArrayList<AccessibilityNodeInfo>()
        tumpukan.add(akar)

        while (tumpukan.isNotEmpty()) {
            val node = tumpukan.removeAt(tumpukan.size - 1)
            val id = node.viewIdResourceName?.lowercase() ?: ""
            val desc = node.contentDescription?.toString()?.lowercase() ?: ""
            if (node.isEnabled &&
                (id.endsWith("/send") || desc == "kirim" || desc == "send" ||
                    desc == "send message" || desc == "kirim pesan")
            ) {
                return node
            }
            for (i in 0 until node.childCount) {
                node.getChild(i)?.let { tumpukan.add(it) }
            }
        }
        return null
    }

    override fun onInterrupt() {
        WaListener.catat("Layanan akses terganggu")
    }

    override fun onDestroy() {
        AKTIF = false
        TARGET = null
        utama.removeCallbacks(pekerja)
        super.onDestroy()
    }

    companion object {
        private const val PAKET_WA = "com.whatsapp"
        private const val PAKET_WABIZ = "com.whatsapp.w4b"

        @Volatile
        var AKTIF = false
            private set

        @Volatile
        var TARGET: Pesan? = null
    }
}
