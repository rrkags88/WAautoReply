package com.example.waautoreply

import android.app.PendingIntent

data class Pesan(
    val sbnKey: String,
    val nama: String,
    val nomor: String?,
    val buka: PendingIntent?,
    val masukPada: Long
)
