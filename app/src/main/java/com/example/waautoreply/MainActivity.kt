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

    private lateinit var halamanIzin: LinearLayout
    private lateinit var halamanUtama: View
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
    private lateinit var daftarChatMasuk: LinearLayout

    private var daftarTampil = false
    private val stateKotak = HashMap<String, Boolean>()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_main)

        halamanIzin = findViewById(R.id.halamanIzin)
        halamanUtama = findViewById(R.id.halamanUtama)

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

        findViewById<Button>(R.id.tombolIzin).setOnClickListener {
            startActivity(Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS))
        }
        findViewById<Button>(R.id.tombolAkses).setOnClickListener {
            startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS))
        }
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
        perbaruiHalaman()
        perbaruiStatus()
        if (!daftarTampil) perbaruiDaftarKontak()
        perbaruiDaftarChatMasuk()
    }

    private fun perbaruiHalaman() {
        if (izinListenerAktif() && KirimService.AKTIF) {
            halamanIzin.visibility = View.GONE
            halamanUtama.visibility = View.VISIBLE
            perbaruiDaftarKontak()
        } else {
            halamanIzin.visibility = View.VISIBLE
            halamanUtama.visibility = View.GONE
        }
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
            if (grantResults.isNotEmpty() && grantResults[0] == PackageManager.PERMISSION_GRANTED) {
                scanKontak()
            } else {
                statusLog.text = "Izin baca kontak ditolak"
            }
        }
    }

    private fun scanKontak() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M &&
            checkSelfPermission(Manifest.permission.READ_CONTACTS) != PackageManager.PERMISSION_GRANTED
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

    private fun simpan() {
        val jeda = kotakJeda.text.toString().toIntOrNull() ?: 5
        Prefs.simpan(this, jeda, kotakPesan.text.toString().trim(), kotakOtomatis.isChecked, kotakJedaManual.isChecked)

        val mulai = kotakMulai.text.toString().toIntOrNull()?.coerceIn(0, 23) ?: 8
        val selesai = kotakSelesai.text.toString().toIntOrNull()?.coerceIn(0, 23) ?: 22
        Prefs.simpanJadwal(this, kotakJadwal.isChecked, mulai, selesai)

        var ringkas = "Tersimpan · jeda $jeda menit"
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
        for (i in 0 until daftarKontak.childCount) {
            val kotak = daftarKontak.getChildAt(i) as? CheckBox ?: continue
            stateKotak[kotak.text.toString()] = kotak.isChecked
        }
