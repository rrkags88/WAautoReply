package com.example.waautoreply

import android.content.Context

object Prefs {

    private const val NAMA = "waautoreply"

    fun jedaMenit(ctx: Context): Int =
        ctx.getSharedPreferences(NAMA, Context.MODE_PRIVATE).getInt("jeda", 5)

    fun pesan(ctx: Context): String =
        ctx.getSharedPreferences(NAMA, Context.MODE_PRIVATE).getString("pesan", "") ?:
