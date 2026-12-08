package com.example.ui.screens

import android.Manifest
import android.content.pm.PackageManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.annotation.OptIn
import androidx.camera.core.Camera
import androidx.camera.core.CameraSelector
import androidx.camera.core.ExperimentalGetImage
import androidx.camera.core.ImageAnalysis
import androidx.camera.core.Preview
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.view.PreviewView
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.CameraAlt
import androidx.compose.material.icons.rounded.Event
import androidx.compose.material.icons.rounded.FlashlightOff
import androidx.compose.material.icons.rounded.FlashlightOn
import androidx.compose.material.icons.rounded.Keyboard
import androidx.compose.material.icons.rounded.Payments
import androidx.compose.material.icons.rounded.PointOfSale
import androidx.compose.material.icons.rounded.Radar
import androidx.compose.material.icons.rounded.VerifiedUser
import androidx.compose.material.icons.rounded.Warning
import androidx.compose.material.icons.rounded.Wifi
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.R
import com.example.model.ScanMode
import com.example.ui.components.ScanResultCard
import com.example.ui.theme.ErrorCrimson
import com.example.ui.theme.SuccessGreen
import com.example.ui.viewmodel.ClientViewModel
import com.google.mlkit.vision.barcode.BarcodeScannerOptions
import com.google.mlkit.vision.barcode.BarcodeScanning
import com.google.mlkit.vision.barcode.common.Barcode
import com.google.mlkit.vision.common.InputImage
import java.util.concurrent.Executors

