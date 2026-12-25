package io.github.antonldev.radiodroid3.proxy

import android.content.DialogInterface
import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.ComposeView
import androidx.compose.ui.platform.ViewCompositionStrategy
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.fragment.app.DialogFragment
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.lifecycleScope
import androidx.preference.PreferenceManager
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import io.github.antonldev.radiodroid3.R
import io.github.antonldev.radiodroid3.RadioDroidApp
import io.github.antonldev.radiodroid3.Utils
import io.github.antonldev.radiodroid3.Utils.parseIntWithDefault
import io.github.antonldev.radiodroid3.ui.theme.RadioDroidTheme
import okhttp3.Request
import java.io.IOException
import java.net.Proxy
import java.util.concurrent.TimeUnit

class ProxySettingsDialog : DialogFragment() {
    private data class TestState(
        val isTesting: Boolean = false,
        val resultText: String = ""
    )

    private val testState = MutableStateFlow(TestState())
    private var proxyTestJob: Job? = null

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?
    ): View {
        dialog?.window?.setBackgroundDrawableResource(android.R.color.transparent)

        val sharedPref = PreferenceManager.getDefaultSharedPreferences(requireContext())
        val initialSettings = ProxySettings.fromPreferences(sharedPref)

        return ComposeView(requireContext()).apply {
            setViewCompositionStrategy(ViewCompositionStrategy.DisposeOnViewTreeLifecycleDestroyed)
            setContent {
                RadioDroidTheme {
                    val currentTestState by testState.collectAsStateWithLifecycle()
                    ProxySettingsContent(
                        initialSettings = initialSettings,
                        isTesting = currentTestState.isTesting,
                        testResult = currentTestState.resultText,
                        onTest = { settings -> testProxy(settings) },
                        onDismiss = { dismissAllowingStateLoss() },
                        onSave = { settings ->
                            val prefs = PreferenceManager.getDefaultSharedPreferences(requireContext())
                            prefs.edit().also { editor ->
                                settings.toPreferences(editor)
                                editor.apply()
                            }
                            (requireActivity().application as RadioDroidApp).rebuildHttpClient()
                            dismissAllowingStateLoss()
                        }
                    )
                }
            }
        }
    }

    override fun onDismiss(dialog: DialogInterface) {
        super.onDismiss(dialog)
        proxyTestJob?.cancel()
    }

    private fun testProxy(proxySettings: ProxySettings) {
        proxyTestJob?.cancel()

        val radioDroidApp = requireActivity().application as RadioDroidApp
        testState.update { it.copy(isTesting = true, resultText = "") }

        val connectionSuccessStr = radioDroidApp.getString(R.string.settings_proxy_working, TEST_ADDRESS)
        val connectionFailedStr = radioDroidApp.getString(R.string.settings_proxy_not_working)
        val connectionInvalidInputStr = radioDroidApp.getString(R.string.settings_proxy_invalid)

        val builder = radioDroidApp.newHttpClientWithoutProxy()
            .connectTimeout(PROXY_TEST_TIMEOUT_SECONDS, TimeUnit.SECONDS)
            .writeTimeout(PROXY_TEST_TIMEOUT_SECONDS, TimeUnit.SECONDS)
            .readTimeout(PROXY_TEST_TIMEOUT_SECONDS, TimeUnit.SECONDS)

        if (!Utils.setOkHttpProxy(builder, proxySettings)) {
            testState.update { it.copy(isTesting = false, resultText = connectionInvalidInputStr) }
            return
        }

        val okHttpClient = builder.build()
        val request = Request.Builder().url(TEST_ADDRESS).build()

        proxyTestJob = lifecycleScope.launch {
            val (succeeded, errorStr) = withContext(Dispatchers.IO) {
                try {
                    okHttpClient.newCall(request).execute().use { response ->
                        if (response.isSuccessful) {
                            true to null
                        } else {
                            false to response.message
                        }
                    }
                } catch (e: IOException) {
                    false to e.message
                }
            }

            val resultText = if (succeeded) {
                connectionSuccessStr
            } else {
                @Suppress("StringFormatMatches")
                runCatching {
                    @android.annotation.SuppressLint("StringFormatMatches")
                    fun formatErr() = String.format(connectionFailedStr, TEST_ADDRESS, errorStr)
                    formatErr()
                }.getOrElse { "$connectionFailedStr ($errorStr)" }
            }
            testState.update { it.copy(isTesting = false, resultText = resultText) }
        }
    }

    companion object {
        private const val TEST_ADDRESS = "http://radio-browser.info"
        private const val PROXY_TEST_TIMEOUT_SECONDS = 10L
    }
}

