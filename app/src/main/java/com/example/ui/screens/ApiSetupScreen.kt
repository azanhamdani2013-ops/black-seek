package com.example.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.ErrorOutline
import androidx.compose.material.icons.filled.Key
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Public
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.security.ConnectionMode
import com.example.security.ConnectionState
import com.example.security.DeltaRegion
import com.example.ui.ApiSetupStatus
import com.example.ui.theme.AmberNeutral
import com.example.ui.theme.CrimsonBearish
import com.example.ui.theme.CyanVwap
import com.example.ui.theme.EmeraldBright
import com.example.ui.theme.EmeraldContainer
import com.example.ui.theme.EmeraldPrimary
import com.example.ui.theme.ObsidianBlack
import com.example.ui.theme.TerminalBorder
import com.example.ui.theme.TerminalCard
import com.example.ui.theme.TerminalSurface
import com.example.ui.theme.TextMuted
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary

@Composable
fun ApiSetupScreen(
    connectionState: ConnectionState,
    setupStatus: ApiSetupStatus,
    canDismiss: Boolean,
    onTestAndConnect: (apiKey: String, apiSecret: String, region: DeltaRegion) -> Unit,
    onConnectPublicFeed: (region: DeltaRegion) -> Unit,
    onDisconnect: () -> Unit,
    onDismiss: () -> Unit
) {
    if (canDismiss) {
        BackHandler(onBack = onDismiss)
    }

    var selectedRegion by rememberSaveable { mutableStateOf(connectionState.region) }
    var apiKeyInput by rememberSaveable { mutableStateOf("") }
    var apiSecretInput by rememberSaveable { mutableStateOf("") }
    var secretVisible by rememberSaveable { mutableStateOf(false) }

    val isTesting = setupStatus is ApiSetupStatus.Testing

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(ObsidianBlack)
            .windowInsetsPadding(WindowInsets.safeDrawing)
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp, vertical = 16.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Column(
                modifier = Modifier.widthIn(max = 560.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                if (canDismiss) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        IconButton(
                            onClick = onDismiss,
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .testTag("api_setup_back_button")
                        ) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                                contentDescription = "Back to terminal",
                                tint = TextPrimary
                            )
                        }
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = "Delta Exchange Connection",
                            style = MaterialTheme.typography.titleLarge,
                            color = TextPrimary
                        )
                    }
                }

                // Hero Banner Card
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(168.dp)
                        .clip(RoundedCornerShape(18.dp))
                        .background(TerminalCard)
                ) {
                    Image(
                        painter = painterResource(id = R.drawable.img_terminal_hero),
                        contentDescription = "Black Seeker AI Terminal Banner",
                        contentScale = ContentScale.Crop,
                        modifier = Modifier
                            .fillMaxSize()
                            .alpha(0.55f)
                    )
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(
                                Brush.verticalGradient(
                                    colors = listOf(
                                        ObsidianBlack.copy(alpha = 0.25f),
                                        ObsidianBlack.copy(alpha = 0.92f)
                                    )
                                )
                            )
                    )
                    Column(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(18.dp),
                        verticalArrangement = Arrangement.SpaceBetween
                    ) {
                        ConnectionStatusPill(connectionState = connectionState)

                        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Text(
                                text = "BLACK SEEKER AI",
                                style = MaterialTheme.typography.headlineMedium,
                                color = TextPrimary
                            )
                            Text(
                                text = "Official Delta Exchange API • Live ICT & Smart Money Engine",
                                style = MaterialTheme.typography.bodyMedium,
                                color = EmeraldBright
                            )
                        }
                    }
                }

                // Current status card if stored credentials exist
                if (connectionState.hasStoredCredentials) {
                    Card(
                        colors = CardDefaults.cardColors(containerColor = TerminalSurface),
                        border = BorderStroke(1.dp, TerminalBorder),
                        shape = RoundedCornerShape(14.dp)
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(14.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "Encrypted Key Stored (${connectionState.maskedApiKey})",
                                    style = MaterialTheme.typography.labelLarge,
                                    color = EmeraldBright
                                )
                                Text(
                                    text = connectionState.statusDetail,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = TextSecondary
                                )
                            }
                            TextButton(
                                onClick = onDisconnect,
                                modifier = Modifier.testTag("clear_credentials_button")
                            ) {
                                Text("Clear", color = CrimsonBearish)
                            }
                        }
                    }
                }

                // Region & Credentials Form Card
                Card(
                    colors = CardDefaults.cardColors(containerColor = TerminalCard),
                    border = BorderStroke(1.dp, TerminalBorder),
                    shape = RoundedCornerShape(16.dp)
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(18.dp),
                        verticalArrangement = Arrangement.spacedBy(14.dp)
                    ) {
                        Text(
                            text = "Connect Delta Exchange API",
                            style = MaterialTheme.typography.titleLarge,
                            color = TextPrimary
                        )
                        Text(
                            text = "Enter read-only API credentials to verify your Delta Exchange account and stream live market pairs, order books, and historical candles.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = TextSecondary
                        )

                        // Region Selector
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            DeltaRegion.entries.forEach { region ->
                                val selected = selectedRegion == region
                                FilterChip(
                                    selected = selected,
                                    onClick = { selectedRegion = region },
                                    label = {
                                        Text(
                                            text = region.label,
                                            style = MaterialTheme.typography.labelLarge
                                        )
                                    },
                                    leadingIcon = {
                                        Icon(
                                            imageVector = Icons.Default.Public,
                                            contentDescription = null,
                                            modifier = Modifier.size(16.dp)
                                        )
                                    },
                                    colors = FilterChipDefaults.filterChipColors(
                                        selectedContainerColor = EmeraldContainer,
                                        selectedLabelColor = EmeraldBright,
                                        selectedLeadingIconColor = EmeraldBright
                                    ),
                                    modifier = Modifier
                                        .weight(1f)
                                        .minimumInteractiveComponentSize()
                                        .testTag("region_${region.name.lowercase()}")
                                )
                            }
                        }

                        OutlinedTextField(
                            value = apiKeyInput,
                            onValueChange = { apiKeyInput = it },
                            label = { Text("Delta Exchange API Key") },
                            placeholder = { Text("Paste read-only API key") },
                            leadingIcon = {
                                Icon(Icons.Default.Key, contentDescription = "API Key", tint = EmeraldPrimary)
                            },
                            singleLine = true,
                            enabled = !isTesting,
                            colors = OutlinedTextFieldDefaults.colors(
                                focusedBorderColor = EmeraldPrimary,
                                unfocusedBorderColor = TerminalBorder,
                                focusedLabelColor = EmeraldBright
                            ),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("api_key_input")
                        )

                        OutlinedTextField(
                            value = apiSecretInput,
                            onValueChange = { apiSecretInput = it },
                            label = { Text("Delta Exchange API Secret") },
                            placeholder = { Text("Encrypted in Android Keystore") },
                            leadingIcon = {
                                Icon(Icons.Default.Lock, contentDescription = "API Secret", tint = EmeraldPrimary)
                            },
                            trailingIcon = {
                                IconButton(
                                    onClick = { secretVisible = !secretVisible },
                                    modifier = Modifier.minimumInteractiveComponentSize()
                                ) {
                                    Icon(
                                        imageVector = if (secretVisible) Icons.Default.VisibilityOff else Icons.Default.Visibility,
                                        contentDescription = if (secretVisible) "Hide secret" else "Show secret",
                                        tint = TextSecondary
                                    )
                                }
                            },
                            visualTransformation = if (secretVisible) VisualTransformation.None else PasswordVisualTransformation(),
                            singleLine = true,
                            enabled = !isTesting,
                            colors = OutlinedTextFieldDefaults.colors(
                                focusedBorderColor = EmeraldPrimary,
                                unfocusedBorderColor = TerminalBorder,
                                focusedLabelColor = EmeraldBright
                            ),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("api_secret_input")
                        )

                        // Security disclosure
                        Surface(
                            color = EmeraldContainer.copy(alpha = 0.45f),
                            shape = RoundedCornerShape(10.dp),
                            border = BorderStroke(1.dp, EmeraldPrimary.copy(alpha = 0.35f))
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(12.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Shield,
                                    contentDescription = "Security notice",
                                    tint = EmeraldBright,
                                    modifier = Modifier.size(18.dp)
                                )
                                Text(
                                    text = "Read-only keys only. Credentials are encrypted with AES-256-GCM in Android Keystore and never exposed or used to execute orders.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = TextPrimary
                                )
                            }
                        }

                        // Status / Error Feedback
                        AnimatedVisibility(visible = setupStatus !is ApiSetupStatus.Idle && setupStatus !is ApiSetupStatus.Testing) {
                            when (setupStatus) {
                                is ApiSetupStatus.Success -> {
                                    StatusAlertCard(
                                        isError = false,
                                        text = setupStatus.message
                                    )
                                }
                                is ApiSetupStatus.Error -> {
                                    StatusAlertCard(
                                        isError = true,
                                        text = setupStatus.message
                                    )
                                }
                                else -> Unit
                            }
                        }

                        Button(
                            onClick = {
                                onTestAndConnect(apiKeyInput, apiSecretInput, selectedRegion)
                            },
                            enabled = !isTesting,
                            colors = ButtonDefaults.buttonColors(
                                containerColor = EmeraldPrimary,
                                contentColor = ObsidianBlack
                            ),
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(52.dp)
                                .testTag("test_connect_button")
                        ) {
                            if (isTesting) {
                                CircularProgressIndicator(
                                    modifier = Modifier.size(20.dp),
                                    strokeWidth = 2.dp,
                                    color = ObsidianBlack
                                )
                                Spacer(modifier = Modifier.width(10.dp))
                                Text(
                                    text = "Testing Delta Exchange API...",
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.Bold
                                )
                            } else {
                                Text(
                                    text = "Test & Connect API",
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                        }

                        OutlinedButton(
                            onClick = { onConnectPublicFeed(selectedRegion) },
                            enabled = !isTesting,
                            border = BorderStroke(1.dp, TerminalBorder),
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(48.dp)
                                .testTag("connect_public_button")
                        ) {
                            Text(
                                text = "Connect Public Market Feed (No Keys)",
                                style = MaterialTheme.typography.bodyMedium,
                                color = CyanVwap
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun ConnectionStatusPill(
    connectionState: ConnectionState,
    modifier: Modifier = Modifier
) {
    val (bg, fg, label) = when (connectionState.mode) {
        ConnectionMode.AUTHENTICATED_READ_ONLY -> Triple(
            EmeraldContainer,
            EmeraldBright,
            "CONNECTED • AUTH"
        )
        ConnectionMode.PUBLIC_FEED -> Triple(
            CyanVwap.copy(alpha = 0.14f),
            CyanVwap,
            "CONNECTED • PUBLIC"
        )
        ConnectionMode.DISCONNECTED -> Triple(
            CrimsonBearish.copy(alpha = 0.18f),
            CrimsonBearish,
            "DISCONNECTED"
        )
    }

    Surface(
        color = bg,
        shape = RoundedCornerShape(50),
        border = BorderStroke(1.dp, fg.copy(alpha = 0.5f)),
        modifier = modifier
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(7.dp)
                    .clip(CircleShape)
                    .background(fg)
            )
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = fg,
                fontWeight = FontWeight.Bold
            )
        }
    }
}

@Composable
private fun StatusAlertCard(isError: Boolean, text: String) {
    val accent = if (isError) CrimsonBearish else EmeraldBright
    Surface(
        color = accent.copy(alpha = 0.12f),
        border = BorderStroke(1.dp, accent.copy(alpha = 0.45f)),
        shape = RoundedCornerShape(10.dp)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Icon(
                imageVector = if (isError) Icons.Default.ErrorOutline else Icons.Default.CheckCircle,
                contentDescription = null,
                tint = accent,
                modifier = Modifier.size(18.dp)
            )
            Text(
                text = text,
                style = MaterialTheme.typography.bodySmall,
                color = TextPrimary
            )
        }
    }
}
