    private fun salin(teks: String) {
        val cm = getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
        cm.setPrimaryClip(ClipData.newPlainText("balasan", teks))
    }

    private fun beriTahu(judul: String, isi: String) {
        val n = Notification.Builder(this, "wa_ar")
            .setSmallIcon(android.R.drawable.ic_dialog_email)
            .setContentTitle(judul)
            .setContentText(isi)
            .setAutoCancel(true)
            .build()
        getSystemService(NotificationManager::class.java).notify(100, n)
    }

    override fun onDestroy() {
        utama.removeCallbacks(pengecek)
        super.onDestroy()
    }

    companion object {
        private const val TAG = "WAautoReply"
        private const val PAKET_WA = "com.whatsapp"
        private const val PAKET_WABIZ = "com.whatsapp.w4b"

        // Nilai sama dengan konstanta resmi API 27+ (compileSdk proyek < 27)
        private const val FLAG_SHOW_WHEN_LOCKED = -2147483648
        private const val FLAG_TURN_SCREEN_ON = 0x08000000
        private const val FLAG_ACQUIRE_CAUSES_WAKEUP = 0x10000000

        val LOGS = mutableListOf<String>()

        fun catat(teks: String) {
            val jam = SimpleDateFormat("HH:mm", Locale.US).format(Date())
            Log.d(TAG, teks)
            LOGS.add(0, "$jam · $teks")
            if (LOGS.size > 20) LOGS.removeAt(LOGS.size - 1)
        }
    }
}
