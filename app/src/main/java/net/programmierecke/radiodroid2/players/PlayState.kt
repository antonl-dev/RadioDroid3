package net.programmierecke.radiodroid2.players

import android.os.Parcel
import android.os.Parcelable

enum class PlayState : Parcelable {
    Idle,
    PrePlaying,
    Playing,
    Paused;

    override fun describeContents(): Int = 0

    override fun writeToParcel(dest: Parcel, flags: Int) {
        dest.writeInt(ordinal)
    }

    companion object {
        @JvmField
        val CREATOR: Parcelable.Creator<PlayState> = object : Parcelable.Creator<PlayState> {
            override fun createFromParcel(parcel: Parcel): PlayState {
                return entries[parcel.readInt()]
            }

            override fun newArray(size: Int): Array<PlayState?> {
                return arrayOfNulls(size)
            }
        }
    }
}
