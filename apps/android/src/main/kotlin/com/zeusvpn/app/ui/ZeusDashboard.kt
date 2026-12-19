package com.zeusvpn.app.ui

import android.app.Activity
import android.content.ContentResolver
import android.content.Context
import android.content.pm.PackageManager
import android.content.Intent
import android.net.Uri
import android.provider.Settings
import android.net.VpnService
import android.os.Build
import android.os.PowerManager
import android.os.SystemClock
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.ui.draw.clip
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Dns
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material.icons.outlined.Person
import androidx.compose.material.icons.outlined.PowerSettingsNew
import androidx.compose.material.icons.outlined.Shield
import androidx.compose.material.icons.outlined.Tune
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.zeusvpn.app.R
import com.zeusvpn.app.data.ServiceEndpointRepository
import com.zeusvpn.app.data.SettingsRepository
import com.zeusvpn.app.BuildConfig
import com.zeusvpn.app.network.ClientEnrollmentException
import com.zeusvpn.app.network.ClientEnrollmentRepository
import com.zeusvpn.app.network.CustomerIdentityRepository
import com.zeusvpn.app.network.NetworkCondition
import com.zeusvpn.app.network.NetworkMonitor
import com.zeusvpn.app.network.SplitTunnelMode
import com.zeusvpn.app.network.SplitTunnelPolicy
import com.zeusvpn.app.network.TunnelConnectivityChecker
import com.zeusvpn.app.network.TunnelConnectivityResult
import com.zeusvpn.app.network.TunnelProbeFailure
import com.zeusvpn.app.network.TunnelProbeStatus
import com.zeusvpn.app.network.TunnelReconnectPolicy
import com.zeusvpn.app.network.isTunnelConnectionVerified
import com.zeusvpn.app.network.TrafficRateSampler
import com.zeusvpn.app.network.TrafficRateSample
import com.zeusvpn.app.vpn.InvalidWireGuardProfileException
import com.zeusvpn.app.vpn.MissingWireGuardProfileException
import com.zeusvpn.app.vpn.WireGuardEngine
import com.zeusvpn.app.vpn.ZeusStatsNotifier
import com.zeusvpn.app.vpn.WireGuardState
import com.zeusvpn.app.vpn.WireGuardTrafficStats
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collect
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import java.io.IOException
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.TextButton
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import java.util.Locale
import kotlin.math.sin
import com.zeusvpn.app.ui.theme.AccentSwatch
import com.zeusvpn.app.ui.theme.AccentPickerDialog
import java.util.concurrent.atomic.AtomicBoolean

private val AppBackground = Color(0xFF0E0420)
private val BgTop = Color(0xFF21033F)
private val BgMid = Color(0xFF0E0420)
private val BgBottom = Color(0xFF160628)
private val AccentCyan = Color(0xFF22E7FF)
private val Panel = Color(0xFF0C0614)
private val PanelRaised = Color(0xFF140A1F)
private val DefaultPrimary = Color(0xFFFF2BD6)
private val LocalZeusAccent = staticCompositionLocalOf { DefaultPrimary }
private val Primary = DefaultPrimary
private val NeonMagenta = Color(0xFFFF2BD6)
private val NeonViolet = Color(0xFF9B5CFF)
private val Positive = Color(0xFF00FFC6)
private val Warning = Color(0xFFFFC14D)
private val Danger = Color(0xFFFF3B5C)
private val MainText = Color(0xFFF5ECFF)
private val SecondaryText = Color(0xFFB9A7D4)
private val MutedText = Color(0xFF7A6A96)
private val DividerColor = Color(0x33FF2BD6)
private val Silver = Color(0xFFC4B5E0)
private val GraphiteGlow = Color(0xFF0A0312)
private val NeonGrid = Color(0xFF12081C)

