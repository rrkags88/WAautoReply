package com.example.waautoreply

import android.app.PendingIntent
import android.os.Parcel
import android.os.Parcelable

data class Pesan(
    val sbnKey: String,
    val nama: String,
    val nomor: String?,
    val buka: PendingIntent?,
    val masukPada: Long
) : Parcelable {

    constructor(parcel: Parcel) : this(
        parcel.readString() ?: "",
        parcel.readString() ?: "",
        parcel.readString(),
        parcel.readParcelable(PendingIntent::class.java.classLoader),
        parcel.readLong()
    )

    override fun writeToParcel(dest: Parcel, flags: Int) {
        dest.writeString(sbnKey)
        dest.writeString(nama)
        dest.writeString(nomor)
        dest.writeParcelable(buka, flags)
        dest.writeLong(masukPada)
    }

    override fun describeContents(): Int = 0

    companion object CREATOR : Parcelable.Creator<Pesan> {
        override fun createFromParcel(source: Parcel): Pesan = Pesan(source)
        override fun newArray(size: Int): Array<Pesan?> = arrayOfNulls(size)
    }
}
