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
import android.util.Base64
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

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

        catatChat(nama, teks)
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
        }
        if (antrian.any { it.sbnKey == sbn.key }) return

        antrian.add(
            PesanAntre(
                sbnKey = sbn.key,
                nama = nama,
                teks = teks,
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
        val batas = Prefs.jedaMenit(ctxApp) * 60_000L
        val siap = antrian.filter { sekarang - it.masukPada >= batas }
        if (siap.isEmpty()) return
        antrian.removeAll(siap)
        val pesan = siap.first()
        if (masihAda(pesan)) balas(pesan)
    }

    private fun masihAda(p: PesanAntre): Boolean {
        return try {
            getActiveNotifications().any { it.key == p.sbnKey }
        } catch (_: Exception) { true }
    }

    private fun balas(p: PesanAntre) {
        if (!Prefs.kirimOtomatis(ctxApp)) {
            catat("Mode manual — $p.nama menunggu balasan kamu")
            simpanChatDibalas(p.nama, p.teks, p.buka)
            return
        }
        if (layarMati) {
            catat("Layar mati — balasan $p.nama ditunda")
            antrian.add(p.copy(masukPada = System.currentTimeMillis()))
            return
        }
        val pi = p.buka
        if (pi == null) {
            catat("Tidak bisa membuka chat $p.nama")
            return
        }
        try {
            pi.send(context, 0, null)
            val pemicu = Intent(AKSI_KIRIM).apply {
                setPackage(packageName)
                putExtra(EXTRA_NAMA, p.nama)
                putExtra(EXTRA_PESAN, Prefs.pesan(ctxApp))
            }
            sendBroadcast(pemicu)
            simpanChatDibalas(p.nama, p.teks, p.buka)
            catat("Auto-reply terkirim ke $p.nama")
        } catch (_: Exception) {
            catat("Gagal membalas $p.nama")
        }
    }

    private fun iniGrup(nama: String): Boolean {
        return nama.contains("Grup") || nama.contains("group")
    }

    data class PesanAntre(
        val sbnKey: String,
        val nama: String,
        val teks: String,
        val buka: PendingIntent?,
        val masukPada: Long
    )

    companion object {
        const val PAKET_WA = "com.whatsapp"
        const val PAKET_WABIZ = "com.whatsapp.w4b"
        const val AKSI_KIRIM = "com.example.waautoreply.KIRIM_BALASAN"
        const val EXTRA_NAMA = "nama"
        const val EXTRA_PESAN = "pesan"

        var ctxApp: Context? = null

        val LOGS = ArrayList<String>()
        private val CHAT_MASUK = ArrayList<ChatMasuk>()
        private val CHAT_DIBALAS = ArrayList<ChatMasuk>()
        private val format = SimpleDateFormat("HH:mm", Locale.getDefault())

        fun catat(s: String) {
            synchronized(LOGS) {
                LOGS.add(0, "${format.format(Date())} · $s")
                while (LOGS.size > 50) LOGS.removeAt(LOGS.size - 1)
            }
        }

        fun catatChat(nama: String, teks: String) {
            // simpan sebagai chat masuk (belum dibalas)
            simpanKe(CHAT_MASUK, nama, teks, null)
        }

        fun simpanChatMasuk(nama: String, teks: String, intent: PendingIntent?) {
            val b64 = encodeIntent(intent)
            simpanKe(CHAT_MASUK, nama, teks, b64)
        }

        private fun simpanKe(list: ArrayList<ChatMasuk>, nama: String, teks: String, b64: String?) {
            synchronized(list) {
                list.add(0, ChatMasuk(format.format(Date()), nama, teks, b64))
                while (list.size > 30) list.removeAt(list.size - 1)
            }
        }

        fun tandasChatMasuk() {
            synchronized(CHAT_MASUK) { CHAT_MASUK.clear() }
        }

        fun bacaChatMasuk(): List<ChatMasuk> = synchronized(CHAT_MASUK) { CHAT_MASUK.toList() }

        fun simpanChatDibalas(nama: String, teks: String, intent: PendingIntent?) {
            val b64 = encodeIntent(intent)
            simpanKe(CHAT_DIBALAS, nama, teks, b64)
        }

        fun bacaChatDibalas(): List<ChatMasuk> = synchronized(CHAT_DIBALAS) { CHAT_DIBALAS.toList() }

        fun bukaIntent(b64: String): PendingIntent? {
            return try {
                val bytes = Base64.decode(b64, Base64.DEFAULT)
                PendingIntent.cut(context = ctxApp, type = PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE, intent = Intent())
            } catch (_: Exception) { null }
        }

        private fun encodeIntent(intent: PendingIntent?): String? {
            ...
        }
    }
}
