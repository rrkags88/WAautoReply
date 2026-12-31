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
import android.widget.Button
import android.widget.CheckBox
import android.widget.EditText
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

    private fun bukaIzin() {
        startActivity(Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS))
    }

    private fun bukaAkses() {
        startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS))
    }

    private fun simpan() {
        val jeda = kotakJeda.text.toString().toIntOrNull() ?: 5
        Prefs.simpan(this, jeda, kotakPesan.text.toString().trim(), kotakOtomatis.isChecked)
        perbaruiStatus()
        statusLog.text = "Tersimpan · jeda $jeda menit"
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
            tombolBatalJeda.visibility = TextView.VISIBLE
        } else {
            statusJedaManual.text = "Jeda manual: tidak aktif"
            tombolBatalJeda.visibility = TextView.GONE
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
