package com.example.waautoreply

object Aktivitas {

    // Jeda saat kamu sedang pakai WhatsApp: 2 menit
    const val BATAS_PAKAI_MS = 2 * 60_000L

    @Volatile var terakhirDipakai = 0L
    @Volatile var jedaManualSampai = 0L

    fun baruBaru(batasMs: Long) =
        System.currentTimeMillis() - terakhirDipakai < batasMs

    fun jedaManualAktif() = System.currentTimeMillis() < jedaManualSampai

    fun mulaiJedaManual(menit: Int) {
        jedaManualSampai = System.currentTimeMillis() + menit * 60_000L
    }

    fun batalJedaManual() {
        jedaManualSampai = 0L
    }
}
