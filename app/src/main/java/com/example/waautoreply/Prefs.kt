package com.example.waautoreply

import android.content.Context

object Prefs {

    private const val NAMA_FILE = "pengaturan"
    private const val KUNCI_JEDA = "jeda_menit"
    private const val KUNCI_PESAN = "isi_pesan"
    private const val KUNCI_OTOMATIS = "kirim_otomatis"
    private const val KUNCI_JEDA_MANUAL = "jeda_manual"
    private const val KUNCI_KONTAK = "daftar_kontak"
    private const val KUNCI_NONAKTIF = "kontak_nonaktif"

    // Isi balasan bawaan — langsung terisi di aplikasi, tetap bisa diedit
    private const val PESAN_BAWAAN =
        "Saat ini saya sedang tidak bisa membalas. Nanti saya balas."

    private fun getFile(ctx: Context) =
        ctx.getSharedPreferences(NAMA_FILE, Context.MODE_PRIVATE)

    fun jedaMenit(ctx: Context): Int =
        getFile(ctx).getInt(KUNCI_JEDA, 5)

    fun pesan(ctx: Context): String =
        getFile(ctx).getString(KUNCI_PESAN, PESAN_BAWAAN) ?: PESAN_BAWAAN

    fun kirimOtomatis(ctx: Context): Boolean =
        getFile(ctx).getBoolean(KUNCI_OTOMATIS, false)

    fun jedaManual(ctx: Context): Boolean =
        getFile(ctx).getBoolean(KUNCI_JEDA_MANUAL, false)

    fun simpan(ctx: Context, jeda: Int, pesan: String, otomatis: Boolean, jedaManual: Boolean) {
        getFile(ctx).edit()
            .putInt(KUNCI_JEDA, jeda)
            .putString(KUNCI_PESAN, pesan)
            .putBoolean(KUNCI_OTOMATIS, otomatis)
            .putBoolean(KUNCI_JEDA_MANUAL, jedaManual)
            .apply()
    }

    fun kenalKontak(ctx: Context, nama: String) {
        val lama = getFile(ctx).getStringSet(KUNCI_KONTAK, HashSet()) ?: HashSet()
        if (lama.contains(nama)) return
        val baru = HashSet(lama)
        baru.add(nama)
        getFile(ctx).edit().putStringSet(KUNCI_KONTAK, baru).apply()
    }

    fun daftarKontak(ctx: Context): List<String> =
        (getFile(ctx).getStringSet(KUNCI_KONTAK, HashSet()) ?: HashSet()).sorted()

    fun kontakNonaktif(ctx: Context): Set<String> =
        getFile(ctx).getStringSet(KUNCI_NONAKTIF, HashSet()) ?: HashSet()

    fun simpanKontakNonaktif(ctx: Context, nama: Set<String>) {
        getFile(ctx).edit().putStringSet(KUNCI_NONAKTIF, HashSet(nama)).apply()
    }

    fun dinonaktifkan(ctx: Context, nama: String): Boolean =
        kontakNonaktif(ctx).contains(nama)
}
