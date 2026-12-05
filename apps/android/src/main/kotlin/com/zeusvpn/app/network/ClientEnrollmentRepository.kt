package com.zeusvpn.app.network

import android.os.Build
import android.os.SystemClock
import com.wireguard.crypto.KeyPair
import com.zeusvpn.app.data.EncryptedWireGuardConfigStore
import com.zeusvpn.app.data.ServiceEndpointRepository
import com.zeusvpn.app.vpn.WireGuardProfileBuilder
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.ByteArrayOutputStream
import java.io.InputStream
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URI
import java.util.UUID

data class ClientEnrollmentResult(
    val profileText: String,
    val deviceID: String,
)

class ClientEnrollmentException(
    val errorCode: String,
    message: String,
) : Exception(message)

class PendingEnrollmentExistsException : Exception(
    "An unfinished enrollment is stored securely on this device. Retry it before starting another one."
)

private val pendingEnrollmentClearErrorCodes = setOf(
    "activation_code_invalid",
    "activation_code_expired",
    "activation_code_used",
    "device_conflict",
    "device_not_found",
    "enrollment_status_invalid",
    "device_retry_not_allowed",
    "device_state_invalid",
)

internal fun shouldClearPendingEnrollment(errorCode: String): Boolean =
    errorCode in pendingEnrollmentClearErrorCodes

internal fun shouldRetryProvisioning(
    deviceStatus: String,
    peerStatus: String,
    retryAlreadyRequested: Boolean,
): Boolean = !retryAlreadyRequested && deviceStatus == "error" && peerStatus == "error"

/**
 * Client-side activation. The private key is generated locally and remains inside
 * the encrypted pending record/profile store; only its public key is sent to the API.
 */
