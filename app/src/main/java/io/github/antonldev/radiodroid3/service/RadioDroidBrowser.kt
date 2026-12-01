package io.github.antonldev.radiodroid3.service

import android.content.Context
import android.content.res.Resources
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.drawable.BitmapDrawable
import android.graphics.drawable.Drawable
import android.net.Uri
import android.os.Bundle
import android.support.v4.media.MediaBrowserCompat
import android.support.v4.media.MediaDescriptionCompat
import android.support.v4.media.MediaMetadataCompat
import android.util.Log
import androidx.media.MediaBrowserServiceCompat
import androidx.media.utils.MediaConstants.DESCRIPTION_EXTRAS_KEY_CONTENT_STYLE_BROWSABLE
import androidx.media.utils.MediaConstants.DESCRIPTION_EXTRAS_KEY_CONTENT_STYLE_PLAYABLE
import androidx.media.utils.MediaConstants.DESCRIPTION_EXTRAS_VALUE_CONTENT_STYLE_GRID_ITEM
import androidx.media.utils.MediaConstants.DESCRIPTION_EXTRAS_VALUE_CONTENT_STYLE_LIST_ITEM
import androidx.preference.PreferenceManager
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import io.github.antonldev.radiodroid3.R
import io.github.antonldev.radiodroid3.RadioDroidApp
import io.github.antonldev.radiodroid3.Utils
import io.github.antonldev.radiodroid3.Utils.resourceToUri
import io.github.antonldev.radiodroid3.station.DataRadioStation
import io.github.antonldev.radiodroid3.utils.ImageLoader
import java.lang.ref.WeakReference
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit

class RadioDroidBrowser(private val radioDroidApp: RadioDroidApp) {

