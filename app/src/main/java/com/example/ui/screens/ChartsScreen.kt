package com.example.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.CandlestickChart
import androidx.compose.material.icons.filled.Layers
import androidx.compose.material.icons.filled.Restore
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.domain.analysis.MarketStructureEngine
import com.example.domain.model.AnnotationLayer
import com.example.domain.model.ChartTimeframe
import com.example.ui.ChartUiState
import com.example.ui.components.InteractiveCandlestickChart
import com.example.ui.theme.AmberContainer
import com.example.ui.theme.AmberNeutral
import com.example.ui.theme.CrimsonBearish
import com.example.ui.theme.CrimsonContainer
import com.example.ui.theme.CyanVwap
import com.example.ui.theme.EmeraldBright
import com.example.ui.theme.EmeraldContainer
import com.example.ui.theme.EmeraldPrimary
import com.example.ui.theme.GoldOrderBlock
import com.example.ui.theme.ObsidianBlack
import com.example.ui.theme.PurpleIfvg
import com.example.ui.theme.TerminalBorder
import com.example.ui.theme.TerminalCard
import com.example.ui.theme.TerminalSurface
import com.example.ui.theme.TextMuted
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun ChartsScreen(
    uiState: ChartUiState,
    onSelectTimeframe: (ChartTimeframe) -> Unit,
    onToggleLayer: (AnnotationLayer) -> Unit,
    onRunAiOnCurrentTimeframe: (symbol: String, timeframe: ChartTimeframe) -> Unit,
    onGoToAnalyzer: () -> Unit,
    modifier: Modifier = Modifier
) {
    var showLayersSheet by remember { mutableStateOf(false) }

    if (uiState.symbol == null || uiState.candles.isEmpty()) {
        Box(
            modifier = modifier
                .fillMaxSize()
                .background(ObsidianBlack)
                .padding(24.dp),
            contentAlignment = Alignment.Center
        ) {
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Icon(
                    imageVector = Icons.Default.CandlestickChart,
                    contentDescription = null,
                    tint = EmeraldPrimary.copy(alpha = 0.7f),
                    modifier = Modifier.size(52.dp)
                )
                Text(
                    text = "No Active Annotated Chart",
                    style = MaterialTheme.typography.titleLarge,
                    color = TextPrimary
                )
                Text(
                    text = "Analyze any Delta Exchange trading pair in AI ANALYZER and its live candlestick chart with BSL, SSL, FVGs, Order Blocks, Sweeps & Trade Levels will automatically render here.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = TextSecondary
                )
                Button(
                    onClick = onGoToAnalyzer,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = EmeraldPrimary,
                        contentColor = ObsidianBlack
                    ),
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier
                        .height(48.dp)
                        .testTag("chart_empty_go_analyzer")
                ) {
                    Text("Go to AI Analyzer", fontWeight = FontWeight.Bold)
                }
            }
        }
        return
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(ObsidianBlack)
    ) {
        // Header Row: Asset, Price, Layers Button
        Surface(
            color = TerminalSurface,
            border = BorderStroke(1.dp, TerminalBorder),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 14.dp, vertical = 10.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column {
                        Text(
                            text = "${uiState.symbol} • ${uiState.selectedTimeframe.displayLabel}",
                            style = MaterialTheme.typography.titleLarge,
                            color = TextPrimary
                        )
                        Text(
                            text = "Live Mark/Close: ${MarketStructureEngine.formatPrice(uiState.currentPrice)}",
                            style = MaterialTheme.typography.labelLarge,
                            color = EmeraldBright
                        )
                    }

                    OutlinedButton(
                        onClick = { showLayersSheet = true },
                        border = BorderStroke(1.dp, EmeraldPrimary.copy(alpha = 0.6f)),
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier
                            .height(44.dp)
                            .testTag("chart_layers_button")
                    ) {
                        Icon(
                            imageVector = Icons.Default.Layers,
                            contentDescription = "Toggle chart annotations",
                            tint = EmeraldBright,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = "Layers (${uiState.enabledLayers.size}/${AnnotationLayer.entries.size})",
                            style = MaterialTheme.typography.labelMedium,
                            color = TextPrimary
                        )
                    }
                }

                // Original vs Recalculated Timeframe Distinction Banner
                val isOriginal = uiState.annotations?.isOriginalAnalysis != false
                Surface(
                    color = if (isOriginal) EmeraldContainer else AmberContainer,
                    border = BorderStroke(
                        1.dp,
                        if (isOriginal) EmeraldPrimary.copy(alpha = 0.5f) else AmberNeutral.copy(alpha = 0.55f)
                    ),
                    shape = RoundedCornerShape(8.dp)
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 10.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            text = if (isOriginal) {
                                "ORIGINAL AI ANALYSIS (${uiState.originalTimeframe.displayLabel})"
                            } else {
                                uiState.annotations?.recalculatedNote
                                    ?: "RECALCULATED ON ${uiState.selectedTimeframe.displayLabel} (Original AI: ${uiState.originalTimeframe.displayLabel})"
                            },
                            style = MaterialTheme.typography.labelSmall,
                            color = if (isOriginal) EmeraldBright else AmberNeutral,
                            modifier = Modifier.weight(1f)
                        )

                        if (!isOriginal) {
                            Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                                TextButton(
                                    onClick = { onSelectTimeframe(uiState.originalTimeframe) },
                                    modifier = Modifier.testTag("restore_original_tf")
                                ) {
                                    Icon(
                                        Icons.Default.Restore,
                                        contentDescription = null,
                                        tint = TextPrimary,
                                        modifier = Modifier.size(14.dp)
                                    )
                                    Spacer(Modifier.width(3.dp))
                                    Text("Restore", style = MaterialTheme.typography.labelSmall, color = TextPrimary)
                                }
                                TextButton(
                                    onClick = {
                                        onRunAiOnCurrentTimeframe(uiState.symbol, uiState.selectedTimeframe)
                                    },
                                    modifier = Modifier.testTag("rerun_ai_tf")
                                ) {
                                    Icon(
                                        Icons.Default.AutoAwesome,
                                        contentDescription = null,
                                        tint = EmeraldBright,
                                        modifier = Modifier.size(14.dp)
                                    )
                                    Spacer(Modifier.width(3.dp))
                                    Text("AI Scan", style = MaterialTheme.typography.labelSmall, color = EmeraldBright)
                                }
                            }
                        }
                    }
                }

                // 8 Timeframe Selector Strip
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    ChartTimeframe.entries.forEach { tf ->
                        val selected = uiState.selectedTimeframe == tf
                        FilterChip(
                            selected = selected,
                            onClick = { onSelectTimeframe(tf) },
                            enabled = !uiState.isLoadingTimeframe,
                            label = {
                                Text(
                                    text = tf.displayLabel,
                                    style = MaterialTheme.typography.labelMedium
                                )
                            },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = EmeraldContainer,
                                selectedLabelColor = EmeraldBright,
                                containerColor = TerminalCard,
                                labelColor = TextSecondary
                            ),
                            border = FilterChipDefaults.filterChipBorder(
                                enabled = true,
                                selected = selected,
                                borderColor = TerminalBorder,
                                selectedBorderColor = EmeraldPrimary
                            ),
                            modifier = Modifier.testTag("tf_chip_${tf.apiCode}")
                        )
                    }
                }
            }
        }

        // Error banner if timeframe switch failed
        AnimatedVisibility(visible = !uiState.errorMessage.isNullOrBlank()) {
            Surface(
                color = CrimsonContainer,
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(
                    text = uiState.errorMessage.orEmpty(),
                    style = MaterialTheme.typography.bodySmall,
                    color = CrimsonBearish,
                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 6.dp)
                )
            }
        }

        // Interactive Candlestick Canvas
        Box(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
        ) {
            InteractiveCandlestickChart(
                candles = uiState.candles,
                annotations = uiState.annotations,
                enabledLayers = uiState.enabledLayers,
                modifier = Modifier.fillMaxSize()
            )

            if (uiState.isLoadingTimeframe) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(ObsidianBlack.copy(alpha = 0.65f)),
                    contentAlignment = Alignment.Center
                ) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        CircularProgressIndicator(color = EmeraldBright)
                        Spacer(modifier = Modifier.height(8.dp))
                        Text(
                            text = "Fetching ${uiState.selectedTimeframe.displayLabel} candles & recalculating ICT...",
                            style = MaterialTheme.typography.labelMedium,
                            color = TextPrimary
                        )
                    }
                }
            }
        }

        // Quick Annotation Toggle Bar at bottom of chart
        Surface(
            color = TerminalSurface,
            border = BorderStroke(1.dp, TerminalBorder),
            modifier = Modifier.fillMaxWidth()
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState())
                    .padding(horizontal = 12.dp, vertical = 6.dp),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                AnnotationLayer.entries.forEach { layer ->
                    val enabled = layer in uiState.enabledLayers
                    FilterChip(
                        selected = enabled,
                        onClick = { onToggleLayer(layer) },
                        label = {
                            Text(
                                text = layer.label,
                                style = MaterialTheme.typography.labelSmall
                            )
                        },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = EmeraldContainer,
                            selectedLabelColor = EmeraldBright,
                            containerColor = TerminalCard,
                            labelColor = TextMuted
                        ),
                        modifier = Modifier.testTag("toggle_layer_${layer.name.lowercase()}")
                    )
                }
            }
        }
    }

    if (showLayersSheet) {
        ModalBottomSheet(
            onDismissRequest = { showLayersSheet = false },
            containerColor = TerminalSurface,
            contentColor = TextPrimary
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp, vertical = 12.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Text(
                    text = "Chart Annotation Layers",
                    style = MaterialTheme.typography.titleLarge,
                    color = TextPrimary
                )
                Text(
                    text = "Toggle individual ICT, Smart Money, and Indicator overlays. All zones & markers match live retrieved candle data.",
                    style = MaterialTheme.typography.bodySmall,
                    color = TextSecondary
                )

                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    AnnotationLayer.entries.forEach { layer ->
                        val enabled = layer in uiState.enabledLayers
                        FilterChip(
                            selected = enabled,
                            onClick = { onToggleLayer(layer) },
                            label = { Text(layer.label, style = MaterialTheme.typography.labelMedium) },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = EmeraldContainer,
                                selectedLabelColor = EmeraldBright
                            ),
                            modifier = Modifier.minimumInteractiveComponentSize()
                        )
                    }
                }

                // Compact Color Key
                Surface(
                    color = TerminalCard,
                    border = BorderStroke(1.dp, TerminalBorder),
                    shape = RoundedCornerShape(12.dp)
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Text("COLOR LEGEND", style = MaterialTheme.typography.labelMedium, color = TextSecondary)
                        Text("• BSL / TP1 / TP2: Emerald Green", style = MaterialTheme.typography.labelSmall, color = EmeraldBright)
                        Text("• SSL / Bearish FVG / SL: Crimson", style = MaterialTheme.typography.labelSmall, color = CrimsonBearish)
                        Text("• Inverse FVG (IFVG): Purple Dashed Zone", style = MaterialTheme.typography.labelSmall, color = PurpleIfvg)
                        Text("• Order Blocks: Gold Zone", style = MaterialTheme.typography.labelSmall, color = GoldOrderBlock)
                        Text("• VWAP & Entry: Cyan Line", style = MaterialTheme.typography.labelSmall, color = CyanVwap)
                    }
                }

                Spacer(modifier = Modifier.height(16.dp))
            }
        }
    }
}
