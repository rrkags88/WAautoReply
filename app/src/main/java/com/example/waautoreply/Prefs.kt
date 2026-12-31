package com.example.waautoreply

import android.content.Context

object Prefs {

    private const val NAMA = "wa_ar_setelan"
    private const val KUNCI_JEDA = "jeda"
    private const val KUNCI_PESAN = "pesan"
    private const val KUNCI_OTOMATIS = "otomatis"
    private const val KUNCI_KONTAK = "kontak_dikenal"
    private const val KUNCI_NONAKTIF = "kontak_nonaktif"

    private const val DEFAULT_PESAN =
        "Sedang tidak bisa membalas sekarang. Nanti saya hubungi kembali."

    private fun setelan(ctx: Context) =
        ctx.getSharedPreferences(NAMA, Context.MODE_PRIVATE)

    fun jedaMenit(ctx: Context): Int =
        setelan(ctx).getInt(KUNCI_JEDA, 5)

    fun pesan(ctx: Context): String =
        setelan(ctx).getString(KUNCI_PESAN, DEFAULT_PESAN) ?: DEFAULT_PESAN

    fun kirimOtomatis(ctx: Context): Boolean =
        setelan(ctx).getBoolean(KUNCI_OTOMATIS, false)

    fun simpan(ctx: Context, jeda: Int, pesan: String, otomatis: Boolean) {
        setelan(ctx).edit()
            .putInt(KUNCI_JEDA, jeda)
            .putString(KUNCI_PESAN, pesan)
            .putBoolean(KUNCI_OTOMATIS, otomatis)
            .apply()
    }

    /** Tambahkan nama pengirim ke daftar kontak yang dikenal. */
    fun kenalKontak(ctx: Context, nama: String) {
        val s = setelan(ctx)
        val daftar = s.getStringSet(KUNCI_KONTAK, emptySet()) ?: emptySet()
        if (daftar.contains(nama)) return
        s.edit().putStringSet(KUNCI_KONTAK, daftar + nama).apply()
    }

    /** Daftar nama yang pernah mengirim notifikasi, urut alfabet. */
    fun daftarKontak(ctx: Context): List<String> =
        (setelan(ctx).getStringSet(KUNCI_KONTAK, emptySet()) ?: emptySet())
            .sortedBy { it.lowercase() }

    /** Nama-nama yang auto-reply-nya dimatikan. */
    fun kontakNonaktif(ctx: Context): Set<String> =
        setelan(ctx).getStringSet(KUNCI_NONAKTIF, emptySet()) ?: emptySet()

    fun simpanKontakNonaktif(ctx: Context, nama: Set<String>) {
        setelan(ctx).edit().putStringSet(KUNCI_NONAKTIF, nama).apply()
    }

    fun dinonaktifkan(ctx: Context, nama: String): Boolean =
        kontakNonaktif(ctx).contains(nama)
}
