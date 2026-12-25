package io.github.antonldev.radiodroid3.service

import android.content.Context
import android.content.res.Resources
import android.graphics.Bitmap
import android.graphics.drawable.BitmapDrawable
import android.graphics.drawable.Drawable
import android.net.Uri
import android.os.Bundle
import android.support.v4.media.MediaBrowserCompat
import android.support.v4.media.MediaDescriptionCompat
import android.support.v4.media.MediaMetadataCompat
import android.util.Log
import androidx.appcompat.content.res.AppCompatResources
import androidx.core.graphics.drawable.toBitmap
import androidx.media.MediaBrowserServiceCompat
import androidx.media.utils.MediaConstants.BROWSER_SERVICE_EXTRAS_KEY_SEARCH_SUPPORTED
import androidx.media.utils.MediaConstants.DESCRIPTION_EXTRAS_KEY_CONTENT_STYLE_BROWSABLE
import androidx.media.utils.MediaConstants.DESCRIPTION_EXTRAS_KEY_CONTENT_STYLE_PLAYABLE
import androidx.media.utils.MediaConstants.DESCRIPTION_EXTRAS_VALUE_CONTENT_STYLE_GRID_ITEM
import androidx.media.utils.MediaConstants.DESCRIPTION_EXTRAS_VALUE_CONTENT_STYLE_LIST_ITEM
import androidx.preference.PreferenceManager
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.merge
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import io.github.antonldev.radiodroid3.R
import io.github.antonldev.radiodroid3.RadioDroidApp
import io.github.antonldev.radiodroid3.StationSaveManager
import io.github.antonldev.radiodroid3.Utils
import io.github.antonldev.radiodroid3.Utils.resourceToUri
import io.github.antonldev.radiodroid3.station.DataRadioStation
import io.github.antonldev.radiodroid3.utils.ImageLoader
import java.lang.ref.WeakReference
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit

