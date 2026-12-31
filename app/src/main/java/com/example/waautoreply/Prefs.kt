package com.example.waautoreply

import android.content.Context

object Prefs {

    private const val NAMA = "waautoreply"
    private const val KUNCI_JEDA = "jeda"
    private const val KUNCI_PESAN = "pesan"
    private const val JAWAPAN_BAKU = "Maaf sedang tidak bisa balas, nanti saya hubungi."

    private fun sp(ctx: Context) = ctx.getSharedPreferences(NAMA, Context.MODE_PRIVATE)

    fun jedaMenit(ctx: Context): Int =
        sp(ctx).getInt(KUNCI_JEDA, 5).coerceIn(1, 120)

    fun pesan(ctx: Context): String {
        val isi = sp(ctx).getString(KUNCI_PESAN, "") ?: ""
        return isi.ifBlank { JAWAPAN_BAKU }
    }

    fun simpan(ctx: Context, jeda: Int, pesan: String) {
        sp(ctx).edit()
            .putInt(KUNCI_JEDA, jeda.coerceIn(1, 120))
            .putString(KUNCI_PESAN, pesan)
            .apply()
    }
}
