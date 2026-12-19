package dev.thehenrylabs.museglimmer

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.BarChart
import androidx.compose.material.icons.outlined.ChatBubbleOutline
import androidx.compose.material.icons.outlined.Tune
import androidx.compose.material.icons.rounded.BarChart
import androidx.compose.material.icons.rounded.ChatBubble
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import dev.thehenrylabs.museglimmer.ui.screens.BenchmarksScreen
import dev.thehenrylabs.museglimmer.ui.screens.HarnessSettingsScreen
import dev.thehenrylabs.museglimmer.ui.screens.PlaygroundScreen
import dev.thehenrylabs.museglimmer.ui.theme.MuseGlimmerTheme
import dev.thehenrylabs.museglimmer.ui.theme.TelemetryColors
import dev.thehenrylabs.museglimmer.ui.theme.TelemetryMonoStyle
import dev.thehenrylabs.museglimmer.ui.viewmodel.MuseGlimmerViewModel

private enum class AppTab(
    val route: String,
    val label: String,
    val selectedIcon: ImageVector,
    val unselectedIcon: ImageVector,
) {
    PLAYGROUND(
        route = "playground",
        label = "Playground",
        selectedIcon = Icons.Rounded.ChatBubble,
        unselectedIcon = Icons.Outlined.ChatBubbleOutline,
    ),
    BENCHMARKS(
        route = "benchmarks",
        label = "Benchmarks",
        selectedIcon = Icons.Rounded.BarChart,
        unselectedIcon = Icons.Outlined.BarChart,
    ),
    HARNESS(
        route = "harness",
        label = "Harness",
        selectedIcon = Icons.Rounded.Tune,
        unselectedIcon = Icons.Outlined.Tune,
    ),
}

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(TelemetryColors.Background.toArgb()),
            navigationBarStyle = SystemBarStyle.dark(TelemetryColors.Surface.toArgb()),
        )
        setContent {
            MuseGlimmerTheme {
                MuseGlimmerApp()
            }
        }
    }
}

@Composable
private fun MuseGlimmerApp(vm: MuseGlimmerViewModel = viewModel()) {
    val navController = rememberNavController()
    val backStack by navController.currentBackStackEntryAsState()
    val currentRoute = backStack?.destination?.route ?: AppTab.PLAYGROUND.route

    val summary by vm.summary.collectAsStateWithLifecycle()
    val settings by vm.settings.collectAsStateWithLifecycle()
    val messages by vm.messages.collectAsStateWithLifecycle()
    val telemetry by vm.telemetry.collectAsStateWithLifecycle()
    val attachedImage by vm.attachedImage.collectAsStateWithLifecycle()
    val isEncodingImage by vm.isEncodingImage.collectAsStateWithLifecycle()
    val isStreaming by vm.isStreaming.collectAsStateWithLifecycle()
    val endpointTestState by vm.endpointTestState.collectAsStateWithLifecycle()

    fun navigateTo(route: String) {
        navController.navigate(route) {
            popUpTo(navController.graph.findStartDestination().id) {
                saveState = true
            }
            launchSingleTop = true
            restoreState = true
        }
    }

    Scaffold(
        modifier = Modifier.fillMaxSize(),
        containerColor = TelemetryColors.Background,
        bottomBar = {
            Box {
                NavigationBar(
                    containerColor = TelemetryColors.Surface,
                    tonalElevation = 0.dp,
                ) {
                    for (tab in AppTab.entries) {
                        val selected = currentRoute == tab.route
                        NavigationBarItem(
                            selected = selected,
                            onClick = { navigateTo(tab.route) },
                            icon = {
                                Icon(
                                    imageVector = if (selected) tab.selectedIcon else tab.unselectedIcon,
                                    contentDescription = tab.label,
                                )
                            },
                            label = {
                                Text(
                                    text = tab.label.uppercase(),
                                    style = TelemetryMonoStyle.copy(
                                        fontSize = 9.5.sp,
                                        fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                                        letterSpacing = 0.5.sp,
                                    ),
                                )
                            },
                            colors = NavigationBarItemDefaults.colors(
                                selectedIconColor = TelemetryColors.Cyan,
                                selectedTextColor = TelemetryColors.Cyan,
                                unselectedIconColor = TelemetryColors.TextMuted,
                                unselectedTextColor = TelemetryColors.TextMuted,
                                indicatorColor = TelemetryColors.Cyan.copy(alpha = 0.14f),
                            ),
                        )
                    }
                }
                HorizontalDivider(color = TelemetryColors.Outline, thickness = 1.dp)
            }
        },
    ) { innerPadding ->
        NavHost(
            navController = navController,
            startDestination = AppTab.PLAYGROUND.route,
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .imePadding(),
        ) {
            composable(AppTab.PLAYGROUND.route) {
                PlaygroundScreen(
                    messages = messages,
                    telemetry = telemetry,
                    settings = settings,
                    attachedImage = attachedImage,
                    isEncodingImage = isEncodingImage,
                    isStreaming = isStreaming,
                    onSelectEffort = vm::setReasoningEffort,
                    onAttachImageUri = vm::attachImage,
                    onClearImage = vm::clearAttachedImage,
                    onSendPrompt = vm::sendMessage,
                    onStopStream = vm::stopStreaming,
                    onClearChat = vm::clearConversation,
                    onOpenHarnessTab = { navigateTo(AppTab.HARNESS.route) },
                )
            }
            composable(AppTab.BENCHMARKS.route) {
                BenchmarksScreen(summary = summary)
            }
            composable(AppTab.HARNESS.route) {
                HarnessSettingsScreen(
                    settings = settings,
                    endpointTestState = endpointTestState,
                    onSaveTunnelUrl = vm::saveTunnelUrl,
                    onResetTunnelUrl = vm::resetTunnelUrl,
                    onUpdateSampling = vm::updateSampling,
                    onTestEndpoint = vm::testEndpoint,
                )
            }
        }
    }
}
