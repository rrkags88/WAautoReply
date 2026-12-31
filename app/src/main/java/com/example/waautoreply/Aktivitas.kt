package com.example.waautoreply

object Aktivitas {

    @Volatile
    var terakhirDipakai = 0L

    @Volatile
    var jedaManualSampai = 0L

    fun baruBaru(batasMs: Long): Boolean =
        System.currentTimeMillis() - terakhirDipakai < batasMs

    fun jedaManualAktif(): Boolean =
        System.currentTimeMillis() < jedaManualSampai

    fun mulaiJedaManual(menit: Int) {
        jedaManualSampai = System.currentTimeMillis() + menit * 60_000L
    }

    fun batalJedaManual() {
        jedaManualSampai = 0L
    }
}
