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
        requestPermissions(arrayOf(Manifest.permission.POST_NOTIFICATION
