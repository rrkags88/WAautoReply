package com.example.waautoreply

import android.Manifest
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import android.widget.Button
import android.widget.EditText
import android.widget.TextView
import androidx.appcompat.app.AppCompatActivity
import androidx.core.app.ActivityCompat
import androidx.core.content.ContextCompat

class MainActivity : AppCompatActivity() {

    private lateinit var statusIzin: TextView
    private lateinit var statusLog: TextView
    private lateinit var kotakJeda: EditText
    private lateinit var kotakPesan: EditText

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_main)

        statusIzin = findViewById(R.id.statusIzin)
        statusLog = findViewById(R.id.statusLog)
        kotakJeda = findViewById(R.id.kotakJeda)
        kotakPesan = findViewById(R.id.kotakPesan)

        kotakJeda.setText(Prefs.jedaMenit(this).toString())
        kotakPesan.setText(Prefs.pesan(this))

        findViewById<Button>(R.id.tombolIzin).setOnClickListener { bukaIzin() }
        findViewById<Button>(R.id.tombolSimpan).setOnClickListener { simpan() }

        mintaIzinNotifikasi()
    }

    override fun onResume() {
        super.onResume()
        perbaruiStatus()
    }

    private fun mintaIzinNotifikasi() {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) return
        if (ContextCompat.checkSelfPermission(this, Manifest.permission.POST_NOTIFICATIONS)
            == PackageManager.PERMISSION_GRANTED) return
        ActivityCompat.requestPermissions(this, arrayOf(Manifest.permission.POST_NOTIFICATIONS), 1)
    }

    private fun bukaIzin() {
        startActivity(Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS))
    }

    private fun simpan() {
        val jeda = kotakJeda.text.toString().toIntOrNull() ?: 5
        Prefs.simpan(this, jeda, kotakPesan.text.toString().trim())
        perbaruiStatus()
        statusLog.text = "Tersimpan · jeda $jeda menit"
    }

    private fun perbaruiStatus() {
        val aktif = izinListenerAktif()
        statusIzin.text = if (aktif) "Izin: aktif ✓" else "Izin: belum aktif"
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
