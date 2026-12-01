@file:OptIn(ExperimentalMaterial3ExpressiveApi::class, ExperimentalMaterial3Api::class)

package com.bernaferrari.wifiweakspot

import com.bernaferrari.wifiweakspot.core.i18n.strings
import com.bernaferrari.wifiweakspot.navigation.rememberNavigationState
import com.bernaferrari.wifiweakspot.navigation.NavigationState
import com.bernaferrari.wifiweakspot.navigation.WifiWeakspotNavigationSuite
import com.bernaferrari.wifiweakspot.navigation.fadeThrough
import com.bernaferrari.wifiweakspot.navigation.wideFade
import com.bernaferrari.wifiweakspot.feature.tools.ToolType
import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.ui.platform.LocalLocale
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextAlign
import com.bernaferrari.wifiweakspot.core.datastore.SettingsRepository
import com.bernaferrari.wifiweakspot.core.designsystem.WifiWeakspotTheme
import com.bernaferrari.wifiweakspot.core.permissions.PermissionGate
import com.bernaferrari.wifiweakspot.feature.analyze.AnalyzeScreen
import com.bernaferrari.wifiweakspot.feature.analyze.ChartExpansionLayout
import com.bernaferrari.wifiweakspot.feature.history.HistoryScreen
import com.bernaferrari.wifiweakspot.feature.lan.LanScreen
import com.bernaferrari.wifiweakspot.feature.lan.LanDeviceDetailScreen
import com.bernaferrari.wifiweakspot.feature.overview.OverviewScreen
import com.bernaferrari.wifiweakspot.feature.settings.SettingsScreen
import com.bernaferrari.wifiweakspot.feature.setup.ScanSetupScreen
import com.bernaferrari.wifiweakspot.feature.walk.WalkScreen
import com.bernaferrari.wifiweakspot.feature.linktest.LinkTestScreen
import com.bernaferrari.wifiweakspot.feature.linktest.InternetSpeedScreen
import com.bernaferrari.wifiweakspot.feature.survey.SurveyScreen
import com.bernaferrari.wifiweakspot.feature.tools.ToolsScreen
import org.koin.compose.koinInject
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import androidx.lifecycle.compose.collectAsStateWithLifecycle

@Composable
fun App(locale: androidx.compose.ui.text.intl.Locale = LocalLocale.current) {
    val settingsRepository: SettingsRepository = koinInject()
    val hapticsEnabled by settingsRepository.hapticsEnabled.collectAsStateWithLifecycle(initialValue = true)
    val signalDisplay by settingsRepository.signalDisplay.collectAsStateWithLifecycle(initialValue = com.bernaferrari.wifiweakspot.core.wifi.SignalDisplay.Percentage)
    val permissionGate: PermissionGate = koinInject()
    val permissionState by permissionGate.state.collectAsStateWithLifecycle()
    val lifecycleOwner = androidx.lifecycle.compose.LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner, permissionGate) {
        val observer = androidx.lifecycle.LifecycleEventObserver { _, event ->
            if (event == androidx.lifecycle.Lifecycle.Event.ON_RESUME) permissionGate.checkPermissions()
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        permissionGate.checkPermissions()
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }
    val requestScanPermission = com.bernaferrari.wifiweakspot.core.platform.rememberScanPermissionRequest()
    WifiWeakspotTheme {
        CompositionLocalProvider(
            com.bernaferrari.wifiweakspot.core.i18n.LocalStrings provides com.bernaferrari.wifiweakspot.core.i18n.stringsFor(locale),
            com.bernaferrari.wifiweakspot.core.designsystem.LocalHapticsEnabled provides hapticsEnabled,
            com.bernaferrari.wifiweakspot.core.designsystem.LocalSignalDisplay provides signalDisplay
        ) {
            // Null while preferences load, so returning users never see the welcome flash by.
            val onboardingDone by remember(settingsRepository) {
                settingsRepository.onboardingDone.map<Boolean, Boolean?> { it }
            }.collectAsStateWithLifecycle(initialValue = null)
            val scope = rememberCoroutineScope()
            when (onboardingDone) {
                null -> Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.surface) {}
                false -> com.bernaferrari.wifiweakspot.feature.onboarding.OnboardingScreen(onFinish = {
                    scope.launch { settingsRepository.setOnboardingDone() }
                })
                true -> MainAppContent(
                    canScanWifi = permissionState.canScanWifi,
                    onRequestScanPermission = requestScanPermission,
                    onOpenSettings = permissionGate::openAppSettings
                )
            }
        }
    }
}

