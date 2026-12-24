package io.github.antonldev.radiodroid3

import android.content.Intent
import android.os.Bundle
import android.text.TextUtils
import android.util.Log
import android.widget.Toast
import androidx.fragment.app.Fragment
import androidx.lifecycle.lifecycleScope
import androidx.localbroadcastmanager.content.LocalBroadcastManager
import androidx.preference.PreferenceManager
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

open class FragmentBase : Fragment() {
    private var relativeUrl: String? = null
    private var urlResult: String? = null
    private var isCreated = false
    private var downloadJob: Job? = null
    var isDownloading: Boolean = false
        private set

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        isCreated = true

        if (relativeUrl == null) {
            relativeUrl = arguments?.getString("url")
        }

        DownloadUrl(false)
    }

    override fun onDestroy() {
        downloadJob?.cancel()
        super.onDestroy()
    }

    protected fun getUrlResult(): String? = urlResult

    protected fun hasUrl(): Boolean = !TextUtils.isEmpty(relativeUrl)

    @JvmOverloads
    fun DownloadUrl(forceUpdate: Boolean, displayProgress: Boolean = true) {
        if (!isCreated) {
            return
        }
        downloadJob?.cancel()
        downloadJob = null

        val ctx = context ?: return
        val act = activity ?: return
        val url = relativeUrl

        val sharedPref = PreferenceManager.getDefaultSharedPreferences(ctx)
        val showBroken = sharedPref.getBoolean("show_broken", false)

        if (BuildConfig.DEBUG) {
            Log.d(TAG, "Download relativeUrl:$url")
        }

        if (url != null && TextUtils.isGraphic(url)) {
            val radioDroidApp = act.application as RadioDroidApp
            val httpClient = radioDroidApp.httpClient

            var job: Job? = null
            job = lifecycleScope.launch(start = CoroutineStart.LAZY) {
                isDownloading = true
                DownloadStarted()
                var showedLoading = false
                try {
                    val cached = if (!forceUpdate) {
                        withContext(Dispatchers.IO) {
                            Utils.getCacheFile(act, url)
                        }
                    } else {
                        null
                    }

                    val result = if (cached != null) {
                        cached
                    } else {
                        if (displayProgress) {
                            showedLoading = true
                            val tabsParent = parentFragment as? FragmentTabs
                            if (tabsParent != null) {
                                tabsParent.syncCurrentTabLoading()
                            } else {
                                context?.let { currentCtx ->
                                    LocalBroadcastManager.getInstance(currentCtx)
                                        .sendBroadcast(Intent(ActivityMain.ACTION_SHOW_LOADING))
                                }
                            }
                        }

                        withContext(Dispatchers.IO) {
                            val params = hashMapOf("hidebroken" to (!showBroken).toString())
                            Utils.downloadFeedRelative(httpClient, act, url, forceUpdate, params)
                        }
                    }

                    if (BuildConfig.DEBUG) {
                        Log.d(TAG, "Download relativeUrl finished:$url")
                    }
                    if (result != null) {
                        if (BuildConfig.DEBUG) {
                            Log.d(TAG, "Download relativeUrl OK:$url")
                        }
                        urlResult = result
                        withContext(Dispatchers.Default) {
                            processResultInBackground(result)
                        }
                        RefreshListGui()
                    } else {
                        try {
                            Toast.makeText(
                                context,
                                resources.getText(R.string.error_list_update),
                                Toast.LENGTH_SHORT
                            ).show()
                        } catch (e: Exception) {
                            Log.e("ERR", e.toString())
                        }
                    }
                } finally {
                    if (downloadJob === job) {
                        downloadJob = null
                        isDownloading = false
                        DownloadFinished()
                        val tabsParent = parentFragment as? FragmentTabs
                        if (tabsParent != null) {
                            tabsParent.syncCurrentTabLoading()
                        } else if (showedLoading) {
                            context?.let { currentCtx ->
                                LocalBroadcastManager.getInstance(currentCtx)
                                    .sendBroadcast(Intent(ActivityMain.ACTION_HIDE_LOADING))
                            }
                        }
                    }
                }
            }
            downloadJob = job
            job.start()
        } else {
            RefreshListGui()
        }
    }

    protected open suspend fun processResultInBackground(rawResult: String) {
    }

    protected open fun RefreshListGui() {
    }

    protected open fun DownloadStarted() {
    }

    protected open fun DownloadFinished() {
    }

    companion object {
        private const val TAG = "FragmentBase"
    }
}
