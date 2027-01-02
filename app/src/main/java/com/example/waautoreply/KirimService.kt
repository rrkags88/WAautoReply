package com.example.waautoreply

import android.accessibilityservice.AccessibilityService
import android.app.NotificationChannel
import android.app.NotificationManager
import android.content.Intent
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityNodeInfo
import androidx.core.app.NotificationCompat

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

        // Lacak apakah WhatsApp sedang terbuka di layar
        if (event.eventType == AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED) {
            if (event.packageName == PAKET_WA || event.packageName == PAKET_WABIZ) {
                WA_TERBUKA = true
            } else if (WA_TERBUKA) {
                WA_TERBUKA = false
                olehAplikasi = false
                WaListener.catat("WhatsApp ditutup — balasan tertahan dilanjutkan")
                WaListener.pemicu?.invoke()
            }
        }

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

            val pesanBalas = Prefs.pesan(this)
            val kotak = cariKotakTeks(akar)

            if (kotak != null && pesanBalas.isNotEmpty()) {
                val arg = Bundle()
                arg.putCharSequence(AccessibilityNodeInfo.ACTION_ARGUMENT_SET_TEXT_CHARSEQUENCE, pesanBalas)
                val ok = kotak.performAction(AccessibilityNodeInfo.ACTION_SET_TEXT, arg)
                kotak.recycle()
                if (!ok) {
                    gagal("Gagal menulis pesan ke kotak chat")
                    return
                }
                WaListener.catat("Pesan ditulis, tunggu tombol kirim...")
                handler.postDelayed({ klikTombolKirim() }, 1500)
            } else {
                klikTombolKirim()
            }
        } catch (_: Exception) {
            gagal("Error saat mengirim")
        }
    }

    private fun klikTombolKirim() {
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
                kirimNotifKonfirmasi("Balasan terkirim ✓", "Pesan otomatis sudah dikirim.")
                if (olehAplikasi) {
                    olehAplikasi = false
                    performGlobalAction(GLOBAL_ACTION_HOME)
                }
            } else {
                gagal("Klik tombol kirim gagal")
            }
        } catch (_: Exception) {
            gagal("Error saat mengirim")
        }
    }

    private fun kirimNotifKonfirmasi(judul: String, isi: String) {
        try {
            val nm = getSystemService(NOTIFICATION_SERVICE) as NotificationManager
            val id = "konfirmasi"
            if (nm.getNotificationChannel(id) == null) {
                val ch = NotificationChannel(id, "Konfirmasi balasan", NotificationManager.IMPORTANCE_DEFAULT)
                nm.createNotificationChannel(ch)
            }
            val n = NotificationCompat.Builder(this, id)
                .setSmallIcon(android.R.drawable.ic_dialog_info)
                .setContentTitle(judul)
                .setContentText(isi)
                .setAutoCancel(true)
                .build()
            nm.notify(1, n)
        } catch (_: Exception) {}
    }

    private fun cariKotakTeks(node: AccessibilityNodeInfo?): AccessibilityNodeInfo? {
        if (node == null) return null
        if (node.isEditable || node.className == "android.widget.EditText") return node
        for (i in 0 until node.childCount) {
            val hasil = cariKotakTeks(node.getChild(i))
            if (hasil != null) return hasil
        }
        return null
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
        if (olehAplikasi) {
            olehAplikasi = false
            performGlobalAction(GLOBAL_ACTION_HOME)
        }
    }

    override fun onInterrupt() {}

    companion object {
        private const val PAKET_WA = "com.whatsapp"
        private const val PAKET_WABIZ = "com.whatsapp.w4b"

        @Volatile
        var AKTIF = false

        @Volatile
        var menungguKirim = false

        @Volatile
        var WA_TERBUKA = false

        @Volatile
        var olehAplikasi = false
    }
}
