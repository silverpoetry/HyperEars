package dev.hyperears

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.Bundle
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.key
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Density
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import dev.hyperears.R
import dev.hyperears.bridge.BroadcastIdentity
import dev.hyperears.bridge.ModuleContract
import dev.hyperears.bridge.SessionHistoryContract
import dev.hyperears.diagnostics.AppDiagnosticLog
import dev.hyperears.diagnostics.DiagnosticLogExporter
import dev.hyperears.integration.ControlOwnership
import dev.hyperears.integration.EarbudState
import dev.hyperears.integration.NoiseMode
import dev.hyperears.integration.RoseCambrianAdapter
import dev.hyperears.integration.RoseCambrianGameModeFeatureState
import dev.hyperears.integration.RoseCambrianSetGameModeRequest
import dev.hyperears.integration.RoseCambrianControlRequest
import dev.hyperears.integration.RoseCambrianTransparencyFeatureState
import dev.hyperears.integration.RoseCambrianTransparencyLevel
import dev.hyperears.integration.StandardControlRequest
import dev.hyperears.localization.localizedText
import dev.hyperears.root.RootAction
import dev.hyperears.root.RootActionState
import dev.hyperears.root.RootCommandRunner
import dev.hyperears.settings.ModuleSettings
import dev.hyperears.settings.SettingsCommit
import dev.hyperears.ui.components.openProjectLink
import dev.hyperears.ui.dashboard.DashboardRuntimeState
import dev.hyperears.ui.dashboard.DeviceSessionCollection
import dev.hyperears.ui.dashboard.DeviceSessionReducer
import dev.hyperears.ui.dashboard.DeviceSessionSnapshot
import dev.hyperears.ui.navigation.HyperEarsApp
import dev.hyperears.ui.theme.HyperEarsTheme
import dev.hyperears.ui.theme.UiPreferencesStore
import dev.hyperears.update.ReleaseInfo
import dev.hyperears.update.UpdateCheckCoordinator
import dev.hyperears.update.UpdateCheckPreferences
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.launch

class MainActivity : ComponentActivity() {
    private val sessionCollection = MutableStateFlow(DeviceSessionCollection())
    private val runtimeState = MutableStateFlow(DashboardRuntimeState())
    private val settings get() = (application as HyperEarsApplication).settings
    private val autoCheckUpdates = MutableStateFlow(true)
    private val rootAvailable = MutableStateFlow<Boolean?>(null)
    private val rootActionState = MutableStateFlow<RootActionState>(RootActionState.Idle)
    private val activityScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private val updateCheckPreferences by lazy { UpdateCheckPreferences(this) }
    private val updateCheckCoordinator by lazy {
        UpdateCheckCoordinator(
            preferences = updateCheckPreferences,
            scope = activityScope,
            currentVersion = BuildConfig.VERSION_NAME,
        )
    }
    private val uiPreferencesStore by lazy { UiPreferencesStore(this) }
    private val dashboardRefreshedSessionTokens = mutableSetOf<String>()
    private var activityStarted = false
    private var dashboardVisible = false

    private val createDiagnosticDocument = registerForActivityResult(
        ActivityResultContracts.CreateDocument("text/plain"),
    ) { destination ->
        if (destination == null) return@registerForActivityResult
        activityScope.launch {
            val diagnosticEnabled = settings.value.diagnosticLogging
            val result = DiagnosticLogExporter.export(
                context = this@MainActivity,
                destination = destination,
                diagnosticLoggingEnabled = diagnosticEnabled,
            )
            AppDiagnosticLog.record(
                context = this@MainActivity,
                enabled = diagnosticEnabled,
                component = "LogExport",
                message = "success=${result.success} · ${result.detail}",
            )
            Toast.makeText(
                this@MainActivity,
                if (result.success) result.detail else localizedText(R.string.log_export_failed),
                Toast.LENGTH_SHORT,
            ).show()
        }
    }