@Composable
fun ZeusDashboard() {
    val context = LocalContext.current.applicationContext
    val monitor = remember(context) { NetworkMonitor(context) }
    val settings = remember(context) { SettingsRepository(context) }
    val endpoints = remember(context) { ServiceEndpointRepository(context) }
    val wireGuard = remember(context) { WireGuardEngine.getInstance(context) }
    val enrollment = remember(context) { ClientEnrollmentRepository(context) }
    val identity = remember(context) { CustomerIdentityRepository(context) }
    val tunnelChecker = remember { TunnelConnectivityChecker() }
    val wireGuardState by wireGuard.state.collectAsState()
    val scope = rememberCoroutineScope()

    var profileSaved by remember { mutableStateOf(false) }
    var activationCodeDraft by remember { mutableStateOf("") }
    var serviceUrlDraft by remember { mutableStateOf(endpoints.savedBaseUrl().ifBlank { endpoints.effectiveBaseUrl() }) }
    var serviceUrlMessage by remember { mutableStateOf("") }
    var enrollmentBusy by remember { mutableStateOf(false) }
    var enrollmentMessage by remember { mutableStateOf("") }
    var hasPendingEnrollment by remember { mutableStateOf(false) }
    var pendingInviteEnrollment by remember { mutableStateOf(false) }
    var profileDraft by remember { mutableStateOf("") }
    var wireGuardMessage by remember { mutableStateOf("") }
    var profileSetupMessage by remember { mutableStateOf("") }
    var profileImportBusy by remember { mutableStateOf(false) }
    var showAdvancedImport by remember { mutableStateOf(false) } // release: conf import hidden by default
    var showInviteFallback by remember { mutableStateOf(false) }
    var customerSignedIn by remember { mutableStateOf(identity.hasStoredSession()) }
    var authBusy by remember { mutableStateOf(false) }
    var authMessage by remember { mutableStateOf("") }
    var selectedTab by remember { mutableIntStateOf(0) }
    var manualProbeRequest by remember { mutableIntStateOf(0) }
    var connectAfterProvisioning by remember { mutableStateOf(false) }
    var pendingResumeAttempted by remember { mutableStateOf(false) }
    var showSplitTunnelDialog by remember { mutableStateOf(false) }
    var showAccentDialog by remember { mutableStateOf(false) }
    var accentSwatch by remember { mutableStateOf(AccentSwatch.Magenta) }
    var splitTunnelNotice by remember { mutableStateOf<SplitTunnelNotice?>(null) }
    val enrollmentGate = remember { AtomicBoolean(false) }

    val network by produceState(NetworkCondition.UNKNOWN, monitor) {
        monitor.observe().collect { value = it }
    }
    val autoReconnect by produceState(true, settings) {
        settings.autoReconnectEnabled.collect { value = it }
    }
    val tunnelDesired by produceState(false, settings) {
        settings.tunnelDesired.collect { value = it }
    }
    val splitTunnelPolicy by produceState(SplitTunnelPolicy.DEFAULT, settings) {
        settings.splitTunnelPolicy.collect { value = it }
    }
    

    val installedApps by produceState(emptyList<LaunchableApp>(), context) {
        value = withContext(Dispatchers.IO) { loadLaunchableApps(context) }
    }
    val trafficStats by produceState(WireGuardTrafficStats.EMPTY, wireGuard, wireGuardState) {
        if (wireGuardState != WireGuardState.ENGINE_UP) {
            value = WireGuardTrafficStats.EMPTY
        } else {
            while (true) {
                runCatching { wireGuard.trafficStats() }.onSuccess { value = it }
                delay(1_000L)
            }
        }
    }
    val tunnelReachability by produceState(
        TunnelConnectivityResult.IDLE,
        tunnelChecker,
        wireGuardState,
        manualProbeRequest,
    ) {
        if (wireGuardState != WireGuardState.ENGINE_UP) {
            value = TunnelConnectivityResult.IDLE
        } else {
            while (true) {
                value = TunnelConnectivityResult.CHECKING
                value = tunnelChecker.check()
                delay(15_000L)
            }
        }
    }

    LaunchedEffect(wireGuardState, tunnelReachability.latencyMs) {
        if (wireGuardState != WireGuardState.ENGINE_UP) {
            ZeusStatsNotifier.cancel(context)
            return@LaunchedEffect
        }
        val sampler = TrafficRateSampler(maxSamples = 8)
        while (true) {
            try {
                val stats = wireGuard.trafficStats()
                val history = sampler.addSnapshot(
                    receivedBytes = stats.receivedBytes,
                    sentBytes = stats.sentBytes,
                    timestampMillis = android.os.SystemClock.elapsedRealtime(),
                )
                val latest = history.lastOrNull()
                ZeusStatsNotifier.update(
                    context = context,
                    downloadBps = latest?.downloadBytesPerSecond,
                    uploadBps = latest?.uploadBytesPerSecond,
                    receivedBytes = stats.receivedBytes,
                    sentBytes = stats.sentBytes,
                    latencyMs = tunnelReachability.latencyMs,
                )
            } catch (_: Exception) {
            }
            kotlinx.coroutines.delay(1_000)
        }
    }


    val connectingMessage = stringResource(R.string.wg_connecting)
    val connectedMessage = stringResource(R.string.wg_engine_started)
    val connectionFailedMessage = stringResource(R.string.wg_connect_failed)
    val permissionDeniedMessage = stringResource(R.string.wg_permission_denied)
    val profileSavedMessage = stringResource(R.string.wg_profile_saved_message)
    val invalidProfileMessage = stringResource(R.string.wg_invalid_profile)
    val missingProfileMessage = stringResource(R.string.wg_missing_profile)
    val disconnectedMessage = stringResource(R.string.wg_disconnected_message)
    val profileDeletedMessage = stringResource(R.string.wg_profile_deleted)

    LaunchedEffect(wireGuard, enrollment, identity) {
        runCatching { wireGuard.refreshState() }
        profileSaved = runCatching { wireGuard.hasProfile() }.getOrDefault(false)
        hasPendingEnrollment = runCatching { enrollment.hasPendingEnrollment() }.getOrDefault(false)
        pendingInviteEnrollment = runCatching { enrollment.hasPendingInviteEnrollment() }.getOrDefault(false)
        customerSignedIn = identity.hasStoredSession()
        if (profileSaved && hasPendingEnrollment) {
            runCatching { enrollment.completeEnrollment() }
            hasPendingEnrollment = runCatching { enrollment.hasPendingEnrollment() }.getOrDefault(false)
            pendingInviteEnrollment = runCatching { enrollment.hasPendingInviteEnrollment() }.getOrDefault(false)
        }
    }

    val connectWireGuard: () -> Unit = {
        scope.launch {
            wireGuardMessage = connectingMessage
            try {
                // Persist the user's intent before starting the tunnel so a process
                // death during startup does not lose an explicit connection request.
                settings.setTunnelDesired(true)
                wireGuard.connect(settings.loadSplitTunnelPolicy())
                wireGuardMessage = connectedMessage
            } catch (_: MissingWireGuardProfileException) {
                settings.setTunnelDesired(false)
                profileSaved = false
                wireGuardMessage = missingProfileMessage
            } catch (error: IllegalArgumentException) {
                settings.setTunnelDesired(false)
                wireGuardMessage = error.message ?: connectionFailedMessage
            } catch (error: Exception) {
                if (error is CancellationException) throw error
                settings.setTunnelDesired(false)
                wireGuardMessage = connectionFailedMessage
            }
        }
    }

    LaunchedEffect(autoReconnect, tunnelDesired, profileSaved) {
        if (!autoReconnect || !tunnelDesired || !profileSaved) return@LaunchedEffect

        var failedAttempts = 0
        // Observe live network changes; do not capture the initial Compose value.
        snapshotFlow { network }.collectLatest { currentNetwork ->
            if (currentNetwork != NetworkCondition.ONLINE && currentNetwork != NetworkCondition.LIMITED) {
                return@collectLatest
            }

            while (true) {
                val actualState = runCatching { wireGuard.refreshState() }
                    .getOrDefault(wireGuard.state.value)
                when (actualState) {
                    WireGuardState.ENGINE_UP -> {
                        failedAttempts = 0
                        delay(8_000L)
                    }
                    WireGuardState.CONNECTING, WireGuardState.DISCONNECTING -> delay(1_000L)
                    WireGuardState.DISCONNECTED -> {
                        if (VpnService.prepare(context) != null) {
                            wireGuardMessage = "برای اتصال مجدد، مجوز VPN اندروید را دوباره تأیید کنید."
                            settings.setTunnelDesired(false)
                            return@collectLatest
                        }
                        try {
                            wireGuardMessage = "شبکه در دسترس است؛ در حال برقراری مجدد تونل..."
                            wireGuard.connect(settings.loadSplitTunnelPolicy())
                            wireGuardMessage = "اتصال پس از بازگشت شبکه برقرار شد."
                            failedAttempts = 0
                        } catch (cancelled: CancellationException) {
                            throw cancelled
                        } catch (error: IllegalArgumentException) {
                            settings.setTunnelDesired(false)
                            wireGuardMessage = error.message ?: "تنظیم مسیریابی برنامه‌ها معتبر نیست؛ آن را بررسی کنید."
                            return@collectLatest
                        } catch (error: Exception) {
                            if (error is CancellationException) throw error
                            failedAttempts += 1
                            wireGuardMessage = "اتصال مجدد انجام نشد؛ تلاش بعدی با فاصلهٔ کنترل‌شده انجام می‌شود."
                            delay(TunnelReconnectPolicy.delayAfterFailure(failedAttempts - 1))
                        }
                    }
                }
            }
        }
    }

    val vpnPermissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.StartActivityForResult(),
    ) { result ->
        if (result.resultCode == Activity.RESULT_OK) connectWireGuard()
        else {
            connectAfterProvisioning = false
            scope.launch { settings.setTunnelDesired(false) }
            wireGuardMessage = permissionDeniedMessage
        }
    }

    val disconnectWireGuard: () -> Unit = {
        connectAfterProvisioning = false
        scope.launch {
            settings.setTunnelDesired(false)
            try {
                wireGuard.disconnect()
                wireGuardMessage = disconnectedMessage
            } catch (error: Exception) {
                if (error is CancellationException) throw error
                wireGuardMessage = connectionFailedMessage
            }
        }
    }

    val saveWireGuardProfile: () -> Unit = {
        scope.launch {
            try {
                wireGuard.saveProfile(profileDraft)
                profileSaved = true
                profileDraft = ""
                showAdvancedImport = false
                profileSetupMessage = profileSavedMessage
            } catch (_: InvalidWireGuardProfileException) {
                wireGuardMessage = invalidProfileMessage
            } catch (error: Exception) {
                if (error is CancellationException) throw error
                wireGuardMessage = invalidProfileMessage
            }
        }
    }

    val forgetWireGuardProfile: () -> Unit = {
        scope.launch {
            settings.setTunnelDesired(false)
            try {
                wireGuard.forgetProfile()
                profileSaved = false
                profileDraft = ""
                profileSetupMessage = profileDeletedMessage
            } catch (error: Exception) {
                if (error is CancellationException) throw error
                wireGuardMessage = connectionFailedMessage
            }
        }
    }

    val performEnrollment: suspend (String?, String) -> Unit = { idToken, activationCode ->
        if (!enrollmentGate.compareAndSet(false, true)) {
            enrollmentMessage = "درخواست ثبت دستگاه از قبل در حال اجراست؛ از ارسال درخواست تکراری جلوگیری شد."
        } else {
            try {
                if (!enrollment.isConfigured) {
                    enrollmentMessage = "نشانی HTTPS کنترل‌پلین در این نسخه تنظیم نشده است."
                } else if (profileSaved) {
                    enrollmentMessage = "پروفایل فعلی روی این گوشی وجود دارد."
                } else if (enrollmentBusy) {
                    enrollmentMessage = "درخواست ثبت دستگاه در حال اجراست."
                } else {
                    enrollmentBusy = true
                    enrollmentMessage = "در حال ساخت کلید روی گوشی و دریافت خودکار پروفایل..."
                    try {
                        val result = enrollment.enroll(
                            activationCode = activationCode,
                            deviceName = Build.MODEL.orEmpty(),
                            idToken = idToken,
                        )
                        wireGuard.saveProfile(result.profileText)
                        enrollment.completeEnrollment()
                        profileSaved = true
                        hasPendingEnrollment = false
                        activationCodeDraft = ""
                        enrollmentMessage = "دستگاه ثبت شد؛ پروفایل اتصال به‌صورت رمزگذاری‌شده ذخیره شد."
                    } catch (error: ClientEnrollmentException) {
                        connectAfterProvisioning = false
                        enrollmentMessage = enrollmentUserMessage(error)
                        if (error.errorCode in setOf(
                                "activation_code_invalid",
                                "activation_code_expired",
                                "activation_code_used",
                            )
                        ) {
                            activationCodeDraft = ""
                        }
                    } catch (error: Exception) {
                        if (error is CancellationException) throw error
                        connectAfterProvisioning = false
                        // Never surface raw exception text to the UI.
                        enrollmentMessage = "ثبت انجام نشد؛ اتصال شبکه و تنظیمات سرویس را بررسی کنید و دوباره تلاش کنید."
                    } finally {
                        hasPendingEnrollment = runCatching { enrollment.hasPendingEnrollment() }.getOrDefault(false)
                        pendingInviteEnrollment = runCatching { enrollment.hasPendingInviteEnrollment() }.getOrDefault(false)
                        enrollmentBusy = false
                    }
                }
            } finally {
                enrollmentGate.set(false)
            }
        }
    }

    val customerSignInLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.StartActivityForResult(),
    ) { result ->
        scope.launch {
            authBusy = false
            if (result.resultCode != Activity.RESULT_OK) {
                connectAfterProvisioning = false
                authMessage = "ورود لغو شد؛ هر زمان آماده بودید دوباره تلاش کنید."
            } else {
                try {
                    val idToken = identity.completeAuthorization(result.data)
                    customerSignedIn = true
                    authMessage = "حساب شما با موفقیت تأیید شد."
                    if (!profileSaved && enrollment.isConfigured) {
                        performEnrollment(idToken, "")
                    }
                } catch (error: Exception) {
                    if (error is CancellationException) throw error
                    connectAfterProvisioning = false
                    authMessage = error.message ?: "ورود امن انجام نشد."
                }
            }
        }
    }

    val startCustomerSignIn: () -> Unit = {
        if (!identity.isConfigured) {
            authMessage = "تنظیمات ارائه‌دهندهٔ هویت OIDC هنوز برای این نسخه وارد نشده است."
        } else if (!authBusy) {
            scope.launch {
                authBusy = true
                authMessage = "در حال آماده‌سازی ورود امن..."
                try {
                    customerSignInLauncher.launch(identity.createAuthorizationIntent())
                } catch (error: Exception) {
                    if (error is CancellationException) throw error
                    authBusy = false
                    authMessage = error.message ?: "صفحهٔ ورود در دسترس نیست."
                }
            }
        }
    }

    val signOutCustomer: () -> Unit = {
        identity.signOutLocally()
        customerSignedIn = false
        authMessage = "از حساب خارج شدید؛ پروفایل ذخیره‌شده روی این گوشی حذف نشد."
    }

    val enrollDevice: () -> Unit = {
        if (!enrollment.isConfigured) {
            enrollmentMessage = "سرویس هنوز پیکربندی نشده است."
        } else if (profileSaved) {
            enrollmentMessage = "پروفایل اتصال از قبل آماده است."
        } else if (hasPendingEnrollment && pendingInviteEnrollment) {
            scope.launch { performEnrollment(null, "") }
        } else {
            scope.launch { performEnrollment(null, BuildConfig.ZEUS_BOOTSTRAP_CODE) }
        }
    }

    // Resume pending enrollment once after process restart. The encrypted pending
    // record preserves the same device ID and WireGuard key; OIDC gets a fresh token.
    LaunchedEffect(hasPendingEnrollment, pendingInviteEnrollment, customerSignedIn, profileSaved) {
        if (pendingResumeAttempted || profileSaved || !hasPendingEnrollment || enrollmentBusy) {
            return@LaunchedEffect
        }
        when {
            pendingInviteEnrollment -> {
                pendingResumeAttempted = true
                performEnrollment(null, "")
            }
            customerSignedIn && identity.isConfigured && enrollment.isConfigured -> {
                pendingResumeAttempted = true
                try {
                    performEnrollment(identity.freshIdToken(), "")
                } catch (error: Exception) {
                    if (error is CancellationException) throw error
                    customerSignedIn = identity.hasStoredSession()
                    authMessage = error.message ?: "برای ادامهٔ ثبت دستگاه دوباره وارد حساب شوید."
                }
            }
        }
    }

    // Do not start the local tunnel until the backend has created and acknowledged
    // the peer and the profile has been saved encrypted on this device.
    LaunchedEffect(profileSaved, connectAfterProvisioning) {
        if (profileSaved && connectAfterProvisioning) {
            connectAfterProvisioning = false
            val permissionIntent = VpnService.prepare(context)
            if (permissionIntent == null) connectWireGuard()
            else vpnPermissionLauncher.launch(permissionIntent)
        }
    }

    // A connect tap now provisions a missing profile instead of failing with
    // MissingWireGuardProfileException. Import and invitation flows stay available.
    val requestWireGuardConnection: () -> Unit = {
        when {
            profileSaved -> {
                val permissionIntent = VpnService.prepare(context)
                if (permissionIntent == null) connectWireGuard()
                else vpnPermissionLauncher.launch(permissionIntent)
            }
            !enrollment.isConfigured -> {
                connectAfterProvisioning = false
                enrollmentMessage = "سرویس هنوز پیکربندی نشده است."
            }
            enrollmentBusy -> {
                connectAfterProvisioning = true
                enrollmentMessage = "در حال آماده‌سازی اتصال امن..."
            }
            else -> {
                connectAfterProvisioning = true
                scope.launch { performEnrollment(null, BuildConfig.ZEUS_BOOTSTRAP_CODE) }
            }
        }
    }

    val profilePicker = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocument(),
    ) { uri: Uri? ->
        if (uri != null) {
            scope.launch {
                profileImportBusy = true
                wireGuardMessage = "در حال خواندن و اعتبارسنجی فایل..."
                try {
                    val profileText = readProfileDocument(context.contentResolver, uri)
                    wireGuard.saveProfile(profileText)
                    profileSaved = true
                    profileDraft = ""
                    showAdvancedImport = false
                    profileSetupMessage = profileSavedMessage
                } catch (_: InvalidWireGuardProfileException) {
                    wireGuardMessage = invalidProfileMessage
                } catch (error: Exception) {
                    if (error is CancellationException) throw error
                    wireGuardMessage = "فایل انتخاب‌شده قابل خواندن یا معتبر نیست."
                } finally {
                    profileImportBusy = false
                }
            }
        }
    }

    CompositionLocalProvider(
        LocalLayoutDirection provides LayoutDirection.Rtl,
        LocalZeusAccent provides accentSwatch.color,
    ) {
    val accent = LocalZeusAccent.current

    Scaffold(
        containerColor = BgMid,
        bottomBar = {
            NavigationBar(
                containerColor = Color(0xE618052D),
                contentColor = SecondaryText,
                tonalElevation = 0.dp,
            ) {
                NavigationBarItem(
                    selected = selectedTab == 0,
                    onClick = { selectedTab = 0 },
                    icon = { Icon(Icons.Outlined.Home, contentDescription = "خانه") },
                    label = { Text("خانه") },
                    colors = NavigationBarItemDefaults.colors(
                        selectedIconColor = Primary,
                        selectedTextColor = MainText,
                        indicatorColor = Primary.copy(alpha = 0.13f),
                        unselectedIconColor = MutedText,
                        unselectedTextColor = MutedText,
                    ),
                )
                NavigationBarItem(
                    selected = selectedTab == 1,
                    onClick = { selectedTab = 1 },
                    icon = { Icon(Icons.Outlined.Tune, contentDescription = "تنظیمات") },
                    label = { Text("تنظیمات") },
                    colors = NavigationBarItemDefaults.colors(
                        selectedIconColor = Primary,
                        selectedTextColor = MainText,
                        indicatorColor = Primary.copy(alpha = 0.13f),
                        unselectedIconColor = MutedText,
                        unselectedTextColor = MutedText,
                    ),
                )
            }
        },
    ) { insets ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(
                    Brush.verticalGradient(
                        listOf(Color(0xFF12110F), AppBackground, Color(0xFF0A0908)),
                    ),
                )
                .padding(insets),
        ) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .verticalScroll(rememberScrollState())
                    .imePadding()
                    .padding(horizontal = 18.dp, vertical = 16.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp),
            ) {
                BrandHeader(customerSignedIn)
                when (selectedTab) {
                    0 -> {
                        ConnectionCard(
                            state = wireGuardState,
                            profileSaved = profileSaved,
                            autoProvisionAvailable = enrollment.isConfigured,
                            message = wireGuardMessage,
                            stats = trafficStats,
                            reachability = tunnelReachability,
                            onConnect = requestWireGuardConnection,
                            onDisconnect = disconnectWireGuard,
                            onRefreshPing = { manualProbeRequest += 1 },
                        )
                        if (wireGuardState == WireGuardState.ENGINE_UP) {
                            LiveStatsDrawer(
                                state = wireGuardState,
                                stats = trafficStats,
                                reachability = tunnelReachability,
                                connectionVerified = isTunnelConnectionVerified(
                                    engineRunning = true,
                                    latestHandshakeEpochMillis = trafficStats.latestHandshakeEpochMillis,
                                    nowEpochMillis = System.currentTimeMillis(),
                                    httpsProbeSucceeded = tunnelReachability.status == TunnelProbeStatus.REACHABLE,
                                ),
                                onRefreshProbe = { manualProbeRequest += 1 },
                            )
                        }
                        DottedNeonWave(
                            active = wireGuardState == WireGuardState.ENGINE_UP,
                            accent = LocalZeusAccent.current,
                        )
                        if (showAdvancedImport) {
                        ProfileSetupCard(
                            configured = enrollment.isConfigured,
                            identityConfigured = identity.isConfigured,
                            customerSignedIn = customerSignedIn,
                            authBusy = authBusy,
                            authMessage = authMessage,
                            onSignIn = startCustomerSignIn,
                            onSignOut = signOutCustomer,
                            profileSaved = profileSaved,
                            hasPendingEnrollment = hasPendingEnrollment,
                            hasPendingInviteEnrollment = pendingInviteEnrollment,
                            activationCode = activationCodeDraft,
                            showInviteFallback = showInviteFallback,
                            enrollmentBusy = enrollmentBusy,
                            importBusy = profileImportBusy,
                            enrollmentMessage = enrollmentMessage,
                            profileMessage = profileSetupMessage,
                            profileDraft = profileDraft,
                            showAdvancedImport = showAdvancedImport,
                            canForgetProfile = wireGuardState == WireGuardState.DISCONNECTED,
                            onActivationCodeChange = { value ->
                                if (value.length <= 43 && value.all {
                                    it in 'A'..'Z' || it in 'a'..'z' || it in '0'..'9' || it == '-' || it == '_'
                                }) activationCodeDraft = value
                            },
                            onToggleInviteFallback = { showInviteFallback = !showInviteFallback },
                            onEnroll = enrollDevice,
                            onChooseFile = {
                                if (!profileImportBusy && wireGuardState == WireGuardState.DISCONNECTED) {
                                    profilePicker.launch(arrayOf("*/*"))
                                }
                            },
                            onToggleAdvanced = { showAdvancedImport = !showAdvancedImport },
                            onProfileDraftChange = { profileDraft = it },
                            onSaveProfile = saveWireGuardProfile,
                            onForgetProfile = forgetWireGuardProfile,
                            serviceUrlDraft = serviceUrlDraft,
                            serviceUrlMessage = serviceUrlMessage,
                            onServiceUrlChange = { serviceUrlDraft = it },
                            onSaveServiceUrl = {
                                runCatching {
                                    endpoints.setBaseUrl(serviceUrlDraft)
                                    serviceUrlMessage = "آدرس سرویس ذخیره شد؛ می‌توانید با کد دعوت ثبت دستگاه کنید."
                                    enrollmentMessage = ""
                                }.onFailure {
                                    serviceUrlMessage = "آدرس باید HTTPS معتبر باشد (مثال: https://api.example.com)"
                                }
                            },
                        )
                        }
                        Text(
                            stringResource(R.string.disclaimer),
                            modifier = Modifier.fillMaxWidth().padding(bottom = 8.dp),
                            color = MutedText,
                            style = MaterialTheme.typography.bodySmall,
                            lineHeight = 18.sp,
                        )
                    }
                    else -> {
                        SettingsCard(
                            enabled = autoReconnect,
                            onEnabledChange = { enabled ->
                                scope.launch { settings.setAutoReconnectEnabled(enabled) }
                            },
                            splitTunnelPolicy = splitTunnelPolicy,
                            onEditSplitTunnel = { showSplitTunnelDialog = true },
                            onApplyIranPreset = {
                                val installed = installedApps.map { it.packageName }.toSet()
                                val matched = IranianAppPackages.KNOWN.intersect(installed)
                                val policy = SplitTunnelPolicy(
                                    mode = SplitTunnelMode.EXCLUDE_SELECTED,
                                    packageNames = matched.ifEmpty { IranianAppPackages.KNOWN },
                                )
                                scope.launch {
                                    try {
                                        settings.setSplitTunnelPolicy(policy)
                                        splitTunnelNotice = SplitTunnelNotice(
                                            message = "برنامه‌های ایرانی از VPN خارج شدند (" + policy.packageNames.size + " مورد).",
                                            isSuccess = true,
                                        )
                                    } catch (cancelled: CancellationException) {
                                        throw cancelled
                                    } catch (_: Exception) {
                                        splitTunnelNotice = SplitTunnelNotice(
                                            message = "اعمال پیش‌فرض ایرانی انجام نشد.",
                                            isSuccess = false,
                                        )
                                    }
                                }
                            },
                            onOpenAccentPalette = { showAccentDialog = true }
                        )
                        splitTunnelNotice?.takeIf { it.message.isNotBlank() }?.let { notice ->
                            InlineNotice(notice.message, if (noticeIsPositive(notice.isSuccess)) Positive else Warning)
                        }
                        
                        if (showAccentDialog) {
                            AccentPickerDialog(
                                selected = accentSwatch,
                                onSelect = { accentSwatch = it },
                                onDismiss = { showAccentDialog = false },
                                panelColor = Panel,
                                textColor = MainText,
                                mutedColor = SecondaryText,
                            )
                        }
                        if (showSplitTunnelDialog) {
                            SplitTunnelDialog(
                                currentPolicy = splitTunnelPolicy,
                                applications = installedApps,
                                onDismiss = { showSplitTunnelDialog = false },
                                onApply = { updatedPolicy ->
                                    scope.launch {
                                        try {
                                            settings.setSplitTunnelPolicy(updatedPolicy)
                                            showSplitTunnelDialog = false
                                            splitTunnelNotice = SplitTunnelNotice(
                                                message = if (wireGuardState == WireGuardState.ENGINE_UP) {
                                                    "قانون مسیریابی ذخیره شد؛ برای اعمال آن تونل را قطع و دوباره وصل کنید."
                                                } else {
                                                    "قانون مسیریابی ذخیره شد و در اتصال بعدی اعمال می‌شود."
                                                },
                                                isSuccess = true,
                                            )
                                        } catch (cancelled: CancellationException) {
                                            throw cancelled
                                        } catch (_: Exception) {
                                            splitTunnelNotice = SplitTunnelNotice(
                                                message = "ذخیرهٔ قانون مسیریابی انجام نشد؛ فضای ذخیره‌سازی دستگاه را بررسی و دوباره تلاش کنید.",
                                                isSuccess = false,
                                            )
                                        }
                                    }
                                },
                            )
                        }
                    }
                }
            }
        }
    }
    }
}