class ClientEnrollmentRepository(
    context: android.content.Context,
) {
    private val appContext = context.applicationContext
    private val encryptedStore = EncryptedWireGuardConfigStore(appContext)
    private val endpoints = ServiceEndpointRepository(appContext)

    val isConfigured: Boolean
        get() = endpoints.isConfigured

    fun hasPendingEnrollment(): Boolean = encryptedStore.hasPendingEnrollment()

    fun hasPendingInviteEnrollment(): Boolean =
        loadPendingEnrollment()?.activationCode?.isNotBlank() == true

    suspend fun enroll(
        activationCode: String,
        deviceName: String = Build.MODEL.orEmpty(),
        idToken: String? = null,
    ): ClientEnrollmentResult = withContext(Dispatchers.IO) {
        val safeDeviceName = deviceName.trim().ifBlank { "Android device" }.take(80)
        val cleanIdToken = idToken?.trim()?.takeIf { it.isNotEmpty() }
        val cleanActivationCode = activationCode.trim().ifBlank {
            // Zero-touch consumer path: baked multi-use bootstrap code.
            com.zeusvpn.app.BuildConfig.ZEUS_BOOTSTRAP_CODE.trim()
        }
        val pending = loadPendingEnrollment() ?: createPendingEnrollment(
            activationCode = cleanActivationCode,
            deviceName = safeDeviceName,
            hasCustomerIdentity = cleanIdToken != null,
        )

        try {
            if (cleanActivationCode.isNotBlank() && cleanActivationCode != pending.activationCode) {
                throw PendingEnrollmentExistsException()
            }

            val response = postEnrollment(pending, cleanIdToken)
            var device = response.getJSONObject("device")
            val statusAuthorization = if (pending.activationCode.isNotBlank()) {
                "EnrollmentCode ${pending.activationCode}"
            } else {
                val identityToken = cleanIdToken
                    ?: throw ClientEnrollmentException("customer_identity_required", "برای ادامهٔ ثبت دستگاه دوباره وارد حساب شوید.")
                "Bearer $identityToken"
            }
            device = awaitDeviceActive(device, statusAuthorization)
            val peer = device.getJSONObject("peer")
            val profile = WireGuardProfileBuilder.build(
                clientPrivateKey = pending.privateKey,
                clientIPv4 = peer.getString("assigned_ipv4"),
                clientIPv6 = peer.optString("assigned_ipv6"),
                serverPublicKey = peer.getString("server_public_key"),
                endpointHost = peer.getString("endpoint_host"),
                endpointPort = peer.getInt("endpoint_port"),
            )
            ClientEnrollmentResult(
                profileText = profile,
                deviceID = device.getString("id"),
            )
        } catch (error: ClientEnrollmentException) {
            if (shouldClearPendingEnrollment(error.errorCode)) {
                encryptedStore.clearPendingEnrollment()
            }
            throw error
        }
    }

    fun completeEnrollment() {
        encryptedStore.clearPendingEnrollment()
    }

    private suspend fun awaitDeviceActive(initial: JSONObject, authorization: String): JSONObject {
        val deviceID = initial.getString("id")
        require(deviceID.matches(Regex("^[0-9a-fA-F-]{36}$"))) {
            "The ZEUS API returned an invalid device identifier."
        }
        var current = initial
        var retryRequested = false
        var deadline = SystemClock.elapsedRealtime() + PROVISIONING_TIMEOUT_MS

        while (true) {
            val deviceStatus = current.optString("status")
            val peerStatus = current.optJSONObject("peer")?.optString("status").orEmpty()
            if (deviceStatus == "active" && peerStatus == "active") return current
            if (deviceStatus in setOf("revoking", "revoked") || peerStatus in setOf("revoking", "revoked")) {
                val code = current.optString("last_error").ifBlank { "device_state_invalid" }
                throw ClientEnrollmentException(
                    code,
                    "وضعیت دستگاه اجازه فعال‌سازی مجدد نمی‌دهد؛ وضعیت دستگاه باید در پنل بررسی شود.",
                )
            }
            if (shouldRetryProvisioning(deviceStatus, peerStatus, retryRequested)) {
                retryRequested = true
                current = retryDeviceProvisioning(deviceID, authorization)
                deadline = SystemClock.elapsedRealtime() + PROVISIONING_TIMEOUT_MS
                continue
            }
            if (deviceStatus == "error" || peerStatus == "error") {
                val code = current.optString("last_error").ifBlank { "peer_provision_failed" }
                throw ClientEnrollmentException(
                    code,
                    "سرور نتوانست دستگاه را فعال کند. وضعیت نود یا ظرفیت سرور باید بررسی شود.",
                )
            }
            if (SystemClock.elapsedRealtime() >= deadline) {
                throw ClientEnrollmentException(
                    "provisioning_timeout",
                    "زمان انتظار برای آماده‌سازی دستگاه تمام شد؛ دوباره تلاش کنید.",
                )
            }
            delay(PROVISIONING_POLL_INTERVAL_MS)
            current = getDeviceStatus(deviceID, authorization)
        }
    }

    private fun retryDeviceProvisioning(deviceID: String, authorization: String): JSONObject {
        val url = URI(endpoints.effectiveBaseUrl() + "/v1/client/devices/$deviceID/retry").toURL()
        val connection = (url.openConnection() as HttpURLConnection).apply {
            requestMethod = "POST"
            connectTimeout = CONNECT_TIMEOUT_MS
            readTimeout = READ_TIMEOUT_MS
            setRequestProperty("Authorization", authorization)
            setRequestProperty("Accept", "application/json")
            doInput = true
        }
        try {
            val status = connection.responseCode
            val stream = if (status >= 400) connection.errorStream else connection.inputStream
            val raw = stream?.readUtf8Limited(MAX_RESPONSE_BYTES).orEmpty()
            val json = if (raw.isBlank()) JSONObject() else JSONObject(raw)
            if (status !in 200..299) {
                val error = json.optJSONObject("error")
                throw ClientEnrollmentException(
                    errorCode = error?.optString("code").orEmpty().ifBlank { "http_$status" },
                    message = error?.optString("message").orEmpty().ifBlank { "Retry failed (HTTP $status)." },
                )
            }
            return json.optJSONObject("device") ?: json
        } finally {
            connection.disconnect()
        }
    }

    private fun getDeviceStatus(deviceID: String, authorization: String): JSONObject {
        val url = URI(endpoints.effectiveBaseUrl() + "/v1/client/devices/$deviceID").toURL()
        val connection = (url.openConnection() as HttpURLConnection).apply {
            requestMethod = "GET"
            connectTimeout = CONNECT_TIMEOUT_MS
            readTimeout = READ_TIMEOUT_MS
            setRequestProperty("Authorization", authorization)
            setRequestProperty("Accept", "application/json")
            doInput = true
        }
        try {
            val status = connection.responseCode
            val stream = if (status >= 400) connection.errorStream else connection.inputStream
            val raw = stream?.readUtf8Limited(MAX_RESPONSE_BYTES).orEmpty()
            val json = if (raw.isBlank()) JSONObject() else JSONObject(raw)
            if (status !in 200..299) {
                val error = json.optJSONObject("error")
                throw ClientEnrollmentException(
                    errorCode = error?.optString("code").orEmpty().ifBlank { "http_$status" },
                    message = error?.optString("message").orEmpty().ifBlank { "Status poll failed (HTTP $status)." },
                )
            }
            return json.optJSONObject("device") ?: json
        } finally {
            connection.disconnect()
        }
    }

    private fun createPendingEnrollment(
        activationCode: String,
        deviceName: String,
        hasCustomerIdentity: Boolean,
    ): PendingEnrollment {
        require(
            (activationCode.isNotBlank() && isActivationCodeShapeValid(activationCode)) ||
                (activationCode.isBlank() && hasCustomerIdentity)
        ) {
            "A valid one-time activation code or verified customer session is required."
        }
        require(deviceName.isNotBlank() && deviceName.length <= 80) {
            "Device name is invalid."
        }

        val pair = KeyPair()
        val pending = PendingEnrollment(
            activationCode = activationCode,
            deviceRef = UUID.randomUUID().toString(),
            deviceName = deviceName,
            platform = "android",
            publicKey = pair.publicKey.toBase64(),
            privateKey = pair.privateKey.toBase64(),
            idempotencyKey = UUID.randomUUID().toString(),
        )
        persistPendingEnrollment(pending)
        return pending
    }

    private fun persistPendingEnrollment(pending: PendingEnrollment) {
        val payload = JSONObject()
            .put("activation_code", pending.activationCode)
            .put("device_ref", pending.deviceRef)
            .put("device_name", pending.deviceName)
            .put("platform", pending.platform)
            .put("public_key", pending.publicKey)
            .put("private_key", pending.privateKey)
            .put("idempotency_key", pending.idempotencyKey)
            .toString()
            .toByteArray(Charsets.UTF_8)
        try {
            encryptedStore.savePendingEnrollment(payload)
        } finally {
            payload.fill(0)
        }
    }

    private fun loadPendingEnrollment(): PendingEnrollment? {
        val bytes = encryptedStore.readPendingEnrollment() ?: return null
        return try {
            val json = JSONObject(String(bytes, Charsets.UTF_8))
            PendingEnrollment(
                activationCode = json.optString("activation_code"),
                deviceRef = json.getString("device_ref"),
                deviceName = json.getString("device_name"),
                platform = json.getString("platform"),
                publicKey = json.getString("public_key"),
                privateKey = json.getString("private_key"),
                idempotencyKey = json.getString("idempotency_key"),
            )
        } catch (_: Exception) {
            null
        } finally {
            bytes.fill(0)
        }
    }

    private fun postEnrollment(pending: PendingEnrollment, idToken: String?): JSONObject {
        val url = enrollmentEndpoint()
        val bodyJson = JSONObject()
            .put("device_ref", pending.deviceRef)
            .put("device_name", pending.deviceName)
            .put("platform", pending.platform)
            .put("public_key", pending.publicKey)
        if (pending.activationCode.isNotBlank()) {
            bodyJson.put("activation_code", pending.activationCode)
        }
        if (!idToken.isNullOrBlank()) {
            bodyJson.put("id_token", idToken)
        }
        val body = bodyJson.toString().toByteArray(Charsets.UTF_8)
        val connection = (url.openConnection() as HttpURLConnection).apply {
            requestMethod = "POST"
            connectTimeout = CONNECT_TIMEOUT_MS
            readTimeout = READ_TIMEOUT_MS
            doOutput = true
            doInput = true
            setRequestProperty("Content-Type", "application/json; charset=utf-8")
            setRequestProperty("Accept", "application/json")
            setRequestProperty("Idempotency-Key", pending.idempotencyKey)
            if (!idToken.isNullOrBlank()) {
                setRequestProperty("Authorization", "Bearer $idToken")
            }
        }
        try {
            connection.outputStream.use { it.write(body) }
            val status = connection.responseCode
            val stream = if (status >= 400) connection.errorStream else connection.inputStream
            val raw = stream?.readUtf8Limited(MAX_RESPONSE_BYTES).orEmpty()
            val json = if (raw.isBlank()) JSONObject() else JSONObject(raw)
            if (status !in 200..299) {
                val error = json.optJSONObject("error")
                throw ClientEnrollmentException(
                    errorCode = error?.optString("code").orEmpty().ifBlank { "http_$status" },
                    message = error?.optString("message").orEmpty().ifBlank {
                        "Device activation failed (HTTP $status)."
                    },
                )
            }
            if (status != 202) {
                throw IOException("The ZEUS API returned an unexpected enrollment status.")
            }
            return JSONObject().put("device", json)
        } finally {
            body.fill(0)
            connection.disconnect()
        }
    }

    private fun enrollmentEndpoint(): java.net.URL {
        val configuredBaseUrl = endpoints.effectiveBaseUrl()
        require(configuredBaseUrl.isNotBlank()) {
            "Control Plane URL is not configured. Set the service address in the app or bake ZEUS_API_BASE_URL into the build."
        }
        return URI(configuredBaseUrl + "/v1/client/enroll").toURL()
    }

    private fun isActivationCodeShapeValid(code: String): Boolean =
        code.length == ACTIVATION_CODE_LENGTH &&
            code.all {
                it in 'A'..'Z' || it in 'a'..'z' || it in '0'..'9' || it == '-' || it == '_'
            }

    private data class PendingEnrollment(
        val activationCode: String,
        val deviceRef: String,
        val deviceName: String,
        val platform: String,
        val publicKey: String,
        val privateKey: String,
        val idempotencyKey: String,
    )

    private companion object {
        const val ACTIVATION_CODE_LENGTH = 43
        const val CONNECT_TIMEOUT_MS = 10_000
        const val READ_TIMEOUT_MS = 20_000
        const val PROVISIONING_TIMEOUT_MS = 90_000L
        const val PROVISIONING_POLL_INTERVAL_MS = 3_000L
        const val MAX_RESPONSE_BYTES = 32 * 1024
    }
}

private fun InputStream.readUtf8Limited(maximumBytes: Int): String {
    val output = ByteArrayOutputStream()
    val buffer = ByteArray(4096)
    var total = 0
    while (true) {
        val count = read(buffer)
        if (count < 0) break
        total += count
        if (total > maximumBytes) throw IOException("ZEUS API response is too large.")
        output.write(buffer, 0, count)
    }
    buffer.fill(0)
    val bytes = output.toByteArray()
    return try {
        String(bytes, Charsets.UTF_8)
    } finally {
        bytes.fill(0)
    }
}
