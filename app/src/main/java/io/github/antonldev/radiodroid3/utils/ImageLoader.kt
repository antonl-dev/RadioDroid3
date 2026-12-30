package io.github.antonldev.radiodroid3.utils

import android.content.Context
import android.graphics.Bitmap
import android.graphics.drawable.Drawable
import android.util.LruCache
import android.util.TypedValue
import android.widget.ImageView
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.graphics.asImageBitmap
import com.bumptech.glide.Glide
import com.bumptech.glide.load.DataSource
import com.bumptech.glide.load.engine.DiskCacheStrategy
import com.bumptech.glide.load.engine.GlideException
import com.bumptech.glide.load.resource.bitmap.CenterCrop
import com.bumptech.glide.load.resource.bitmap.CircleCrop
import com.bumptech.glide.load.resource.bitmap.DownsampleStrategy
import com.bumptech.glide.load.resource.bitmap.RoundedCorners
import com.bumptech.glide.request.RequestListener
import com.bumptech.glide.request.RequestOptions
import com.bumptech.glide.request.target.CustomTarget
import com.bumptech.glide.request.target.Target
import com.bumptech.glide.request.transition.Transition
import io.github.antonldev.radiodroid3.R
import io.github.antonldev.radiodroid3.Utils
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlin.math.min
import kotlin.math.roundToInt

/**
 * Utility class for loading images using Glide.
 * Replaces the deprecated Picasso implementation.
 */
object ImageLoader {

    sealed class ComposeArtworkState {
        data class Loaded(val bitmap: ImageBitmap, val isTiny: Boolean) : ComposeArtworkState()
        data object Failed : ComposeArtworkState()
    }

    private const val ARTWORK_CACHE_MAX_ENTRIES = 128
    private const val MIN_THUMBNAIL_FULL_BLEED_PX = 96
    private const val MIN_FULL_BLEED_PX = 128
    private const val THUMBNAIL_DP = 42f
    private const val MAX_THUMBNAIL_PX = 180
    private const val ROUNDED_CORNER_RADIUS_PX = 12
    private const val OFFLINE_ICON_DP = 70f
    private const val MAX_INLINE_COPY_PIXELS = 256 * 256

    private val artworkCopyScope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private val composeArtworkCache = LruCache<String, ComposeArtworkState>(ARTWORK_CACHE_MAX_ENTRIES)

    fun getCachedComposeArtwork(cacheKey: String): ComposeArtworkState? {
        val cached = composeArtworkCache.get(cacheKey)
        if (cached is ComposeArtworkState.Loaded && cached.bitmap.asAndroidBitmap().isRecycled) {
            composeArtworkCache.remove(cacheKey)
            return null
        }
        return cached
    }

    data class ComposeArtworkRequest(
        val url: String,
        val cacheKey: String,
        val useThumbnail: Boolean = false,
        val forceFresh: Boolean = false
    )

    private fun copyAndBuildArtworkState(resource: Bitmap, minFullBleedPx: Int): ComposeArtworkState {
        // Copy out of Glide's BitmapPool so clearing/evicting the target cannot recycle Compose's bitmap.
        val safeBitmap = resource.copy(resource.config ?: Bitmap.Config.ARGB_8888, false) ?: resource
        val minDim = min(safeBitmap.width, safeBitmap.height)
        return ComposeArtworkState.Loaded(
            bitmap = safeBitmap.asImageBitmap(),
            isTiny = minDim in 1 until minFullBleedPx
        )
    }