@Composable
private fun BrandHeader(customerSignedIn: Boolean) {
    val accent = LocalZeusAccent.current
    val Primary = accent
    Row(
        modifier = Modifier.fillMaxWidth().padding(top = 4.dp, bottom = 2.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Surface(
            modifier = Modifier
                .size(52.dp)
                .border(
                    width = 1.5.dp,
                    brush = Brush.linearGradient(listOf(Primary, NeonMagenta, NeonViolet)),
                    shape = RoundedCornerShape(16.dp),
                ),
            shape = RoundedCornerShape(16.dp),
            color = Primary.copy(alpha = 0.12f),
        ) {
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier.background(
                    Brush.radialGradient(listOf(Primary.copy(alpha = 0.22f), Color.Transparent)),
                ),
            ) {
                Icon(Icons.Outlined.Shield, contentDescription = null, tint = Primary, modifier = Modifier.size(28.dp))
            }
        }
        Spacer(Modifier.width(12.dp))
        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(
                "ZEUS",
                style = MaterialTheme.typography.headlineMedium.copy(
                    brush = Brush.linearGradient(listOf(Primary, AccentCyan, Primary)),
                    fontWeight = FontWeight.Black,
                    letterSpacing = 2.2.sp,
                    fontSize = 24.sp,
                ),
            )
            Text("SECURE LAYER", color = Primary.copy(alpha = 0.85f), style = MaterialTheme.typography.labelSmall, letterSpacing = 2.sp)
        }
        Column(horizontalAlignment = Alignment.End, verticalArrangement = Arrangement.spacedBy(4.dp)) {
            StatusPill(Positive, "SECURE")
            Text("v" + BuildConfig.VERSION_NAME, color = MutedText, style = MaterialTheme.typography.labelSmall, letterSpacing = 0.6.sp)
        }
    }
}

@Composable
private fun ConnectionCard(
    state: WireGuardState,
    profileSaved: Boolean,
    autoProvisionAvailable: Boolean,
    message: String,
    stats: WireGuardTrafficStats,
    reachability: TunnelConnectivityResult,
    onConnect: () -> Unit,
    onDisconnect: () -> Unit,
    onRefreshPing: () -> Unit = {},
) {
    val accent = LocalZeusAccent.current
    val Primary = accent
    val engineRunning = state == WireGuardState.ENGINE_UP
    val busy = state == WireGuardState.CONNECTING || state == WireGuardState.DISCONNECTING
    val now = System.currentTimeMillis()
    val handshakeFresh = stats.latestHandshakeEpochMillis > 0L &&
        now >= stats.latestHandshakeEpochMillis &&
        now - stats.latestHandshakeEpochMillis <= 180_000L
    val connectionVerified = isTunnelConnectionVerified(
        engineRunning = engineRunning,
        latestHandshakeEpochMillis = stats.latestHandshakeEpochMillis,
        nowEpochMillis = now,
        httpsProbeSucceeded = reachability.status == TunnelProbeStatus.REACHABLE,
    )
    val statusColor = when (state) {
        WireGuardState.ENGINE_UP -> if (connectionVerified) Positive else Warning
        WireGuardState.CONNECTING, WireGuardState.DISCONNECTING -> Warning
        WireGuardState.DISCONNECTED -> MutedText
    }
    val title = when (state) {
        WireGuardState.ENGINE_UP -> when {
            connectionVerified -> "متصل و امن"
            handshakeFresh -> "در حال تأیید اینترنت"
            reachability.status == TunnelProbeStatus.REACHABLE -> "در حال تکمیل اتصال"
            else -> "در حال برقراری ارتباط امن"
        }
        WireGuardState.CONNECTING -> "در حال اتصال"
        WireGuardState.DISCONNECTING -> "در حال قطع اتصال"
        WireGuardState.DISCONNECTED -> "آمادهٔ اتصال"
    }
    val detail = when (state) {
        WireGuardState.ENGINE_UP -> when {
            connectionVerified -> "ترافیک شما رمزگذاری شده و از مسیر امن ZEUS عبور می‌کند."
            reachability.status == TunnelProbeStatus.CHECKING -> "تونل فعال است؛ در حال اطمینان از دسترسی اینترنت..."
            handshakeFresh -> "ارتباط با سرور برقرار شد؛ تکمیل بررسی اینترنت..."
            reachability.status == TunnelProbeStatus.REACHABLE -> "اینترنت در دسترس است؛ در حال تثبیت اتصال امن..."
            else -> "در حال هماهنگی با سرور. چند ثانیه صبر کنید."
        }
        WireGuardState.CONNECTING -> "در حال ایجاد تونل رمزگذاری‌شده..."
        WireGuardState.DISCONNECTING -> "در حال بستن تونل..."
        WireGuardState.DISCONNECTED -> when {
            profileSaved -> "برای شروع، دکمه اتصال را بزنید."
            autoProvisionAvailable -> "برای شروع فقط اتصال را بزنید."
            else -> "سرویس در حال آماده‌سازی است."
        }
    }


    var sessionSeconds by remember { mutableLongStateOf(0L) }
    LaunchedEffect(engineRunning) {
        if (!engineRunning) {
            sessionSeconds = 0L
            return@LaunchedEffect
        }
        val started = SystemClock.elapsedRealtime()
        while (true) {
            sessionSeconds = ((SystemClock.elapsedRealtime() - started) / 1000L).coerceAtLeast(0L)
            delay(1_000)
        }
    }
    val sessionLabel = run {
        val h = sessionSeconds / 3600L
        val m = (sessionSeconds % 3600L) / 60L
        val s = sessionSeconds % 60L
        if (h > 0L) "%d:%02d:%02d".format(h, m, s) else "%02d:%02d".format(m, s)
    }

    PanelCard {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(5.dp)) {
                Text("وضعیت اتصال", color = MutedText, style = MaterialTheme.typography.labelSmall, letterSpacing = 1.2.sp)
                Text(title, color = MainText, style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
            }
            StatusPill(statusColor, when (state) {
                WireGuardState.ENGINE_UP -> if (connectionVerified) "ONLINE" else "VERIFY"
                WireGuardState.CONNECTING, WireGuardState.DISCONNECTING -> "BUSY"
                WireGuardState.DISCONNECTED -> "READY"
            })
        }
        if (engineRunning) {
            Text(
                "مدت اتصال  " + sessionLabel,
                color = Primary,
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.SemiBold,
            )
        }
        Box(modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp), contentAlignment = Alignment.Center) {
            ConnectionOrb(statusColor, connectionVerified, engineRunning, busy)
        }
        if (engineRunning || busy) {
            
            if (engineRunning) {
                val pingText = when {
                    reachability.status == TunnelProbeStatus.CHECKING -> "پینگ: در حال اندازه‌گیری…"
                    reachability.latencyMs != null -> "پینگ: ${reachability.latencyMs} ms"
                    reachability.status == TunnelProbeStatus.REACHABLE -> "پینگ: —"
                    else -> "پینگ: نامشخص"
                }
                Text(
                    text = pingText + if (reachability.status != TunnelProbeStatus.CHECKING) "  ·  ضربه برای تازه‌سازی" else "",
                    color = if (reachability.status == TunnelProbeStatus.CHECKING) Warning
                    else if (reachability.latencyMs != null) Positive else MutedText,
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.SemiBold,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 4.dp)
                        .clickable(enabled = reachability.status != TunnelProbeStatus.CHECKING) {
                            onRefreshPing()
                        },
                    textAlign = androidx.compose.ui.text.style.TextAlign.Center,
                )
            }

            ConnectionVerificationStrip(
                engineRunning = engineRunning,
                handshakeFresh = handshakeFresh,
                httpsReachable = reachability.status == TunnelProbeStatus.REACHABLE,
                httpsChecking = reachability.status == TunnelProbeStatus.CHECKING,
            )
            Spacer(Modifier.height(10.dp))
        }
        Text(
            detail,
            modifier = Modifier.fillMaxWidth(),
            color = SecondaryText,
            style = MaterialTheme.typography.bodyMedium,
            lineHeight = 21.sp,
        )
        Button(
            onClick = if (engineRunning) onDisconnect else onConnect,
            enabled = !busy && (engineRunning || profileSaved || autoProvisionAvailable),
            modifier = Modifier.fillMaxWidth().height(54.dp),
            shape = RoundedCornerShape(16.dp),
            colors = ButtonDefaults.buttonColors(
                containerColor = if (engineRunning) Danger else Primary,
                contentColor = Color.White,
                disabledContainerColor = PanelRaised,
                disabledContentColor = MutedText,
            ),
        ) {
            Icon(if (engineRunning) Icons.Outlined.PowerSettingsNew else Icons.Outlined.Shield, contentDescription = null)
            Spacer(Modifier.width(9.dp))
            Text(
                when {
                    busy -> "لطفاً صبر کنید..."
                    engineRunning -> "قطع اتصال"
                    profileSaved -> "اتصال"
                    autoProvisionAvailable -> "اتصال"
                    else -> "غیرفعال"
                },
                fontWeight = FontWeight.Bold,
                fontSize = 15.sp,
            )
        }
        if (message.isNotBlank()) {
            // Color must not depend on localized message text; success is driven by
            // verified tunnel state (handshake + HTTPS probe), not string matching.
            InlineNotice(
                text = message,
                color = if (connectionNoticeIsPositive(connectionVerified)) Positive else Warning,
            )
        }
    }
}


