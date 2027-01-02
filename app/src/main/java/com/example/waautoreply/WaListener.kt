package com.example.waautoreply

import android.app.Notification
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.Handler
import android.os.Looper
import android.os.PowerManager
import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale
import java.util.concurrent.atomic.AtomicInteger

data class ChatMasuk(val waktu: String, val nama: String, val teks: String, val intentB64: String?)

class WaListener : NotificationListenerService() {

    private val utama = Handler(Looper.getMainLooper())
    private val antrian = ArrayList<PesanAntre>()
    private val menungguBuka = ArrayList<PesanAntre>()

    @Volatile
    private var layarMati = false

    @Volatile
    private var sedangKirim = false

    private var tahanSejak = 0L
    private var wakeLock: PowerManager.WakeLock? = null
    private var batasBukaRunnable: Runnable? = null

    private val penerimaLayar = object : BroadcastReceiver() {
        override fun onReceive(context: Context?, intent: Intent?) {
            when (intent?.action) {
                Intent.ACTION_SCREEN_OFF -> layarMati = true
                Intent.ACTION_SCREEN_ON -> {
                    layarMati = false
                    utama.postDelayed({ cobaBalasSemua() }, 1000)
                }
                Intent.ACTION_USER_PRESENT -> {
                    // Kamu sudah membuka pola/kunci — lanjut balas
                    if (menungguBuka.isNotEmpty()) {
                        catat("Kamu membuka kunci — melanjutkan balasan")
                        kirimSetelahTerbuka()
                    }
                }
            }
        }
    }

    private val pengecek = object : Runnable {
        override fun run() {
            cobaBalasSemua()
            utama.postDelayed(this, 15000)
        }
    }

    override fun onCreate() {
        super.onCreate()
        val filter = IntentFilter().apply {
            addAction(Intent.ACTION_SCREEN_OFF)
            addAction(Intent.ACTION_SCREEN_ON)
            addAction(Intent.ACTION_USER_PRESENT)
        }
        registerReceiver(penerimaLayar, filter)
        pemicu = { cobaBalasSemua() }
    }

    override fun onDestroy() {
        try { unregisterReceiver(penerimaLayar) } catch (_: Exception) {}
        utama.removeCallbacks(pengecek)
        batasBukaRunnable?.let { utama.removeCallbacks(it) }
        pemicu = null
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
        val ex = notif.extras ?: return
        val nama = ex.getCharSequence(Notification.EXTRA_TITLE)?.toString()?.trim() ?: ""
        val teks = ex.getCharSequence(Notification.EXTRA_TEXT)?.toString()?.trim() ?: ""
        if (nama.isEmpty() || teks.isEmpty()) return

        simpanChatMasuk(nama, teks, notif.contentIntent)

        if (notif.flags and Notification.FLAG_GROUP_SUMMARY != 0) return
        if (nama.contains("Grup")) return

        val ctx = applicationContext
        Prefs.kenalKontak(ctx, nama)
        if (Prefs.kontakNonaktif(ctx).contains(nama)) return
        if (Prefs.jadwalAktif(ctx) && !dalamJam(ctx)) return
        if (antrian.any { it.k == sbn.key }) return

        antrian.add(PesanAntre(sbn.key, nama, teks, notif.contentIntent, System.currentTimeMillis()))
        catat("Pesan dari $nama masuk antrean")
    }

    override fun onNotificationRemoved(sbn: StatusBarNotification?) {
        if (sbn == null) return
        antrian.removeAll { it.k == sbn.key }
    }

    private fun dalamJam(ctx: Context): Boolean {
        val jam = Calendar.getInstance().get(Calendar.HOUR_OF_DAY)
        val a = Prefs.jamMulai(ctx)
        val b = Prefs.jamSelesai(ctx)
        return if (a <= b) jam in a until b else jam >= a || jam < b
    }

    private fun cobaBalasSemua() {
        if (sedangKirim) return

        val batas = Prefs.jedaMenit(applicationContext) * 60000L
        val siap = antrian.filter { System.currentTimeMillis() - it.masuk >= batas }
        if (siap.isEmpty()) {
            tahanSejak = 0
            return
        }

        // Tahan selama WhatsApp terbuka, maksimal 5 menit
        if (KirimService.WA_TERBUKA && !KirimService.olehAplikasi) {
            val sekarang = System.currentTimeMillis()
            if (tahanSejak == 0L) {
                tahanSejak = sekarang
                catat("WhatsApp terbuka — balasan ditahan (maks 5 menit)")
            }
            val sudahLimaMenit = sekarang - tahanSejak >= 5 * 60000L
            if (!sudahLimaMenit) return
            catat("Batas 5 menit habis — balasan tetap dikirim walau WA terbuka")
        }
        tahanSejak = 0

        antrian.removeAll(siap)
        sedangKirim = true
        kirimBerurutan(siap, 0)
    }