@Composable
fun PermissionRequiredScreen(
    onRequestPermission: () -> Unit,
    onOpenSettings: () -> Unit,
    title: String = strings.common.permissionScreenTitle,
    body: String = strings.analyze.scanPermissionBody,
    onBack: () -> Unit = {}
) {
    Scaffold(topBar = {
        TopAppBar(title = {}, navigationIcon = {
            IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, strings.common.back) }
        })
    }) { padding ->
        Column(
            Modifier.fillMaxSize().padding(padding)
                .verticalScroll(androidx.compose.foundation.rememberScrollState()).padding(32.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center
        ) {
            com.bernaferrari.wifiweakspot.core.designsystem.component.ShapeIcon(
                Icons.Outlined.WifiFind, MaterialShapes.Cookie9Sided,
                MaterialTheme.colorScheme.primaryContainer, MaterialTheme.colorScheme.onPrimaryContainer,
                size = 120.dp, iconSize = 56.dp
            )
            Spacer(Modifier.height(24.dp))
            Text(title, style = MaterialTheme.typography.headlineSmall, textAlign = TextAlign.Center)
            Spacer(Modifier.height(8.dp))
            Text(
                body,
                style = MaterialTheme.typography.bodyLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center
            )
            Spacer(Modifier.height(24.dp))
            Button(onClick = onRequestPermission, shapes = ButtonDefaults.shapes(), modifier = Modifier.fillMaxWidth().heightIn(min = ButtonDefaults.MediumContainerHeight)) {
                Text(strings.common.permissionAllowAccess, style = ButtonDefaults.textStyleFor(ButtonDefaults.MediumContainerHeight))
            }
            TextButton(onClick = onOpenSettings) { Text(strings.common.openAppSettings) }
        }
    }
}

@Composable
internal fun LocalNetworkPermissionScreen(onBack: () -> Unit) {
    val gate: PermissionGate = koinInject()
    PermissionRequiredScreen(
        onRequestPermission = com.bernaferrari.wifiweakspot.core.platform.LocalPermissionLaunchers.current.requestLocalNetwork,
        onOpenSettings = gate::openAppSettings,
        title = strings.common.localNetworkTitle,
        body = strings.common.localNetworkBody,
        onBack = onBack
    )
}

@Composable
private fun LocalNetworkContent(onBack: () -> Unit, content: @Composable () -> Unit) {
    val gate: PermissionGate = koinInject()
    val permissions by gate.state.collectAsStateWithLifecycle()
    if (permissions.localNetworkGranted) content() else LocalNetworkPermissionScreen(onBack)
}

/**
 * Each tab keeps its own Navigation 3 back stack. The bar and rail stay outside screen transitions.
 */
@Composable
fun MainAppContent(
    canScanWifi: Boolean = false,
    onRequestScanPermission: () -> Unit = {},
    onOpenSettings: () -> Unit = {}
) {
    val navigation = rememberNavigationState()
    ChartExpansionLayout {
        WifiWeakspotNavigationSuite(navigation) { wide ->
            AppDestinations(navigation, wide, canScanWifi, onRequestScanPermission, onOpenSettings)
        }
    }
}