private fun enrollmentUserMessage(error: ClientEnrollmentException): String = when (error.errorCode) {
    "activation_code_invalid", "activation_code_expired", "activation_code_used" ->
        "کد دعوت نامعتبر یا منقضی است؛ از مدیر کد جدید بگیرید."
    "customer_identity_required" ->
        "برای ادامه باید دوباره وارد حساب شوید."
    "device_conflict", "device_not_found", "device_state_invalid", "device_retry_not_allowed" ->
        "وضعیت این دستگاه اجازه ثبت مجدد را نمی‌دهد؛ از پنل مدیریت بررسی شود."
    "enrollment_status_invalid" ->
        "وضعیت ثبت دستگاه نامعتبر است؛ دوباره تلاش کنید یا با پشتیبانی تماس بگیرید."
    "network_error", "timeout" ->
        "ارتباط با سرور برقرار نشد؛ اینترنت را بررسی کنید و دوباره تلاش کنید."
    else ->
        error.message?.takeIf { it.isNotBlank() && it.length <= 180 }
            ?: "ثبت دستگاه انجام نشد."
}

@Composable
private fun probeFailureMessage(failure: TunnelProbeFailure?): String = when (failure) {
    TunnelProbeFailure.DNS -> "نام دامنه resolve نشد؛ DNS پروفایل و دسترسی DNS از مسیر VPN را بررسی کنید."
    TunnelProbeFailure.TIMEOUT -> "پاسخ در مهلت مقرر نرسید؛ مسیر خروجی، فایروال، NAT و MTU نود را بررسی کنید."
    TunnelProbeFailure.ROUTE -> "مسیر شبکه برقرار نشد؛ IP forwarding، NAT و مسیر پیش‌فرض سرور را بررسی کنید."
    TunnelProbeFailure.TLS -> "ارتباط HTTPS در مرحله TLS شکست خورد؛ ساعت دستگاه و فیلتر یا بازرسی TLS را بررسی کنید."
    TunnelProbeFailure.HTTP_STATUS -> "مقصد آزمون پاسخ ۲۰۴ مورد انتظار را نداد؛ ممکن است مقصد فیلتر یا پاسخ آن تغییر کرده باشد."
    TunnelProbeFailure.UNKNOWN, null -> "DNS، IP forwarding، NAT، مسیر خروجی و فایروال VPS را بررسی کنید."
}

@Composable
private fun ConnectionVerificationStrip(
    engineRunning: Boolean,
    handshakeFresh: Boolean,
    httpsReachable: Boolean,
    httpsChecking: Boolean,
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        VerificationChip(
            label = "ENGINE",
            color = if (engineRunning) Positive else MutedText,
        )
        VerificationChip(
            label = "HANDSHAKE",
            color = if (handshakeFresh) Positive else if (engineRunning) Warning else MutedText,
        )
        VerificationChip(
            label = "HTTPS",
            color = when {
                httpsReachable -> Positive
                httpsChecking -> Warning
                engineRunning -> Warning
                else -> MutedText
            },
        )
    }
}

@Composable
private fun VerificationChip(label: String, color: Color) {
    Row(
        modifier = Modifier
            .background(color.copy(alpha = 0.12f), RoundedCornerShape(999.dp))
            .border(1.dp, color.copy(alpha = 0.28f), RoundedCornerShape(999.dp))
            .padding(horizontal = 10.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(Modifier.size(6.dp).background(color, CircleShape))
        Spacer(Modifier.width(6.dp))
        Text(label, color = color, style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.SemiBold)
    }
}

@Composable
private fun ConnectionOrb(statusColor: Color, connected: Boolean, engineRunning: Boolean, busy: Boolean) {
    val pulse = rememberInfiniteTransition(label = "zeus-connection-pulse")
    val scale by pulse.animateFloat(
        initialValue = if (connected) 0.98f else 0.96f,
        targetValue = if (connected) 1.05f else 1.02f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = if (connected) 1_600 else 2_400, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse,
        ),
        label = "zeus-pulse-scale",
    )
    val spin by pulse.animateFloat(
        initialValue = 0f,
        targetValue = 360f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = if (busy) 1_100 else if (connected) 4_800 else 7_200, easing = LinearEasing),
            repeatMode = RepeatMode.Restart,
        ),
        label = "zeus-ring-spin",
    )
    val halo by pulse.animateFloat(
        initialValue = 0.08f,
        targetValue = if (connected || busy) 0.30f else 0.12f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 1_800, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse,
        ),
        label = "zeus-halo",
    )
    Box(modifier = Modifier.size(200.dp), contentAlignment = Alignment.Center) {
        Canvas(Modifier.fillMaxSize()) {
            val radius = size.minDimension * 0.47f
            val c = Offset(size.width / 2f, size.height / 2f)
            drawCircle(statusColor.copy(alpha = halo * 0.45f), radius = radius * 1.05f, center = c)
            drawCircle(statusColor.copy(alpha = 0.14f), radius = radius * 0.88f, center = c, style = Stroke(1.2.dp.toPx()))
            drawArc(
                brush = Brush.sweepGradient(
                    listOf(
                        statusColor.copy(alpha = 0.05f),
                        statusColor,
                        Primary.copy(alpha = 0.55f),
                        statusColor.copy(alpha = 0.05f),
                    ),
                ),
                startAngle = -90f + spin,
                sweepAngle = if (connected) 300f else if (busy) 120f else 220f,
                useCenter = false,
                topLeft = Offset((size.width - radius * 1.7f) / 2f, (size.height - radius * 1.7f) / 2f),
                size = Size(radius * 1.7f, radius * 1.7f),
                style = Stroke(width = 6.dp.toPx(), cap = StrokeCap.Round),
            )
            if (connected) {
                drawArc(
                    color = Positive.copy(alpha = 0.35f),
                    startAngle = 90f - spin * 0.5f,
                    sweepAngle = 70f,
                    useCenter = false,
                    topLeft = Offset((size.width - radius * 1.45f) / 2f, (size.height - radius * 1.45f) / 2f),
                    size = Size(radius * 1.45f, radius * 1.45f),
                    style = Stroke(width = 2.dp.toPx(), cap = StrokeCap.Round),
                )
            }
        }
        Surface(
            modifier = Modifier.size(132.dp).graphicsLayer {
                scaleX = scale
                scaleY = scale
            },
shape = CircleShape,
            color = PanelRaised,
            border = androidx.compose.foundation.BorderStroke(1.dp, statusColor.copy(alpha = 0.35f)),
            shadowElevation = 12.dp,
        ) {
            Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
                Icon(
                    imageVector = if (engineRunning) Icons.Outlined.Shield else Icons.Outlined.PowerSettingsNew,
                    contentDescription = null,
                    tint = statusColor,
                    modifier = Modifier.size(39.dp),
                )
                Spacer(Modifier.height(7.dp))
                Text(
                    when {
                        connected -> "ONLINE"
                        engineRunning -> "VERIFY"
                        busy -> "WORKING"
                        else -> "ZEUS"
                    },
                    color = MainText,
                    fontWeight = FontWeight.ExtraBold,
                    letterSpacing = 1.3.sp,
                )
                Text(
                    when {
                        connected -> "VERIFIED"
                        engineRunning -> "NOT VERIFIED"
                        else -> "TUNNEL OFF"
                    },
                    color = MutedText,
                    style = MaterialTheme.typography.labelSmall,
                    letterSpacing = 0.7.sp,
                )
            }
        }
    }
}

@Composable
private fun NetworkSummaryCard(network: NetworkCondition) {
    val (label, detail, color) = when (network) {
        NetworkCondition.ONLINE -> Triple("شبکه آماده است", "دستگاه به اینترنت دسترسی دارد.", Positive)
        NetworkCondition.LIMITED -> Triple("اینترنت محدود است", "شبکه وجود دارد اما دسترسی اینترنت تأیید نشده است.", Warning)
        NetworkCondition.OFFLINE -> Triple("دستگاه آفلاین است", "اتصال شبکه‌ای با دسترسی اینترنت پیدا نشد.", Danger)
        NetworkCondition.UNKNOWN -> Triple("در حال بررسی شبکه", "وضعیت شبکه دستگاه هنوز مشخص نیست.", MutedText)
    }
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .background(Panel, RoundedCornerShape(14.dp))
            .border(1.dp, DividerColor, RoundedCornerShape(14.dp))
            .padding(horizontal = 15.dp, vertical = 13.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            Modifier.size(9.dp).background(color, CircleShape)
        )
        Spacer(Modifier.width(11.dp))
        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
            Text(label, color = MainText, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
            Text(detail, color = SecondaryText, style = MaterialTheme.typography.bodySmall, lineHeight = 17.sp)
        }
    }
}

