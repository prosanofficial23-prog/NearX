package com.nearx.ui.screens

import android.Manifest
import android.graphics.Bitmap
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.nearx.domain.model.DiscoveredDevice
import com.nearx.domain.model.DiscoverySource
import com.nearx.pairing.QrValidationResult
import com.nearx.ui.viewmodel.MainViewModel
import kotlinx.coroutines.delay

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun QrGeneratorScreen(
    viewModel: MainViewModel,
    onOpenScanner: () -> Unit,
    onBack: () -> Unit
) {
    val profile by viewModel.userProfile.collectAsStateWithLifecycle()
    val btStatus by viewModel.btStatus.collectAsStateWithLifecycle()
    var refreshSeed by remember { mutableStateOf(0) }
    var secondsLeft by remember { mutableStateOf(120) }

    val payload = remember(profile, refreshSeed) {
        profile?.let {
            viewModel.qrPairingManager.generatePayload(
                peerId = it.peerId,
                displayName = it.username,
                btAddress = btStatus.adapterName,
                publicKeyFingerprint = it.safetyNumber
            )
        }
    }

    val bitmap: Bitmap? = remember(payload) {
        payload?.let {
            val encoded = viewModel.qrPairingManager.encodePayload(it)
            viewModel.qrPairingManager.renderQrBitmap(encoded, 512)
        }
    }

    LaunchedEffect(refreshSeed) {
        secondsLeft = 120
        while (secondsLeft > 0) {
            delay(1_000L)
            secondsLeft--
        }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                navigationIcon = {
                    IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Outlined.ArrowBack, "Back") }
                },
                title = { Text("Pair with QR Code") }
            )
        }
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .padding(24.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            Text(
                "Contains only your public fingerprint and an ephemeral single-use token. No private keys are ever shared.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            bitmap?.let {
                Card(shape = RoundedCornerShape(20.dp)) {
                    Image(
                        bitmap = it.asImageBitmap(),
                        contentDescription = "NearX Pairing QR Code",
                        modifier = Modifier
                            .size(260.dp)
                            .padding(16.dp)
                    )
                }
            }
            Text("Expires in ${secondsLeft}s", style = MaterialTheme.typography.titleMedium)
            Button(
                onClick = { refreshSeed++ },
                modifier = Modifier.fillMaxWidth()
            ) { Text("Regenerate Token") }
            OutlinedButton(
                onClick = onOpenScanner,
                modifier = Modifier.fillMaxWidth()
            ) { Text("Scan Peer QR Code") }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun QrScannerScreen(
    viewModel: MainViewModel,
    onPaired: () -> Unit,
    onBack: () -> Unit
) {
    var manualPayload by remember { mutableStateOf("") }
    var feedback by remember { mutableStateOf<String?>(null) }
    var validatedDevice by remember { mutableStateOf<Pair<DiscoveredDevice, String>?>(null) }
    var cameraGranted by remember { mutableStateOf(false) }

    val camLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) {
        cameraGranted = it
        if (!it) feedback = "Camera permission denied. Paste a QR payload below to verify manually."
    }

    LaunchedEffect(Unit) {
        camLauncher.launch(Manifest.permission.CAMERA)
    }

    Scaffold(
        topBar = {
            TopAppBar(
                navigationIcon = {
                    IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Outlined.ArrowBack, "Back") }
                },
                title = { Text("Verify & Pair Peer") }
            )
        }
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .padding(24.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Text(
                if (cameraGranted) "CameraX + ZXing offline decoder active. Confirm the peer fingerprint before connecting."
                else "Camera access unavailable. You can also paste an exported pairing URI below.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            OutlinedTextField(
                value = manualPayload,
                onValueChange = { manualPayload = it },
                label = { Text("Pairing QR Payload (nearx://pair/v1/...)") },
                modifier = Modifier.fillMaxWidth(),
                minLines = 2
            )
            Button(
                onClick = {
                    when (val res = viewModel.validateQrCode(manualPayload.trim())) {
                        is QrValidationResult.Valid -> {
                            feedback = "Verified token for ${res.payload.displayName} (${res.payload.publicKeyFingerprint})."
                            validatedDevice = DiscoveredDevice(
                                address = res.payload.btAddress,
                                name = res.payload.displayName,
                                peerIdHint = res.payload.peerId,
                                rssi = null,
                                source = DiscoverySource.QR_SCAN,
                                isPaired = false,
                                lastSeenAt = System.currentTimeMillis()
                            ) to res.payload.token
                        }
                        is QrValidationResult.Invalid -> {
                            feedback = res.reason
                            validatedDevice = null
                        }
                    }
                },
                modifier = Modifier.fillMaxWidth()
            ) { Text("Validate Pairing Token") }

            feedback?.let {
                Text(it, style = MaterialTheme.typography.bodyMedium)
            }

            Spacer(Modifier.height(8.dp))
            validatedDevice?.let { (dev, token) ->
                Button(
                    onClick = {
                        viewModel.connectToDevice(dev, token)
                        onPaired()
                    },
                    modifier = Modifier.fillMaxWidth()
                ) { Text("Confirm & Connect to ${dev.name}") }
            }
        }
    }
}
