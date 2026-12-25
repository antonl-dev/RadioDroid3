package io.github.antonldev.radiodroid3

import android.os.Bundle
import android.text.TextUtils
import android.util.Log
import android.widget.Toast
import androidx.fragment.app.Fragment
import androidx.lifecycle.lifecycleScope
import androidx.preference.PreferenceManager
import io.github.antonldev.radiodroid3.utils.LoadingState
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

        val ctx = context
        val act = activity
        if (ctx == null || act == null) {
            return
        }
        val url = relativeUrl

        val sharedPref = PreferenceManager.getDefaultSharedPreferences(ctx)
        val showBroken = sharedPref.getBoolean("show_broken", false)

        if (BuildConfig.DEBUG) {
            Log.d(TAG, "Download relativeUrl:$url")
        }

        if (url == null || !TextUtils.isGraphic(url)) {
            refreshListGui()
        } else {
            launchDownloadJob(act, url, forceUpdate, showBroken, displayProgress)
        }
    }

    private fun launchDownloadJob(
        act: android.app.Activity,
        url: String,
        forceUpdate: Boolean,
        showBroken: Boolean,
        displayProgress: Boolean
    ) {

        val loadingKey = "fragment_base_${hashCode()}"
        var job: Job? = null
        job = lifecycleScope.launch(start = CoroutineStart.LAZY) {
            isDownloading = true
            DownloadStarted()
            var showedLoading = false
            try {
                val result = fetchUrlResult(
                    act = act,
                    url = url,
                    forceUpdate = forceUpdate,
                    showBroken = showBroken
                ) {
                    if (displayProgress) {
                        showedLoading = true
                        setLoadingIndicator(loadingKey, true)
                    }
                }

                if (BuildConfig.DEBUG) {
                    Log.d(TAG, "Download relativeUrl finished:$url")
                }
                handleDownloadResult(url, result)
            } finally {
                if (downloadJob === job) {
                    downloadJob = null
                    isDownloading = false
                    DownloadFinished()
                    if (showedLoading || parentFragment is FragmentTabs) {
                        setLoadingIndicator(loadingKey, false)
                    }
                }
            }
        }
        downloadJob = job
        job.start()
    }

    private suspend fun fetchUrlResult(
        act: android.app.Activity,
        url: String,
        forceUpdate: Boolean,
        showBroken: Boolean,
        onBeforeNetwork: () -> Unit
    ): String? {
        if (!forceUpdate) {
            val cached = withContext(Dispatchers.IO) { Utils.getCacheFile(act, url) }
            if (cached != null) return cached
        }
        onBeforeNetwork()
        val app = act.application as RadioDroidApp
        return withContext(Dispatchers.IO) {
            val params = hashMapOf("hidebroken" to (!showBroken).toString())
            Utils.downloadFeedRelative(app.httpClient, act, url, forceUpdate, params)
        }
    }

    private suspend fun handleDownloadResult(url: String, result: String?) {
        if (result == null) {
            context?.let { fragmentCtx ->
                Toast.makeText(
                    fragmentCtx,
                    fragmentCtx.getText(R.string.error_list_update),
                    Toast.LENGTH_SHORT
                ).show()
            }
            return
        }
        if (BuildConfig.DEBUG) {
            Log.d(TAG, "Download relativeUrl OK:$url")
        }
        urlResult = result
        withContext(Dispatchers.Default) {
            processResultInBackground(result)
        }
        refreshListGui()
    }

    private fun setLoadingIndicator(loadingKey: String, active: Boolean) {
        val tabsParent = parentFragment as? FragmentTabs
        if (tabsParent != null) {
            tabsParent.syncCurrentTabLoading()
        } else {
            LoadingState.setActive(loadingKey, active)
        }
    }

    protected open suspend fun processResultInBackground(rawResult: String) {
    }

    protected open fun refreshListGui() {
    }

    protected open fun DownloadStarted() {
    }

    protected open fun DownloadFinished() {
    }

    companion object {
        private const val TAG = "FragmentBase"
    }
}
