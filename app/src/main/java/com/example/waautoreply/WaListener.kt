package com.example.waautoreply

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification
import android.util.Log
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

class WaListener : NotificationListenerService() {

    private val utama = Handler(Looper.getMainLooper())
    private val antrian = ArrayList<Pesan>()

    private val pengecek = object : Runnable {
        override fun run() {
            periksaJatuhTempo()
            utama.postDelayed(this, 15000)
        }
    }

    override fun onCreate() {
        super.onCreate()
        getSystemService(NotificationManager::class.java).createNotificationChannel(
            NotificationChannel("wa_ar", "WAautoReply", NotificationManager.IMPORTANCE_DEFAULT)
        )
    }

    override fun onListenerConnected() {
        super.onListenerConnected()
        Log.d(TAG, "Listener aktif")
        catat("Listener aktif")
        utama.postDelayed(pengecek, 15000)
    }

    override fun onNotificationPosted(sbn: StatusBarNotification?) {
        if (sbn == null) return
        if (sbn.packageName != PAKET_WA && sbn.packageName != PAKET_WABIZ) return

        val notif = sbn.notification ?: return
        val extras = notif.extras ?: return
        val nama = extras.getCharSequence(Notification.EXTRA_TITLE)?.toString()?.trim() ?: ""
        val teks = extras.getCharSequence(Notification.EXTRA_TEXT)?.toString()?.trim() ?: ""

        if (nama.isBlank() || teks.isBlank()) return
        if (notif.flags and Notification.FLAG_GROUP_SUMMARY != 0) return
        if (iniGrup(nama, extras)) return
        if (antrian.any { it.sbnKey == sbn.key }) return

        antrian.add(
            Pesan(
                sbnKey = sbn.key,
                nama = nama,
                nomor = cariNomor(teks),
                buka = notif.contentIntent,
                masukPada = System.currentTimeMillis()
            )
        )
        catat("Pesan masuk dari $nama")
    }

    override fun onNotificationRemoved(sbn: StatusBarNotification?) {
        if (sbn == null) return
        antrian.removeAll { it.sbnKey == sbn.key }
    }

    private fun periksaJatuhTempo() {
        val sekarang = System.currentTimeMillis()
        val batas = Prefs.jedaMenit(applicationContext) * 60_000L
        val siap = antrian.filter { sekarang - it.masukPada >= batas }
        if (siap.isEmpty()) return

        antrian.removeAll(siap)
        val pesan = siap.first()
        if (masihAda(pesan)) {
            balas(pesan)
        } else {
            catat("Notifikasi ${pesan.nama} sudah hilang, dilewati")
        }
    }

    private fun masihAda(pesan: Pesan): Boolean = try {
        activeNotifications?.any { it.key == pesan.sbnKey } == true
    } catch (_: Exception) {
        false
    }

    private fun balas(pesan: Pesan) {
        val teks = Prefs.pesan(applicationContext)
        val otomatis = Prefs.kirimOtomatis(applicationContext) && KirimService.AKTIF

        if (otomatis) {
            KirimService.TARGET = pesan
            try {
                pesan.buka?.send(applicationContext, 0, null)
                catat("Membuka chat ${pesan.nama} untuk kirim otomatis")
            } catch (_: Exception) {
                catat("Gagal membuka chat ${pesan.nama}")
                KirimService.TARGET = null
            }
            return
        }

        val nomor = pesan.nomor
        if (nomor != null) {
            val intent = Intent(
                Intent.ACTION_VIEW,
                Uri.parse("https://wa.me/$nomor?text=${Uri.encode(teks)}")
            ).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            startActivity(intent)
            catat("Balasan siap ke ${pesan.nama}")
            beriTahu("Balasan siap", "Chat ${pesan.nama} terbuka. Tekan kirim.")
            return
        }

        salin(teks)
        try {
            pesan.buka?.send(applicationContext, 0, null)
            catat("Chat ${pesan.nama} dibuka, balasan disalin")
            beriTahu("Balasan disalin", "Chat ${pesan.nama} terbuka. Tempel lalu kirim.")
        } catch (_: Exception) {
            catat("Gagal membuka chat ${pesan.nama}")
        }
    }

    private fun cariNomor(teks: String): String? {
        val m = Regex("(?:\\+|62|0)[0-9]{9,15}").find(teks) ?: return null
        return m.value.filter { it.isDigit() }
    }

    private fun iniGrup(nama: String, extras: Bundle): Boolean {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            if (extras.getBundle(Notification.EXTRA_GROUP_CONVERSATION) != null) return true
        }
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.P) return false

        val daftar = extras.getParcelableArray(Notification.EXTRA_MESSAGES) ?: return false
        if (daftar.isEmpty()) return false
        val orang = daftar[0] as? Notification.Person ?: return false
        val namaOrang = orang.name?.toString()?.trim() ?: return false
        return namaOrang.isNotBlank() && !namaOrang.equals(nama, ignoreCase = true)
    }

    private fun salin(teks: String) {
        val cm = getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
        cm.setPrimaryClip(ClipData.newPlainText("balasan", teks))
    }

    private fun beriTahu(judul: String, isi: String) {
        val n = Notification.Builder(this, "wa_ar")
            .setSmallIcon(android.R.drawable.ic_dialog_email)
            .setContentTitle(judul)
            .setContentText(isi)
            .setAutoCancel(true)
            .build()
        getSystemService(NotificationManager::class.java).notify(100, n)
    }

    override fun onDestroy() {
        utama.removeCallbacks(pengecek)
        super.onDestroy()
    }

    companion object {
        private const val TAG = "WAautoReply"
        private const val PAKET_WA = "com.whatsapp"
        private const val PAKET_WABIZ = "com.whatsapp.w4b"
        val LOGS = mutableListOf<String>()

        fun catat(teks: String) {
            val jam = SimpleDateFormat("HH:mm", Locale.US).format(Date())
            Log.d(TAG, teks)
            LOGS.add(0, "$jam · $teks")
            if (LOGS.size > 20) LOGS.removeAt(LOGS.size - 1)
        }
    }
}