@Composable
private fun TrafficStatsCard(
    stats: WireGuardTrafficStats,
    reachability: TunnelConnectivityResult,
    onRefresh: () -> Unit,
) {
    val rateSampler = remember { TrafficRateSampler(maxSamples = 24) }
    var rateHistory by remember { mutableStateOf(emptyList<TrafficRateSample>()) }
    LaunchedEffect(stats.receivedBytes, stats.sentBytes) {
        rateHistory = rateSampler.addSnapshot(
            receivedBytes = stats.receivedBytes,
            sentBytes = stats.sentBytes,
            timestampMillis = SystemClock.elapsedRealtime(),
        )
    }
    val latestRate = rateHistory.lastOrNull()

    PanelCard {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                Text("آمار اتصال", color = MainText, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                Text("به‌روزرسانی زنده", color = MutedText, style = MaterialTheme.typography.labelSmall)
            }
            TextButton(onClick = onRefresh, enabled = reachability.status != TunnelProbeStatus.CHECKING) {
                Text("آزمون مجدد")
            }
            StatusPill(
                when (reachability.status) {
                    TunnelProbeStatus.REACHABLE -> Positive
                    TunnelProbeStatus.UNREACHABLE -> Danger
                    TunnelProbeStatus.CHECKING -> Warning
                    TunnelProbeStatus.IDLE -> MutedText
                },
                when (reachability.status) {
                    TunnelProbeStatus.REACHABLE -> "ONLINE"
                    TunnelProbeStatus.UNREACHABLE -> "NO NET"
                    TunnelProbeStatus.CHECKING -> "CHECK"
                    TunnelProbeStatus.IDLE -> "IDLE"
                },
            )
        }
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            TrafficValue(
                modifier = Modifier.weight(1f),
                label = "دریافت",
                value = formatTrafficBytes(stats.receivedBytes),
                accent = Primary,
                symbol = "↓",
            )
            TrafficValue(
                modifier = Modifier.weight(1f),
                label = "ارسال",
                value = formatTrafficBytes(stats.sentBytes),
                accent = Positive,
                symbol = "↑",
            )
        }
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            ThroughputMetric(
                modifier = Modifier.weight(1f),
                label = "دانلود لحظه‌ای",
                value = formatThroughputMbps(latestRate?.downloadBytesPerSecond),
                accent = Primary,
            )
            ThroughputMetric(
                modifier = Modifier.weight(1f),
                label = "آپلود لحظه‌ای",
                value = formatThroughputMbps(latestRate?.uploadBytesPerSecond),
                accent = Positive,
            )
        }
        LiveThroughputChart(rateHistory)
        HorizontalDivider(color = DividerColor)
        val handshakeLabel = if (stats.latestHandshakeEpochMillis > 0L) {
            "آخرین Handshake: " + elapsedSince(stats.latestHandshakeEpochMillis)
        } else {
            "هنوز Handshake موفقی ثبت نشده است"
        }
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(7.dp).background(
                if (stats.latestHandshakeEpochMillis > 0L) Positive else Warning,
                CircleShape,
            ))
            Spacer(Modifier.width(9.dp))
            Text(
                handshakeLabel,
                color = if (stats.latestHandshakeEpochMillis > 0L) Positive else Warning,
                style = MaterialTheme.typography.bodySmall,
            )
        }
        val probeMessage = when (reachability.status) {
            TunnelProbeStatus.REACHABLE ->
                "آزمون HTTPS از داخل برنامه موفق بود (${reachability.successfulProvider ?: "مقصد تأییدشده"})."
            TunnelProbeStatus.CHECKING ->
                "در حال آزمون HTTPS از داخل نشست برنامه..."
            TunnelProbeStatus.UNREACHABLE ->
                "آزمون HTTPS از داخل برنامه شکست خورد. " + probeFailureMessage(reachability.failure)
            TunnelProbeStatus.IDLE ->
                "آزمون اینترنت پس از فعال‌شدن موتور اجرا می‌شود."
        }
        Text(
            probeMessage,
            color = when (reachability.status) {
                TunnelProbeStatus.REACHABLE -> Positive
                TunnelProbeStatus.UNREACHABLE -> Danger
                TunnelProbeStatus.CHECKING -> Warning
                TunnelProbeStatus.IDLE -> MutedText
            },
            style = MaterialTheme.typography.bodySmall,
            lineHeight = 18.sp,
        )
        Text(
            "شمارنده‌ها و Handshake از موتور WireGuard خوانده می‌شوند. آزمون HTTPS فقط دسترسی همان مقصدها را می‌سنجد و سلامت تمام سایت‌ها را تضمین نمی‌کند.",
            color = MutedText,
            style = MaterialTheme.typography.labelSmall,
            lineHeight = 17.sp,
        )
    }
}

@Composable
private fun TrafficValue(
    modifier: Modifier,
    label: String,
    value: String,
    accent: Color,
    symbol: String,
) {
    Column(
        modifier
            .background(PanelRaised, RoundedCornerShape(12.dp))
            .border(1.dp, DividerColor, RoundedCornerShape(12.dp))
            .padding(horizontal = 12.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(7.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(symbol, color = accent, fontWeight = FontWeight.Bold, fontSize = 16.sp)
            Spacer(Modifier.width(6.dp))
            Text(label, color = SecondaryText, style = MaterialTheme.typography.labelMedium)
        }
        Text(
            value,
            color = MainText,
            fontSize = 17.sp,
            fontWeight = FontWeight.Bold,
            maxLines = 1,
        )
    }
}

@Composable
private fun ThroughputMetric(
    modifier: Modifier,
    label: String,
    value: String,
    accent: Color,
) {
    Column(
        modifier
            .background(PanelRaised, RoundedCornerShape(12.dp))
            .border(1.dp, DividerColor, RoundedCornerShape(12.dp))
            .padding(horizontal = 12.dp, vertical = 11.dp),
        verticalArrangement = Arrangement.spacedBy(7.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(7.dp).background(accent, CircleShape))
            Spacer(Modifier.width(7.dp))
            Text(label, color = SecondaryText, style = MaterialTheme.typography.labelSmall)
        }
        Text(
            value,
            color = MainText,
            fontSize = 16.sp,
            fontWeight = FontWeight.Bold,
            maxLines = 1,
        )
    }
}

@Composable
private fun LiveThroughputChart(samples: List<TrafficRateSample>) {
    val glowTransition = rememberInfiniteTransition(label = "zeus-throughput-glow")
    val glowAlpha by glowTransition.animateFloat(
        initialValue = 0.45f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 1_700, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse,
        ),
        label = "zeus-throughput-glow-alpha",
    )

    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text("نمودار زندهٔ پهنای باند", color = MainText, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.size(6.dp).background(Positive.copy(alpha = glowAlpha), CircleShape))
                Spacer(Modifier.width(6.dp))
                Text("LIVE · 3s", color = Positive, style = MaterialTheme.typography.labelSmall, letterSpacing = 0.6.sp)
            }
        }
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(116.dp)
                .background(Panel.copy(alpha = 0.76f), RoundedCornerShape(13.dp))
                .border(1.dp, DividerColor, RoundedCornerShape(13.dp))
                .padding(horizontal = 10.dp, vertical = 9.dp),
        ) {
            Canvas(Modifier.fillMaxSize()) {
                val top = size.height * 0.08f
                val bottom = size.height * 0.92f
                for (index in 0..3) {
                    val y = top + (bottom - top) * index / 3f
                    drawLine(
                        color = DividerColor.copy(alpha = 0.7f),
                        start = Offset(0f, y),
                        end = Offset(size.width, y),
                        strokeWidth = 1.dp.toPx(),
                    )
                }

                if (samples.size == 1) {
                    drawCircle(
                        color = Primary.copy(alpha = glowAlpha),
                        radius = 4.dp.toPx(),
                        center = Offset(size.width / 2f, bottom),
                    )
                } else if (samples.size >= 2) {
                    val peakBytesPerSecond = samples.maxOf {
                        maxOf(it.downloadBytesPerSecond, it.uploadBytesPerSecond)
                    }.coerceAtLeast(32_000.0)

                    fun point(index: Int, bytesPerSecond: Double): Offset {
                        val x = size.width * index.toFloat() / (samples.size - 1).toFloat()
                        val normalized = (bytesPerSecond / peakBytesPerSecond).toFloat().coerceIn(0f, 1f)
                        val y = bottom - normalized * (bottom - top)
                        return Offset(x, y)
                    }

                    val downloadPath = Path()
                    val uploadPath = Path()
                    samples.forEachIndexed { index, sample ->
                        val download = point(index, sample.downloadBytesPerSecond)
                        val upload = point(index, sample.uploadBytesPerSecond)
                        if (index == 0) {
                            downloadPath.moveTo(download.x, download.y)
                            uploadPath.moveTo(upload.x, upload.y)
                        } else {
                            downloadPath.lineTo(download.x, download.y)
                            uploadPath.lineTo(upload.x, upload.y)
                        }
                    }

                    drawPath(
                        path = downloadPath,
                        color = Primary.copy(alpha = 0.14f + 0.10f * glowAlpha),
                        style = Stroke(width = 8.dp.toPx(), cap = StrokeCap.Round),
                    )
                    drawPath(
                        path = uploadPath,
                        color = Positive.copy(alpha = 0.14f + 0.10f * glowAlpha),
                        style = Stroke(width = 8.dp.toPx(), cap = StrokeCap.Round),
                    )
                    drawPath(
                        path = downloadPath,
                        color = Primary,
                        style = Stroke(width = 2.5.dp.toPx(), cap = StrokeCap.Round),
                    )
                    drawPath(
                        path = uploadPath,
                        color = Positive,
                        style = Stroke(width = 2.5.dp.toPx(), cap = StrokeCap.Round),
                    )

                    val last = samples.last()
                    val lastIndex = samples.lastIndex
                    val downloadPoint = point(lastIndex, last.downloadBytesPerSecond)
                    val uploadPoint = point(lastIndex, last.uploadBytesPerSecond)
                    drawCircle(Primary, radius = 3.5.dp.toPx(), center = downloadPoint)
                    drawCircle(Positive, radius = 3.5.dp.toPx(), center = uploadPoint)
                }
            }
            if (samples.size < 2) {
                Text(
                    "در حال جمع‌آوری نمونه‌های واقعی تونل...",
                    modifier = Modifier.align(Alignment.Center),
                    color = MutedText,
                    style = MaterialTheme.typography.labelSmall,
                )
            }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.size(7.dp).background(Primary, CircleShape))
                Spacer(Modifier.width(6.dp))
                Text("دریافت از سرور", color = SecondaryText, style = MaterialTheme.typography.labelSmall)
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.size(7.dp).background(Positive, CircleShape))
                Spacer(Modifier.width(6.dp))
                Text("ارسال به سرور", color = SecondaryText, style = MaterialTheme.typography.labelSmall)
            }
        }
    }
}

private fun formatThroughputMbps(bytesPerSecond: Double?): String {
    if (bytesPerSecond == null) return "در حال سنجش"
    val megabitsPerSecond = bytesPerSecond * 8.0 / 1_000_000.0
    return String.format(Locale.US, "%.1f Mbps", megabitsPerSecond)
}


