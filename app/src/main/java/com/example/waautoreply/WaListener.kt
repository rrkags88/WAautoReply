package com.example.waautoreply

import android.app.Notification
import android.app.PendingIntent
import android.content.Intent
import android.os.Handler
import android.os.Looper
import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale
import java.util.concurrent.atomic.AtomicInteger

data class ChatMasuk(
    val waktu: String,
    val nama: String,
    val teks: String,
    val intentB64: String?
)

class WaListener : NotificationListenerService() {

    private val utama = Handler(Looper.getMainLooper())
    private val antrian = ArrayList<PesanAntre>()

    private val pengecek = object : Runnable {
        override fun run() {
            periksaJatuhTempo()
            utama.postDelayed(this, 15000)
        }
    }

    override fun onListenerConnected() {
        super.onListenerConnected()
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

        simpanChatMasuk(nama, teks, notif.contentIntent)

        if (notif.flags and Notification.FLAG_GROUP_SUMMARY != 0) {
            catat("Rangkuman grup $nama — dilewati")
            return
        }
        if (nama.contains("Grup") || nama.contains("group")) {
            catat("Grup $nama — dilewati")
            return
        }

        Prefs.kenalKontak(applicationContext, nama)
        if (Prefs.kontakNonaktif(applicationContext).contains(nama)) {
            catat("$nama nonaktif — dilewati")
            return
        }
        if (Prefs.jadwalAktif(applicationContext) && !dalamJamAktif()) {
            catat("Di luar jam aktif — $nama dilewati")
            return
        }
        if (antrian.any { it.sbnKey == sbn.key }) return

        antrian.add(PesanAntre(sbn.key, nama, teks, notif.contentIntent, System.currentTimeMillis()))
        catat("Pesan dari $nama masuk antrean")
    }

    override fun onNotificationRemoved(sbn: StatusBarNotification?) {
        if (sbn == null) return
        antrian.removeAll { it.sbnKey == sbn.key }
    }

    private fun dalamJamAktif(): Boolean {
        val jam = Calendar.getInstance().get(Calendar.HOUR_OF_DAY)
        val mulai = Prefs.jamMulai(applicationContext)
        val selesai = Prefs.jamSelesai(applicationContext)
        return if (mulai <= selesai) jam in mulai until selesai else jam >= mulai || jam < selesai
    }

    private fun periksaJatuhTempo() {
        val sekarang = System.currentTimeMillis()
        val batas = Prefs.jedaMenit(applicationContext) * 60_000L
        val siap = antrian.filter { sekarang - it.masukPada >= batas }
        if (siap.isEmpty())
