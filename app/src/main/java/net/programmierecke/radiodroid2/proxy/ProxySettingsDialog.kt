package net.programmierecke.radiodroid2.proxy

import android.app.Dialog
import android.content.DialogInterface
import android.os.Bundle
import android.view.View
import android.widget.ArrayAdapter
import android.widget.EditText
import android.widget.TextView
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.widget.AppCompatSpinner
import androidx.fragment.app.DialogFragment
import androidx.lifecycle.lifecycleScope
import androidx.preference.PreferenceManager
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import net.programmierecke.radiodroid2.R
import net.programmierecke.radiodroid2.RadioDroidApp
import net.programmierecke.radiodroid2.Utils
import net.programmierecke.radiodroid2.Utils.parseIntWithDefault
import okhttp3.Request
import java.io.IOException
import java.net.Proxy
import java.util.concurrent.TimeUnit

class ProxySettingsDialog : DialogFragment() {

    private lateinit var editProxyHost: EditText
    private lateinit var editProxyPort: EditText
    private lateinit var spinnerProxyType: AppCompatSpinner
    private lateinit var editLogin: EditText
    private lateinit var editProxyPassword: EditText
    private lateinit var textProxyTestResult: TextView

    private lateinit var proxyTypeAdapter: ArrayAdapter<Proxy.Type>
    private var proxyTestJob: Job? = null

    override fun onCreateDialog(savedInstanceState: Bundle?): Dialog {
        val activity = requireActivity()
        val builder = AlertDialog.Builder(activity)
        val inflater = activity.layoutInflater

        val layout: View = inflater.inflate(R.layout.dialog_proxy_settings, null)

        editProxyHost = layout.findViewById(R.id.edit_proxy_host)
        editProxyPort = layout.findViewById(R.id.edit_proxy_port)
        spinnerProxyType = layout.findViewById(R.id.spinner_proxy_type)
        editLogin = layout.findViewById(R.id.edit_proxy_login)
        editProxyPassword = layout.findViewById(R.id.edit_proxy_password)
        textProxyTestResult = layout.findViewById(R.id.text_test_proxy_result)

        proxyTypeAdapter = ArrayAdapter(
            requireContext(),
            android.R.layout.simple_spinner_item,
            arrayOf(Proxy.Type.DIRECT, Proxy.Type.HTTP, Proxy.Type.SOCKS)
        )
        spinnerProxyType.adapter = proxyTypeAdapter

        val sharedPref = PreferenceManager.getDefaultSharedPreferences(requireContext())
        ProxySettings.fromPreferences(sharedPref)?.let { proxySettings ->
            editProxyHost.setText(proxySettings.host)
            editProxyPort.setText(proxySettings.port.toString())
            editLogin.setText(proxySettings.login)
            editProxyPassword.setText(proxySettings.password)
            spinnerProxyType.setSelection(proxyTypeAdapter.getPosition(proxySettings.type))
        }

        val dialog = builder.setView(layout)
            .setPositiveButton(R.string.action_ok) { _, _ ->
                val prefs = PreferenceManager.getDefaultSharedPreferences(requireContext())
                val editor = prefs.edit()
                val proxySettings = createProxySettings()
                proxySettings.toPreferences(editor)
                editor.apply()

                val radioDroidApp = requireActivity().application as RadioDroidApp
                radioDroidApp.rebuildHttpClient()
            }
            .setNegativeButton(R.string.action_cancel) { _, _ ->
                getDialog()?.cancel()
            }
            .setNeutralButton(R.string.settings_proxy_action_test, null)
            .create()

        dialog.setOnShowListener {
            val button = dialog.getButton(AlertDialog.BUTTON_NEUTRAL)
            button.setOnClickListener {
                testProxy(createProxySettings())
            }
        }

        return dialog
    }

    override fun onDismiss(dialog: DialogInterface) {
        super.onDismiss(dialog)
        proxyTestJob?.cancel()
    }

    private fun createProxySettings(): ProxySettings {
        return ProxySettings().apply {
            host = editProxyHost.text.toString()
            port = parseIntWithDefault(editProxyPort.text.toString(), 0)
            login = editLogin.text.toString()
            password = editProxyPassword.text.toString()
            type = proxyTypeAdapter.getItem(spinnerProxyType.selectedItemPosition) ?: Proxy.Type.DIRECT
        }
    }

    private fun testProxy(proxySettings: ProxySettings) {
        proxyTestJob?.cancel()

        val radioDroidApp = requireActivity().application as RadioDroidApp
        textProxyTestResult.text = ""

        val connectionSuccessStr = radioDroidApp.getString(R.string.settings_proxy_working, TEST_ADDRESS)
        val connectionFailedStr = radioDroidApp.getString(R.string.settings_proxy_not_working)
        val connectionInvalidInputStr = radioDroidApp.getString(R.string.settings_proxy_invalid)

        val builder = radioDroidApp.newHttpClientWithoutProxy()
            .connectTimeout(10, TimeUnit.SECONDS)
            .writeTimeout(10, TimeUnit.SECONDS)
            .readTimeout(10, TimeUnit.SECONDS)

        if (!Utils.setOkHttpProxy(builder, proxySettings)) {
            textProxyTestResult.text = connectionInvalidInputStr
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

            textProxyTestResult.text = if (succeeded) {
                connectionSuccessStr
            } else {
                String.format(connectionFailedStr, TEST_ADDRESS, errorStr)
            }
        }
    }

    companion object {
        private const val TEST_ADDRESS = "http://radio-browser.info"
    }
}
