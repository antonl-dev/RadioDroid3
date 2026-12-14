package io.github.antonldev.radiodroid3.history

import android.content.ActivityNotFoundException
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Bundle
import android.text.format.DateUtils
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.ImageView
import android.widget.Toast
import androidx.appcompat.content.res.AppCompatResources
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.BottomSheetDefaults
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.ComposeView
import androidx.compose.ui.platform.ViewCompositionStrategy
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import com.bumptech.glide.Glide
import com.bumptech.glide.request.RequestOptions
import com.google.android.material.bottomsheet.BottomSheetDialogFragment
import io.github.antonldev.radiodroid3.R
import io.github.antonldev.radiodroid3.ui.components.showMaterialConfirmDialog
import io.github.antonldev.radiodroid3.ui.theme.RadioDroidTheme
import java.text.DateFormat

class TrackHistoryInfoDialog(private val historyEntry: TrackHistoryEntry) : BottomSheetDialogFragment() {

    @OptIn(ExperimentalMaterial3Api::class)
    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?
    ): View {
        val dateText = DateFormat.getDateInstance().format(historyEntry.startTime)
        val durationText = if (historyEntry.endTime.after(historyEntry.startTime)) {
            DateUtils.formatElapsedTime((historyEntry.endTime.time - historyEntry.startTime.time) / 1000)
        } else {
            ""
        }

        return ComposeView(requireContext()).apply {
            setViewCompositionStrategy(ViewCompositionStrategy.DisposeOnViewTreeLifecycleDestroyed)
            setContent {
                RadioDroidTheme {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .navigationBarsPadding()
                            .padding(horizontal = 24.dp)
                            .padding(bottom = 24.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        BottomSheetDefaults.DragHandle()

                        Surface(
                            modifier = Modifier.size(160.dp),
                            shape = RoundedCornerShape(20.dp),
                            tonalElevation = 2.dp
                        ) {
                            AndroidView(
                                modifier = Modifier.fillMaxSize(),
                                factory = { ctx ->
                                    ImageView(ctx).apply {
                                        scaleType = ImageView.ScaleType.CENTER_CROP
                                    }
                                },
                                update = { imageView ->
                                    val placeholder = AppCompatResources.getDrawable(
                                        imageView.context,
                                        R.drawable.ic_photo_24dp
                                    )
                                    Glide.with(imageView)
                                        .load(historyEntry.artUrl)
                                        .apply(RequestOptions().placeholder(placeholder))
                                        .into(imageView)
                                }
                            )
                        }

                        if (historyEntry.track.isNotBlank()) {
                            Text(
                                text = historyEntry.track,
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.SemiBold,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        if (historyEntry.artist.isNotBlank()) {
                            Text(
                                text = historyEntry.artist,
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        Text(
                            text = if (durationText.isNotEmpty()) "$dateText • $durationText" else dateText,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            FilledTonalButton(
                                onClick = { copyTrackInfo() },
                                modifier = Modifier.weight(1f)
                            ) {
                                Text(stringResource(R.string.action_copy_info))
                            }
                            Button(
                                onClick = { openLyrics() },
                                modifier = Modifier.weight(1f)
                            ) {
                                Text(stringResource(R.string.action_lyrics))
                            }
                        }
                    }
                }
            }
        }
    }

    private fun copyTrackInfo() {
        val ctx = requireContext()
        val clipboard = ctx.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
        if (clipboard != null) {
            val clip = ClipData.newPlainText("Track info", "${historyEntry.artist} ${historyEntry.track}")
            clipboard.setPrimaryClip(clip)
            Toast.makeText(ctx, R.string.notify_track_info_copied, Toast.LENGTH_SHORT).show()
        }
    }

    private fun openLyrics() {
        val ctx = requireContext()
        if (isQuickLyricInstalled()) {
            ctx.startActivity(
                Intent("com.geecko.QuickLyric.getLyrics")
                    .putExtra("TAGS", arrayOf(historyEntry.artist, historyEntry.track))
            )
        } else {
            showMaterialConfirmDialog(
                context = ctx,
                message = getString(R.string.alert_install_lyrics_app),
                confirmText = getString(R.string.yes),
                cancelText = getString(R.string.no)
            ) {
                try {
                    ctx.startActivity(
                        Intent(Intent.ACTION_VIEW, Uri.parse("market://details?id=com.geecko.QuickLyric"))
                    )
                } catch (_: ActivityNotFoundException) {
                    try {
                        ctx.startActivity(
                            Intent(
                                Intent.ACTION_VIEW,
                                Uri.parse("https://play.google.com/store/apps/details?id=com.geecko.QuickLyric")
                            )
                        )
                    } catch (_: ActivityNotFoundException) {
                        Toast.makeText(ctx, R.string.notify_open_link_failure, Toast.LENGTH_LONG).show()
                    }
                }
            }
        }
    }

    private fun isQuickLyricInstalled(): Boolean {
        val pm = requireContext().packageManager
        return try {
            pm.getPackageInfo("com.geecko.QuickLyric", PackageManager.GET_ACTIVITIES)
            true
        } catch (_: PackageManager.NameNotFoundException) {
            false
        }
    }
}
