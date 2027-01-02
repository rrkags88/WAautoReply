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
