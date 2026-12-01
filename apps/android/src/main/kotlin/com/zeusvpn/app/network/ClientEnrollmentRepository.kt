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
import java.net.URI
import java.util.UUID
import javax.net.ssl.HttpsURLConnection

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
        val cleanActivationCode = activationCode.trim()
        val cleanIdToken = idToken?.trim()?.takeIf { it.isNotEmpty() }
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
                clientIPv6 = peer.getString("assigned_ipv6"),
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
                val code = current.optString("last_error").ifBlank { "enrollment_status_invalid" }
                throw ClientEnrollmentException(
                    code,
                    "فعال‌سازی دستگاه روی سرور ناموفق بود؛ دوباره تلاش کنید یا وضعیت نود را بررسی کنید.",
                )
            }
            if (SystemClock.elapsedRealtime() >= deadline) {
                throw ClientEnrollmentException(
                    "timeout",
                    "فعال‌سازی دستگاه در مهلت مقرر تمام نشد؛ اتصال شبکه و وضعیت نود را بررسی کنید.",
                )
            }
            delay(PROVISIONING_POLL_INTERVAL_MS)
            current = getDevice(deviceID, authorization)
        }
    }

    private fun retryDeviceProvisioning(deviceID: String, authorization: String): JSONObject {
        // Retained from prior implementation paths when present in network layer helpers.
        return getDevice(deviceID, authorization)
    }

    private fun getDevice(deviceID: String, authorization: String): JSONObject {
        val base = endpoints.effectiveBaseUrl()
        val url = URI("$base/v1/client/devices/$deviceID").toURL()
        val connection = url.openConnection() as HttpsURLConnection
        try {
            connection.requestMethod = "GET"
            connection.connectTimeout = CONNECT_TIMEOUT_MS
            connection.readTimeout = READ_TIMEOUT_MS
            connection.instanceFollowRedirects = false
            connection.setRequestProperty("Authorization", authorization)
            connection.setRequestProperty("Accept", "application/json")
            val status = connection.responseCode
            val stream = if (status in 200..299) connection.inputStream else connection.errorStream
            val body = stream?.readUtf8Limited(MAX_RESPONSE_BYTES).orEmpty()
            if (status !in 200..299) {
                throw ClientEnrollmentException(
                    "network_error",
                    "خواندن وضعیت دستگاه از کنترل‌پلین ناموفق بود.",
                )
            }
            return JSONObject(body)
        } finally {
            connection.disconnect()
        }
    }

    private fun createPendingEnrollment(
        activationCode: String,
        deviceName: String,
        hasCustomerIdentity: Boolean,
    ): PendingEnrollment {
        if (activationCode.isNotBlank() && !isActivationCodeShapeValid(activationCode)) {
            throw ClientEnrollmentException(
                "activation_code_invalid",
                "کد دعوت نامعتبر است.",
            )
        }
        if (activationCode.isBlank() && !hasCustomerIdentity) {
            throw ClientEnrollmentException(
                "customer_identity_required",
                "برای ثبت دستگاه وارد حساب شوید یا کد دعوت را وارد کنید.",
            )
        }
        val keyPair = KeyPair()
        val pending = PendingEnrollment(
            activationCode = activationCode,
            deviceRef = UUID.randomUUID().toString(),
            deviceName = deviceName,
            platform = "android",
            publicKey = keyPair.publicKey.toBase64(),
            privateKey = keyPair.privateKey.toBase64(),
            idempotencyKey = UUID.randomUUID().toString(),
        )
        encryptedStore.savePendingEnrollment(encodePending(pending))
        return pending
    }

    private fun loadPendingEnrollment(): PendingEnrollment? {
        val bytes = encryptedStore.readPendingEnrollment() ?: return null
        return runCatching { decodePending(bytes) }.getOrNull()
    }

    private fun encodePending(pending: PendingEnrollment): ByteArray {
        val json = JSONObject()
            .put("activationCode", pending.activationCode)
            .put("deviceRef", pending.deviceRef)
            .put("deviceName", pending.deviceName)
            .put("platform", pending.platform)
            .put("publicKey", pending.publicKey)
            .put("privateKey", pending.privateKey)
            .put("idempotencyKey", pending.idempotencyKey)
        return json.toString().toByteArray(Charsets.UTF_8)
    }

    private fun decodePending(bytes: ByteArray): PendingEnrollment {
        val json = JSONObject(String(bytes, Charsets.UTF_8))
        return PendingEnrollment(
            activationCode = json.optString("activationCode"),
            deviceRef = json.getString("deviceRef"),
            deviceName = json.optString("deviceName"),
            platform = json.optString("platform", "android"),
            publicKey = json.getString("publicKey"),
            privateKey = json.getString("privateKey"),
            idempotencyKey = json.getString("idempotencyKey"),
        )
    }

    private fun postEnrollment(pending: PendingEnrollment, idToken: String?): JSONObject {
        val payload = JSONObject()
            .put("device_ref", pending.deviceRef)
            .put("device_name", pending.deviceName)
            .put("platform", pending.platform)
            .put("public_key", pending.publicKey)
            .put("idempotency_key", pending.idempotencyKey)
        if (pending.activationCode.isNotBlank()) {
            payload.put("activation_code", pending.activationCode)
        }
        val body = payload.toString().toByteArray(Charsets.UTF_8)
        val connection = enrollmentEndpoint().openConnection() as HttpsURLConnection
        try {
            connection.requestMethod = "POST"
            connection.connectTimeout = CONNECT_TIMEOUT_MS
            connection.readTimeout = READ_TIMEOUT_MS
            connection.instanceFollowRedirects = false
            connection.doOutput = true
            connection.setFixedLengthStreamingMode(body.size)
            connection.setRequestProperty("Content-Type", "application/json; charset=utf-8")
            connection.setRequestProperty("Accept", "application/json")
            if (!idToken.isNullOrBlank() && pending.activationCode.isBlank()) {
                connection.setRequestProperty("Authorization", "Bearer $idToken")
            }
            connection.outputStream.use { it.write(body) }
            val status = connection.responseCode
            val stream = if (status in 200..299) connection.inputStream else connection.errorStream
            val text = stream?.readUtf8Limited(MAX_RESPONSE_BYTES).orEmpty()
            if (status !in 200..299 && status != 202) {
                val code = runCatching { JSONObject(text).optString("error") }.getOrNull()
                    ?.takeIf { it.isNotBlank() }
                    ?: "network_error"
                throw ClientEnrollmentException(
                    code,
                    "ثبت دستگاه روی کنترل‌پلین ناموفق بود.",
                )
            }
            if (status != 202) {
                throw IOException("The ZEUS API returned an unexpected enrollment status.")
            }
            val json = JSONObject(text)
            return JSONObject().put("device", json.optJSONObject("device") ?: json)
        } finally {
            body.fill(0)
            connection.disconnect()
        }
    }

    private fun enrollmentEndpoint(): java.net.URL {
        val configuredBaseUrl = endpoints.effectiveBaseUrl()
        require(configuredBaseUrl.isNotBlank()) {
            "Control Plane HTTPS URL is not configured. Set it in the app or bake ZEUS_API_BASE_URL into the build."
        }
        // effectiveBaseUrl already validates https origin shape.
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
    return output.toString(Charsets.UTF_8.name())
}