@Composable
private fun ProfileSetupCard(
    configured: Boolean,
    identityConfigured: Boolean,
    customerSignedIn: Boolean,
    authBusy: Boolean,
    authMessage: String,
    onSignIn: () -> Unit,
    onSignOut: () -> Unit,
    profileSaved: Boolean,
    hasPendingEnrollment: Boolean,
    hasPendingInviteEnrollment: Boolean,
    activationCode: String,
    showInviteFallback: Boolean,
    enrollmentBusy: Boolean,
    importBusy: Boolean,
    enrollmentMessage: String,
    profileMessage: String,
    profileDraft: String,
    showAdvancedImport: Boolean,
    canForgetProfile: Boolean,
    onActivationCodeChange: (String) -> Unit,
    onToggleInviteFallback: () -> Unit,
    onEnroll: () -> Unit,
    onChooseFile: () -> Unit,
    onToggleAdvanced: () -> Unit,
    onProfileDraftChange: (String) -> Unit,
    onSaveProfile: () -> Unit,
    onForgetProfile: () -> Unit,
    serviceUrlDraft: String,
    serviceUrlMessage: String,
    onServiceUrlChange: (String) -> Unit,
    onSaveServiceUrl: () -> Unit,
) {
    PanelCard {
        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text("اتصال امن ZEUS", color = MainText, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
            Text(
                "با یک لمس متصل شوید. کلیدها روی همین گوشی ساخته می‌شوند و پروفایل به‌صورت رمزگذاری‌شده ذخیره می‌گردد.",
                color = SecondaryText,
                style = MaterialTheme.typography.bodySmall,
                lineHeight = 19.sp,
            )
        }

        if (profileSaved) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                StatusPill(Positive, "READY")
                Spacer(Modifier.width(9.dp))
                Text("پروفایل رمزگذاری‌شده روی این گوشی ذخیره است.", color = SecondaryText, style = MaterialTheme.typography.bodySmall)
            }
            Text(
                "پروفایل این دستگاه آماده است و به‌صورت امن روی گوشی نگهداری می‌شود.",
                color = SecondaryText,
                style = MaterialTheme.typography.bodySmall,
                lineHeight = 18.sp,
            )
            OutlinedButton(
                onClick = onChooseFile,
                enabled = canForgetProfile && !importBusy,
                modifier = Modifier.fillMaxWidth().height(46.dp),
                shape = RoundedCornerShape(13.dp),
                border = androidx.compose.foundation.BorderStroke(1.dp, DividerColor),
            ) {
                Text(if (importBusy) "در حال خواندن فایل..." else "جایگزینی با فایل کانفیگ")
            }
            TextButton(onClick = onForgetProfile, enabled = canForgetProfile, modifier = Modifier.align(Alignment.End)) {
                Text("حذف پروفایل از این گوشی", color = Danger)
            }
        } else {
            if (hasPendingEnrollment) {
                InlineNotice(
                    text = if (hasPendingInviteEnrollment) {
                        "ثبت قبلی با کد دعوت به‌صورت رمزگذاری‌شده ذخیره شده است؛ برای ادامه نیازی به واردکردن دوبارهٔ کد نیست."
                    } else {
                        "ثبت قبلی به‌صورت امن ذخیره شده است. برای ادامه از همان کلید دستگاه استفاده می‌شود؛ ممکن است ورود دوباره لازم باشد."
                    },
                    color = Warning,
                )
            }
            if (hasPendingInviteEnrollment) {
                Button(
                    onClick = onEnroll,
                    enabled = configured && !enrollmentBusy,
                    modifier = Modifier.fillMaxWidth().height(48.dp),
                    shape = RoundedCornerShape(13.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = Primary, contentColor = Color.White),
                ) {
                    Text(if (enrollmentBusy) "در حال ادامهٔ ثبت..." else "ادامهٔ ثبت قبلی")
                }
            }

            if (identityConfigured) {
                if (customerSignedIn) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        StatusPill(Positive, "ACCOUNT VERIFIED")
                        Spacer(Modifier.width(8.dp))
                        Text("حساب برای ثبت دستگاه آماده است.", color = SecondaryText, style = MaterialTheme.typography.bodySmall)
                    }
                    Button(
                        onClick = onEnroll,
                        enabled = configured && !enrollmentBusy && !profileSaved,
                        modifier = Modifier.fillMaxWidth().height(52.dp),
                        shape = RoundedCornerShape(15.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = Primary, contentColor = Color.White),
                    ) {
                        Text(if (enrollmentBusy) "در حال دریافت کلید..." else "ثبت دستگاه و دریافت خودکار کلید", fontWeight = FontWeight.Bold)
                    }
                    TextButton(onClick = onSignOut, modifier = Modifier.align(Alignment.End)) {
                        Text("خروج از حساب", color = SecondaryText)
                    }
                } else {
                    Text(
                        "برای ساخت حساب جدید یا ورود، تأیید هویت در صفحهٔ رسمی سرویس انجام می‌شود.",
                        color = SecondaryText,
                        style = MaterialTheme.typography.bodySmall,
                        lineHeight = 19.sp,
                    )
                    Button(
                        onClick = onSignIn,
                        enabled = configured && !authBusy,
                        modifier = Modifier.fillMaxWidth().height(52.dp),
                        shape = RoundedCornerShape(15.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = Primary, contentColor = Color.White),
                    ) {
                        Icon(Icons.Outlined.Person, contentDescription = null)
                        Spacer(Modifier.width(8.dp))
                        Text(if (authBusy) "در حال بازکردن ورود امن..." else "ورود / ساخت حساب ZEUS", fontWeight = FontWeight.Bold)
                    }
                }
            } else {
                InlineNotice(
                    text = "برای شروع فقط دکمه اتصال را در بالای صفحه بزنید.",
                    color = Warning,
                )
            }

            if (!configured) {
                InlineNotice(
                    text = "آدرس سرویس هنوز تنظیم نشده است.",
                    color = Warning,
                )
                OutlinedTextField(
                    value = serviceUrlDraft,
                    onValueChange = onServiceUrlChange,
                    modifier = Modifier.fillMaxWidth(),
                    label = { Text("آدرس سرویس ZEUS (HTTPS)") },
                    placeholder = { Text("https://api.example.com") },
                    singleLine = true,
                    textStyle = MaterialTheme.typography.bodyMedium,
                    shape = RoundedCornerShape(13.dp),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = Primary,
                        unfocusedBorderColor = DividerColor,
                        focusedLabelColor = Primary,
                        unfocusedLabelColor = MutedText,
                        cursorColor = Primary,
                    ),
                )
                Button(
                    onClick = onSaveServiceUrl,
                    enabled = serviceUrlDraft.isNotBlank(),
                    modifier = Modifier.fillMaxWidth().height(48.dp),
                    shape = RoundedCornerShape(13.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = PanelRaised, contentColor = MainText),
                ) {
                    Text("ذخیره آدرس سرویس")
                }
                if (serviceUrlMessage.isNotBlank()) {
                    InlineNotice(
                        text = serviceUrlMessage,
                        color = if (serviceUrlMessage.startsWith("آدرس سرویس ذخیره")) Positive else Warning,
                    )
                }
            }

            if (false && !customerSignedIn && !showInviteFallback && !hasPendingInviteEnrollment) {
                TextButton(onClick = onToggleInviteFallback, modifier = Modifier.align(Alignment.Start)) {
                    Text("کد دعوت یک‌بارمصرف دارم", color = SecondaryText)
                }
            }

            if (false && showInviteFallback && !customerSignedIn && !hasPendingInviteEnrollment) {
                OutlinedTextField(
                    value = activationCode,
                    onValueChange = onActivationCodeChange,
                    modifier = Modifier.fillMaxWidth(),
                    label = { Text("کد دعوت") },
                    placeholder = { Text("کد یک‌بارمصرف ۴۳ نویسه‌ای") },
                    singleLine = true,
                    visualTransformation = PasswordVisualTransformation(),
                    textStyle = MaterialTheme.typography.bodyMedium,
                    shape = RoundedCornerShape(13.dp),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = Primary,
                        unfocusedBorderColor = DividerColor,
                        focusedLabelColor = Primary,
                        unfocusedLabelColor = MutedText,
                        cursorColor = Primary,
                    ),
                )
                Button(
                    onClick = onEnroll,
                    enabled = configured && activationCode.isNotBlank() && !enrollmentBusy,
                    modifier = Modifier.fillMaxWidth().height(48.dp),
                    shape = RoundedCornerShape(13.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = PanelRaised, contentColor = MainText),
                ) {
                    Text(if (enrollmentBusy) "در حال ثبت..." else "ثبت دستگاه با کد دعوت")
                }
            }

            if (authMessage.isNotBlank()) {
                InlineNotice(
                    text = authMessage,
                    color = if (noticeIsPositive(customerSignedIn)) Positive else Warning,
                )
            }

            OutlinedButton(
                onClick = onChooseFile,
                enabled = canForgetProfile && !importBusy,
                modifier = Modifier.fillMaxWidth().height(46.dp),
                shape = RoundedCornerShape(13.dp),
                border = androidx.compose.foundation.BorderStroke(1.dp, DividerColor),
            ) {
                Text(if (importBusy) "در حال خواندن فایل..." else "واردکردن فایل کانفیگ (.conf)")
            }

            TextButton(onClick = onToggleAdvanced, modifier = Modifier.align(Alignment.Start)) {
                Text(if (showAdvancedImport) "بستن ورود دستی پیشرفته" else "ورود دستی متن کانفیگ (پیشرفته)", color = MutedText)
            }

            if (showAdvancedImport) {
                OutlinedTextField(
                    value = profileDraft,
                    onValueChange = onProfileDraftChange,
                    modifier = Modifier.fillMaxWidth(),
                    label = { Text("متن کامل WireGuard") },
                    placeholder = { Text("[Interface] ... [Peer] ...") },
                    minLines = 4,
                    maxLines = 8,
                    textStyle = MaterialTheme.typography.bodySmall,
                    shape = RoundedCornerShape(13.dp),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = Primary,
                        unfocusedBorderColor = DividerColor,
                        focusedLabelColor = Primary,
                        unfocusedLabelColor = MutedText,
                        cursorColor = Primary,
                    ),
                )
                Button(
                    onClick = onSaveProfile,
                    enabled = profileDraft.isNotBlank() && canForgetProfile && !importBusy,
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(13.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = PanelRaised, contentColor = MainText),
                ) { Text("اعتبارسنجی و ذخیرهٔ امن") }
            }
        }

        if (enrollmentMessage.isNotBlank()) {
            // Success styling follows profileSaved state, not localized message text.
            InlineNotice(
                text = enrollmentMessage,
                color = if (noticeIsPositive(profileSaved)) Positive else Warning,
            )
        }
        if (profileMessage.isNotBlank()) {
            // Success styling follows profileSaved state, not localized message text.
            InlineNotice(
                text = profileMessage,
                color = if (noticeIsPositive(profileSaved)) Positive else Warning,
            )
        }
    }
}

@Composable
private fun LiveStatusCard(
    state: WireGuardState,
    profileSaved: Boolean,
    network: NetworkCondition,
    stats: WireGuardTrafficStats,
    reachability: TunnelConnectivityResult,
) {
    val engineUp = state == WireGuardState.ENGINE_UP
    val netLabel = when (network) {
        NetworkCondition.ONLINE -> "آنلاین"
        NetworkCondition.LIMITED -> "محدود"
        NetworkCondition.OFFLINE -> "آفلاین"
        else -> "نامشخص"
    }
    val netColor = when (network) {
        NetworkCondition.ONLINE -> Positive
        NetworkCondition.LIMITED -> Warning
        NetworkCondition.OFFLINE -> Danger
        else -> MutedText
    }
    val tunnelLabel = when (state) {
        WireGuardState.ENGINE_UP -> "فعال"
        WireGuardState.CONNECTING -> "در حال اتصال"
        WireGuardState.DISCONNECTING -> "قطع شدن"
        WireGuardState.DISCONNECTED -> "خاموش"
    }
    PanelCard {
        Text("وضعیت لحظه‌ای", color = MainText, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            StatusPill(netColor, "شبکه " + netLabel)
            StatusPill(if (engineUp) Positive else MutedText, "تونل " + tunnelLabel)
            StatusPill(if (profileSaved) Positive else Warning, if (profileSaved) "پروفایل" else "بدون پروفایل")
        }
        HorizontalDivider(color = DividerColor)
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Column {
                Text("ارسال", color = MutedText, style = MaterialTheme.typography.labelSmall)
                Text(formatTrafficBytes(stats.sentBytes), color = MainText, fontWeight = FontWeight.SemiBold)
            }
            Column(horizontalAlignment = Alignment.End) {
                Text("دریافت", color = MutedText, style = MaterialTheme.typography.labelSmall)
                Text(formatTrafficBytes(stats.receivedBytes), color = MainText, fontWeight = FontWeight.SemiBold)
            }
        }
        HorizontalDivider(color = DividerColor)
        Text(
            if (engineUp) {
                when (reachability.status) {
                    TunnelProbeStatus.REACHABLE -> "مسیر اینترنت از داخل تونل تأیید شد."
                    TunnelProbeStatus.CHECKING -> "در حال بررسی دسترسی اینترنت..."
                    else -> "تونل روشن است؛ تأیید HTTPS هنوز کامل نشده."
                }
            } else {
                "برای دیدن آمار زنده، از خانه وصل شوید."
            },
            color = SecondaryText,
            style = MaterialTheme.typography.bodyMedium,
            lineHeight = 20.sp,
        )
    }
}

@Composable
private fun SmartRoutingCard() {
    LiveStatusCard(
        state = WireGuardState.DISCONNECTED,
        profileSaved = false,
        network = NetworkCondition.UNKNOWN,
        stats = WireGuardTrafficStats.EMPTY,
        reachability = TunnelConnectivityResult.IDLE,
    )
}

