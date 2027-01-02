package com.example.waautoreply

import android.Manifest
import android.app.Activity
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Color
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.PowerManager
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
        findViewById<Button>(R.id.tombolDibalas).setOnClickListener { tampilkanChatDibalas() }

        mintaIzinNotifikasi()
        mintaIzinTambahan()
    }

    override fun onResume() {
        super.onResume()
        perbaruiHalaman()
        perbaruiStatus()
        if (!daftarTampil) perbaruiDaftarKontak()
        perbaruiDaftarChatDibalas()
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

    private fun mintaIzinTambahan() {
        // 1. Bebas optimasi baterai
        val pm = getSystemService(Context.POWER_SERVICE) as PowerManager
        if (!pm.isIgnoringBatteryOptimizations(packageName)) {
            startActivity(Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS).apply {
                data = Uri.parse("package:$packageName")
            })
        }
        // 2. Tampil di atas aplikasi lain
        if (!Settings.canDrawOverlays(this)) {
            startActivity(Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION).apply {
                data = Uri.parse("package:$packageName")
            })
        }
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

        daftarKontak.removeAllViews()
        val namaList = Prefs.daftarKontak(this)
        if (namaList.isEmpty()) {
            keteranganKontak.visibility = View.VISIBLE
            keteranganKontak.text = "Belum ada kontak. Tekan Scan Kontak HP, atau tunggu notifikasi WhatsApp masuk."
            return
        }
        keteranganKontak.visibility = View.GONE

        val nonaktif = Prefs.kontakNonaktif(this)
        for (nama in namaList) {
            val kotak = CheckBox(this)
            kotak.text = nama
            kotak.setTextColor(Color.parseColor("#E2E8F0"))
            kotak.buttonTintList = android.content.res.ColorStateList.valueOf(Color.parseColor("#22C55E"))
            kotak.isChecked = stateKotak[nama] ?: !nonaktif.contains(nama)
            daftarKontak.addView(kotak)
        }
    }

    private fun tampilkanChatDibalas() {
        perbaruiDaftarChatDibalas()
        statusLog.text = "Menampilkan chat yang sudah dibalas auto-reply"
    }

    private fun perbaruiDaftarChatDibalas() {
        daftarChatMasuk.removeAllViews()
        val daftar = WaListener.bacaChatDibalas()
        if (daftar.isEmpty()) {
            val kosong = TextView(this)
            kosong.text = "Belum ada chat yang dibalas auto-reply"
            kosong.textSize = 13f
            kosong.setTextColor(Color.parseColor("#94A3B8"))
            daftarChatMasuk.addView(kosong)
            return
        }
        for (chat in daftar) {
            val baris = TextView(this)
            baris.text = "${chat.waktu} · ${chat.nama}\n${chat.teks}"
            baris.textSize = 13f
            baris.setTextColor(Color.parseColor("#E2E8F0"))
            baris.setPadding(0, 12, 0, 12)
            baris.setOnClickListener {
                val kunci = chat.intentB64
                val pi = if (kunci != null) WaListener.bukaIntent(kunci) else null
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
        statusIzin.text = if (izinListenerAktif()) "Izin notifikasi: aktif ✓" else "Izin notifikasi: belum aktif"
        statusAkses.text = if (KirimService.AKTIF) "Layanan akses: aktif ✓" else "Layanan akses: belum aktif"
        val log = WaListener.LOGS
        statusLog.text = if (log.isEmpty()) "Belum ada aktivitas." else log.joinToString("\n")
    }

    private fun izinListenerAktif(): Boolean {
        val daftar = Settings.Secure.getString(contentResolver, "enabled_notification_listeners") ?: return false
        val nama = "$packageName/${ComponentName(this, WaListener::class.java).className}"
        return daftar.contains(nama) || daftar.contains(packageName)
    }
}