@Composable
private fun ProxySettingsContent(
    initialSettings: ProxySettings?,
    isTesting: Boolean,
    testResult: String,
    onTest: (ProxySettings) -> Unit,
    onDismiss: () -> Unit,
    onSave: (ProxySettings) -> Unit
) {
    val proxyTypes = remember { listOf(Proxy.Type.DIRECT, Proxy.Type.HTTP, Proxy.Type.SOCKS) }
    var host by remember { mutableStateOf(initialSettings?.host ?: "") }
    var port by remember { mutableStateOf(initialSettings?.port?.takeIf { it > 0 }?.toString() ?: "") }
    var login by remember { mutableStateOf(initialSettings?.login ?: "") }
    var password by remember { mutableStateOf(initialSettings?.password ?: "") }
    var selectedType by remember { mutableStateOf(initialSettings?.type ?: Proxy.Type.DIRECT) }

    fun buildSettings(): ProxySettings = ProxySettings().apply {
        this.host = host
        this.port = parseIntWithDefault(port, 0)
        this.login = login
        this.password = password
        this.type = selectedType
    }

    Surface(
        shape = RoundedCornerShape(28.dp),
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
        tonalElevation = 6.dp
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(24.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Text(
                text = stringResource(R.string.settings_proxy),
                style = MaterialTheme.typography.headlineSmall,
                color = MaterialTheme.colorScheme.onSurface
            )

            SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                proxyTypes.forEachIndexed { index, type ->
                    SegmentedButton(
                        selected = selectedType == type,
                        onClick = { selectedType = type },
                        shape = SegmentedButtonDefaults.itemShape(index = index, count = proxyTypes.size),
                        label = { Text(type.name) }
                    )
                }
            }

            OutlinedTextField(
                value = host,
                onValueChange = { host = it },
                label = { Text(stringResource(R.string.hostname)) },
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )

            OutlinedTextField(
                value = port,
                onValueChange = { port = it },
                label = { Text(stringResource(R.string.port)) },
                singleLine = true,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                modifier = Modifier.fillMaxWidth()
            )

            OutlinedTextField(
                value = login,
                onValueChange = { login = it },
                label = { Text(stringResource(R.string.settings_proxy_login)) },
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )

            OutlinedTextField(
                value = password,
                onValueChange = { password = it },
                label = { Text(stringResource(R.string.settings_proxy_password)) },
                singleLine = true,
                visualTransformation = PasswordVisualTransformation(),
                modifier = Modifier.fillMaxWidth()
            )

            ProxyTestStatusSection(isTesting = isTesting, testResult = testResult)

            Spacer(modifier = Modifier.height(4.dp))

            ProxyDialogActions(
                onTest = { onTest(buildSettings()) },
                onDismiss = onDismiss,
                onSave = { onSave(buildSettings()) }
            )
        }
    }
}

@Composable
private fun ProxyTestStatusSection(isTesting: Boolean, testResult: String) {
    if (isTesting) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp)
            Text(
                text = stringResource(R.string.settings_proxy_action_test),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    } else if (testResult.isNotEmpty()) {
        Text(
            text = testResult,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}

@Composable
private fun ProxyDialogActions(
    onTest: () -> Unit,
    onDismiss: () -> Unit,
    onSave: () -> Unit
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        TextButton(onClick = onTest) {
            Text(stringResource(R.string.settings_proxy_action_test))
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            TextButton(onClick = onDismiss) {
                Text(stringResource(R.string.action_cancel))
            }
            Button(onClick = onSave) {
                Text(stringResource(R.string.action_ok))
            }
        }
    }
}