    private val stationIdToStation = HashMap<String, DataRadioStation>()
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)

    private fun retrieveStationsIconAndSendResult(
        result: MediaBrowserServiceCompat.Result<List<MediaBrowserCompat.MediaItem>>,
        stations: List<DataRadioStation>,
        context: Context
    ) {
        val contextRef = WeakReference(context)
        val resources = context.applicationContext.resources
        val stationIdToIcon = HashMap<String, Bitmap>()
        val countDownLatch = CountDownLatch(stations.size)
        val imageLoadTargets = ArrayList<ImageLoader.BitmapTarget>()

        for (station in stations) {
            val ctx = contextRef.get() ?: break
            val imageLoadTarget = object : ImageLoader.BitmapTarget {
                override fun onBitmapLoaded(bitmap: Bitmap) {
                    stationIdToIcon[station.StationUuid] = bitmap
                    countDownLatch.countDown()
                }

                override fun onBitmapFailed(errorDrawable: Drawable?) {
                    if (errorDrawable is BitmapDrawable) {
                        onBitmapLoaded(errorDrawable.bitmap)
                    } else {
                        countDownLatch.countDown()
                    }
                }

                override fun onPrepareLoad(placeHolderDrawable: Drawable?) {
                    // No action needed
                }
            }
            imageLoadTargets.add(imageLoadTarget)

            val iconUrl = if (station.hasIcon()) {
                station.IconUrl
            } else {
                resourceToUri(resources, R.drawable.ic_launcher).toString()
            }
            ImageLoader.loadStationIconForBrowser(
                ctx,
                iconUrl,
                128,
                Utils.useCircularIcons(ctx),
                imageLoadTarget
            )
        }

        scope.launch {
            withContext(Dispatchers.IO) {
                try {
                    countDownLatch.await(IMAGE_LOAD_TIMEOUT_MS.toLong(), TimeUnit.MILLISECONDS)
                } catch (e: InterruptedException) {
                    e.printStackTrace()
                }
            }

            val mediaItems = ArrayList<MediaBrowserCompat.MediaItem>()

            for (station in stations) {
                var stationIcon = stationIdToIcon[station.StationUuid]
                if (stationIcon == null) {
                    stationIcon = BitmapFactory.decodeResource(Resources.getSystem(), R.drawable.ic_launcher)
                }

                val extras = Bundle().apply {
                    putParcelable(MediaMetadataCompat.METADATA_KEY_ALBUM_ART, stationIcon)
                    putParcelable(MediaMetadataCompat.METADATA_KEY_DISPLAY_ICON, stationIcon)
                }

                val mediaItem = MediaDescriptionCompat.Builder()
                    .setMediaId("$MEDIA_ID_MUSICS_HISTORY$LEAF_SEPARATOR${station.StationUuid}")
                    .setTitle(station.Name)
                    .setDescription("${station.Country} ${station.Country} ${station.TagsAll}")
                    .setExtras(extras)

                if (!station.IconUrl.isNullOrEmpty()) {
                    var iconUrl = station.IconUrl
                    if (iconUrl.startsWith("http:")) {
                        iconUrl = iconUrl.replace("http:", "https:")
                    }
                    mediaItem.setIconUri(Uri.parse(iconUrl))
                } else {
                    mediaItem.setIconUri(resourceToUri(resources, R.drawable.ic_photo_24dp))
                }

                mediaItems.add(
                    MediaBrowserCompat.MediaItem(
                        mediaItem.build(),
                        MediaBrowserCompat.MediaItem.FLAG_PLAYABLE
                    )
                )
            }

            result.sendResult(mediaItems)
        }
    }

    fun onGetRoot(
        clientPackageName: String,
        clientUid: Int,
        rootHints: Bundle?
    ): MediaBrowserServiceCompat.BrowserRoot {
        val sharedPref = PreferenceManager.getDefaultSharedPreferences(radioDroidApp.applicationContext)
        val extras = Bundle().apply {
            putInt(DESCRIPTION_EXTRAS_KEY_CONTENT_STYLE_BROWSABLE, DESCRIPTION_EXTRAS_VALUE_CONTENT_STYLE_LIST_ITEM)
            if (sharedPref.getBoolean("load_icons", false) &&
                sharedPref.getBoolean("icons_only_favorites_style", false)
            ) {
                Log.d(TAG, "Setting grid style for playables")
                putInt(DESCRIPTION_EXTRAS_KEY_CONTENT_STYLE_PLAYABLE, DESCRIPTION_EXTRAS_VALUE_CONTENT_STYLE_GRID_ITEM)
            } else {
                Log.d(TAG, "Setting list style for playables")
                putInt(DESCRIPTION_EXTRAS_KEY_CONTENT_STYLE_PLAYABLE, DESCRIPTION_EXTRAS_VALUE_CONTENT_STYLE_LIST_ITEM)
            }
        }
        return MediaBrowserServiceCompat.BrowserRoot(MEDIA_ID_ROOT, extras)
    }

    fun onLoadChildren(
        parentId: String,
        result: MediaBrowserServiceCompat.Result<List<MediaBrowserCompat.MediaItem>>
    ) {
        val resources = radioDroidApp.resources
        if (MEDIA_ID_ROOT == parentId) {
            result.sendResult(createBrowsableMediaItemsForRoot(resources))
            return
        }

        val mediaItems = ArrayList<MediaBrowserCompat.MediaItem>()
        val stations: List<DataRadioStation>? = when (parentId) {
            MEDIA_ID_MUSICS_FAVORITE -> radioDroidApp.favouriteManager.getList()
            MEDIA_ID_MUSICS_HISTORY -> radioDroidApp.historyManager.getList()
            MEDIA_ID_MUSICS_TOP -> null
            else -> null
        }

        if (!stations.isNullOrEmpty()) {
            stationIdToStation.clear()
            for (station in stations) {
                stationIdToStation[station.StationUuid] = station
            }
            result.detach()
            retrieveStationsIconAndSendResult(result, stations, radioDroidApp)
        } else {
            result.sendResult(mediaItems)
        }
    }

    fun getStationById(stationId: String): DataRadioStation? = stationIdToStation[stationId]

    private fun createBrowsableMediaItemsForRoot(resources: Resources): List<MediaBrowserCompat.MediaItem> {
        val mediaItems = ArrayList<MediaBrowserCompat.MediaItem>()
        mediaItems.add(
            MediaBrowserCompat.MediaItem(
                MediaDescriptionCompat.Builder()
                    .setMediaId(MEDIA_ID_MUSICS_FAVORITE)
                    .setTitle(resources.getString(R.string.nav_item_starred))
                    .setIconUri(resourceToUri(resources, R.drawable.ic_star_white_24))
                    .build(),
                MediaBrowserCompat.MediaItem.FLAG_BROWSABLE
            )
        )

        mediaItems.add(
            MediaBrowserCompat.MediaItem(
                MediaDescriptionCompat.Builder()
                    .setMediaId(MEDIA_ID_MUSICS_HISTORY)
                    .setTitle(resources.getString(R.string.nav_item_history))
                    .setIconUri(resourceToUri(resources, R.drawable.ic_star_white_24))
                    .build(),
                MediaBrowserCompat.MediaItem.FLAG_BROWSABLE
            )
        )

        return mediaItems
    }

    companion object {
        private const val TAG = "RadioDroidBrowser"
        private const val MEDIA_ID_ROOT = "__ROOT__"
        private const val MEDIA_ID_MUSICS_FAVORITE = "__FAVORITE__"
        private const val MEDIA_ID_MUSICS_HISTORY = "__HISTORY__"
        private const val MEDIA_ID_MUSICS_TOP = "__TOP__"
        private const val MEDIA_ID_MUSICS_TOP_TAGS = "__TOP_TAGS__"
        private const val LEAF_SEPARATOR = '|'
        private const val IMAGE_LOAD_TIMEOUT_MS = 2000

        @JvmStatic
        fun stationIdFromMediaId(mediaId: String?): String {
            if (mediaId == null) {
                return ""
            }
            val separatorIdx = mediaId.indexOf(LEAF_SEPARATOR)
            return if (separatorIdx <= 0) {
                mediaId
            } else {
                mediaId.substring(separatorIdx + 1)
            }
        }
    }
}