    fun loadComposeArtwork(
        context: Context,
        request: ComposeArtworkRequest,
        onResult: (ComposeArtworkState) -> Unit
    ): CustomTarget<Bitmap> {
        val appCtx = context.applicationContext
        val minFullBleedPx = if (request.useThumbnail) MIN_THUMBNAIL_FULL_BLEED_PX else MIN_FULL_BLEED_PX
        var options = RequestOptions().downsample(DownsampleStrategy.CENTER_INSIDE)
        if (request.useThumbnail) {
            val targetPx = (THUMBNAIL_DP * appCtx.resources.displayMetrics.density)
                .roundToInt()
                .coerceIn(MIN_THUMBNAIL_FULL_BLEED_PX, MAX_THUMBNAIL_PX)
            options = options.override(targetPx, targetPx)
        }
        if (request.forceFresh) {
            options = options.diskCacheStrategy(DiskCacheStrategy.NONE).skipMemoryCache(true)
        }
        val target = object : CustomTarget<Bitmap>() {
            @Volatile
            private var isCleared = false

            override fun onResourceReady(resource: Bitmap, transition: Transition<in Bitmap>?) {
                if (isCleared || resource.isRecycled) {
                    onResult(ComposeArtworkState.Failed)
                    return
                }
                val pixelCount = resource.width.toLong() * resource.height.toLong()
                if (pixelCount <= MAX_INLINE_COPY_PIXELS) {
                    val state = copyAndBuildArtworkState(resource, minFullBleedPx)
                    composeArtworkCache.put(request.cacheKey, state)
                    onResult(state)
                    return
                }
                artworkCopyScope.launch {
                    val state = if (isCleared || resource.isRecycled) {
                        null
                    } else {
                        copyAndBuildArtworkState(resource, minFullBleedPx)
                    }
                    withContext(Dispatchers.Main) {
                        if (isCleared || state == null) return@withContext
                        composeArtworkCache.put(request.cacheKey, state)
                        onResult(state)
                    }
                }
            }

            override fun onLoadFailed(errorDrawable: Drawable?) {
                if (!request.forceFresh) {
                    composeArtworkCache.put(request.cacheKey, ComposeArtworkState.Failed)
                }
                onResult(ComposeArtworkState.Failed)
            }

            override fun onLoadCleared(placeholder: Drawable?) {
                isCleared = true
            }
        }
        Glide.with(appCtx)
            .asBitmap()
            .load(request.url)
            .apply(options)
            .into(target)
        return target
    }

    /**
     * Interface for bitmap loading callbacks.
     */
    interface BitmapTarget {
        fun onBitmapLoaded(bitmap: Bitmap)
        fun onBitmapFailed(errorDrawable: Drawable?)
        fun onPrepareLoad(placeHolderDrawable: Drawable?)
    }

    private fun adaptiveScaleListener(
        imageView: ImageView,
        minFullBleedPx: Int,
        onFinished: (() -> Unit)? = null
    ): RequestListener<Drawable> = object : RequestListener<Drawable> {
        override fun onLoadFailed(
            e: GlideException?,
            model: Any?,
            target: Target<Drawable>,
            isFirstResource: Boolean
        ): Boolean {
            imageView.setPadding(0, 0, 0, 0)
            imageView.scaleType = ImageView.ScaleType.CENTER_CROP
            onFinished?.invoke()
            return false
        }

        override fun onResourceReady(
            resource: Drawable,
            model: Any,
            target: Target<Drawable>,
            dataSource: DataSource,
            isFirstResource: Boolean
        ): Boolean {
            val minDim = min(resource.intrinsicWidth, resource.intrinsicHeight)
            imageView.setPadding(0, 0, 0, 0)
            imageView.scaleType = if (minDim in 1 until minFullBleedPx) {
                ImageView.ScaleType.CENTER
            } else {
                ImageView.ScaleType.CENTER_CROP
            }
            onFinished?.invoke()
            return false
        }
    }

    /**
     * Load image into ImageView with quality-aware framing.
     */
    @JvmOverloads
    @JvmStatic
    fun loadImage(
        context: Context,
        url: String?,
        imageView: ImageView,
        onFinished: (() -> Unit)? = null
    ) {
        Glide.with(context)
            .load(url)
            .apply(
                RequestOptions()
                    .downsample(DownsampleStrategy.CENTER_INSIDE)
                    .error(R.drawable.ic_launcher)
            )
            .listener(adaptiveScaleListener(imageView, minFullBleedPx = 128, onFinished = onFinished))
            .into(imageView)
    }

    /**
     * Load bounded-size station thumbnail into ImageView to minimize GPU texture memory
     * while avoiding stretching tiny favicons full-bleed.
     */
    @JvmOverloads
    @JvmStatic
    fun loadStationThumbnail(
        context: Context,
        url: String?,
        imageView: ImageView,
        sizePx: Int = 0,
        onFinished: (() -> Unit)? = null
    ) {
        val targetPx = if (sizePx > 0) {
            sizePx
        } else {
            (THUMBNAIL_DP * context.resources.displayMetrics.density)
                .roundToInt()
                .coerceIn(MIN_THUMBNAIL_FULL_BLEED_PX, MAX_THUMBNAIL_PX)
        }
        Glide.with(context)
            .load(url)
            .apply(
                RequestOptions()
                    .override(targetPx, targetPx)
                    .downsample(DownsampleStrategy.CENTER_INSIDE)
                    .dontAnimate()
                    .error(R.drawable.ic_launcher)
            )
            .listener(
                adaptiveScaleListener(
                    imageView,
                    minFullBleedPx = MIN_THUMBNAIL_FULL_BLEED_PX,
                    onFinished = onFinished
                )
            )
            .into(imageView)
    }

