package com.example.waautoreply

import android.content.Context

object Prefs {

    private const val NAMA = "wa_ar_setelan"
    private const val KUNCI_JEDA = "jeda"
    private const val KUNCI_PESAN = "pesan"
    private const val KUNCI_OTOMATIS = "otomatis"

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
}
