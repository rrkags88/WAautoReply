package com.example.waautoreply

import android.Manifest
import android.app.Activity
import android.content.ComponentName
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import android.widget.Button
import android.widget.CheckBox
import android.widget.EditText
import android.widget.TextView

class MainActivity : Activity() {

    private lateinit var statusIzin: TextView
    private lateinit var statusAkses: TextView
    private lateinit var statusLog: TextView
    private lateinit var kotakJeda: EditText
    private lateinit var kotakPesan: EditText
    private lateinit var kotakOtomatis: CheckBox

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_main)

        statusIzin = findViewById(R.id.statusIzin)
        statusAkses = findViewById(R.id.statusAkses)
        statusLog = findViewById(R.id.statusLog)
        kotakJeda = findViewById(R.id.kotakJeda)
        kotakPesan = findViewById(R.id.kotakPesan)
        kotakOtomatis = findViewById(R.id.kotakOtomatis)

        kotakJeda.setText(Prefs.jedaMenit(this).toString())
        kotakPesan.setText(Prefs.pesan(this))
        kotakOtomatis.isChecked = Prefs.kirimOtomatis(this)

        findViewById<Button>(R.id.tombolIzin).setOnClickListener { bukaIzin() }
        findViewById<Button>(R.id.tombolAkses).setOnClickListener { bukaAkses() }
        findViewById<Button>(R.id.tombolSimpan).setOnClickListener { simpan() }

        mintaIzinNotifikasi()
    }

    override fun onResume() {
        super.onResume()
        perbaruiStatus()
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
