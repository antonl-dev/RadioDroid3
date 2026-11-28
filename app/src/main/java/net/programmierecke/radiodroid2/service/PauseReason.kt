package net.programmierecke.radiodroid2.service

import android.os.Parcel
import android.os.Parcelable

enum class PauseReason : Parcelable {
    NONE,
    BECAME_NOISY,
    FOCUS_LOSS,
    FOCUS_LOSS_TRANSIENT,
    METERED_CONNECTION,
    USER;

    override fun describeContents(): Int = 0

    override fun writeToParcel(dest: Parcel, flags: Int) {
        dest.writeInt(ordinal)
    }

    companion object {
        @JvmField
        val CREATOR: Parcelable.Creator<PauseReason> = object : Parcelable.Creator<PauseReason> {
            override fun createFromParcel(parcel: Parcel): PauseReason {
                return entries[parcel.readInt()]
            }

            override fun newArray(size: Int): Array<PauseReason?> {
                return arrayOfNulls(size)
            }
        }
    }
}
