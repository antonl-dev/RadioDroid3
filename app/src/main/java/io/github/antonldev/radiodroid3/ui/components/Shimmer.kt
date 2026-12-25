package io.github.antonldev.radiodroid3.ui.components

import android.widget.ImageView
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ElevatedCard
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.dp
import io.github.antonldev.radiodroid3.R
import io.github.antonldev.radiodroid3.utils.DevicePerformance
import io.github.antonldev.radiodroid3.utils.ImageLoader

private const val SHIMMER_WIDTH_PX = 220f
private const val SHIMMER_END_OFFSET_PX = 520f
private const val SHIMMER_SLOPE = 0.4f
private const val IMAGE_LOADED_THRESHOLD = 0.99f
private const val SKELETON_TITLE_WIDTH_FRACTION = 0.68f
private const val SKELETON_SUBTITLE_WIDTH_FRACTION = 0.42f

@Composable
fun rememberShimmerBrush(
    baseColor: Color,
    highlightColor: Color
): Brush {
    val transition = rememberInfiniteTransition(label = "shimmer")
    val shift by transition.animateFloat(
        initialValue = -SHIMMER_WIDTH_PX,
        targetValue = SHIMMER_END_OFFSET_PX,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 1050, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "shimmerShift"
    )
    return Brush.linearGradient(
        colors = listOf(baseColor, highlightColor, baseColor),
        start = Offset(shift, shift * SHIMMER_SLOPE),
        end = Offset(shift + SHIMMER_WIDTH_PX, (shift + SHIMMER_WIDTH_PX) * SHIMMER_SLOPE)
    )
}

/**
 * Displays a station icon/artwork with a shimmer placeholder only while the image
 * itself is actively loading, and caches the loaded tag on [ImageView] to prevent
 * redundant Glide rebinds on recomposition.
 */
@Composable
fun StationArtworkBox(
    url: String?,
    modifier: Modifier = Modifier,
    useThumbnail: Boolean = true,
    forceFresh: Boolean = false,
    @Suppress("UNUSED_PARAMETER")
    defaultScaleType: ImageView.ScaleType = ImageView.ScaleType.CENTER_CROP,
    fallbackBackground: Color = MaterialTheme.colorScheme.surfaceContainerHigh,
    @Suppress("UNUSED_PARAMETER")
    enableReset: Boolean = false,
    fillBounds: Boolean = false
) {
    val context = LocalContext.current
    val appContext = context.applicationContext
    val shimmerEnabled = remember(appContext) { DevicePerformance.isShimmerEnabled(appContext) }
    val fadeEnabled = remember(appContext) { DevicePerformance.isFadeEnabled(appContext) }
    val cleanUrl = url?.takeIf { it.isNotBlank() }

    if (cleanUrl == null) {
        Box(modifier = modifier.background(fallbackBackground)) {
            StationArtworkFallback()
        }
        return
    }

    val (artworkState, wasInitiallyCached) = rememberStationArtworkState(
        appContext = appContext,
        cleanUrl = cleanUrl,
        useThumbnail = useThumbnail,
        forceFresh = forceFresh
    )

    val isLoading = artworkState == null
    val imageAlpha by animateFloatAsState(
        targetValue = if (isLoading) 0f else 1f,
        animationSpec = tween(
            durationMillis = if (!fadeEnabled || wasInitiallyCached) 0 else 200
        ),
        label = "artworkFade"
    )

    val shimmerBrush = if (shimmerEnabled && (isLoading || imageAlpha < IMAGE_LOADED_THRESHOLD)) {
        rememberShimmerBrush(
            baseColor = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.08f),
            highlightColor = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.22f)
        )
    } else {
        null
    }

    Box(
        modifier = modifier.let { mod ->
            if (shimmerBrush != null) mod.background(shimmerBrush)
            else mod.background(fallbackBackground)
        }
    ) {
        val layerModifier = if (!wasInitiallyCached && imageAlpha < IMAGE_LOADED_THRESHOLD) {
            Modifier.fillMaxSize().graphicsLayer { alpha = imageAlpha }
        } else {
            Modifier.fillMaxSize()
        }
        when (val state = artworkState) {
            is ImageLoader.ComposeArtworkState.Loaded -> {
                Image(
                    bitmap = state.bitmap,
                    contentDescription = null,
                    contentScale = if (state.isTiny && !fillBounds) ContentScale.Inside else ContentScale.Crop,
                    modifier = layerModifier
                )
            }
            ImageLoader.ComposeArtworkState.Failed -> StationArtworkFallback(modifier = layerModifier)
            null -> Unit
        }
    }
}

@Composable
private fun rememberStationArtworkState(
    appContext: android.content.Context,
    cleanUrl: String,
    useThumbnail: Boolean,
    forceFresh: Boolean
): Pair<ImageLoader.ComposeArtworkState?, Boolean> {
    val cacheKey = remember(cleanUrl, useThumbnail) { "$cleanUrl|thumb=$useThumbnail" }
    val initialCached = remember(cacheKey, forceFresh) {
        if (forceFresh) null else ImageLoader.getCachedComposeArtwork(cacheKey)
    }
    var artworkState by remember(cacheKey, forceFresh) { mutableStateOf(initialCached) }
    DisposableEffect(cacheKey, forceFresh) {
        if (!forceFresh && artworkState != null) {
            onDispose { }
        } else {
            val target = ImageLoader.loadComposeArtwork(
                context = appContext,
                request = ImageLoader.ComposeArtworkRequest(
                    url = cleanUrl,
                    cacheKey = cacheKey,
                    useThumbnail = useThumbnail,
                    forceFresh = forceFresh
                ),
                onResult = { result -> artworkState = result }
            )
            onDispose { ImageLoader.cancelRequest(appContext, target) }
        }
    }
    return artworkState to (initialCached != null)
}

@Composable
private fun StationArtworkFallback(modifier: Modifier = Modifier.fillMaxSize()) {
    Image(
        painter = painterResource(R.drawable.ic_launcher),
        contentDescription = null,
        contentScale = ContentScale.Crop,
        modifier = modifier
    )
}

@Composable
fun StationRowSkeletonList(
    count: Int = 8,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val shimmerEnabled = remember(context) { DevicePerformance.isShimmerEnabled(context) }
    val shimmerBrush = if (shimmerEnabled) {
        rememberShimmerBrush(
            baseColor = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.08f),
            highlightColor = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.20f)
        )
    } else {
        null
    }
    val staticColor = MaterialTheme.colorScheme.surfaceContainerHigh

    fun Modifier.skeletonFill(): Modifier =
        if (shimmerBrush != null) background(shimmerBrush) else background(staticColor)

    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
        userScrollEnabled = false
    ) {
        items(count) {
            ElevatedCard(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(16.dp)
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 14.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(42.dp)
                            .clip(RoundedCornerShape(10.dp))
                            .skeletonFill()
                    )
                    Column(
                        modifier = Modifier.weight(1f),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth(SKELETON_TITLE_WIDTH_FRACTION)
                                .height(14.dp)
                                .clip(RoundedCornerShape(4.dp))
                                .skeletonFill()
                        )
                        Box(
                            modifier = Modifier
                                .fillMaxWidth(SKELETON_SUBTITLE_WIDTH_FRACTION)
                                .height(11.dp)
                                .clip(RoundedCornerShape(4.dp))
                                .skeletonFill()
                        )
                    }
                }
            }
        }
    }
}
