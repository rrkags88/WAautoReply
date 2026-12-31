package com.example.waautoreply

import android.content.Context

object Prefs {

    private const val NAMA = "waautoreply"

    private const val KUNCI_JEDA = "jeda_menit"
    private const val KUNCI_PESAN = "pesan_balasan"
    private const val KUNCI_OTOMATIS = "kirim_otomatis"

    // Dua kunci TERPISAH: daftar kenal vs daftar nonaktif
    private const val KUNCI_KONTAK = "kontak_dikenal"
    private const val KUNCI_NONAKTIF = "kontak_nonaktif"

    private fun p(ctx: Context) =
        ctx.getSharedPreferences(NAMA, Context.MODE_PRIVATE)

    fun jedaMenit(ctx: Context): Int = p(ctx).getInt(KUNCI_JEDA, 5)

    fun pesan(ctx: Context): String = p(ctx).getString(KUNCI_PESAN, "") ?: ""

    fun kirimOtomatis(ctx: Context): Boolean = p(ctx).getBoolean(KUNCI_OTOMATIS, false)

    fun simpan(ctx: Context, jeda: Int, pesan: String, otomatis: Boolean) {
        p(ctx).edit()
            .putInt(KUNCI_JEDA, jeda)
            .putString(KUNCI_PESAN, pesan)
            .putBoolean(KUNCI_OTOMATIS, otomatis)
            .apply()
    }

    // Tambah satu nama ke daftar kenal (dipakai notifikasi & scan)
    fun kenalKontak(ctx: Context, nama: String) {
        val lama = HashSet(p(ctx).getStringSet(KUNCI_KONTAK, emptySet()) ?: emptySet())
        lama.add(nama)
        p(ctx).edit().putStringSet(KUNCI_KONTAK, lama).apply()
    }

    // Semua nama yang dikenal, urut alfabet
    fun daftarKontak(ctx: Context): List<String> =
        (p(ctx).getStringSet(KUNCI_KONTAK, emptySet()) ?: emptySet()).sorted()

    // Nama yang auto-reply-nya DIMATIKAN
    fun kontakNonaktif(ctx: Context): Set<String> =
        p(ctx).getStringSet(KUNCI_NONAKTIF, emptySet()) ?: emptySet()

    // Simpan daftar nonaktif — HANYA menulis KUNCI_NONAKTIF,
    // tidak pernah menyentuh KUNCI_KONTAK
    fun simpanKontakNonaktif(ctx: Context, nama: Set<String>) {
        p(ctx).edit().putStringSet(KUNCI_NONAKTIF, HashSet(nama)).apply()
    }

    fun dinonaktifkan(ctx: Context, nama: String): Boolean =
        kontakNonaktif(ctx).contains(nama)
}
