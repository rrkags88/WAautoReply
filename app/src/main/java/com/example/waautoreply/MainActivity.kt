package com.example.waautoreply

import android.Manifest
import android.app.Activity
import android.content.ComponentName
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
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
    private lateinit var statusJedaManual: TextView
    private lateinit var kotakJeda: EditText
    private lateinit var kotakPesan: EditText
    private lateinit var kotakOtomatis: CheckBox
    private lateinit var kotakJedaManual: EditText
    private lateinit var tombolBatalJeda: Button
    private lateinit var daftarKontak: LinearLayout
    private lateinit var keteranganKontak: TextView

    // Daftar kontak hanya tampil setelah Scan, dan disembunyikan lagi
    // setelah Simpan
    private var daftarTampil = false

    private val utama = Handler(Looper.getMainLooper())

    private val penghitung = object : Runnable {
        override fun run() {
            perbaruiJedaManual()
            utama.postDelayed(this, 1000)
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_main)

        statusIzin = findViewById(R.id.statusIzin)
        statusAkses = findViewById(R.id.statusAkses)
        statusLog = findViewById(R.id.statusLog)
        statusJedaManual = findViewById(R.id.statusJedaManual)
        kotakJeda = findViewById(R.id.kotakJeda)
        kotakPesan = findViewById(R.id.kotakPesan)
        kotakOtomatis = findViewById(R.id.kotakOtomatis)
        kotakJedaManual = findViewById(R.id.kotakJedaManual)
        tombolBatalJeda = findViewById(R.id.tombolBatalJeda)
        daftarKontak = findViewById(R.id.daftarKontak)
        keteranganKontak = findViewById(R.id.keteranganKontak)

        kotakJeda.setText(Prefs.jedaMenit(this).toString())
        kotakPesan.setText(Prefs.pesan(this))
        kotakOtomatis.isChecked = Prefs.kirimOtomatis(this)

        findViewById<Button>(R.id.tombolIzin).setOnClickListener { bukaIzin() }
        findViewById<Button>(R.id.tombolAkses).setOnClickListener { bukaAkses() }
        findViewById<Button>(R.id.tombolSimpan).setOnClickListener { simpan() }
        findViewById<Button>(R.id.tombolJedaManual).setOnClickListener { mulaiJeda() }
        findViewById<Button>(R.id.tombolScanKontak).setOnClickListener { scanKontak() }
        tombolBatalJeda.setOnClickListener { batalJeda() }

        mintaIzinNotifikasi()
    }

    override fun onResume() {
        super.onResume()
        perbaruiStatus()
        perbaruiDaftarKontak()
        utama.post(penghitung)
    }

    override fun onPause() {
        utama.removeCallbacks(penghitung)
        super.onPause()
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
        Prefs.simpan(this, jeda, kotakPesan.text.toString().trim(), kotakOtomatis.isChecked)

        val nonaktif = HashSet<String>()
        for (i in 0 until daftarKontak.childCount) {
            val kotak = daftarKontak.getChildAt(i) as? CheckBox ?: continue
            if (!kotak.isChecked) nonaktif.add(kotak.text.toString())
        }
        Prefs.simpanKontakNonaktif(this, nonaktif)

        // Sembunyikan daftar setelah disimpan
        daftarTampil = false
        perbaruiDaftarKontak()

        perbaruiStatus()
        statusLog.text = "Tersimpan · jeda $jeda menit · ${nonaktif.size} kontak nonaktif"
    }

    private fun perbaruiDaftarKontak() {
        if (!daftarTampil) {
            daftarKontak.removeAllViews()
            daftarKontak.visibility = View.GONE
            keteranganKontak.visibility = View.GONE
            return
        }

        daftarKontak.removeAllViews()
        val namaList = Prefs.daftarKontak(this)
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
            kotak.isChecked = !nonaktif.contains(nama)
            daftarKontak.addView(kotak)
        }
    }

    private fun mulaiJeda() {
        val menit = kotakJedaManual.text.toString().toIntOrNull()
        if (menit == null || menit < 1) {
            statusJedaManual.text = "Isi menit yang benar, minimal 1"
            return
        }
        Aktivitas.mulaiJedaManual(menit)
        WaListener.catat("Jeda manual $menit menit dimulai")
        perbaruiJedaManual()
    }

    private fun batalJeda() {
        Aktivitas.batalJedaManual()
        WaListener.catat("Jeda manual dibatalkan")
        perbaruiJedaManual()
    }

    private fun perbaruiJedaManual() {
        if (Aktivitas.jedaManualAktif()) {
            val sisaMs = Aktivitas.jedaManualSampai - System.currentTimeMillis()
            val sisaMenit = sisaMs / 60_000
            val sisaDetik = (sisaMs % 60_000) / 1000
            statusJedaManual.text = "Jeda manual: aktif · sisa $sisaMenit m $sisaDetik d"
            tombolBatalJeda.visibility = View.VISIBLE
        } else {
            statusJedaManual.text = "Jeda manual: tidak aktif"
            tombolBatalJeda.visibility = View.GONE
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