@Composable
private fun AppDestinations(
    navigation: NavigationState,
    wide: Boolean,
    canScanWifi: Boolean,
    onRequestScanPermission: () -> Unit,
    onOpenSettings: () -> Unit,
) {
    val reduceMotion = com.bernaferrari.wifiweakspot.core.designsystem.LocalReduceMotion.current
    val push = if (wide) emptyMap() else com.bernaferrari.wifiweakspot.navigation.rememberPushTransitionMetadata(reduceMotion)
    // Keep the signal history and Walk session running across tabs.
    val overviewViewModel: com.bernaferrari.wifiweakspot.feature.overview.OverviewViewModel = org.koin.compose.viewmodel.koinViewModel()
    val analyzeViewModel: com.bernaferrari.wifiweakspot.feature.analyze.AnalyzeViewModel = org.koin.compose.viewmodel.koinViewModel()
    val walkViewModel: com.bernaferrari.wifiweakspot.feature.walk.WalkViewModel = org.koin.compose.viewmodel.koinViewModel()
    val open = navigation::open

    // Pushed screens are single-column; keep them readable on tablets and desktop windows.
    @Composable
    fun Readable(content: @Composable () -> Unit) = com.bernaferrari.wifiweakspot.core.designsystem.ReadableWidth { content() }

    val entryProvider = androidx.navigation3.runtime.entryProvider<androidx.navigation3.runtime.NavKey> {
        entry<com.bernaferrari.wifiweakspot.navigation.HomeDestination> {
            OverviewScreen(
                viewModel = overviewViewModel,
                onNavigateToRooms = { navigation.selectTab(com.bernaferrari.wifiweakspot.navigation.WalkDestination) },
                onNavigateToWifi = { navigation.selectTab(com.bernaferrari.wifiweakspot.navigation.NetworksDestination) },
                onNavigateToLan = { open(com.bernaferrari.wifiweakspot.navigation.DevicesDestination) },
                onNavigateToSpeedTest = { open(com.bernaferrari.wifiweakspot.navigation.SpeedTestDestination) },
                onNavigateToHistory = { open(com.bernaferrari.wifiweakspot.navigation.HistoryDestination) },
                onNavigateToDiagnose = { open(com.bernaferrari.wifiweakspot.navigation.ToolsDestination()) },
                onNavigateToScanSetup = { open(com.bernaferrari.wifiweakspot.navigation.ScanSetupDestination) },
                onRequestScanPermission = onRequestScanPermission
            )
        }
        entry<com.bernaferrari.wifiweakspot.navigation.NetworksDestination> {
            AnalyzeScreen(viewModel = analyzeViewModel, onNavigateToPowerTools = { open(com.bernaferrari.wifiweakspot.navigation.ScanSetupDestination) })
        }
        entry<com.bernaferrari.wifiweakspot.navigation.WalkDestination> {
            Readable { WalkScreen(viewModel = walkViewModel, onOpenFloorPlan = { open(com.bernaferrari.wifiweakspot.navigation.FloorPlanDestination) }) }
        }
        entry<com.bernaferrari.wifiweakspot.navigation.SettingsDestination> {
            Readable {
                SettingsScreen(
                    onNavigateToScanSetup = { open(com.bernaferrari.wifiweakspot.navigation.ScanSetupDestination) },
                    onNavigateToAbout = { open(com.bernaferrari.wifiweakspot.navigation.AboutDestination) }
                )
            }
        }
        entry<com.bernaferrari.wifiweakspot.navigation.DevicesDestination>(metadata = push) { key ->
            Readable {
                LocalNetworkContent(onBack = { navigation.pop(key) }) {
                    LanScreen(onDeviceClick = { ip -> open(com.bernaferrari.wifiweakspot.navigation.DeviceDestination(ip)) }, onBack = { navigation.pop(key) })
                }
            }
        }
        entry<com.bernaferrari.wifiweakspot.navigation.DeviceDestination>(metadata = push) { key ->
            Readable {
                LanDeviceDetailScreen(
                    ip = key.ip,
                    onBack = { navigation.pop(key) },
                    onPing = { target -> open(com.bernaferrari.wifiweakspot.navigation.ToolsDestination(target, ToolType.PING.name)) },
                    onPortScan = { target -> open(com.bernaferrari.wifiweakspot.navigation.ToolsDestination(target, ToolType.PORT_SCAN.name)) }
                )
            }
        }
        entry<com.bernaferrari.wifiweakspot.navigation.ToolsDestination>(metadata = push) { key ->
            Readable {
                ToolsScreen(
                    initialTarget = key.target,
                    initialTool = ToolType.entries.firstOrNull { it.name == key.tool },
                    onBack = { navigation.pop(key) }
                )
            }
        }
        entry<com.bernaferrari.wifiweakspot.navigation.SpeedTestDestination>(metadata = push) { key ->
            Readable {
                LocalNetworkContent(onBack = { navigation.pop(key) }) {
                    LinkTestScreen(
                        onBack = { navigation.pop(key) },
                        onOpenInternetTest = { open(com.bernaferrari.wifiweakspot.navigation.InternetSpeedDestination) },
                        onOpenHistory = { open(com.bernaferrari.wifiweakspot.navigation.HistoryDestination) }
                    )
                }
            }
        }
        entry<com.bernaferrari.wifiweakspot.navigation.InternetSpeedDestination>(metadata = push) { key ->
            Readable { InternetSpeedScreen(onBack = { navigation.pop(key) }) }
        }
        entry<com.bernaferrari.wifiweakspot.navigation.HistoryDestination>(metadata = push) { key ->
            Readable { HistoryScreen(onBack = { navigation.pop(key) }) }
        }
        entry<com.bernaferrari.wifiweakspot.navigation.FloorPlanDestination>(metadata = push) { key ->
            Readable {
                if (canScanWifi) SurveyScreen(onBack = { navigation.pop(key) })
                else PermissionRequiredScreen(onRequestScanPermission, onOpenSettings) { navigation.pop(key) }
            }
        }
        entry<com.bernaferrari.wifiweakspot.navigation.AboutDestination>(metadata = push) { key ->
            Readable { com.bernaferrari.wifiweakspot.feature.settings.AboutScreen(onBack = { navigation.pop(key) }) }
        }
        entry<com.bernaferrari.wifiweakspot.navigation.ScanSetupDestination>(metadata = push) { key ->
            Readable { ScanSetupScreen(onBack = { navigation.pop(key) }) }
        }
    }
    val transition = remember(wide, reduceMotion) { if (wide) wideFade<androidx.navigation3.runtime.NavKey>(reduceMotion) else fadeThrough(reduceMotion) }
    androidx.navigation3.ui.NavDisplay(
        entries = navigation.entries(entryProvider),
        onBack = { navigation.pop() },
        transitionSpec = transition,
        popTransitionSpec = transition,
        predictivePopTransitionSpec = { transition() },
    )
}
