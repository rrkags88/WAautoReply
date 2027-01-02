package com.example.waautoreply

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.net.Uri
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

        if (notif.flags and Notification.FLAG_GROUP_SUMMARY != 0) {
            catat("Rangkuman grup $nama — tidak dibalas")
            return
        }

        if (iniGrup(nama, extras)) {
            catat("Grup $nama — tidak dibalas")
            return
        }

        Prefs.kenalKontak(this, nama)

        if (Prefs.dinonaktifkan(this, nama)) {
            catat("$nama dinonaktifkan — tidak dibalas")
            return
        }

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
        catat("Pesan pribadi dari $nama")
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
        if (Aktivitas.jedaManualAktif()) {
            catat("Jeda manual aktif — balasan ${pesan.nama} dilewati")
            return
        }

        val teks = Prefs.pesan(applicationContext)
        val otomatis = Prefs.kirimOtomatis(applicationContext) && KirimService.AKTIF

        if (otomatis) {
            // Jeda 2 menit kalau kamu sedang pakai WhatsApp
            if (Aktivitas.baruBaru(Aktivitas.BATAS_PAKAI_MS)) {
                catat("Kamu sedang pakai WhatsApp — balasan ${pesan.nama} dilewati")
                return
            }
            bangunkanLayar(pesan)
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

    private fun bangunkanLayar(pesan: Pesan) {
        val id = pesan.sbnKey.hashCode()

        val intent = Intent(this, LayarActivity::class.java)
            .addFlags(
                Intent.FLAG_ACTIVITY_NEW_TASK or
                    Intent.FLAG_ACTIVITY_EXCLUDE_FROM_RECENTS or
                    FLAG_SHOW_WHEN_LOCKED or
                    FLAG_TURN_SCREEN_ON or
                    FLAG_ACQUIRE_CAUSES_WAKEUP
            )
            .putExtra("pesan", pesan)

        try {
            startActivity(intent)
            catat("Membangun layar langsung untuk ${pesan.nama}")
        } catch (_: Exception) {
            catat("Gagal bangun layar langsung, pakai notifikasi")
        }

        val minta = PendingIntent.getActivity(
            this, id, intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val n = Notification.Builder(this, "wa_ar")
            .setSmallIcon(android.R.drawable.ic_dialog_email)
            .setContentTitle("WAautoReply")
            .setContentText("Membalas ${pesan.nama}")
            .setPriority(Notification.PRIORITY_HIGH)
            .setCategory(Notification.CATEGORY_CALL)
            .setFullScreenIntent(minta, true)
            .setAutoCancel(true)
            .build()

        getSystemService(NotificationManager::class.java).notify(id, n)

        utama.postDelayed({
            getSystemService(NotificationManager::class.java).cancel(id)
            if (!LayarActivity.SUDAH_JALAN) {
                catat("Layar tidak dibangunkan, coba cara langsung")
                bukaLangsung(pesan)
            }
            LayarActivity.SUDAH_JALAN = false
        }, 10_000)
    }

    private fun bukaLangsung(pesan: Pesan) {
        KirimService.TARGET = pesan
        try {
            pesan.buka?.send(applicationContext, 0, null)
            catat("Membuka chat ${pesan.nama} untuk kirim otomatis")
        } catch (_: Exception) {
            catat("Gagal membuka chat ${pesan.nama}")
            KirimService.TARGET = null
        }
    }

    private fun cariNomor(teks: String): String? {
        val m = Regex("(?:\\+|62|0)[0-9]{9,15}").find(teks) ?: return null
        return m.value.filter { it.isDigit() }
    }

    private fun iniGrup(nama: String, extras: Bundle): Boolean {
        val daftar = extras.getParcelableArray(Notification.EXTRA_MESSAGES) ?: return false
        if (daftar.isEmpty()) return false
        val item = daftar[0] ?: return false
        val namaOrang = try {
            item.javaClass.getMethod("getName").invoke(item)?.toString()?.trim()
        } catch (_: Exception) {
            null
        } ?: return false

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

        // Nilai sama dengan konstanta resmi API 27+ (compileSdk proyek < 27)
        private const val FLAG_SHOW_WHEN_LOCKED = -2147483648
        private const val FLAG_TURN_SCREEN_ON = 0x08000000
        private const val FLAG_ACQUIRE_CAUSES_WAKEUP = 0x10000000

        val LOGS = mutableListOf<String>()

        fun catat(teks: String) {
            val jam = SimpleDateFormat("HH:mm", Locale.US).format(Date())
            Log.d(TAG, teks)
            LOGS.add(0, "$jam · $teks")
            if (LOGS.size > 20) LOGS.removeAt(LOGS.size - 1)
        }
    }
}
