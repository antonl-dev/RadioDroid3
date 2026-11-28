package net.programmierecke.radiodroid2.players.selector

import android.os.Parcel
import android.os.Parcelable

enum class PlayerType(val value: Int) : Parcelable {
    MPD_SERVER(0),
    RADIODROID(1),
    EXTERNAL(2),
    CAST(3);

    override fun writeToParcel(dest: Parcel, flags: Int) {
        dest.writeInt(ordinal)
    }

    override fun describeContents(): Int = 0

    companion object {
        @JvmField
        val CREATOR: Parcelable.Creator<PlayerType> = object : Parcelable.Creator<PlayerType> {
            override fun createFromParcel(parcel: Parcel): PlayerType {
                return entries[parcel.readInt()]
            }

            override fun newArray(size: Int): Array<PlayerType?> {
                return arrayOfNulls(size)
            }
        }
    }
}
