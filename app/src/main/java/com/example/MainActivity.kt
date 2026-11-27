package com.example

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.animation.Crossfade
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.CandlestickChart
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.CandlestickChart
import androidx.compose.material.icons.outlined.History
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.NavigationRailItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.security.configureAppCheck
import com.example.ui.BlackSeekerViewModel
import com.example.ui.MainTab
import com.example.ui.screens.AnalyzerScreen
import com.example.ui.screens.ApiSetupScreen
import com.example.ui.screens.ChartsScreen
import com.example.ui.screens.ConnectionStatusPill
import com.example.ui.screens.HistoryScreen
import com.example.ui.theme.BlackSeekerTheme
import com.example.ui.theme.EmeraldBright
import com.example.ui.theme.EmeraldContainer
import com.example.ui.theme.ObsidianBlack
import com.example.ui.theme.TerminalBorder
import com.example.ui.theme.TerminalSurface
import com.example.ui.theme.TextMuted
import com.example.ui.theme.TextPrimary

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        // Configure Firebase App Check with launch Intent before UI or ViewModels
        configureAppCheck(this, intent)

        enableEdgeToEdge()
        setContent {
            BlackSeekerTheme {
                BlackSeekerApp()
            }
        }
    }
}

@Composable
fun BlackSeekerApp(
    viewModel: BlackSeekerViewModel = viewModel()
) {
    val showApiSetup by viewModel.showApiSetupScreen.collectAsStateWithLifecycle()
    val connectionState by viewModel.connectionState.collectAsStateWithLifecycle()
    val apiSetupStatus by viewModel.apiSetupStatus.collectAsStateWithLifecycle()
    val selectedTab by viewModel.selectedTab.collectAsStateWithLifecycle()
    val analyzerState by viewModel.analyzerState.collectAsStateWithLifecycle()
    val chartState by viewModel.chartState.collectAsStateWithLifecycle()
    val savedAnalyses by viewModel.savedAnalyses.collectAsStateWithLifecycle()

    if (showApiSetup) {
        ApiSetupScreen(
            connectionState = connectionState,
            setupStatus = apiSetupStatus,
            canDismiss = connectionState.setupCompleted,
            onTestAndConnect = { key, secret, region ->
                viewModel.testAndConnectApi(key, secret, region)
            },
            onConnectPublicFeed = { region ->
                viewModel.connectPublicFeed(region)
            },
            onDisconnect = {
                viewModel.disconnectAndClearCredentials()
            },
            onDismiss = {
                viewModel.closeApiSetup()
            }
        )
        return
    }

    val isExpandedWidth = LocalConfiguration.current.screenWidthDp >= 700

    Scaffold(
        containerColor = ObsidianBlack,
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
        topBar = {
            Surface(
                color = TerminalSurface,
                border = BorderStroke(1.dp, TerminalBorder),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .windowInsetsPadding(WindowInsets.statusBars)
                        .padding(horizontal = 16.dp, vertical = 10.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Image(
                            painter = painterResource(id = R.drawable.img_launcher_symbol),
                            contentDescription = "Black Seeker AI logo",
                            modifier = Modifier
                                .size(30.dp)
                                .clip(RoundedCornerShape(8.dp))
                        )
                        Column {
                            Text(
                                text = "BLACK SEEKER AI",
                                style = MaterialTheme.typography.titleMedium,
                                color = TextPrimary,
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                text = connectionState.region.label,
                                style = MaterialTheme.typography.labelSmall,
                                color = TextMuted
                            )
                        }
                    }

                    Box(
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .clip(RoundedCornerShape(50))
                            .clickable { viewModel.openApiSetup() }
                            .testTag("top_connection_pill"),
                        contentAlignment = Alignment.Center
                    ) {
                        ConnectionStatusPill(connectionState = connectionState)
                    }
                }
            }
        },
        bottomBar = {
            if (!isExpandedWidth) {
                NavigationBar(
                    containerColor = TerminalSurface,
                    windowInsets = WindowInsets.navigationBars,
                    tonalElevation = 0.dp
                ) {
                    MainTab.entries.forEach { tab ->
                        val selected = selectedTab == tab
                        NavigationBarItem(
                            selected = selected,
                            onClick = { viewModel.selectTab(tab) },
                            icon = {
                                Icon(
                                    imageVector = tabIcon(tab, selected),
                                    contentDescription = tab.label
                                )
                            },
                            label = {
                                Text(
                                    text = tab.label,
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal
                                )
                            },
                            colors = NavigationBarItemDefaults.colors(
                                selectedIconColor = EmeraldBright,
                                selectedTextColor = EmeraldBright,
                                indicatorColor = EmeraldContainer,
                                unselectedIconColor = TextMuted,
                                unselectedTextColor = TextMuted
                            ),
                            modifier = Modifier.testTag("nav_${tab.route}")
                        )
                    }
                }
            }
        }
    ) { innerPadding ->
        Row(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .background(ObsidianBlack)
        ) {
            if (isExpandedWidth) {
                NavigationRail(
                    containerColor = TerminalSurface,
                    modifier = Modifier.fillMaxHeight()
                ) {
                    Spacer(modifier = Modifier.size(12.dp))
                    MainTab.entries.forEach { tab ->
                        val selected = selectedTab == tab
                        NavigationRailItem(
                            selected = selected,
                            onClick = { viewModel.selectTab(tab) },
                            icon = {
                                Icon(
                                    imageVector = tabIcon(tab, selected),
                                    contentDescription = tab.label
                                )
                            },
                            label = {
                                Text(
                                    text = tab.label,
                                    style = MaterialTheme.typography.labelSmall
                                )
                            },
                            colors = NavigationRailItemDefaults.colors(
                                selectedIconColor = EmeraldBright,
                                selectedTextColor = EmeraldBright,
                                indicatorColor = EmeraldContainer,
                                unselectedIconColor = TextMuted,
                                unselectedTextColor = TextMuted
                            ),
                            modifier = Modifier.testTag("rail_${tab.route}")
                        )
                    }
                }
            }

            Crossfade(
                targetState = selectedTab,
                label = "main_tab_crossfade",
                modifier = Modifier.weight(1f)
            ) { tab ->
                when (tab) {
                    MainTab.ANALYZER -> AnalyzerScreen(
                        uiState = analyzerState,
                        onSubmitQuery = { viewModel.submitUserInput(it) },
                        onQuickPairClick = { viewModel.analyzePairDirectly(it) },
                        onOpenChart = { viewModel.openActiveChart() }
                    )

                    MainTab.CHARTS -> ChartsScreen(
                        uiState = chartState,
                        onSelectTimeframe = { viewModel.switchChartTimeframe(it) },
                        onToggleLayer = { viewModel.toggleAnnotationLayer(it) },
                        onRunAiOnCurrentTimeframe = { sym, tf ->
                            viewModel.selectTab(MainTab.ANALYZER)
                            viewModel.analyzePairDirectly(sym, tf)
                        },
                        onGoToAnalyzer = { viewModel.selectTab(MainTab.ANALYZER) }
                    )

                    MainTab.HISTORY -> HistoryScreen(
                        analyses = savedAnalyses,
                        onReopenAnalysis = { viewModel.reopenAnalysisInAnalyzer(it) },
                        onOpenChart = { viewModel.openChartForSavedAnalysis(it) },
                        onDeleteAnalysis = { viewModel.deleteSavedAnalysis(it) }
                    )
                }
            }
        }
    }
}

private fun tabIcon(tab: MainTab, selected: Boolean) = when (tab) {
    MainTab.ANALYZER -> if (selected) Icons.Filled.AutoAwesome else Icons.Outlined.AutoAwesome
    MainTab.CHARTS -> if (selected) Icons.Filled.CandlestickChart else Icons.Outlined.CandlestickChart
    MainTab.HISTORY -> if (selected) Icons.Filled.History else Icons.Outlined.History
}
