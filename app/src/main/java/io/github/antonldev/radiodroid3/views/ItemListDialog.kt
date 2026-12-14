package io.github.antonldev.radiodroid3.views

import android.app.Activity
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.BottomSheetDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ListItem
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.ComposeView
import androidx.compose.ui.platform.ViewCompositionStrategy
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.google.android.material.bottomsheet.BottomSheetDialog
import io.github.antonldev.radiodroid3.ui.theme.RadioDroidTheme

object ItemListDialog {

    fun interface Callback {
        fun onItemSelected(resourceId: Int)
    }

    @OptIn(ExperimentalMaterial3Api::class)
    @JvmStatic
    fun create(activity: Activity, resourceIds: IntArray, callback: Callback): BottomSheetDialog {
        val bottomSheetDialog = BottomSheetDialog(activity)
        val composeView = ComposeView(activity).apply {
            setViewCompositionStrategy(ViewCompositionStrategy.DisposeOnViewTreeLifecycleDestroyed)
            setContent {
                RadioDroidTheme {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .navigationBarsPadding()
                            .padding(bottom = 12.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        BottomSheetDefaults.DragHandle()
                        resourceIds.forEach { resourceId ->
                            ListItem(
                                headlineContent = {
                                    Text(
                                        text = stringResource(resourceId),
                                        style = MaterialTheme.typography.bodyLarge
                                    )
                                },
                                colors = ListItemDefaults.colors(containerColor = Color.Transparent),
                                modifier = Modifier.clickable {
                                    callback.onItemSelected(resourceId)
                                    bottomSheetDialog.dismiss()
                                }
                            )
                        }
                    }
                }
            }
        }
        bottomSheetDialog.setContentView(composeView)
        return bottomSheetDialog
    }
}
