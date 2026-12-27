package com.nearx.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.nearx.domain.model.AccentColor
import com.nearx.domain.model.ThemeMode
import com.nearx.ui.viewmodel.MainViewModel

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ProfileScreen(viewModel: MainViewModel, onOpenQr: () -> Unit, onBack: () -> Unit) {
    val profile by viewModel.userProfile.collectAsStateWithLifecycle()
    var name by remember(profile) { mutableStateOf(profile?.username.orEmpty()) }
    var about by remember(profile) { mutableStateOf(profile?.about.orEmpty()) }

    Scaffold(
        topBar = {
            TopAppBar(
                navigationIcon = { IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Outlined.ArrowBack, "Back") } },
                title = { Text("Local Identity & Profile") }
            )
        }
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .padding(20.dp)
                .verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Text("Peer ID: ${profile?.peerId.orEmpty()}", style = MaterialTheme.typography.titleMedium)
            Text(
                "Fingerprint: ${profile?.safetyNumber.orEmpty()}",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            OutlinedTextField(value = name, onValueChange = { name = it }, label = { Text("Username") }, modifier = Modifier.fillMaxWidth())
            OutlinedTextField(value = about, onValueChange = { about = it }, label = { Text("About") }, modifier = Modifier.fillMaxWidth())
            Button(onClick = { viewModel.updateProfile(name, about) }, modifier = Modifier.fillMaxWidth()) {
                Text("Save Profile")
            }
            OutlinedButton(onClick = onOpenQr, modifier = Modifier.fillMaxWidth()) {
                Text("Show QR Identity Code")
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsScreen(
    viewModel: MainViewModel,
    onOpenPrivacy: () -> Unit,
    onOpenDiagnostics: () -> Unit,
    onOpenStorage: () -> Unit,
    onOpenAbout: () -> Unit,
    onBack: () -> Unit
) {
    val settings by viewModel.settings.collectAsStateWithLifecycle()

    Scaffold(
        topBar = {
            TopAppBar(
                navigationIcon = { IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Outlined.ArrowBack, "Back") } },
                title = { Text("Settings") }
            )
        }
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .padding(20.dp)
                .verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            Text("Theme", style = MaterialTheme.typography.titleMedium)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                ThemeMode.entries.forEach { mode ->
                    FilterChip(
                        selected = settings.themeMode == mode,
                        onClick = { viewModel.setThemeMode(mode) },
                        label = { Text(mode.name.lowercase().replaceFirstChar { it.uppercase() }) }
                    )
                }
            }
            Text("Accent Color", style = MaterialTheme.typography.titleMedium)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                AccentColor.entries.forEach { accent ->
                    FilterChip(
                        selected = settings.accentColor == accent,
                        onClick = { viewModel.setAccentColor(accent) },
                        label = { Text(accent.label) }
                    )
                }
            }
            OutlinedButton(onClick = onOpenPrivacy, modifier = Modifier.fillMaxWidth()) { Text("Privacy & Blocked Peers") }
            OutlinedButton(onClick = onOpenDiagnostics, modifier = Modifier.fillMaxWidth()) { Text("Bluetooth Diagnostics") }
            OutlinedButton(onClick = onOpenStorage, modifier = Modifier.fillMaxWidth()) { Text("Storage & File Limits") }
            OutlinedButton(onClick = onOpenAbout, modifier = Modifier.fillMaxWidth()) { Text("About NearX") }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PrivacySettingsScreen(viewModel: MainViewModel, onBack: () -> Unit) {
    val settings by viewModel.settings.collectAsStateWithLifecycle()
    Scaffold(
        topBar = {
            TopAppBar(
                navigationIcon = { IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Outlined.ArrowBack, "Back") } },
                title = { Text("Privacy & Security") }
            )
        }
    ) { padding ->
        Column(modifier = Modifier.padding(padding).padding(20.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            ToggleRow("BLE Discoverable", settings.bleDiscoverable) { v ->
                viewModel.updateSettings { it.copy(bleDiscoverable = v) }
            }
            ToggleRow("Send Read Receipts", settings.readReceiptsEnabled) { v ->
                viewModel.updateSettings { it.copy(readReceiptsEnabled = v) }
            }
            ToggleRow("Send Typing Indicators", settings.typingIndicatorsEnabled) { v ->
                viewModel.updateSettings { it.copy(typingIndicatorsEnabled = v) }
            }
            ToggleRow("Auto-Accept Paired Files", settings.autoAcceptFromPaired) { v ->
                viewModel.updateSettings { it.copy(autoAcceptFromPaired = v) }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DiagnosticsScreen(viewModel: MainViewModel, onBack: () -> Unit) {
    val bt by viewModel.btStatus.collectAsStateWithLifecycle()
    val scanning by viewModel.isScanning.collectAsStateWithLifecycle()
    val advertising by viewModel.isAdvertising.collectAsStateWithLifecycle()
    val links by viewModel.peerLinks.collectAsStateWithLifecycle()

    Scaffold(
        topBar = {
            TopAppBar(
                navigationIcon = { IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Outlined.ArrowBack, "Back") } },
                title = { Text("Bluetooth Diagnostics") }
            )
        }
    ) { padding ->
        Column(modifier = Modifier.padding(padding).padding(20.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Text("Adapter Supported: ${bt.isSupported}")
            Text("Adapter Enabled: ${bt.isEnabled}")
            Text("BLE Advertising Supported: ${bt.supportsBleAdvertising}")
            Text("BLE Scanning Supported: ${bt.supportsBleScanning}")
            Text("Active BLE Scan: $scanning")
            Text("Active BLE Advertise: $advertising")
            Text("RFCOMM Links Tracked: ${links.size}")
            Text(
                "Typical Bluetooth Classic RFCOMM throughput is 80–220 KB/s at 1–10 meters line of sight.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun StorageSettingsScreen(viewModel: MainViewModel, onBack: () -> Unit) {
    val settings by viewModel.settings.collectAsStateWithLifecycle()
    val freeMb = remember { viewModel.availableStorageMb() }
    Scaffold(
        topBar = {
            TopAppBar(
                navigationIcon = { IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Outlined.ArrowBack, "Back") } },
                title = { Text("Storage & Limits") }
            )
        }
    ) { padding ->
        Column(modifier = Modifier.padding(padding).padding(20.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Text("Available Internal Storage: $freeMb MB", style = MaterialTheme.typography.titleMedium)
            Text("Max File Size Limit: ${settings.maxFileSizeMb} MB", style = MaterialTheme.typography.bodyMedium)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf(10, 25, 50, 100).forEach { limit ->
                    FilterChip(
                        selected = settings.maxFileSizeMb == limit,
                        onClick = { viewModel.updateSettings { it.copy(maxFileSizeMb = limit) } },
                        label = { Text("${limit} MB") }
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AboutScreen(onBack: () -> Unit) {
    Scaffold(
        topBar = {
            TopAppBar(
                navigationIcon = { IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Outlined.ArrowBack, "Back") } },
                title = { Text("About NearX") }
            )
        }
    ) { padding ->
        Column(modifier = Modifier.padding(padding).padding(20.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Text("NearX 1.0.0", style = MaterialTheme.typography.headlineLarge)
            Text(
                "Offline peer-to-peer Bluetooth messenger for Android. Built with Kotlin, Jetpack Compose, Material 3, Room, DataStore, Hilt, BLE discovery, Classic RFCOMM sockets, ECDH-P256 + HKDF-SHA256 + AES-256-GCM encryption, and offline ZXing QR pairing.",
                style = MaterialTheme.typography.bodyLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Text("Zero analytics · Zero tracking · Zero INTERNET permission.")
        }
    }
}

@Composable
private fun ToggleRow(label: String, checked: Boolean, onChange: (Boolean) -> Unit) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(label, style = MaterialTheme.typography.bodyLarge)
        Switch(checked = checked, onCheckedChange = onChange)
    }
}