@kotlin.OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ClientScannerScreen(
  onBack: () -> Unit,
  viewModel: ClientViewModel = viewModel(),
) {
  val uiState by viewModel.uiState.collectAsStateWithLifecycle()
  val context = LocalContext.current

  var hasCameraPermission by remember {
    mutableStateOf(
      ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) ==
        PackageManager.PERMISSION_GRANTED
    )
  }
  val permissionLauncher =
    rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
      hasCameraPermission = granted
    }

  LaunchedEffect(Unit) {
    if (!hasCameraPermission) {
      permissionLauncher.launch(Manifest.permission.CAMERA)
    }
  }

  var torchEnabled by remember { mutableStateOf(false) }
  var boundCamera by remember { mutableStateOf<Camera?>(null) }
  var showManualDialog by remember { mutableStateOf(false) }
  var manualCodeInput by remember { mutableStateOf("") }

  LaunchedEffect(torchEnabled, boundCamera) {
    boundCamera?.cameraControl?.enableTorch(torchEnabled)
  }

  Scaffold(
    contentWindowInsets = WindowInsets.safeDrawing,
    topBar = {
      TopAppBar(
        title = { Text("Scanner • ${uiState.mode.label}") },
        navigationIcon = {
          IconButton(
            onClick = onBack,
            modifier = Modifier.minimumInteractiveComponentSize().testTag("client_back_button"),
          ) {
            Icon(
              imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
              contentDescription = stringResource(R.string.back_cd),
            )
          }
        },
        actions = {
          IconButton(
            onClick = { showManualDialog = true },
            modifier = Modifier.minimumInteractiveComponentSize().testTag("manual_entry_button"),
          ) {
            Icon(
              imageVector = Icons.Rounded.Keyboard,
              contentDescription = stringResource(R.string.client_manual_entry),
            )
          }
          if (hasCameraPermission) {
            IconButton(
              onClick = { torchEnabled = !torchEnabled },
              modifier = Modifier.minimumInteractiveComponentSize().testTag("torch_button"),
            ) {
              Icon(
                imageVector =
                  if (torchEnabled) Icons.Rounded.FlashlightOn else Icons.Rounded.FlashlightOff,
                contentDescription = stringResource(R.string.client_torch_toggle),
              )
            }
          }
        },
      )
    },
  ) { innerPadding ->
    Column(
      modifier = Modifier.fillMaxSize().padding(innerPadding),
      horizontalAlignment = Alignment.CenterHorizontally,
    ) {
      // Panneau configuration IP, Bannière d'événement connecté & Mode (Caisse / Entrée)
      Column(
        modifier =
          Modifier.fillMaxWidth()
            .widthIn(max = 640.dp)
            .padding(horizontal = 16.dp, vertical = 10.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
      ) {
        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.spacedBy(8.dp),
          verticalAlignment = Alignment.CenterVertically,
        ) {
          OutlinedTextField(
            value = uiState.serverIp,
            onValueChange = { viewModel.updateServerIp(it) },
            label = { Text(stringResource(R.string.client_ip_label)) },
            placeholder = { Text(stringResource(R.string.client_ip_hint)) },
            leadingIcon = { Icon(imageVector = Icons.Rounded.Wifi, contentDescription = null) },
            singleLine = true,
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
            modifier = Modifier.weight(1f).testTag("server_ip_input"),
          )

          FilledTonalButton(
            onClick = { viewModel.discoverAdminOnWifi() },
            enabled = !uiState.isDiscovering,
            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 16.dp),
            modifier =
              Modifier.minimumInteractiveComponentSize().testTag("discover_admin_button"),
          ) {
            Icon(
              imageVector = Icons.Rounded.Radar,
              contentDescription = "Détecter l'Admin sur le Wi-Fi",
              modifier = Modifier.size(18.dp),
            )
          }

          FilledTonalButton(
            onClick = { viewModel.testConnection() },
            enabled = !uiState.isTestingConnection,
            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 16.dp),
            modifier = Modifier.minimumInteractiveComponentSize().testTag("test_connection_button"),
          ) {
            Text(stringResource(R.string.client_test_connection))
          }
        }

        // Bannière indiquant clairement dans quel événement le client scanne
        val eventBannerBg =
          when {
            uiState.mismatchedEventName != null -> ErrorCrimson.copy(alpha = 0.14f)
            uiState.connectedEventName != null -> SuccessGreen.copy(alpha = 0.14f)
            uiState.connectionHealthy == false -> ErrorCrimson.copy(alpha = 0.12f)
            else -> MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.6f)
          }
        val eventBannerContent =
          when {
            uiState.mismatchedEventName != null -> ErrorCrimson
            uiState.connectedEventName != null -> SuccessGreen
            uiState.connectionHealthy == false -> ErrorCrimson
            else -> MaterialTheme.colorScheme.onSurfaceVariant
          }

        Surface(
          color = eventBannerBg,
          shape = RoundedCornerShape(12.dp),
          modifier = Modifier.fillMaxWidth().testTag("client_event_banner"),
        ) {
          Row(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
          ) {
            Icon(
              imageVector =
                if (uiState.mismatchedEventName != null || uiState.connectionHealthy == false) {
                  Icons.Rounded.Warning
                } else {
                  Icons.Rounded.Event
                },
              contentDescription = null,
              tint = eventBannerContent,
              modifier = Modifier.size(18.dp),
            )
            Spacer(modifier = Modifier.width(8.dp))
            Text(
              text =
                when {
                  uiState.mismatchedEventName != null ->
                    "Conflit : serveur sur « ${uiState.mismatchedEventName} » (attendu : « ${uiState.connectedEventName} »)"
                  uiState.connectedEventName != null ->
                    "Événement : ${uiState.connectedEventName}"
                  uiState.connectionStatus != null -> uiState.connectionStatus!!
                  else -> "Appuyez sur Tester pour identifier l'événement Admin"
                },
              style = MaterialTheme.typography.bodySmall,
              fontWeight = FontWeight.SemiBold,
              color = eventBannerContent,
              modifier = Modifier.weight(1f),
            )
            if (uiState.mismatchedEventName != null) {
              TextButton(
                onClick = { viewModel.acceptDetectedEventSwitch() },
                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 0.dp),
              ) {
                Text("Basculer", color = ErrorCrimson, fontWeight = FontWeight.Bold)
              }
            }
          }
        }

        SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
          ScanMode.entries.forEachIndexed { index, scanMode ->
            SegmentedButton(
              selected = uiState.mode == scanMode,
              onClick = { viewModel.setScanMode(scanMode) },
              shape = SegmentedButtonDefaults.itemShape(index = index, count = ScanMode.entries.size),
              icon = {
                Icon(
                  imageVector =
                    when (scanMode) {
                      ScanMode.CAISSE -> Icons.Rounded.PointOfSale
                      ScanMode.VERIF_PAIEMENT -> Icons.Rounded.Payments
                      ScanMode.ENTREE -> Icons.Rounded.VerifiedUser
                    },
                  contentDescription = null,
                  modifier = Modifier.size(18.dp),
                )
              },
              modifier = Modifier.testTag("mode_${scanMode.apiValue.lowercase()}_button"),
            ) {
              Text(
                text =
                  when (scanMode) {
                    ScanMode.CAISSE -> stringResource(R.string.client_mode_caisse)
                    ScanMode.VERIF_PAIEMENT -> stringResource(R.string.client_mode_verif)
                    ScanMode.ENTREE -> stringResource(R.string.client_mode_entree)
                  },
                maxLines = 1,
              )
            }
          }
        }
      }

      // Zone Scanner Caméra + Résultat
      Box(modifier = Modifier.fillMaxWidth().weight(1f)) {
        if (hasCameraPermission) {
          QrCameraPreview(
            onBarcodeDetected = { code -> viewModel.submitScannedCode(code) },
            onCameraBound = { camera -> boundCamera = camera },
            modifier = Modifier.fillMaxSize(),
          )

          Canvas(modifier = Modifier.fillMaxSize()) {
            val boxSize = (size.minDimension * 0.62f).coerceAtMost(280.dp.toPx())
            val left = (size.width - boxSize) / 2f
            val top = (size.height - boxSize) / 2f
            drawRoundRect(
              color = Color.White.copy(alpha = 0.85f),
              topLeft = Offset(left, top),
              size = Size(boxSize, boxSize),
              cornerRadius = CornerRadius(24.dp.toPx(), 24.dp.toPx()),
              style = Stroke(width = 3.5.dp.toPx()),
            )
          }
        } else {
          Column(
            modifier = Modifier.fillMaxSize().padding(28.dp),
            verticalArrangement = Arrangement.Center,
            horizontalAlignment = Alignment.CenterHorizontally,
          ) {
            Surface(
              color = MaterialTheme.colorScheme.primaryContainer,
              shape = RoundedCornerShape(20.dp),
            ) {
              Icon(
                imageVector = Icons.Rounded.CameraAlt,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onPrimaryContainer,
                modifier = Modifier.padding(20.dp).size(42.dp),
              )
            }
            Spacer(modifier = Modifier.height(16.dp))
            Text(
              text = stringResource(R.string.client_camera_permission_title),
              style = MaterialTheme.typography.titleLarge,
              textAlign = TextAlign.Center,
            )
            Spacer(modifier = Modifier.height(8.dp))
            Text(
              text = stringResource(R.string.client_camera_permission_desc),
              style = MaterialTheme.typography.bodyMedium,
              color = MaterialTheme.colorScheme.onSurfaceVariant,
              textAlign = TextAlign.Center,
            )
            Spacer(modifier = Modifier.height(18.dp))
            Button(
              onClick = { permissionLauncher.launch(Manifest.permission.CAMERA) },
              modifier = Modifier.minimumInteractiveComponentSize().testTag("grant_camera_button"),
            ) {
              Text(stringResource(R.string.client_grant_camera))
            }
          }
        }

        if (uiState.isSending) {
          Surface(
            color = Color.Black.copy(alpha = 0.45f),
            modifier = Modifier.fillMaxSize(),
          ) {
            Box(contentAlignment = Alignment.Center) {
              CircularProgressIndicator(color = Color.White)
            }
          }
        }

        ScanResultCard(
          result = uiState.lastResult,
          ticketCode = uiState.lastScannedCode,
          onDismiss = { viewModel.dismissResult() },
          modifier =
            Modifier.align(Alignment.BottomCenter)
              .widthIn(max = 560.dp)
              .padding(horizontal = 16.dp, vertical = 18.dp),
        )
      }
    }
  }

  if (showManualDialog) {
    AlertDialog(
      onDismissRequest = { showManualDialog = false },
      title = { Text(stringResource(R.string.client_manual_dialog_title)) },
      text = {
        OutlinedTextField(
          value = manualCodeInput,
          onValueChange = { manualCodeInput = it },
          label = { Text(stringResource(R.string.client_manual_dialog_hint)) },
          singleLine = true,
          modifier = Modifier.fillMaxWidth().testTag("manual_code_input"),
        )
      },
      confirmButton = {
        Button(
          onClick = {
            val code = manualCodeInput.trim()
            if (code.isNotEmpty()) {
              showManualDialog = false
              manualCodeInput = ""
              viewModel.submitScannedCode(code)
            }
          },
          modifier = Modifier.testTag("submit_manual_code_button"),
        ) {
          Text(stringResource(R.string.client_send_code))
        }
      },
      dismissButton = {
        TextButton(onClick = { showManualDialog = false }) {
          Text(stringResource(R.string.client_cancel))
        }
      },
    )
  }
}

