package com.nearx.ui.screens

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.Bluetooth
import androidx.compose.material.icons.outlined.ChatBubbleOutline
import androidx.compose.material.icons.outlined.Group
import androidx.compose.material.icons.outlined.Person
import androidx.compose.material.icons.outlined.QrCode2
import androidx.compose.material.icons.outlined.QrCodeScanner
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.outlined.SwapVert
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Snackbar
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.nearx.domain.model.TransferState
import com.nearx.ui.viewmodel.MainViewModel
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HomeScreen(
    viewModel: MainViewModel,
    onOpenChat: (id: String, title: String, isGroup: Boolean) -> Unit,
    onOpenProfile: () -> Unit,
    onOpenQrGenerate: () -> Unit,
    onOpenQrScan: () -> Unit,
    onOpenSettings: () -> Unit
) {
    var selectedTab by remember { mutableIntStateOf(0) }
    var showCreateGroup by remember { mutableStateOf(false) }

    val conversations by viewModel.conversations.collectAsStateWithLifecycle()
    val discovered by viewModel.discoveredDevices.collectAsStateWithLifecycle()
    val isScanning by viewModel.isScanning.collectAsStateWithLifecycle()
    val btStatus by viewModel.btStatus.collectAsStateWithLifecycle()
    val peerLinks by viewModel.peerLinks.collectAsStateWithLifecycle()
    val groups by viewModel.groups.collectAsStateWithLifecycle()
    val transfers by viewModel.transfers.collectAsStateWithLifecycle()
    val peers by viewModel.peers.collectAsStateWithLifecycle()
    val banner by viewModel.bannerMessage.collectAsStateWithLifecycle()

    val connectedCount = peerLinks.values.count { it.state.name == "CONNECTED" }

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Column {
                        Text("NearX", fontWeight = FontWeight.Bold)
                        Text(
                            text = if (!btStatus.isEnabled) "Bluetooth Off" else "$connectedCount connected · Offline",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                },
                actions = {
                    IconButton(onClick = onOpenQrScan) {
                        Icon(Icons.Outlined.QrCodeScanner, contentDescription = "Scan QR")
                    }
                    IconButton(onClick = onOpenProfile) {
                        Icon(Icons.Outlined.Person, contentDescription = "Profile")
                    }
                    IconButton(onClick = onOpenSettings) {
                        Icon(Icons.Outlined.Settings, contentDescription = "Settings")
                    }
                }
            )
        },
        bottomBar = {
            NavigationBar {
                NavigationBarItem(
                    selected = selectedTab == 0,
                    onClick = { selectedTab = 0 },
                    icon = { Icon(Icons.Outlined.ChatBubbleOutline, null) },
                    label = { Text("Chats") }
                )
                NavigationBarItem(
                    selected = selectedTab == 1,
                    onClick = { selectedTab = 1 },
                    icon = { Icon(Icons.Outlined.Bluetooth, null) },
                    label = { Text("Nearby") }
                )
                NavigationBarItem(
                    selected = selectedTab == 2,
                    onClick = { selectedTab = 2 },
                    icon = { Icon(Icons.Outlined.Group, null) },
                    label = { Text("Groups") }
                )
                NavigationBarItem(
                    selected = selectedTab == 3,
                    onClick = { selectedTab = 3 },
                    icon = { Icon(Icons.Outlined.SwapVert, null) },
                    label = { Text("Transfers") }
                )
            }
        },
        floatingActionButton = {
            when (selectedTab) {
                1 -> FloatingActionButton(onClick = onOpenQrGenerate) {
                    Icon(Icons.Outlined.QrCode2, contentDescription = "Show QR")
                }
                2 -> FloatingActionButton(onClick = { showCreateGroup = true }) {
                    Icon(Icons.Outlined.Add, contentDescription = "New Group")
                }
            }
        }
    ) { padding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
        ) {
            when (selectedTab) {
                0 -> {
                    if (conversations.isEmpty()) {
                        EmptyStateBox(
                            title = "No conversations yet",
                            body = "Discover nearby NearX devices via BLE or scan a peer QR code to start an encrypted RFCOMM chat."
                        )
                    } else {
                        LazyColumn(modifier = Modifier.fillMaxSize()) {
                            items(conversations, key = { it.conversationId }) { item ->
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clickable { onOpenChat(item.conversationId, item.title, item.isGroup) }
                                        .padding(horizontal = 16.dp, vertical = 14.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = item.title,
                                            style = MaterialTheme.typography.titleMedium,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        Spacer(Modifier.height(2.dp))
                                        Text(
                                            text = item.lastMessagePreview,
                                            style = MaterialTheme.typography.bodyMedium,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                    Spacer(Modifier.width(12.dp))
                                    Text(
                                        text = formatShortTime(item.lastMessageTimestamp),
                                        style = MaterialTheme.typography.labelMedium,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                        }
                    }
                }
                1 -> {
                    LazyColumn(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        item {
                            Card(
                                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
                                shape = RoundedCornerShape(16.dp)
                            ) {
                                Column(
                                    modifier = Modifier.padding(16.dp),
                                    verticalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Text("BLE Discovery → Classic RFCOMM", style = MaterialTheme.typography.titleMedium)
                                    Text(
                                        "Scanning listens for NearX BLE service hints to preserve battery. Connecting pauses scanning and opens a Bluetooth Classic RFCOMM socket for encrypted chat & files.",
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                        Button(onClick = { viewModel.toggleScan() }) {
                                            Text(if (isScanning) "Stop Scan" else "Scan Nearby")
                                        }
                                        OutlinedButton(onClick = onOpenQrScan) {
                                            Text("Scan QR")
                                        }
                                    }
                                }
                            }
                        }
                        if (discovered.isEmpty()) {
                            item {
                                Text(
                                    "No nearby devices discovered yet. Ensure Bluetooth is enabled on both Android devices.",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        } else {
                            items(discovered.values.toList(), key = { it.address }) { dev ->
                                Card(
                                    shape = RoundedCornerShape(14.dp),
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(14.dp),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(dev.name, style = MaterialTheme.typography.titleMedium)
                                            Text(
                                                text = "${dev.source.name} · ${dev.rssi?.let { "$it dBm" } ?: "Bonded"}",
                                                style = MaterialTheme.typography.labelMedium,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                        }
                                        Button(onClick = { viewModel.connectToDevice(dev) }) {
                                            Text("Connect")
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
                2 -> {
                    if (groups.isEmpty()) {
                        EmptyStateBox(
                            title = "No offline groups",
                            body = "Create a local group to message nearby members using explicit multi-hop RFCOMM forwarding (max 3 hops). Unreachable members are clearly reported."
                        )
                    } else {
                        LazyColumn(
                            modifier = Modifier
                                .fillMaxSize()
                                .padding(16.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            items(groups, key = { it.groupId }) { group ->
                                Card(
                                    shape = RoundedCornerShape(14.dp),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clickable { onOpenChat(group.groupId, group.name, true) }
                                ) {
                                    Column(modifier = Modifier.padding(16.dp)) {
                                        Text(group.name, style = MaterialTheme.typography.titleMedium)
                                        Text(
                                            "${group.memberIds.size} members · max ${group.maxHops} hops",
                                            style = MaterialTheme.typography.labelMedium,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
                3 -> {
                    LazyColumn(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        item {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text("File Transfers", style = MaterialTheme.typography.titleLarge)
                                TextButton(onClick = { viewModel.clearCompletedTransfers() }) {
                                    Text("Clear Done")
                                }
                            }
                        }
                        if (transfers.isEmpty()) {
                            item {
                                Text(
                                    "No incoming or outgoing Bluetooth file transfers yet.",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        } else {
                            items(transfers, key = { it.transferId }) { tx ->
                                val progress = if (tx.totalBytes > 0) {
                                    (tx.transferredBytes.toFloat() / tx.totalBytes.toFloat()).coerceIn(0f, 1f)
                                } else 0f
                                Card(shape = RoundedCornerShape(14.dp), modifier = Modifier.fillMaxWidth()) {
                                    Column(
                                        modifier = Modifier.padding(14.dp),
                                        verticalArrangement = Arrangement.spacedBy(6.dp)
                                    ) {
                                        Text(tx.fileName, style = MaterialTheme.typography.titleMedium)
                                        Text(
                                            "${tx.direction.name} · ${tx.state.name} · ${tx.completedChunks}/${tx.totalChunks} chunks",
                                            style = MaterialTheme.typography.labelMedium,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                        LinearProgressIndicator(
                                            progress = { progress },
                                            modifier = Modifier.fillMaxWidth()
                                        )
                                        tx.errorMessage?.let {
                                            Text(it, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.error)
                                        }
                                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                            if (tx.state == TransferState.IN_PROGRESS) {
                                                TextButton(onClick = { viewModel.pauseTransfer(tx.transferId) }) { Text("Pause") }
                                                TextButton(onClick = { viewModel.cancelTransfer(tx.transferId) }) { Text("Cancel") }
                                            } else if (tx.state == TransferState.PAUSED || tx.state == TransferState.FAILED) {
                                                TextButton(onClick = { viewModel.resumeTransfer(tx) }) { Text("Resume") }
                                                TextButton(onClick = { viewModel.cancelTransfer(tx.transferId) }) { Text("Cancel") }
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }

            banner?.let { msg ->
                Snackbar(
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .padding(16.dp),
                    action = { TextButton(onClick = { viewModel.dismissBanner() }) { Text("OK") } }
                ) { Text(msg) }
            }
        }
    }

    if (showCreateGroup) {
        var groupName by remember { mutableStateOf("") }
        var groupDesc by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { showCreateGroup = false },
            title = { Text("Create Offline Group") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(value = groupName, onValueChange = { groupName = it }, label = { Text("Group Name") })
                    OutlinedTextField(value = groupDesc, onValueChange = { groupDesc = it }, label = { Text("Description") })
                    Text(
                        "Includes ${peers.size} known paired peer(s). Unreachable peers stay queued honestly.",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            },
            confirmButton = {
                Button(onClick = {
                    viewModel.createGroup(groupName, groupDesc, peers.map { it.peerId })
                    showCreateGroup = false
                }) { Text("Create") }
            },
            dismissButton = {
                TextButton(onClick = { showCreateGroup = false }) { Text("Cancel") }
            }
        )
    }
}

@Composable
private fun EmptyStateBox(title: String, body: String) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(32.dp),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Text(title, style = MaterialTheme.typography.titleLarge)
        Spacer(Modifier.height(8.dp))
        Text(body, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

internal fun formatShortTime(ts: Long): String {
    if (ts <= 0L) return ""
    return SimpleDateFormat("HH:mm", Locale.getDefault()).format(Date(ts))
}