@Composable
private fun CustomerAccountCard(
    identityConfigured: Boolean,
    signedIn: Boolean,
    authBusy: Boolean,
    authMessage: String,
    onSignIn: () -> Unit,
    onSignOut: () -> Unit,
    profileSaved: Boolean,
    onGoHome: () -> Unit,
) {
    PanelCard {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Surface(shape = RoundedCornerShape(14.dp), color = Primary.copy(alpha = 0.15f)) {
                Icon(Icons.Outlined.Person, contentDescription = null, tint = Primary, modifier = Modifier.padding(13.dp).size(25.dp))
            }
            Spacer(modifier = Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                Text("دستگاه ZEUS", color = MainText, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
                Text(
                    if (profileSaved) "پروفایل امن روی این گوشی آماده است."
                    else "برای اتصال فقط از صفحه خانه دکمه اتصال را بزنید.",
                    color = SecondaryText,
                    style = MaterialTheme.typography.bodySmall,
                )
            }
            StatusPill(
                if (profileSaved) Positive else Primary,
                if (profileSaved) "READY" else "LOCAL",
            )
        }
        Text(
            "این نسخه بدون ورود ابری کار می‌کند. پروفایل با یک لمس ساخته و روی دستگاه نگهداری می‌شود.",
            color = SecondaryText,
            style = MaterialTheme.typography.bodySmall,
            lineHeight = 19.sp,
        )
        if (signedIn) {
            Button(
                onClick = onSignOut,
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(13.dp),
                colors = ButtonDefaults.buttonColors(containerColor = PanelRaised, contentColor = MainText),
            ) {
                Text("خروج از نشست ابری")
            }
        }
        if (authMessage.isNotBlank()) {
            InlineNotice(authMessage, if (noticeIsPositive(signedIn)) Positive else Warning)
        }
        if (!profileSaved) {
            Button(
                onClick = onGoHome,
                modifier = Modifier.fillMaxWidth().height(50.dp),
                shape = RoundedCornerShape(13.dp),
                colors = ButtonDefaults.buttonColors(containerColor = Primary, contentColor = Color.Black),
            ) {
                Text("رفتن به اتصال", fontWeight = FontWeight.Bold)
            }
        } else {
            Text("از خانه می‌توانید وصل یا قطع کنید.", color = MutedText, style = MaterialTheme.typography.bodySmall)
        }
        // Keep parameters used for future OIDC without showing dead UI.
        if (false && identityConfigured) {
            Button(onClick = onSignIn, enabled = !authBusy) { Text("ورود") }
        }
    }
}

@Composable
private fun SettingsCard(
    enabled: Boolean,
    onEnabledChange: (Boolean) -> Unit,
    splitTunnelPolicy: SplitTunnelPolicy,
    onEditSplitTunnel: () -> Unit,
    onApplyIranPreset: () -> Unit,
    onOpenAccentPalette: () -> Unit,
) {
    val accent = LocalZeusAccent.current
    val Primary = accent
    val context = LocalContext.current
    val powerManager = remember(context) {
        context.getSystemService(PowerManager::class.java)
    }
    var batteryExempt by remember {
        mutableStateOf(
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M && powerManager != null) {
                powerManager.isIgnoringBatteryOptimizations(context.packageName)
            } else {
                true
            },
        )
    }
    PanelCard {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text("اتصال مجدد خودکار", color = MainText, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                Text(
                    "اگر تونل قطع شود، با برگشت شبکه دوباره وصل می‌شود.",
                    color = SecondaryText,
                    style = MaterialTheme.typography.bodySmall,
                    lineHeight = 18.sp,
                )
            }
            Switch(
                checked = enabled,
                onCheckedChange = onEnabledChange,
                colors = SwitchDefaults.colors(
                    checkedThumbColor = Color.White,
                    checkedTrackColor = Positive,
                    uncheckedThumbColor = SecondaryText,
                    uncheckedTrackColor = PanelRaised,
                ),
            )
        }
        HorizontalDivider(color = DividerColor)
        Text("Split Tunnel پیشرفته", color = MainText, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
        Text(
            when (splitTunnelPolicy.mode) {
                SplitTunnelMode.ALL -> "حالت کامل: همه برنامه‌ها از VPN."
                SplitTunnelMode.INCLUDE_SELECTED -> "فقط ${splitTunnelPolicy.packageNames.size} برنامه از VPN (Allowlist)."
                SplitTunnelMode.EXCLUDE_SELECTED -> "همه به‌جز ${splitTunnelPolicy.packageNames.size} برنامه از VPN (Bypass)."
            },
            color = SecondaryText,
            style = MaterialTheme.typography.bodySmall,
            lineHeight = 18.sp,
        )
        OutlinedButton(
            onClick = onEditSplitTunnel,
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(13.dp),
            border = androidx.compose.foundation.BorderStroke(1.dp, DividerColor),
        ) {
            Text("مدیریت برنامه‌ها و حالت تونل")
        }
        OutlinedButton(
            onClick = onApplyIranPreset,
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(13.dp),
            border = androidx.compose.foundation.BorderStroke(1.dp, Primary.copy(alpha = 0.35f)),
        ) {
            Text("خودکار: برنامه‌های ایرانی خارج از VPN")
        }

        OutlinedButton(
            onClick = onOpenAccentPalette,
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(13.dp),
            border = androidx.compose.foundation.BorderStroke(1.dp, Primary.copy(alpha = 0.45f)),
        ) {
            Text("پالت رنگی داشبورد")
        }
                        HorizontalDivider(color = DividerColor)
        Text("بهینه‌سازی باتری", color = MainText, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
        Text(
            if (batteryExempt) "محدودیت باتری برای ZEUS غیرفعال است؛ اتصال پایدارتر می‌ماند."
            else "برای اتصال پایدار در پس‌زمینه، محدودیت باتری را بردارید.",
            color = SecondaryText,
            style = MaterialTheme.typography.bodySmall,
            lineHeight = 18.sp,
        )
        if (!batteryExempt) {
            Button(
                onClick = {
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
                        runCatching {
                            val intent = Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS).apply {
                                data = Uri.parse("package:" + context.packageName)
                            }
                            context.startActivity(intent)
                        }
                        batteryExempt = powerManager?.isIgnoringBatteryOptimizations(context.packageName) == true
                    }
                },
                modifier = Modifier.fillMaxWidth().height(48.dp),
                shape = RoundedCornerShape(13.dp),
                colors = ButtonDefaults.buttonColors(containerColor = Primary, contentColor = Color.Black),
            ) {
                Text("رفع محدودیت باتری", fontWeight = FontWeight.Bold)
            }
        } else {
            StatusPill(Positive, "OPTIMIZED")
        }
        Text(
            "نسخه " + BuildConfig.VERSION_NAME,
            color = MutedText,
            style = MaterialTheme.typography.labelSmall,
        )
    }
}





@Composable
private fun LiveStatsDrawer(
    state: WireGuardState,
    stats: WireGuardTrafficStats,
    reachability: TunnelConnectivityResult,
    connectionVerified: Boolean,
    onRefreshProbe: () -> Unit,
) {
    var expanded by remember { mutableStateOf(false) }
    val accent = LocalZeusAccent.current
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .background(
                Brush.verticalGradient(listOf(Color(0xE6140824), Color(0xC0130519))),
                RoundedCornerShape(18.dp),
            )
            .border(1.dp, accent.copy(alpha = 0.35f), RoundedCornerShape(18.dp))
            .clickable { expanded = !expanded }
            .padding(horizontal = 14.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Row(
            Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text("آمار زنده اتصال", color = MainText, fontWeight = FontWeight.Bold)
                Text(
                    if (expanded) "برای جمع کردن ضربه بزنید" else "برای مشاهده جزئیات ضربه بزنید",
                    color = MutedText,
                    style = MaterialTheme.typography.labelSmall,
                )
            }
            Text(if (expanded) "▲" else "▼", color = accent, fontWeight = FontWeight.Bold)
        }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Text("↓ ${formatTrafficBytes(stats.receivedBytes)}", color = accent, style = MaterialTheme.typography.labelMedium, modifier = Modifier.weight(1f))
            Text("↑ ${formatTrafficBytes(stats.sentBytes)}", color = Positive, style = MaterialTheme.typography.labelMedium, modifier = Modifier.weight(1f))
            Text(
                text = when {
                    reachability.status == TunnelProbeStatus.CHECKING -> "⏱ …"
                    reachability.latencyMs != null -> "⏱ ${reachability.latencyMs}ms"
                    else -> "⏱ —"
                },
                color = if (reachability.status == TunnelProbeStatus.CHECKING) Warning else SecondaryText,
                style = MaterialTheme.typography.labelMedium,
                modifier = Modifier.clickable(enabled = reachability.status != TunnelProbeStatus.CHECKING) {
                    onRefreshProbe()
                },
            )
        }
        androidx.compose.animation.AnimatedVisibility(visible = expanded) {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                SmartMetricsRow(state = state, stats = stats, reachability = reachability, connectionVerified = connectionVerified)
                TrafficStatsCard(stats, reachability, onRefreshProbe)
                DualTrafficCards(stats)
            }
        }
    }
}

@Composable
private fun DualTrafficCards(stats: WireGuardTrafficStats) {
    val accent = LocalZeusAccent.current
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        NeonTrafficTile(
            modifier = Modifier.weight(1f),
            title = "دانلود",
            value = formatTrafficBytes(stats.receivedBytes),
            accent = accent,
            symbol = "↓",
        )
        NeonTrafficTile(
            modifier = Modifier.weight(1f),
            title = "آپلود",
            value = formatTrafficBytes(stats.sentBytes),
            accent = Positive,
            symbol = "↑",
        )
    }
}

@Composable
private fun NeonTrafficTile(
    modifier: Modifier,
    title: String,
    value: String,
    accent: Color,
    symbol: String,
) {
    Column(
        modifier
            .background(
                Brush.verticalGradient(listOf(Color(0xE6140824), Color(0xC0130519))),
                RoundedCornerShape(21.dp),
            )
            .border(1.dp, accent.copy(alpha = 0.55f), RoundedCornerShape(21.dp))
            .padding(horizontal = 14.dp, vertical = 16.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(symbol, color = accent, fontWeight = FontWeight.Black, fontSize = 18.sp)
            Text(title, color = AccentCyan, style = MaterialTheme.typography.labelMedium)
        }
        Text(value, color = MainText, fontWeight = FontWeight.Black, fontSize = 22.sp, maxLines = 1)
        Box(
            Modifier
                .fillMaxWidth()
                .height(3.dp)
                .background(
                    Brush.horizontalGradient(listOf(accent, AccentCyan)),
                    RoundedCornerShape(99.dp),
                ),
        )
    }
}

@Composable
private fun DottedNeonWave(active: Boolean, accent: Color) {
    val infinite = rememberInfiniteTransition(label = "dotted-wave")
    val phase by infinite.animateFloat(
        initialValue = 0f,
        targetValue = (Math.PI * 2).toFloat(),
        animationSpec = infiniteRepeatable(
            animation = tween(if (active) 1600 else 2800, easing = LinearEasing),
            repeatMode = RepeatMode.Restart,
        ),
        label = "wave-phase",
    )
    Canvas(
        modifier = Modifier
            .fillMaxWidth()
            .height(36.dp)
            .padding(vertical = 4.dp),
    ) {
        val dots = 28
        val amp = size.height * if (active) 0.38f else 0.22f
        val mid = size.height / 2f
        for (i in 0 until dots) {
            val x = size.width * (i / (dots - 1f))
            val y = mid + sin(phase + i * 0.45f) * amp
            val r = if (active) 3.2f else 2.2f
            drawCircle(
                color = accent.copy(alpha = 0.35f + 0.55f * (0.5f + 0.5f * sin(phase + i))),
                radius = r,
                center = Offset(x, y),
            )
        }
    }
}

private object IranianAppPackages {
    /** Common Iranian banking / local services — excluded from VPN so they stay reachable. */
    val KNOWN: Set<String> = setOf(
        "com.farsitel.bazaar",
        "com.myket",
        "ir.mservices.bank",
        "com.sibche.aspardproject.app",
        "cab.snapp.passenger",
        "cab.snapp.driver",
        "com.digikala.android",
        "com.digikala.digikala",
        "com.torob",
        "ir.divar",
        "com.aparat",
        "com.tebyan.android.tnews",
        "ir.nasim",
        "org.telegram.messenger",
        "org.telegram.plus",
        "com.whatsapp",
        "com.instagram.android",
        "com.samanpr.blu",
        "com.bmi.android.mobilebanking",
        "com.mobile.android.formobilebanking",
        "com.latam.android.persianbank",
        "ir.shaparak.softpos",
        "com.asan.pardakht",
    )
}

private data class SplitTunnelNotice(val message: String, val isSuccess: Boolean)

private data class LaunchableApp(
    val packageName: String,
    val label: String,
)