class RadioDroidBrowser(private val radioDroidApp: RadioDroidApp) {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)

    private fun retrieveStationsIconAndSendResult(
        parentId: String,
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
                    stationIdToIcon[station.stationUuid] = bitmap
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
                station.iconUrl
            } else {
                resourceToUri(resources, R.drawable.ic_launcher).toString()
            }
            ImageLoader.loadStationIconForBrowser(
                ctx,
                iconUrl,
                ICON_SIZE_PX,
                Utils.useCircularIcons(ctx),
                imageLoadTarget
            )
        }

        scope.launch {
            withContext(Dispatchers.IO) {
                try {
                    countDownLatch.await(IMAGE_LOAD_TIMEOUT_MS.toLong(), TimeUnit.MILLISECONDS)
                } catch (e: InterruptedException) {
                    Thread.currentThread().interrupt()
                    Log.w(TAG, "Interrupted while waiting for station icons", e)
                }
            }

            val fallbackIcon by lazy(LazyThreadSafetyMode.NONE) {
                fallbackStationIcon(contextRef.get() ?: radioDroidApp.applicationContext)
            }
            val mediaItems = ArrayList<MediaBrowserCompat.MediaItem>()

            for (station in stations) {
                val stationIcon = stationIdToIcon[station.stationUuid] ?: fallbackIcon

                val extras = Bundle().apply {
                    putParcelable(MediaMetadataCompat.METADATA_KEY_ALBUM_ART, stationIcon)
                    putParcelable(MediaMetadataCompat.METADATA_KEY_DISPLAY_ICON, stationIcon)
                }

                val mediaItem = MediaDescriptionCompat.Builder()
                    .setMediaId(mediaIdFor(parentId, station.stationUuid))
                    .setTitle(station.name)
                    .setSubtitle(StationDisplayText.subtitle(station))
                    .setIconBitmap(stationIcon)
                    .setExtras(extras)

                if (!station.iconUrl.isNullOrEmpty()) {
                    var iconUrl = station.iconUrl
                    if (iconUrl.startsWith("http:")) {
                        iconUrl = iconUrl.replace("http:", "https:")
                    }
                    mediaItem.setIconUri(Uri.parse(iconUrl))
                } else {
                    mediaItem.setIconUri(resourceToUri(resources, R.drawable.ic_launcher))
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

    fun onGetRoot(): MediaBrowserServiceCompat.BrowserRoot {
        val sharedPref = PreferenceManager.getDefaultSharedPreferences(radioDroidApp.applicationContext)
        val extras = Bundle().apply {
            putBoolean(BROWSER_SERVICE_EXTRAS_KEY_SEARCH_SUPPORTED, true)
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
            result.detach()
            retrieveStationsIconAndSendResult(parentId, result, stations, radioDroidApp)
        } else {
            result.sendResult(mediaItems)
        }
    }

    fun onSearch(
        query: String,
        result: MediaBrowserServiceCompat.Result<List<MediaBrowserCompat.MediaItem>>
    ) {
        result.detach()
        scope.launch {
            val stations = withContext(Dispatchers.IO) { AutoSearch.search(radioDroidApp, query) }
            if (stations.isEmpty()) {
                result.sendResult(emptyList())
            } else {
                retrieveStationsIconAndSendResult(MEDIA_ID_SEARCH, result, stations, radioDroidApp)
            }
        }
    }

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
                    .setIconUri(resourceToUri(resources, R.drawable.ic_restore_white_24))
                    .build(),
                MediaBrowserCompat.MediaItem.FLAG_BROWSABLE
            )
        )

        return mediaItems
    }

    companion object {
        private const val TAG = "RadioDroidBrowser"
        private const val MEDIA_ID_ROOT = "__ROOT__"
        internal const val MEDIA_ID_MUSICS_FAVORITE = "__FAVORITE__"
        internal const val MEDIA_ID_MUSICS_HISTORY = "__HISTORY__"
        internal const val MEDIA_ID_SEARCH = "__SEARCH__"
        private const val MEDIA_ID_MUSICS_TOP = "__TOP__"
        private const val LEAF_SEPARATOR = '|'
        private const val IMAGE_LOAD_TIMEOUT_MS = 2000
        private const val ICON_SIZE_PX = 256

        private fun fallbackStationIcon(context: Context): Bitmap? =
            AppCompatResources.getDrawable(context, R.drawable.ic_launcher)
                ?.toBitmap(ICON_SIZE_PX, ICON_SIZE_PX)

        /** Media ID of a station item: the list it was browsed in, then the station UUID. */
        fun mediaIdFor(parentId: String, stationUuid: String): String =
            "$parentId$LEAF_SEPARATOR$stationUuid"

        /**
         * Finds the station behind a media ID in the user's favourites or history.
         *
         * Android Auto loads every tab of the browse tree, so the lookup cannot rely on the
         * last list that was browsed. The list named in the media ID is searched first, so the
         * station keeps that list as its queue for next/previous. Search results come from
         * [searchResults], the stations of the latest search.
         */
        fun findStation(
            mediaId: String,
            favourites: StationSaveManager,
            history: StationSaveManager,
            searchResults: Map<String, DataRadioStation> = emptyMap()
        ): DataRadioStation? {
            val stationId = stationIdFromMediaId(mediaId)
            if (mediaId.startsWith("$MEDIA_ID_SEARCH$LEAF_SEPARATOR")) {
                searchResults[stationId]?.let { return it }
            }
            val lists = if (mediaId.startsWith("$MEDIA_ID_MUSICS_HISTORY$LEAF_SEPARATOR")) {
                listOf(history, favourites)
            } else {
                listOf(favourites, history)
            }
            return lists.firstNotNullOfOrNull { it.getById(stationId) }
        }

        /**
         * Media IDs of the tabs whose stations changed, so media browsers such as Android Auto
         * can reload them. The lists' current values are not reported.
         */
        fun browseTreeChanges(
            favourites: Flow<List<DataRadioStation>>,
            history: Flow<List<DataRadioStation>>
        ): Flow<String> = merge(
            favourites.drop(1).map { MEDIA_ID_MUSICS_FAVORITE },
            history.drop(1).map { MEDIA_ID_MUSICS_HISTORY }
        )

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
