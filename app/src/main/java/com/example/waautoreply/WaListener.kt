package com.example.waautoreply

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.net.Uri
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.os.Parcel
import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification
import android.util.Base64
import android.util.Log
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

class WaListener : NotificationListenerService() {

    private val utama = Handler(Looper.getMainLooper())
    private val antrian = ArrayList<Pesan>()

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
        getSystemService(NotificationManager::class.java).createNotificationChannel(
            NotificationChannel("wa_ar", "WAautoReply", NotificationManager.IMPORTANCE_DEFAULT)
        )
        val filter = IntentFilter().apply {
            addAction(Intent.ACTION_SCREEN_OFF)
            addAction(Intent.ACTION_SCREEN_ON)
        }
        registerReceiver(penerimaLayar, filter)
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

        // Semua chat masuk dicatat + intent pembuka chat-nya disimpan
        catatChat(nama, teks)
        simpanChatMasuk(nama, teks, notif.contentIntent)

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

        if (Prefs.jadwalAktif(this) && !Prefs.dalamJamAktif(this)) {
            catat("Di luar jam aktif — pesan $nama tidak dibalas")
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
        // Jeda manual = aplikasi diam total
        if (Prefs.jedaManual(applicationContext)) {
            catat("Jeda manual aktif — ${pesan.nama} tidak dibalas")
            return
        }

        // Kirim otomatis mati = tidak membalas sama sekali
        if (!Prefs.kirimOtomatis(applicationContext)) {
            catat("Kirim otomatis mati — ${pesan.nama} tidak dibalas")
            return
        }

        if (!KirimService.AKTIF) {
            catat("Layanan akses belum aktif — balasan ${pesan.nama} ditahan")
            beriTahu("Layanan akses belum aktif", "Aktifkan layanan akses agar bisa membalas ${pesan.nama}")
            return
        }

        // Di luar jam aktif = tidak membalas
        if (Prefs.jadwalAktif(applicationContext) && !Prefs.dalamJamAktif(applicationContext)) {
            catat("Di luar jam aktif — balasan ${pesan.nama} ditahan")
            return
        }

        // Diam selama jeda menit kalau kamu sedang pakai WhatsApp.
        // Dilewati kalau layar mati/terkunci — autochat tetap jalan.
        if (!layarMati) {
            val batasPakai = Prefs.jedaMenit(applicationContext) * 60_000L
            if (Aktivitas.baruBaru(batasPakai)) {
                catat("Kamu pakai WhatsApp < ${Prefs.jedaMenit(applicationContext)} menit lalu — balasan ${pesan.nama} ditahan")
                return
            }
        }

        val teks = Prefs.pesan(applicationContext)
        val nomor = pesan.nomor

        if (nomor != null) {
            KirimService.menungguKirim = true
            val intent = Intent(
                Intent.ACTION_VIEW,
                Uri.parse("https://wa.me/$nomor?text=${Uri.encode(teks)}")
            ).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            startActivity(intent)
            catat("Balasan disiapkan ke ${pesan.nama}")
            beriTahu("Balasan disiapkan", "Chat ${pesan.nama} terbuka. Kirim otomatis mencoba menekan tombol kirim.")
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
        try { unregisterReceiver(penerimaLayar) } catch (_: Exception) {}
        super.onDestroy()
    }

    companion object {
        private const val TAG = "WAautoReply"
        private const val PAKET_WA = "com.whatsapp"
        private const val PAKET_WABIZ = "com.whatsapp.w4b"

        @Volatile
        private var ctxApp: Context? = null

        val LOGS = mutableListOf<String>()

        // Satu chat masuk yang tersimpan
        data class ChatMasuk(
            val waktu: String,
            val nama: String,
            val teks: String,
            val intentB64: String?
        )

        fun catat(teks: String) {
            val jam = SimpleDateFormat("HH:mm", Locale.US).format(Date())
            Log.d(TAG, teks)
            LOGS.add(0, "$jam · $teks")
            if (LOGS.size > 20) LOGS.removeAt(LOGS.size - 1)
            tulis("log_balasan.txt", "$jam · $teks", 300)
        }

        fun catatChat(nama: String, teks: String) {
            val jam = SimpleDateFormat("dd/MM HH:mm", Locale.US).format(Date())
            val isi = teks.replace("\n", " ")
            val pendek = if (isi.length > 120) isi.take(120) + "…" else isi
            tulis("log_chat.txt", "$jam · $nama: $pendek", 500)
        }

        // Simpan chat masuk + intent pembuka chat-nya (base64),
        // supaya bisa dibuka lagi dari aplikasi
        fun simpanChatMasuk(nama: String, teks: String, intent: PendingIntent?) {
            val jam = SimpleDateFormat("dd/MM HH:mm", Locale.US).format(Date())
            val b64 = intent?.let {
                try {
                    val data = Parcel.obtain()
                    it.writeToParcel(data, 0)
                    val bytes = data.marshall()
                    data.recycle()
                    Base64.encodeToString(bytes, Base64.DEFAULT)
                } catch (_: Exception) { null }
            } ?: ""
            val baris = "$jam\u0001$nama\u0001${teks.replace("\n", " ")}\u0001$b64"
            tulis("chat_masuk.txt", baris, 100)
        }

        // Baca daftar chat masuk, terbaru dulu
        fun bacaChatMasuk(): List<ChatMasuk> {
            val hasil = ArrayList<ChatMasuk>()
            try {
                val ctx = ctxApp ?: return hasil
                val baris = ctx.openFileInput("chat_masuk.txt").bufferedReader().readLines()
                for (b in baris.reversed()) {
                    val p = b.split("\u0001")
                    if (p.size < 3) continue
                    hasil.add(
                        ChatMasuk(
                            waktu = p[0],
                            nama = p[1],
                            teks = p[2],
                            intentB64 = p.getOrNull(3)?.takeIf { it.isNotEmpty() }
                        )
                    )
                }
            } catch (_: Exception) {}
            return hasil
        }

        // Hapus daftar chat masuk (setelah semua dibalas)
        fun tandasChatMasuk() {
            try {
                ctxApp?.deleteFile("chat_masuk.txt")
            } catch (_: Exception) {}
        }

        // Buka PendingIntent dari base64 (untuk membuka chat pengirim)
        fun bukaIntent(b64: String): PendingIntent? = try {
            val bytes = Base64.decode(b64, Base64.DEFAULT)
            val data = Parcel.obtain()
            data.unmarshall(bytes, 0, bytes.size)
            data.setDataPosition(0)
            PendingIntent.CREATOR.createFromParcel(data)
        } catch (_: Exception) {
            null
        }

        private fun tulis(namaFile: String, baris: String, batas: Int) {
            try {
                val ctx = ctxApp ?: return
                ctx.openFileOutput(namaFile, Context.MODE_APPEND).use {
                    it.write("$baris\n".toByteArray())
                }
                val semua = ctx.openFileInput(namaFile).bufferedReader().readLines()
                if (semua.size > batas) {
                    ctx.openFileOutput(namaFile, Context.MODE_PRIVATE).use {
                        it.write(semua.takeLast(batas).joinToString("\n").toByteArray())
                    }
                }
            } catch (_: Exception) {}
        }
    }
}
