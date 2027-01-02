package com.example.waautoreply

import android.Manifest
import android.app.Activity
import android.content.ComponentName
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import android.provider.ContactsContract
import android.provider.Settings
import android.view.View
import android.widget.Button
import android.widget.CheckBox
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.TextView

class MainActivity : Activity() {

    private lateinit var statusIzin: TextView
    private lateinit var statusAkses: TextView
    private lateinit var statusLog: TextView
    private lateinit var kotakJeda: EditText
    private lateinit var kotakPesan: EditText
    private lateinit var kotakOtomatis: CheckBox
    private lateinit var kotakJedaManual: CheckBox
    private lateinit var kotakJadwal: CheckBox
    private lateinit var kotakMulai: EditText
    private lateinit var kotakSelesai: EditText
    private lateinit var daftarKontak: LinearLayout
    private lateinit var keteranganKontak: TextView
    private lateinit var teksBerjalan: TextView
    private lateinit var daftarChatMasuk: LinearLayout

    // Daftar kontak hanya tampil setelah Scan, dan disembunyikan lagi
    // setelah Simpan
    private var daftarTampil = false

    // Menyimpan centang yang sedang diubah supaya tidak hilang
    // saat daftar dibangun ulang
    private val stateKotak = HashMap<String, Boolean>()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_main)

        teksBerjalan = findViewById(R.id.teksBerjalan)

        // Teks berjalan: mulai dari awal, lalu ulang terus dari awal lagi
        teksBerjalan.post { mulaiBerjalan() }

        statusIzin = findViewById(R.id.statusIzin)
        statusAkses = findViewById(R.id.statusAkses)
        statusLog = findViewById(R.id.statusLog)
        kotakJeda = findViewById(R.id.kotakJeda)
        kotakPesan = findViewById(R.id.kotakPesan)
        kotakOtomatis = findViewById(R.id.kotakOtomatis)
        kotakJedaManual = findViewById(R.id.kotakJedaManual)
        kotakJadwal = findViewById(R.id.kotakJadwal)
        kotakMulai = findViewById(R.id.kotakMulai)
        kotakSelesai = findViewById(R.id.kotakSelesai)
        daftarKontak = findViewById(R.id.daftarKontak)
        keteranganKontak = findViewById(R.id.keteranganKontak)
        daftarChatMasuk = findViewById(R.id.daftarChatMasuk)

        kotakJeda.setText(Prefs.jedaMenit(this).toString())
        kotakPesan.setText(Prefs.pesan(this))
        kotakOtomatis.isChecked = Prefs.kirimOtomatis(this)
        kotakJedaManual.isChecked = Prefs.jedaManual(this)
        kotakJadwal.isChecked = Prefs.jadwalAktif(this)
        kotakMulai.setText(Prefs.jamMulai(this).toString())
        kotakSelesai.setText(Prefs.jamSelesai(this).toString())

        findViewById<Button>(R.id.tombolIzin).setOnClickListener { bukaIzin() }
        findViewById<Button>(R.id.tombolAkses).setOnClickListener { bukaAkses() }
        findViewById<Button>(R.id.tombolSimpan).setOnClickListener { simpan() }
        findViewById<Button>(R.id.tombolScanKontak).setOnClickListener { scanKontak() }
        findViewById<Button>(R.id.tombolTandasChat).setOnClickListener {
            WaListener.tandasChatMasuk()
            perbaruiDaftarChatMasuk()
            statusLog.text = "Daftar chat masuk dikosongkan"
        }

        mintaIzinNotifikasi()
    }

    override fun onResume() {
        super.onResume()
        perbaruiStatus()
        // Jangan bangun ulang daftar saat tampil — nanti centang
        // yang belum disimpan hilang
        if (!daftarTampil) perbaruiDaftarKontak()
        perbaruiDaftarChatMasuk()
        mulaiBerjalan()
    }

    private fun mulaiBerjalan() {
        teksBerjalan.isSelected = false
            private fun mulaiBerjalan() {
        teksBerjalan.isSelected = false
        teksBerjalan.post { teksBerjalan.isSelected = true }
    }

    private fun mintaIzinNotifikasi() {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) return
        if (checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS)
            == PackageManager.PERMISSION_GRANTED) return
        requestPermissions(arrayOf(Manifest.permission.POST_NOTIFICATIONS), 1)
    }

    override fun onRequestPermissionsResult(
        requestCode: Int,
        permissions: Array<out String>,
        grantResults: IntArray
    ) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults)
        if (requestCode == 2) {
            if (grantResults.isNotEmpty() &&
                grantResults[0] == PackageManager.PERMISSION_GRANTED) {
                scanKontak()
            } else {
                statusLog.text = "Izin baca kontak ditolak"
            }
        }
    }

    private fun scanKontak() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M &&
            checkSelfPermission(Manifest.permission.READ_CONTACTS)
            != PackageManager.PERMISSION_GRANTED
        ) {
            requestPermissions(arrayOf(Manifest.permission.READ_CONTACTS), 2)
            return
        }

        val nama = HashSet<String>()
        try {
            contentResolver.query(
                ContactsContract.Contacts.CONTENT_URI,
                arrayOf(ContactsContract.Contacts.DISPLAY_NAME),
                null, null, null
            )?.use { k ->
                val indeks = k.getColumnIndexOrThrow(ContactsContract.Contacts.DISPLAY_NAME)
                while (k.moveToNext()) {
                    val n = k.getString(indeks)?.trim() ?: continue
                    if (n.isNotEmpty()) nama.add(n)
                }
            }
        } catch (_: Exception) {
            statusLog.text = "Gagal membaca kontak"
            return
        }

        for (n in nama) Prefs.kenalKontak(this, n)
        WaListener.catat("Scan kontak: ${nama.size} nama dimuat")
        daftarTampil = true
        perbaruiDaftarKontak()
        statusLog.text = "Scan selesai · ${nama.size} kontak masuk daftar"
    }

    private fun bukaIzin() {
        startActivity(Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS))
    }

    private fun bukaAkses() {
        startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS))
    }

    private fun simpan() {
        val jeda = kotakJeda.text.toString().toIntOrNull() ?: 5
        Prefs.simpan(
            this,
            jeda,
            kotakPesan.text.toString().trim(),
            kotakOtomatis.isChecked,
            kotakJedaManual.isChecked
        )

        // Jadwal jam aktif — jam 0..23
        val mulai = kotakMulai.text.toString().toIntOrNull()?.coerceIn(0, 23) ?: 8
        val selesai = kotakSelesai.text.toString().toIntOrNull()?.coerceIn(0, 23) ?: 22
        Prefs.simpanJadwal(this, kotakJadwal.isChecked, mulai, selesai)

        var ringkas = "Tersimpan · jeda $jeda menit"

        // Hanya perbarui daftar nonaktif kalau daftar sedang tampil.
        // Kalau tidak, daftar kosong dan pengaturan lama terhapus.
        if (daftarTampil) {
            val nonaktif = HashSet<String>()
            for (i in 0 until daftarKontak.childCount) {
                val kotak = daftarKontak.getChildAt(i) as? CheckBox ?: continue
                if (!kotak.isChecked) nonaktif.add(kotak.text.toString())
            }
            Prefs.simpanKontakNonaktif(this, nonaktif)
            ringkas += " · ${nonaktif.size} kontak nonaktif"
        }

        if (kotakJadwal.isChecked) ringkas += " · jam $mulai–$selesai"

        // Sembunyikan daftar setelah disimpan
        daftarTampil = false
        stateKotak.clear()
        perbaruiDaftarKontak()

        perbaruiStatus()
        statusLog.text = ringkas
    }

    private fun perbaruiDaftarKontak() {
        if (!daftarTampil) {
            daftarKontak.removeAllViews()
            daftarKontak.visibility = View.GONE
            keteranganKontak.visibility = View.GONE
            return
        }

        daftarKontak.visibility = View.VISIBLE

        // Simpan dulu centang yang sedang diubah
        for (i in 0 until daftarKontak.childCount) {
            val kotak = daftarKontak.getChildAt(i) as? CheckBox ?: continue
            stateKotak[kotak.text.toString()] = kotak.isChecked
        }

        daftarKontak.removeAllViews()
        val namaList = Prefs.daftarKontak(this)
        WaListener.catat("Daftar kontak: ${namaList.size} nama · tampil=$daftarTampil")
        if (namaList.isEmpty()) {
            keteranganKontak.visibility = View.VISIBLE
            keteranganKontak.text =
                "Belum ada kontak. Tekan Scan Kontak HP, atau tunggu " +
                    "notifikasi WhatsApp masuk."
            return
        }
        keteranganKontak.visibility = View.GONE

        val nonaktif = Prefs.kontakNonaktif(this)
        for (nama in namaList) {
            val kotak = CheckBox(this)
            kotak.text = nama
            // Pakai centang terakhir yang diubah; kalau belum,
            // pakai pengaturan tersimpan
            kotak.isChecked = stateKotak[nama] ?: !nonaktif.contains(nama)
            daftarKontak.addView(kotak)
        }
    }

    // Daftar chat masuk — tap satu baris untuk buka chat pengirim
    private fun perbaruiDaftarChatMasuk() {
        daftarChatMasuk.removeAllViews()
        val chatList = WaListener.bacaChatMasuk()
        for (chat in chatList) {
            val baris = TextView(this)
            baris.text = "${chat.waktu} · ${chat.nama}\n${chat.teks}"
            baris.textSize = 13f
            baris.setPadding(0, 12, 0, 12)
            baris.setOnClickListener {
                val pi = chat.intentB64?.let { WaListener.bukaIntent(it) }
                if (pi != null) {
                    pi.send(this, 0, null)
                } else {
                    statusLog.text = "Chat ${chat.nama} sudah tidak bisa dibuka (notifikasi lama)"
                }
            }
            daftarChatMasuk.addView(baris)
        }
    }

    private fun perbaruiStatus() {
        statusIzin.text =
            if (izinListenerAktif()) "Izin notifikasi: aktif ✓" else "Izin notifikasi: belum aktif"

        statusAkses.text =
            if (KirimService.AKTIF) "Layanan akses: aktif ✓" else "Layanan akses: belum aktif"

        val log = WaListener.LOGS
        statusLog.text = if (log.isEmpty()) "Belum ada aktivitas." else log.joinToString("\n")
    }

    private fun izinListenerAktif(): Boolean {
        val daftar = Settings.Secure.getString(
            contentResolver, "enabled_notification_listeners"
        ) ?: return false
        val nama = "$packageName/${ComponentName(this, WaListener::class.java).className}"
        return daftar.contains(nama) || daftar.contains(packageName)
    }
}