    private val receiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context?, intent: Intent?) {
            when (intent?.action) {
                ModuleContract.ACTION_STATE_CHANGED -> {
                    if (context == null || !BroadcastIdentity.accepts(
                            context, sentFromPackage, sentFromUid, ModuleContract.BLUETOOTH_PACKAGE)) return
                    with(ModuleContract) {
                        val state = intent.readState()
                        val token = intent.readSessionToken()
                        if (state != null && token != null) {
                            sessionCollection.value = DeviceSessionReducer.reduce(
                                previous = sessionCollection.value,
                                state = state,
                                sessionToken = token,
                            )
                            refreshDashboardSessionIfNeeded(state, token)
                        }
                    }
                    runtimeState.value = runtimeState.value.observeBluetooth()
                }

                SessionHistoryContract.ACTION_RESPONSE -> {
                    if (context == null || !BroadcastIdentity.accepts(
                            context, sentFromPackage, sentFromUid, ModuleContract.BLUETOOTH_PACKAGE)) return
                    val history = SessionHistoryContract.readResponse(intent) ?: return
                    sessionCollection.value = DeviceSessionReducer.acceptSessionHistory(sessionCollection.value, history)
                }

                ModuleContract.ACTION_BRIDGE_STATE_OBSERVED -> {
                    if (context == null || !BroadcastIdentity.accepts(
                            context, sentFromPackage, sentFromUid, ModuleContract.MILINK_PACKAGE)) return
                    val receipt = with(ModuleContract) {
                        intent.readBridgeReceipt()
                    } ?: return
                    runtimeState.value = runtimeState.value.observeMiLink(receipt)
                    sessionCollection.value = DeviceSessionReducer.acceptBridgeReceipt(
                        previous = sessionCollection.value,
                        receipt = receipt,
                    )
                }

                ModuleContract.ACTION_BRIDGE_RUNTIME_OBSERVED -> {
                    if (context == null || !BroadcastIdentity.accepts(
                            context, sentFromPackage, sentFromUid, ModuleContract.MILINK_PACKAGE)) return
                    val receipt = with(ModuleContract) {
                        intent.readBridgeRuntimeReceipt()
                    } ?: return
                    runtimeState.value = runtimeState.value.observeMiLink(receipt)
                }
            }
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        autoCheckUpdates.value = updateCheckPreferences.automaticChecksEnabled
        registerReceiver(
            receiver,
            IntentFilter().apply {
                addAction(ModuleContract.ACTION_STATE_CHANGED)
                addAction(SessionHistoryContract.ACTION_RESPONSE)
                addAction(ModuleContract.ACTION_BRIDGE_STATE_OBSERVED)
                addAction(ModuleContract.ACTION_BRIDGE_RUNTIME_OBSERVED)
            },
            Context.RECEIVER_EXPORTED,
        )
        setContent {
            val uiPreferences = uiPreferencesStore.state
                .collectAsStateWithLifecycle()
                .value
            val darkTheme = uiPreferences.themeMode.resolveDark(isSystemInDarkTheme())
            LaunchedEffect(darkTheme) {
                val transparent = android.graphics.Color.TRANSPARENT
                enableEdgeToEdge(
                    statusBarStyle = SystemBarStyle.auto(
                        lightScrim = transparent,
                        darkScrim = transparent,
                        detectDarkMode = { darkTheme },
                    ),
                    navigationBarStyle = SystemBarStyle.auto(
                        lightScrim = transparent,
                        darkScrim = transparent,
                        detectDarkMode = { darkTheme },
                    ),
                )
            }
            val systemDensity = LocalDensity.current
            val scaledDensity = remember(systemDensity, uiPreferences.interfaceScale) {
                Density(
                    density = systemDensity.density * uiPreferences.interfaceScale,
                    fontScale = systemDensity.fontScale,
                )
            }
            // Recreate the UI subtree when the system locale changes.
            key(LocalConfiguration.current.locales.toLanguageTags()) {
                HyperEarsTheme(preferences = uiPreferences) {
                    CompositionLocalProvider(LocalDensity provides scaledDensity) {
                        HyperEarsApp(
                            onRequestSessionHistory = { address, token ->
                                BroadcastIdentity.send(this,
                                    SessionHistoryContract.request(address, token))
                            },
                            sessions = sessionCollection,
                            runtime = runtimeState,
                            onRefresh = {
                                requestRuntimeState()
                                sessionCollection.value.sessions.values.forEach(::sendRefreshControl)
                            },
                            onSetNoiseMode = ::sendNoiseModeControl,
                            onSetTransparencyLevel = ::sendTransparencyLevelControl,
                            onSetGameMode = ::sendGameModeControl,
                            onDashboardVisibilityChanged = ::onDashboardVisibilityChanged,
                            settings = settings,
                            autoCheckUpdates = autoCheckUpdates,
                            rootAvailable = rootAvailable,
                            rootActionState = rootActionState,
                            onSettingsChanged = ::updateSettings,
                            onAutoCheckUpdatesChanged = ::updateAutoCheckUpdates,
                            onRunRootAction = ::runRootAction,
                            onExportLogs = ::exportLogs,
                            updateCheckState = updateCheckCoordinator.state,
                            onCheckUpdates = updateCheckCoordinator::checkManually,
                            onDismissUpdate = updateCheckCoordinator::dismissAvailableDialog,
                            onOpenRelease = ::openRelease,
                            uiPreferences = uiPreferences,
                            onUiPreferencesChanged = uiPreferencesStore::update,
                        )
                    }
                }
            }
        }
        activityScope.launch {
            rootAvailable.value = RootCommandRunner.isAvailable()
        }
    }

    override fun onStart() {
        super.onStart()
        activityStarted = true
        runtimeState.value = DashboardRuntimeState()
        requestRuntimeState()
        if (dashboardVisible) beginDashboardRefresh()
        if (autoCheckUpdates.value) updateCheckCoordinator.checkAutomatically()
    }

    override fun onDestroy() {
        runCatching { unregisterReceiver(receiver) }
        activityScope.cancel()
        super.onDestroy()
    }

    private fun requestRuntimeState() {
        sendBroadcast(
            ModuleContract.requestState(packageName)
                .addFlags(Intent.FLAG_RECEIVER_FOREGROUND),
        )
        BroadcastIdentity.send(this,
            ModuleContract.requestBridgeStatus(packageName)
                .addFlags(Intent.FLAG_RECEIVER_FOREGROUND),
        )
    }

    private fun sendRefreshControl(session: DeviceSessionSnapshot) {
        sendRefreshControl(session.state, session.sessionToken)
    }

    private fun sendRefreshControl(
        state: EarbudState,
        sessionToken: String,
    ) {
        val address = state.address ?: return
        if (!state.connected) return
        sendBroadcast(
            ModuleContract.control(StandardControlRequest.Refresh, address, sessionToken)
                .addFlags(Intent.FLAG_RECEIVER_FOREGROUND),
        )
    }

    private fun sendNoiseModeControl(
        address: String,
        sessionToken: String,
        mode: NoiseMode,
    ) {
        val session = sessionCollection.value.sessions.values.firstOrNull { snapshot ->
            snapshot.sessionToken == sessionToken &&
                snapshot.state.address.equals(address, ignoreCase = true)
        } ?: return
        val state = session.state
        val adapter = state.adapter ?: return
        if (
            !state.connected ||
            state.lifecycle.controlOwnership != ControlOwnership.MODULE ||
            !adapter.capabilities.noiseControl ||
            mode !in adapter.supportedNoiseModes
        ) {
            return
        }
        sendBroadcast(
            ModuleContract.control(
                StandardControlRequest.SetNoiseMode(mode),
                address,
                sessionToken,
            ).addFlags(Intent.FLAG_RECEIVER_FOREGROUND),
        )
    }

    private fun sendTransparencyLevelControl(
        address: String,
        sessionToken: String,
        level: RoseCambrianTransparencyLevel,
    ) {
        val session = sessionCollection.value.sessions.values.firstOrNull { snapshot ->
            snapshot.sessionToken == sessionToken &&
                snapshot.state.address.equals(address, ignoreCase = true)
        } ?: return
        val state = session.state
        val adapter = state.adapter ?: return
        if (
            !state.connected ||
            state.lifecycle.controlOwnership != ControlOwnership.MODULE ||
            adapter.id != RoseCambrianAdapter.ID ||
            state.features.get<RoseCambrianTransparencyFeatureState>() == null
        ) {
            return
        }
        sendBroadcast(
            ModuleContract.control(
                RoseCambrianControlRequest.SetTransparencyLevel(level),
                address,
                sessionToken,
            ).addFlags(Intent.FLAG_RECEIVER_FOREGROUND),
        )
    }

    private fun sendGameModeControl(
        address: String,
        sessionToken: String,
        enabled: Boolean,
    ) {
        val session = sessionCollection.value.sessions.values.firstOrNull { snapshot ->
            snapshot.sessionToken == sessionToken &&
                snapshot.state.address.equals(address, ignoreCase = true)
        } ?: return
        val state = session.state
        val adapter = state.adapter ?: return
        if (
            !state.connected ||
            state.lifecycle.controlOwnership != ControlOwnership.MODULE ||
            adapter.id != RoseCambrianAdapter.ID ||
            state.features.get<RoseCambrianGameModeFeatureState>() == null
        ) {
            return
        }
        sendBroadcast(
            ModuleContract.control(
                RoseCambrianSetGameModeRequest(enabled),
                address,
                sessionToken,
            ).addFlags(Intent.FLAG_RECEIVER_FOREGROUND),
        )
    }

    private fun onDashboardVisibilityChanged(visible: Boolean) {
        if (dashboardVisible == visible) return
        dashboardVisible = visible
        if (visible && activityStarted) {
            requestRuntimeState()
            beginDashboardRefresh()
        } else if (!visible) {
            dashboardRefreshedSessionTokens.clear()
        }
    }

    private fun beginDashboardRefresh() {
        dashboardRefreshedSessionTokens.clear()
        sessionCollection.value.sessions.values.forEach(::refreshDashboardSessionIfNeeded)
    }

    private fun refreshDashboardSessionIfNeeded(session: DeviceSessionSnapshot) {
        refreshDashboardSessionIfNeeded(session.state, session.sessionToken)
    }

    private fun refreshDashboardSessionIfNeeded(
        state: EarbudState,
        sessionToken: String,
    ) {
        if (!activityStarted || !dashboardVisible || !state.connected) return
        if (!dashboardRefreshedSessionTokens.add(sessionToken)) return
        sendRefreshControl(state, sessionToken)
    }

    private fun updateSettings(updated: ModuleSettings) {
        val previous = settings.value
        if (previous == updated) return
        when ((application as HyperEarsApplication).saveSettings(updated)) {
            SettingsCommit.LOCAL_ERROR -> {
                Toast.makeText(this, localizedText(R.string.settings_save_error), Toast.LENGTH_SHORT).show()
                return
            }
            SettingsCommit.PENDING -> Toast.makeText(this, localizedText(R.string.settings_pending), Toast.LENGTH_SHORT).show()
            SettingsCommit.SYNCED -> Unit
        }
        recordSettingsChange(previous, updated)
    }

    override fun onStop() {
        activityStarted = false
        dashboardRefreshedSessionTokens.clear()
        super.onStop()
    }

    private fun runRootAction(action: RootAction) {
        if (rootAvailable.value != true) return
        rootActionState.value = RootActionState.Running(action)
        activityScope.launch {
            val result = RootCommandRunner.run(action)
            rootActionState.value = result
            AppDiagnosticLog.record(
                context = this@MainActivity,
                enabled = settings.value.diagnosticLogging,
                component = "QuickControl",
                message = buildString {
                    append(action.title)
                    append(" · success=")
                    append(result.success)
                    append('\n')
                    append(result.detail)
                },
            )
        }
    }

    private fun exportLogs() {
        if (rootAvailable.value != true) return
        createDiagnosticDocument.launch(DiagnosticLogExporter.defaultFileName())
    }

    private fun updateAutoCheckUpdates(enabled: Boolean) {
        if (autoCheckUpdates.value == enabled) return
        updateCheckPreferences.automaticChecksEnabled = enabled
        autoCheckUpdates.value = enabled
        if (enabled) updateCheckCoordinator.checkAutomatically()
        activityScope.launch {
            AppDiagnosticLog.record(
                context = this@MainActivity,
                enabled = settings.value.diagnosticLogging,
                component = "Settings",
                message = "autoCheckUpdates=$enabled",
            )
        }
    }

    private fun openRelease(release: ReleaseInfo) {
        openProjectLink(release.pageUrl, R.string.unable_to_open_the_release_page)
        updateCheckCoordinator.dismissAvailableDialog()
    }

    private fun recordSettingsChange(
        previous: ModuleSettings,
        updated: ModuleSettings,
    ) {
        if (!updated.diagnosticLogging) return
        activityScope.launch {
            AppDiagnosticLog.record(
                context = this@MainActivity,
                enabled = true,
                component = "Settings",
                message = buildList {
                    if (previous.modulePaused != updated.modulePaused) {
                        add("modulePaused=${updated.modulePaused}")
                    }
                    if (previous.moreSettingsTarget != updated.moreSettingsTarget) {
                        add("moreSettingsTarget=${updated.moreSettingsTarget.name}")
                    }
                    if (previous.yieldToVendorControlApp != updated.yieldToVendorControlApp) {
                        add("yieldToVendorControlApp=${updated.yieldToVendorControlApp}")
                    }
                    if (previous.headsetConnectionPresentation != updated.headsetConnectionPresentation) {
                        add("headsetConnectionPresentation=${updated.headsetConnectionPresentation.name}")
                    }
                    if (previous.headsetDetailNotification != updated.headsetDetailNotification) {
                        add("headsetDetailNotification=${updated.headsetDetailNotification}")
                    }
                    if (previous.diagnosticLogging != updated.diagnosticLogging) {
                        add("diagnosticLogging=${updated.diagnosticLogging}")
                    }
                    if (previous.disabledAdapterIds != updated.disabledAdapterIds) {
                        add(
                            "disabledAdapters=" +
                                updated.disabledAdapterIds.sorted().joinToString(","),
                        )
                    }
                    if (previous.forcedAdapterIds != updated.forcedAdapterIds) {
                        add("forcedAdapters=" + updated.forcedAdapterIds.toSortedMap().entries.joinToString(",") {
                            "**:**:**:**:${it.key.takeLast(5)}=${it.value}"
                        })
                    }
                }.joinToString(separator = " · "),
            )
        }
    }
}
