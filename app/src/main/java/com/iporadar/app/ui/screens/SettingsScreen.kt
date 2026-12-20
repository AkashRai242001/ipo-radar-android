package com.iporadar.app.ui.screens

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import com.iporadar.app.R
import com.iporadar.app.domain.ScanFrequency
import com.iporadar.app.domain.ScanSettings

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsScreen(
    currentSettings: ScanSettings,
    onBack: () -> Unit,
    onSave: (ScanSettings) -> Unit,
    onTestNotification: () -> Boolean,
    onRequestNotificationPermission: () -> Unit,
    onClearHistory: () -> Unit
) {
    var apiKey by remember(currentSettings) { mutableStateOf(currentSettings.geminiApiKey) }
    var showKey by remember { mutableStateOf(false) }
    var selectedModel by remember(currentSettings) { mutableStateOf(currentSettings.geminiModel) }
    var customModel by remember(currentSettings) { mutableStateOf(currentSettings.customModel) }
    var usePaidSearch by remember(currentSettings) { mutableStateOf(currentSettings.usePaidSearchGrounding) }
    var autoScan by remember(currentSettings) { mutableStateOf(currentSettings.autoScanEnabled) }
    var frequency by remember(currentSettings) { mutableStateOf(currentSettings.scanFrequency) }
    var includeSme by remember(currentSettings) { mutableStateOf(currentSettings.includeSme) }
    var notifyAll by remember(currentSettings) { mutableStateOf(currentSettings.notifyAllVerdicts) }
    var maxSlots by remember(currentSettings) { mutableIntStateOf(currentSettings.maxSlots) }
    var feedbackMsg by remember { mutableStateOf<String?>(null) }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Settings", fontWeight = FontWeight.SemiBold) },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(
                            painter = painterResource(R.drawable.ic_arrow_back),
                            contentDescription = "Back"
                        )
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.background
                )
            )
        }
    ) { innerPadding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding),
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            item {
                Card(
                    shape = RoundedCornerShape(16.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
                ) {
                    Column(modifier = Modifier.fillMaxWidth().padding(16.dp)) {
                        Text(
                            text = "Gemini API Key & Model",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold
                        )
                        Spacer(Modifier.height(4.dp))
                        Text(
                            text = "Encrypted on-device with Tink + Android Keystore. Never uploaded to GitHub.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Spacer(Modifier.height(10.dp))
                        OutlinedTextField(
                            value = apiKey,
                            onValueChange = { apiKey = it },
                            label = { Text("Gemini API key") },
                            singleLine = true,
                            visualTransformation = if (showKey) VisualTransformation.None else PasswordVisualTransformation(),
                            trailingIcon = {
                                TextButton(onClick = { showKey = !showKey }) {
                                    Text(if (showKey) "Hide" else "Show")
                                }
                            },
                            modifier = Modifier.fillMaxWidth()
                        )
                        Spacer(Modifier.height(12.dp))
                        Text(
                            text = "Select model",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Spacer(Modifier.height(4.dp))
                        ScanSettings.PRESET_MODELS.forEach { (id, desc) ->
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable {
                                        selectedModel = id
                                        customModel = ""
                                    }
                                    .padding(vertical = 4.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                RadioButton(
                                    selected = selectedModel == id && customModel.isBlank(),
                                    onClick = {
                                        selectedModel = id
                                        customModel = ""
                                    }
                                )
                                Column(modifier = Modifier.padding(start = 6.dp)) {
                                    Text(id, style = MaterialTheme.typography.bodySmall, fontWeight = FontWeight.SemiBold)
                                    Text(desc, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                }
                            }
                        }
                        Spacer(Modifier.height(8.dp))
                        OutlinedTextField(
                            value = customModel,
                            onValueChange = { customModel = it },
                            label = { Text("Optional custom model ID override") },
                            placeholder = { Text("e.g. gemini-helium") },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth()
                        )
                        Spacer(Modifier.height(10.dp))
                        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                        Spacer(Modifier.height(6.dp))
                        SwitchRow(
                            title = "Use Paid Google Search Grounding",
                            subtitle = "OFF (Recommended · 100% Free) = fetches InvestorGain + IPOJi + News directly, then analyzes with free Gemini Helium. Turn ON only if Google Cloud billing is linked.",
                            checked = usePaidSearch,
                            onCheckedChange = { usePaidSearch = it }
                        )
                    }
                }
            }

            item {
                Card(
                    shape = RoundedCornerShape(16.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
                ) {
                    Column(modifier = Modifier.fillMaxWidth().padding(16.dp)) {
                        Text(
                            text = "Schedule (Mon–Fri, 10:30 AM – 2:30 PM IST)",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold
                        )
                        Spacer(Modifier.height(8.dp))
                        SwitchRow(
                            title = "Auto-check during weekday window",
                            subtitle = "Pauses automatically on Sat/Sun and outside 10:30–14:30 IST",
                            checked = autoScan,
                            onCheckedChange = { autoScan = it }
                        )
                        if (autoScan) {
                            Spacer(Modifier.height(8.dp))
                            ScanFrequency.entries.forEach { freq ->
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clickable { frequency = freq }
                                        .padding(vertical = 4.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    RadioButton(
                                        selected = frequency == freq,
                                        onClick = { frequency = freq }
                                    )
                                    Column(modifier = Modifier.padding(start = 6.dp)) {
                                        Text(freq.label, style = MaterialTheme.typography.bodySmall, fontWeight = FontWeight.SemiBold)
                                        Text(freq.description, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                    }
                                }
                            }
                        }
                    }
                }
            }

            item {
                Card(
                    shape = RoundedCornerShape(16.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
                ) {
                    Column(modifier = Modifier.fillMaxWidth().padding(16.dp)) {
                        Text(
                            text = "IPO Scope & Alerts",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold
                        )
                        Spacer(Modifier.height(8.dp))
                        SwitchRow(
                            title = "Notify for ALL verdicts (incl. SKIP & AVOID)",
                            subtitle = "Tap any alert to read exactly why to apply or skip",
                            checked = notifyAll,
                            onCheckedChange = { notifyAll = it }
                        )
                        HorizontalDivider(
                            modifier = Modifier.padding(vertical = 8.dp),
                            color = MaterialTheme.colorScheme.outlineVariant
                        )
                        SwitchRow(
                            title = "Include SME IPOs",
                            subtitle = "OFF = Mainboard only (NSE/BSE)",
                            checked = includeSme,
                            onCheckedChange = { includeSme = it }
                        )
                        HorizontalDivider(
                            modifier = Modifier.padding(vertical = 8.dp),
                            color = MaterialTheme.colorScheme.outlineVariant
                        )
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text("Max slots per batch", style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium)
                                Text("Shows how many top picks to apply for", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                OutlinedButton(onClick = { if (maxSlots > 1) maxSlots-- }, contentPadding = PaddingValues(0.dp), modifier = Modifier.size(34.dp)) { Text("-") }
                                Text("$maxSlots", modifier = Modifier.padding(horizontal = 12.dp), fontWeight = FontWeight.Bold)
                                OutlinedButton(onClick = { if (maxSlots < 5) maxSlots++ }, contentPadding = PaddingValues(0.dp), modifier = Modifier.size(34.dp)) { Text("+") }
                            }
                        }
                    }
                }
            }

            item {
                Button(
                    onClick = {
                        onSave(
                            ScanSettings(
                                geminiApiKey = apiKey.trim(),
                                geminiModel = selectedModel,
                                customModel = customModel.trim(),
                                usePaidSearchGrounding = usePaidSearch,
                                autoScanEnabled = autoScan,
                                scanFrequency = frequency,
                                includeSme = includeSme,
                                notifyAllVerdicts = notifyAll,
                                maxSlots = maxSlots
                            )
                        )
                    },
                    modifier = Modifier.fillMaxWidth().height(50.dp),
                    shape = RoundedCornerShape(12.dp)
                ) {
                    Text("Save Settings", fontWeight = FontWeight.Bold)
                }
            }

            item {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OutlinedButton(
                        onClick = {
                            val sent = onTestNotification()
                            if (sent) {
                                feedbackMsg = "Test AVOID notification sent — pull down your shade and tap it!"
                            } else {
                                onRequestNotificationPermission()
                                feedbackMsg = "Please grant notification permission first."
                            }
                        },
                        modifier = Modifier.weight(1f)
                    ) {
                        Icon(
                            painter = painterResource(R.drawable.ic_bell),
                            contentDescription = null,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(Modifier.width(6.dp))
                        Text("Test Alert")
                    }
                    OutlinedButton(
                        onClick = {
                            onClearHistory()
                            feedbackMsg = "Cleared locally cached IPOs."
                        },
                        modifier = Modifier.weight(1f)
                    ) {
                        Text("Clear Cache")
                    }
                }
            }

            if (feedbackMsg != null) {
                item {
                    Text(
                        text = feedbackMsg!!,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.secondary,
                        modifier = Modifier.padding(horizontal = 4.dp, vertical = 2.dp)
                    )
                }
            }

            item { Spacer(Modifier.height(16.dp)) }
        }
    }
}

@Composable
private fun SwitchRow(
    title: String,
    subtitle: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable { onCheckedChange(!checked) }
            .padding(vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Column(modifier = Modifier.weight(1f).padding(end = 12.dp)) {
            Text(title, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium)
            Text(subtitle, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Switch(checked = checked, onCheckedChange = onCheckedChange)
    }
}
