package io.github.antonldev.radiodroid3.ui.components

import android.widget.ImageView
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import io.github.antonldev.radiodroid3.R
import io.github.antonldev.radiodroid3.utils.DevicePerformance
import io.github.antonldev.radiodroid3.utils.ImageLoader

@Composable
fun rememberShimmerBrush(
    baseColor: Color,
    highlightColor: Color
): Brush {
    val transition = rememberInfiniteTransition(label = "shimmer")
    val shift by transition.animateFloat(
        initialValue = -220f,
        targetValue = 520f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 1050, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "shimmerShift"
    )
    return Brush.linearGradient(
        colors = listOf(baseColor, highlightColor, baseColor),
        start = Offset(shift, shift * 0.4f),
        end = Offset(shift + 220f, (shift + 220f) * 0.4f)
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
    defaultScaleType: ImageView.ScaleType = ImageView.ScaleType.CENTER_CROP,
    fallbackBackground: Color = MaterialTheme.colorScheme.surfaceContainerHigh,
    enableReset: Boolean = false
) {
    val context = LocalContext.current
    val isLowMemory = remember(context) { DevicePerformance.isLowMemoryDevice(context) }
    val targetTag = remember(url, forceFresh) {
        when {
            url.isNullOrBlank() -> "fallback"
            forceFresh -> "${url}_fresh"
            else -> url
        }
    }
    var isImageLoading by remember(targetTag) { mutableStateOf(!url.isNullOrBlank()) }
    val imageAlpha by animateFloatAsState(
        targetValue = if (isImageLoading) 0f else 1f,
        animationSpec = tween(durationMillis = if (isLowMemory) 1 else 220),
        label = "artworkFade"
    )

    val shimmerBrush = if (!isLowMemory && (isImageLoading || imageAlpha < 0.99f)) {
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
        AndroidView(
            modifier = Modifier
                .fillMaxSize()
                .graphicsLayer { alpha = imageAlpha },
            factory = { ctx ->
                ImageView(ctx).apply {
                    scaleType = defaultScaleType
                }
            },
            onReset = if (enableReset) {
                { iv -> ImageLoader.clear(context, iv) }
            } else {
                null
            },
            update = { iv ->
                if (iv.tag == targetTag) return@AndroidView
                iv.tag = targetTag
                if (!url.isNullOrBlank()) {
                    isImageLoading = true
                    val onDone = { isImageLoading = false }
                    when {
                        forceFresh -> ImageLoader.loadImageFresh(context, url, iv, onFinished = onDone)
                        useThumbnail -> ImageLoader.loadStationThumbnail(context, url, iv, onFinished = onDone)
                        else -> ImageLoader.loadImage(context, url, iv, onFinished = onDone)
                    }
                } else {
                    isImageLoading = false
                    iv.setPadding(0, 0, 0, 0)
                    iv.scaleType = defaultScaleType
                    iv.setImageResource(R.drawable.ic_launcher)
                }
            }
        )
    }
}

@Composable
fun StationRowSkeletonList(
    count: Int = 8,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val isLowMemory = remember(context) { DevicePerformance.isLowMemoryDevice(context) }
    val shimmerBrush = if (!isLowMemory) {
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
                                .fillMaxWidth(0.68f)
                                .height(14.dp)
                                .clip(RoundedCornerShape(4.dp))
                                .skeletonFill()
                        )
                        Box(
                            modifier = Modifier
                                .fillMaxWidth(0.42f)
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
