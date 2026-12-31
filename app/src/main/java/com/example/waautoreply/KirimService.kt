package com.example.waautoreply

import android.accessibilityservice.AccessibilityService
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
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
        if (event.packageName != PAKET_WA && event.packageName != PAKET_WABIZ) return

        if (event.eventType == AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED && TARGET == null) {
            if (sedangKetik()) {
                Aktivitas.terakhirDipakai = System.currentTimeMillis()
            }
        }

        if (TARGET == null) return
        if (sibuk) return
        if (event.eventType != AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED &&
            event.eventType != AccessibilityEvent.TYPE_WINDOW_CONTENT_CHANGED) return

        utama.removeCallbacks(pekerja)
        utama.postDelayed(pekerja, 1500)
    }

    private fun sedangKetik(): Boolean {
        val akar = rootInActiveWindow ?: return false
        val fokus = akar.findFocus(AccessibilityNodeInfo.FOCUS_INPUT) ?: return false
        return fokus.isEditable && fokus.className == "android.widget.EditText"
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
            WaListener.catat("Kotak pesan tidak ada · anak=${akar.childCount}")
            sibuk = false
            ulangi()
            return
        }

        val teks = Prefs.pesan(applicationContext)
        val arg = Bundle()
        arg.putCharSequence(
            AccessibilityNodeInfo.ACTION_ARGUMENT_SET_TEXT_CHARSEQUENCE, teks
        )

        if (kotak.performAction(AccessibilityNodeInfo.ACTION_SET_TEXT, arg)) {
            utama.postDelayed({ tekanKirim(target) }, 900)
            return
        }

        salin(teks)
        kotak.performAction(AccessibilityNodeInfo.ACTION_FOCUS)
        if (kotak.performAction(AccessibilityNodeInfo.ACTION_PASTE)) {
            WaListener.catat("Balasan diisi lewat tempel")
            utama.postDelayed({ tekanKirim(target) }, 900)
            return
        }

        WaListener.catat(
            "Gagal isi balasan · id=${kotak.viewIdResourceName} " +
                "desc=${kotak.contentDescription} kelas=${kotak.className}"
        )
        TARGET = null
        sibuk = false
        percobaan = 0
    }

    private fun tekanKirim(target: Pesan) {
        val akar = rootInActiveWindow
        val tombol = akar?.let { cariTombolKirim(it) }
        if (tombol != null && tombol.performAction(AccessibilityNodeInfo.ACTION_CLICK)) {
            WaListener.catat("Terkirim otomatis ke ${target.nama}")
        } else {
            WaListener.catat("Tombol kirim tidak ketemu")
        }
        TARGET = null
        sibuk = false
        percobaan = 0
        utama.postDelayed({ tutupAplikasi() }, 1200)
    }

    private fun tutupAplikasi() {
        performGlobalAction(GLOBAL_ACTION_HOME)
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
                (id.endsWith("/send") || id.contains("send_button") ||
                    desc.contains("kirim") || desc.contains("send"))
            ) {
                return node
            }
            for (i in 0 until node.childCount) {
                node.getChild(i)?.let { tumpukan.add(it) }
            }
        }
        return null
    }

    private fun salin(teks: String) {
        val cm = getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
        cm.setPrimaryClip(ClipData.newPlainText("balasan", teks))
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