    @JvmStatic
    fun clear(context: Context, imageView: ImageView) {
        Glide.with(context).clear(imageView)
        imageView.tag = null
        imageView.setPadding(0, 0, 0, 0)
        imageView.setImageDrawable(null)
    }

    /**
     * Load image into ImageView bypassing cache (for forced refresh).
     */
    @JvmOverloads
    @JvmStatic
    fun loadImageFresh(
        context: Context,
        url: String?,
        imageView: ImageView,
        onFinished: (() -> Unit)? = null
    ) {
        Glide.with(context)
            .load(url)
            .apply(
                RequestOptions()
                    .downsample(DownsampleStrategy.CENTER_INSIDE)
                    .error(R.drawable.ic_launcher)
                    .diskCacheStrategy(DiskCacheStrategy.NONE)
                    .skipMemoryCache(true)
            )
            .listener(adaptiveScaleListener(imageView, minFullBleedPx = 128, onFinished = onFinished))
            .into(imageView)
    }

    /**
     * Load image into ImageView with transformations for radio station icons.
     */
    @JvmStatic
    fun loadStationIcon(context: Context, url: String?, imageView: ImageView) {
        var options = RequestOptions()
            .error(R.drawable.ic_launcher)
            .transform(CenterCrop())

        options = if (Utils.useCircularIcons(context)) {
            options.transform(CircleCrop())
        } else {
            options.transform(RoundedCorners(ROUNDED_CORNER_RADIUS_PX))
        }

        Glide.with(context)
            .load(url)
            .apply(options)
            .into(imageView)
    }

    /**
     * Load image with specific size and transformations for media browser.
     */
    @JvmStatic
    fun loadStationIconForBrowser(
        context: Context,
        url: String?,
        size: Int,
        useCircular: Boolean,
        target: BitmapTarget
    ) {
        var options = RequestOptions()
            .error(R.drawable.ic_launcher)
            .override(size, size)

        options = if (useCircular) {
            options.transform(CenterCrop(), CircleCrop())
        } else {
            options.transform(CenterCrop(), RoundedCorners(ROUNDED_CORNER_RADIUS_PX))
        }

        Glide.with(context)
            .asBitmap()
            .load(url)
            .apply(options)
            .into(object : CustomTarget<Bitmap>() {
                override fun onResourceReady(
                    resource: Bitmap,
                    transition: Transition<in Bitmap>?
                ) {
                    target.onBitmapLoaded(resource)
                }

                override fun onLoadFailed(errorDrawable: Drawable?) {
                    target.onBitmapFailed(errorDrawable)
                }

                override fun onLoadCleared(placeholder: Drawable?) {
                    target.onPrepareLoad(placeholder)
                }
            })
    }

    /**
     * Cancel image loading for a specific ImageView.
     */
    @JvmStatic
    fun cancelRequest(context: Context, imageView: ImageView) {
        Glide.with(context).clear(imageView)
    }

    /**
     * Cancel image loading for a specific target.
     */
    @JvmStatic
    fun cancelRequest(context: Context, target: CustomTarget<*>) {
        Glide.with(context).clear(target)
    }

    /**
     * Load station icon with offline-first strategy and fallback.
     * Mimics Picasso's NetworkPolicy.OFFLINE behavior.
     */
    @JvmStatic
    fun loadStationIconOfflineFirst(
        context: Context,
        url: String?,
        imageView: ImageView,
        placeholder: Drawable?
    ) {
        val px = TypedValue.applyDimension(
            TypedValue.COMPLEX_UNIT_DIP,
            OFFLINE_ICON_DP,
            context.resources.displayMetrics
        ).toInt()

        val offlineOptions = RequestOptions()
            .placeholder(placeholder)
            .override(px, px) // Force square aspect ratio
            .transform(CenterCrop())
            .diskCacheStrategy(DiskCacheStrategy.DATA)
            .onlyRetrieveFromCache(true)

        val fallbackOptions = RequestOptions()
            .placeholder(placeholder)
            .override(px, px) // Force square aspect ratio
            .transform(CenterCrop())
            .diskCacheStrategy(DiskCacheStrategy.ALL)

        // Create a fallback request using Glide's error() method
        val fallbackRequest = Glide.with(context)
            .load(url)
            .apply(fallbackOptions)

        // First try to load from cache only, with network fallback on error
        Glide.with(context)
            .load(url)
            .apply(offlineOptions)
            .error(fallbackRequest)
            .into(imageView)
    }
}
