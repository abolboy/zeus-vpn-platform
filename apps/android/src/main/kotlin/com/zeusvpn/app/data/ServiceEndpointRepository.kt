package com.zeusvpn.app.data

import android.content.Context
import com.zeusvpn.app.BuildConfig
import java.net.URI

/**
 * Public Control Plane base URL used for device enrollment.
 *
 * Preference order:
 * 1) runtime value saved on-device (operator/first-run setup)
 * 2) BuildConfig.ZEUS_API_BASE_URL from the CI/release build
 *
 * This is not a secret. WireGuard private keys never leave the device store.
 *
 * Staging may use plain HTTP (for example http://host:8080). Production should use HTTPS.
 */
class ServiceEndpointRepository(context: Context) {
    private val prefs = context.applicationContext
        .getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    fun effectiveBaseUrl(): String {
        val saved = prefs.getString(KEY_BASE_URL, null)
            ?.trim()
            ?.trimEnd('/')
            .orEmpty()
        if (isValidBaseUrl(saved)) return saved

        val builtIn = BuildConfig.ZEUS_API_BASE_URL.trim().trimEnd('/')
        return if (isValidBaseUrl(builtIn)) builtIn else ""
    }

    val isConfigured: Boolean
        get() = isValidBaseUrl(effectiveBaseUrl())

    fun savedBaseUrl(): String =
        prefs.getString(KEY_BASE_URL, null)?.trim()?.trimEnd('/').orEmpty()

    fun setBaseUrl(raw: String) {
        val clean = raw.trim().trimEnd('/')
        require(isValidBaseUrl(clean)) {
            "Control Plane URL must be a valid http(s) origin (http://host[:port] or https://host[:port])."
        }
        prefs.edit().putString(KEY_BASE_URL, clean).apply()
    }

    fun clearBaseUrl() {
        prefs.edit().remove(KEY_BASE_URL).apply()
    }

    companion object {
        private const val PREFS_NAME = "zeus_service_endpoint"
        private const val KEY_BASE_URL = "control_plane_base_url"

        fun isValidBaseUrl(value: String): Boolean {
            if (value.isBlank() || value.length > 512) return false
            return runCatching {
                val uri = URI(value)
                val scheme = uri.scheme?.lowercase()
                (scheme == "https" || scheme == "http") &&
                    !uri.host.isNullOrBlank() &&
                    uri.userInfo == null &&
                    uri.query == null &&
                    uri.fragment == null &&
                    (uri.path.isNullOrEmpty() || uri.path == "/")
            }.getOrDefault(false)
        }

        /** Kept for older call sites/tests; prefers HTTPS but also accepts HTTP staging URLs. */
        fun isValidHttpsBaseUrl(value: String): Boolean = isValidBaseUrl(value)
    }
}