@OptIn(ExperimentalGetImage::class)
@Composable
private fun QrCameraPreview(
  onBarcodeDetected: (String) -> Unit,
  onCameraBound: (Camera?) -> Unit,
  modifier: Modifier = Modifier,
) {
  val context = LocalContext.current
  val lifecycleOwner = LocalLifecycleOwner.current
  val previewView = remember { PreviewView(context) }
  val analysisExecutor = remember { Executors.newSingleThreadExecutor() }
  val scanner = remember {
    val options =
      BarcodeScannerOptions.Builder().setBarcodeFormats(Barcode.FORMAT_QR_CODE).build()
    BarcodeScanning.getClient(options)
  }

  DisposableEffect(lifecycleOwner) {
    val cameraProviderFuture = ProcessCameraProvider.getInstance(context)
    val mainExecutor = ContextCompat.getMainExecutor(context)

    cameraProviderFuture.addListener(
      {
        val cameraProvider = cameraProviderFuture.get()
        val preview =
          Preview.Builder().build().also {
            it.surfaceProvider = previewView.surfaceProvider
          }

        val imageAnalysis =
          ImageAnalysis.Builder()
            .setBackpressureStrategy(ImageAnalysis.STRATEGY_KEEP_ONLY_LATEST)
            .build()

        imageAnalysis.setAnalyzer(analysisExecutor) { imageProxy ->
          val mediaImage = imageProxy.image
          if (mediaImage != null) {
            val image =
              InputImage.fromMediaImage(mediaImage, imageProxy.imageInfo.rotationDegrees)
            scanner
              .process(image)
              .addOnSuccessListener { barcodes ->
                val raw = barcodes.firstOrNull()?.rawValue
                if (!raw.isNullOrBlank()) {
                  onBarcodeDetected(raw)
                }
              }
              .addOnCompleteListener { imageProxy.close() }
          } else {
            imageProxy.close()
          }
        }

        try {
          cameraProvider.unbindAll()
          val camera =
            cameraProvider.bindToLifecycle(
              lifecycleOwner,
              CameraSelector.DEFAULT_BACK_CAMERA,
              preview,
              imageAnalysis,
            )
          onCameraBound(camera)
        } catch (_: Exception) {
          onCameraBound(null)
        }
      },
      mainExecutor,
    )

    onDispose {
      onCameraBound(null)
      try {
        ProcessCameraProvider.getInstance(context).get().unbindAll()
      } catch (_: Exception) {}
      scanner.close()
      analysisExecutor.shutdown()
    }
  }

  AndroidView(factory = { previewView }, modifier = modifier)
}
