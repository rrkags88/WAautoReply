package com.example.waautoreply

import android.app.Notification
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.Handler
import android.os.Looper
import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification
import java.text.SimpleDateFormat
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

    @Volatile
    private var layarMati = false

    private val penerimaLayar = object : BroadcastReceiver() {
        override fun onReceive(context: Context?, intent: Intent?) {
            when (intent?.action) {
                Intent.ACTION_SCREEN_OFF -> layarMati = true
                Intent.ACTION_SCREEN_ON -> layarMati = false
            }
        }
    }

    private val pengecek = object : Runnable {
        override fun run() {
            periksaJatuhTempo()
            utama.postDelayed(this, 15000)
        }
    }

    override fun onCreate() {
        super.onCreate()
        ctxApp = applicationContext
        val filter = IntentFilter().apply {
            addAction(Intent.ACTION_SCREEN_OFF)
            addAction(Intent.ACTION_SCREEN_ON)
        }
        registerReceiver(penerimaLayar, filter)
    }

    override fun onDestroy() {
        try { unregisterReceiver(penerimaLayar) } catch (_: Exception) {}
        utama.removeCallbacks(pengecek)
        super.onDestroy()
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
            catat("Rangkuman grup $nama — tidak dibalas")
            return
        }
        if (iniGrup(nama)) {
            catat("Grup $nama — tidak dibalas")
            return
        }

        Prefs.kenalKontak(ctxApp, nama)
        if (Prefs.dinonaktifkan(ctxApp, nama)) {
            catat("$nama dinonaktifkan — tidak dibalas")
            return
        }
        if (Prefs.jadwalAktif(ctxApp) && !Prefs.dalamJamAktif(ctxApp)) {
            catat("Di luar jam aktif — pesan $nama tidak dibalas")
            return