private fun loadLaunchableApps(context: Context): List<LaunchableApp> {
    val packageManager = context.packageManager
    val launcherIntent = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
    @Suppress("DEPRECATION")
    return packageManager.queryIntentActivities(launcherIntent, PackageManager.MATCH_ALL)
        .mapNotNull { resolveInfo ->
            val activityInfo = resolveInfo.activityInfo ?: return@mapNotNull null
            val packageName = activityInfo.packageName
            if (packageName == context.packageName) return@mapNotNull null
            val label = resolveInfo.loadLabel(packageManager)?.toString()?.takeIf { it.isNotBlank() }
                ?: packageName
            LaunchableApp(packageName, label)
        }
        .distinctBy { it.packageName }
        .sortedBy { it.label.lowercase(Locale.getDefault()) }
}

@Composable
private fun SplitTunnelDialog(
    currentPolicy: SplitTunnelPolicy,
    applications: List<LaunchableApp>,
    onDismiss: () -> Unit,
    onApply: (SplitTunnelPolicy) -> Unit,
) {
    var mode by remember(currentPolicy) { mutableStateOf(currentPolicy.mode) }
    var selectedPackages by remember(currentPolicy) { mutableStateOf(currentPolicy.packageNames) }
    var search by remember { mutableStateOf("") }
    var validationMessage by remember { mutableStateOf("") }

    val visibleApps = remember(applications, search) {
        applications.filter {
            search.isBlank() ||
                it.label.contains(search, ignoreCase = true) ||
                it.packageName.contains(search, ignoreCase = true)
        }
    }
    val visiblePackageNames = remember(applications) {
        applications.mapTo(mutableSetOf()) { it.packageName }
    }
    val unavailableSelectedPackages = remember(selectedPackages, visiblePackageNames) {
        selectedPackages.filterNot { it in visiblePackageNames }
    }
    val unavailableApps = remember(unavailableSelectedPackages, search) {
        unavailableSelectedPackages
            .filter { search.isBlank() || it.contains(search, ignoreCase = true) }
            .sorted()
            .map { LaunchableApp(it, "در فهرست فعلی Android قابل‌مشاهده نیست") }
    }
    val selectableApps = remember(visibleApps, unavailableApps) {
        unavailableApps + visibleApps
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("مسیریابی برنامه‌ها", color = MainText, fontWeight = FontWeight.Bold) },
        text = {
            Column(
                modifier = Modifier.fillMaxWidth().heightIn(max = 560.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Text("مشخص کن کدام برنامه‌ها از تونل عبور کنند.", color = SecondaryText, style = MaterialTheme.typography.bodySmall)
                listOf(
                    SplitTunnelMode.ALL to "همهٔ برنامه‌ها از VPN",
                    SplitTunnelMode.INCLUDE_SELECTED to "فقط برنامه‌های انتخاب‌شده از VPN",
                    SplitTunnelMode.EXCLUDE_SELECTED to "برنامه‌های انتخاب‌شده خارج از VPN",
                ).forEach { (option, label) ->
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        RadioButton(
                            selected = mode == option,
                            onClick = { mode = option; validationMessage = "" },
                        )
                        Text(label, color = MainText, style = MaterialTheme.typography.bodySmall)
                    }
                }
                if (mode != SplitTunnelMode.ALL) {
                    OutlinedTextField(
                        value = search,
                        onValueChange = { search = it },
                        modifier = Modifier.fillMaxWidth(),
                        singleLine = true,
                        label = { Text("جست‌وجوی برنامه") },
                    )
                    Text(
                        "انتخاب‌شده: ${selectedPackages.size} از حداکثر ${SplitTunnelPolicy.MAX_APPLICATIONS}",
                        color = SecondaryText,
                        style = MaterialTheme.typography.labelSmall,
                    )
                    if (applications.isEmpty() && unavailableSelectedPackages.isEmpty()) {
                        Text(
                            "برنامهٔ قابل‌نمایشی پیدا نشد. فهرست برنامه‌های دارای آیکون اجرا از Android خوانده می‌شود.",
                            color = Warning,
                            style = MaterialTheme.typography.bodySmall,
                        )
                    } else {
                        LazyColumn(
                            modifier = Modifier.fillMaxWidth().heightIn(max = 250.dp),
                        ) {
                            items(selectableApps, key = { it.packageName }) { app ->
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    Checkbox(
                                        checked = app.packageName in selectedPackages,
                                        onCheckedChange = { checked ->
                                            selectedPackages = if (checked) {
                                                if (selectedPackages.size >= SplitTunnelPolicy.MAX_APPLICATIONS) {
                                                    validationMessage = "حداکثر ۱۰۰ برنامه را می‌توان انتخاب کرد."
                                                    selectedPackages
                                                } else {
                                                    selectedPackages + app.packageName
                                                }
                                            } else {
                                                validationMessage = ""
                                                selectedPackages - app.packageName
                                            }
                                        },
                                    )
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(app.label, color = MainText, style = MaterialTheme.typography.bodyMedium)
                                        Text(app.packageName, color = MutedText, style = MaterialTheme.typography.labelSmall)
                                    }
                                }
                            }
                        }
                    }
                }
                if (validationMessage.isNotBlank()) {
                    Text(validationMessage, color = Warning, style = MaterialTheme.typography.bodySmall)
                }
                Text(
                    "تغییرات هنگام اتصال بعدی اعمال می‌شوند. این قابلیت مسیر برنامه‌ها را در Android تنظیم می‌کند؛ به‌تنهایی فیلترینگ را دور نمی‌زند.",
                    color = MutedText,
                    style = MaterialTheme.typography.labelSmall,
                    lineHeight = 16.sp,
                )
            }
        },
        confirmButton = {
            TextButton(
                onClick = {
                    val policy = SplitTunnelPolicy(
                        mode = mode,
                        packageNames = if (mode == SplitTunnelMode.ALL) emptySet() else selectedPackages,
                    )
                    try {
                        policy.validate()
                        onApply(policy)
                    } catch (error: IllegalArgumentException) {
                        validationMessage = error.message ?: "تنظیم انتخاب‌شده معتبر نیست."
                    }
                },
            ) { Text("ذخیره") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("انصراف") } },
        containerColor = Panel,
        titleContentColor = MainText,
        textContentColor = SecondaryText,
    )
}


@Composable
private fun SmartMetricsRow(
    state: WireGuardState,
    stats: WireGuardTrafficStats,
    reachability: TunnelConnectivityResult,
    connectionVerified: Boolean,
) {
    val Primary = LocalZeusAccent.current
    val engineUp = state == WireGuardState.ENGINE_UP
    val securityLabel = when {
        connectionVerified -> "امن"
        engineUp -> "در حال تأیید"
        else -> "آماده"
    }
    val securityColor = when {
        connectionVerified -> Positive
        engineUp -> Warning
        else -> Silver
    }
    val usage = formatTrafficBytes(stats.receivedBytes + stats.sentBytes)
    val tunnelLabel = if (stats.latestHandshakeEpochMillis > 0L) "فعال" else "—"

    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            SmartMetricTile(modifier = Modifier.weight(1f), title = "امنیت", value = securityLabel, accent = securityColor)
            SmartMetricTile(modifier = Modifier.weight(1f), title = "وضعیت", value = if (engineUp) "آنلاین" else "آفلاین", accent = if (engineUp) Primary else MutedText)
        }
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            SmartMetricTile(modifier = Modifier.weight(1f), title = "ترافیک", value = usage, accent = Silver)
            SmartMetricTile(modifier = Modifier.weight(1f), title = "تونل", value = tunnelLabel, accent = if (engineUp) Primary else MutedText)
        }
    }
}

@Composable
private fun SmartMetricTile(
    modifier: Modifier,
    title: String,
    value: String,
    accent: Color,
) {
    Column(
        modifier
            .background(
                brush = Brush.verticalGradient(listOf(PanelRaised, Panel)),
                shape = RoundedCornerShape(18.dp),
            )
            .border(1.dp, accent.copy(alpha = 0.28f), RoundedCornerShape(18.dp))
            .padding(horizontal = 14.dp, vertical = 14.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Text(title, color = MutedText, style = MaterialTheme.typography.labelSmall, letterSpacing = 0.8.sp)
        Text(value, color = MainText, fontWeight = FontWeight.Bold, fontSize = 16.sp, maxLines = 1)
        Box(
            Modifier
                .fillMaxWidth()
                .height(2.dp)
                .background(
                    Brush.horizontalGradient(listOf(accent.copy(alpha = 0.05f), accent, accent.copy(alpha = 0.05f))),
                    RoundedCornerShape(99.dp),
                ),
        )
    }
}

@Composable
private fun PanelCard(content: @Composable ColumnScope.() -> Unit) {
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .border(
                width = 1.dp,
                brush = Brush.linearGradient(
                    listOf(
                        Primary.copy(alpha = 0.55f),
                        Color(0x1FF3EDE2),
                        Primary.copy(alpha = 0.12f),
                    ),
                ),
                shape = RoundedCornerShape(22.dp),
            ),
        shape = RoundedCornerShape(22.dp),
        colors = CardDefaults.cardColors(containerColor = Panel.copy(alpha = 0.94f)),
        elevation = CardDefaults.cardElevation(defaultElevation = 6.dp),
    ) {
        Box {
            Box(
                Modifier
                    .matchParentSize()
                    .background(
                        Brush.linearGradient(
                            listOf(
                                GraphiteGlow.copy(alpha = 0.55f),
                                Color.Transparent,
                                Primary.copy(alpha = 0.04f),
                            ),
                        ),
                    ),
            )
            Column(
                modifier = Modifier.padding(18.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
                content = content,
            )
        }
    }
}

@Composable
private fun StatusPill(color: Color, label: String) {
    Surface(
        shape = RoundedCornerShape(50),
        color = color.copy(alpha = 0.12f),
        border = androidx.compose.foundation.BorderStroke(1.dp, color.copy(alpha = 0.28f)),
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Box(Modifier.size(6.dp).background(color, CircleShape))
            Text(label, color = color, style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.SemiBold)
        }
    }
}

@Composable
private fun InlineNotice(text: String, color: Color) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .background(color.copy(alpha = 0.08f), RoundedCornerShape(11.dp))
            .border(1.dp, color.copy(alpha = 0.22f), RoundedCornerShape(11.dp))
            .padding(horizontal = 12.dp, vertical = 10.dp),
        verticalAlignment = Alignment.Top,
    ) {
        Box(
            Modifier.padding(top = 5.dp).size(6.dp).background(color, CircleShape)
        )
        Spacer(Modifier.width(9.dp))
        Text(text, color = SecondaryText, style = MaterialTheme.typography.bodySmall, lineHeight = 18.sp)
    }
}

private suspend fun readProfileDocument(
    resolver: ContentResolver,
    uri: Uri,
): String = withContext(Dispatchers.IO) {
    val input = resolver.openInputStream(uri) ?: throw IOException("Selected file cannot be opened.")
    input.use { stream ->
        val output = ByteArrayOutputStream()
        val buffer = ByteArray(4_096)
        var total = 0
        try {
            while (true) {
                val count = stream.read(buffer)
                if (count < 0) break
                total += count
                if (total > 64 * 1024) throw IOException("Selected profile exceeds 64 KiB.")
                output.write(buffer, 0, count)
            }
            val bytes = output.toByteArray()
            try {
                String(bytes, Charsets.UTF_8)
            } finally {
                bytes.fill(0)
            }
        } finally {
            buffer.fill(0)
        }
    }
}

private fun formatTrafficBytes(bytes: Long): String {
    val safeBytes = bytes.coerceAtLeast(0L).toDouble()
    val units = arrayOf("B", "KB", "MB", "GB", "TB")
    var value = safeBytes
    var unitIndex = 0
    while (value >= 1024.0 && unitIndex < units.lastIndex) {
        value /= 1024.0
        unitIndex++
    }
    val raw = if (unitIndex == 0) {
        value.toLong().toString() + " " + units[unitIndex]
    } else {
        String.format(Locale.US, "%.1f %s", value, units[unitIndex])
    }
    return "‎" + raw
}

private fun elapsedSince(epochMillis: Long): String {
    if (epochMillis <= 0L) return "نامشخص"
    val seconds = ((System.currentTimeMillis() - epochMillis).coerceAtLeast(0L)) / 1_000L
    return when {
        seconds < 60L -> seconds.toString() + " ثانیه قبل"
        seconds < 3_600L -> (seconds / 60L).toString() + " دقیقه قبل"
        seconds < 86_400L -> (seconds / 3_600L).toString() + " ساعت قبل"
        else -> (seconds / 86_400L).toString() + " روز قبل"
    }
}