    private fun kirimBerurutan(daftar: List<PesanAntre>, indeks: Int) {
        if (indeks >= daftar.size) {
            sedangKirim = false
            return
        }
        balas(daftar[indeks])
        utama.postDelayed({ kirimBerurutan(daftar, indeks + 1) }, 1000)
    }

    @Suppress("DEPRECATION")
    private fun bangunLayar() {
        try {
            val pm = getSystemService(Context.POWER_SERVICE) as PowerManager
            val wl = pm.newWakeLock(
                PowerManager.SCREEN_BRIGHT_WAKE_LOCK or
                    PowerManager.ACQUIRE_CAUSES_WAKEUP or
                    PowerManager.ON_AFTER_RELEASE,
                "WAautoReply:wake"
            )
            wl.acquire(60000)
            wakeLock = wl
            catat("Layar dibangunkan — tunggu kamu membuka kunci")
        } catch (_: Exception) {
            catat("Gagal bangunkan layar")
        }
    }

    private fun kirimSetelahTerbuka() {
        val daftar = ArrayList(menungguBuka)
        menungguBuka.clear()
        lepasWakeLock()
        hapusBatasBuka()
        for (p in daftar) {
            try {
                KirimService.olehAplikasi = true
                KirimService.menungguKirim = true
                p.buka?.send(this, 0, null)
                simpanChatDibalas(p.nama, p.teks, p.buka)
                catat("Membuka chat ${p.nama} untuk membalas")
            } catch (_: Exception) {
                catat("Gagal membalas ${p.nama}")
            }
        }
        sedangKirim = false
    }

    private fun lepasWakeLock() {
        try { wakeLock?.release() } catch (_: Exception) {}
        wakeLock = null
    }

    private fun hapusBatasBuka() {
        batasBukaRunnable?.let { utama.removeCallbacks(it) }
        batasBukaRunnable = null
    }

    private fun balas(p: PesanAntre) {
        val pi = p.buka ?: return
        try {
            if (layarMati) {
                // Layar menyala, lalu TUNGGU kamu membuka pola
                bangunLayar()
                menungguBuka.add(p)
                if (batasBukaRunnable == null) {
                    val batas = Runnable {
                        if (menungguBuka.isNotEmpty()) {
                            catat("Tidak dibuka 60 detik — balasan dibatalkan")
                            menungguBuka.clear()
                            lepasWakeLock()
                            sedangKirim = false
                        }
                        hapusBatasBuka()
                    }
                    batasBukaRunnable = batas
                    utama.postDelayed(batas, 60000)
                }
            } else {
                KirimService.olehAplikasi = true
                KirimService.menungguKirim = true
                pi.send(this, 0, null)
                catat("Membuka chat ${p.nama} untuk membalas")
                simpanChatDibalas(p.nama, p.teks, pi)
            }
        } catch (_: Exception) {
            catat("Gagal membalas ${p.nama}")
        }
    }

    data class PesanAntre(val k: String, val nama: String, val teks: String, val buka: PendingIntent?, val masuk: Long)

    companion object {
        const val PAKET_WA = "com.whatsapp"
        const val PAKET_WABIZ = "com.whatsapp.w4b"
        val LOGS = ArrayList<String>()
        var pemicu: (() -> Unit)? = null
        private val MASUK = ArrayList<ChatMasuk>()
        private val DIBALAS = ArrayList<ChatMasuk>()
        private val LIVE = HashMap<String, PendingIntent>()
        private val noUrut = AtomicInteger(0)
        private val fmt = SimpleDateFormat("HH:mm", Locale.getDefault())

        fun catat(s: String) {
            synchronized(LOGS) {
                LOGS.add(0, "${fmt.format(Date())} $s")
                while (LOGS.size > 50) LOGS.removeAt(LOGS.size - 1)
            }
        }

        private fun simpanKe(list: ArrayList<ChatMasuk>, nama: String, teks: String, pi: PendingIntent?) {
            val kunci = noUrut.incrementAndGet().toString()
            if (pi != null) LIVE[kunci] = pi
            synchronized(list) {
                list.add(0, ChatMasuk(fmt.format(Date()), nama, teks, kunci))
                while (list.size > 30) list.removeAt(list.size - 1)
            }
        }

        fun simpanChatMasuk(nama: String, teks: String, pi: PendingIntent?) = simpanKe(MASUK, nama, teks, pi)
        fun simpanChatDibalas(nama: String, teks: String, pi: PendingIntent?) = simpanKe(DIBALAS, nama, teks, pi)
        fun bacaChatMasuk(): List<ChatMasuk> = synchronized(MASUK) { MASUK.toList() }
        fun bacaChatDibalas(): List<ChatMasuk> = synchronized(DIBALAS) { DIBALAS.toList() }
        fun bukaIntent(kunci: String): PendingIntent? = LIVE[kunci]
    }
}
