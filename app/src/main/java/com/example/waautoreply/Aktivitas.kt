package com.example.waautoreply

object Aktivitas {
    @Volatile
    var terakhirDipakai = 0L

    fun baruBaru(batasMs: Long): Boolean =
        System.currentTimeMillis() - terakhirDipakai < batasMs
}
