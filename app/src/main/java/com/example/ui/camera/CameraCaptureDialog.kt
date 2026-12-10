package com.example.ui.camera

import android.Manifest
import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.net.Uri
import android.provider.Settings
import android.util.Size
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.camera.core.CameraSelector
import androidx.camera.core.ImageCapture
import androidx.camera.core.ImageCaptureException
import androidx.camera.core.Preview
import androidx.camera.core.resolutionselector.AspectRatioStrategy
import androidx.camera.core.resolutionselector.ResolutionSelector
import androidx.camera.core.resolutionselector.ResolutionStrategy
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.view.PreviewView
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CameraAlt
import androidx.compose.material.icons.filled.Cameraswitch
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.ErrorOutline
import androidx.compose.material.icons.filled.FlashAuto
import androidx.compose.material.icons.filled.FlashOff
import androidx.compose.material.icons.filled.FlashOn
import androidx.compose.material.icons.filled.GridOff
import androidx.compose.material.icons.filled.GridOn
import androidx.compose.material.icons.filled.PhotoCamera
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.core.app.ActivityCompat
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.ui.theme.AccentGreen
import com.example.ui.theme.AccentRed
import com.example.ui.theme.BorderColor
import com.example.ui.theme.DarkBackground
import com.example.ui.theme.DarkSurface
import com.example.ui.theme.PrimaryBlue
import com.example.ui.theme.SecondaryTeal
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary
import com.example.viewmodel.CameraCaptureUiState
import com.example.viewmodel.CameraCaptureViewModel
import java.io.File
import java.util.concurrent.Executors

@Composable
fun CameraCaptureDialog(
    onDismiss: () -> Unit,
    onPhotoCaptured: (Bitmap) -> Unit,
    modifier: Modifier = Modifier,
    viewModel: CameraCaptureViewModel = viewModel()
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()

    LaunchedEffect(Unit) {
        viewModel.resetSession()
    }

    var hasCameraPermission by remember {
        mutableStateOf(
            ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) ==
                PackageManager.PERMISSION_GRANTED
        )
    }
    var hasRequestedPermission by rememberSaveable { mutableStateOf(false) }
    var permanentlyDenied by rememberSaveable { mutableStateOf(false) }

    var pendingSystemFilePath by rememberSaveable { mutableStateOf<String?>(null) }
    var pendingSystemUriString by rememberSaveable { mutableStateOf<String?>(null) }
    var retryCounter by remember { mutableIntStateOf(0) }

    val permissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        hasCameraPermission = granted
        hasRequestedPermission = true
        if (!granted) {
            val activity = context.findActivity()
            val shouldShowRationale = activity != null &&
                ActivityCompat.shouldShowRequestPermissionRationale(activity, Manifest.permission.CAMERA)
            permanentlyDenied = !shouldShowRationale
        } else {
            permanentlyDenied = false
        }
    }

    val systemCameraLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.TakePicture()
    ) { success ->
        val filePath = pendingSystemFilePath
        val uriString = pendingSystemUriString
        pendingSystemFilePath = null
        pendingSystemUriString = null

        val tempFile = filePath?.let(::File)
        val uri = uriString?.let { runCatching { Uri.parse(it) }.getOrNull() }

        if (success && uri != null) {
            viewModel.setCapturing(true)
            viewModel.processSavedCaptureUri(context.applicationContext, uri, tempFile)
        } else {
            if (tempFile != null) {
                runCatching { tempFile.delete() }
            }
            viewModel.setCapturing(false)
        }
    }

    fun launchSystemCamera() {
        if (ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) !=
            PackageManager.PERMISSION_GRANTED
        ) {
            permissionLauncher.launch(Manifest.permission.CAMERA)
            return
        }
        runCatching {
            val tempFile = viewModel.createTempCaptureFile(context)
            val uri = viewModel.createFileProviderUri(context, tempFile)
            pendingSystemFilePath = tempFile.absolutePath
            pendingSystemUriString = uri.toString()
            systemCameraLauncher.launch(uri)
        }.onFailure { err ->
            pendingSystemFilePath = null
            pendingSystemUriString = null
            viewModel.setError("System camera unavailable: ${err.localizedMessage ?: "No camera app found"}")
        }
    }

    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                val granted = ContextCompat.checkSelfPermission(
                    context,
                    Manifest.permission.CAMERA
                ) == PackageManager.PERMISSION_GRANTED
                hasCameraPermission = granted
                if (granted) {
                    permanentlyDenied = false
                }
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
        }
    }

    val dismissSafely: () -> Unit = {
        viewModel.resetSession()
        onDismiss()
    }

    Dialog(
        onDismissRequest = dismissSafely,
        properties = DialogProperties(
            usePlatformDefaultWidth = false,
            decorFitsSystemWindows = false
        )
    ) {
        Box(
            modifier = modifier
                .fillMaxSize()
                .background(Color.Black.copy(alpha = 0.80f))
                .statusBarsPadding()
                .navigationBarsPadding()
                .padding(horizontal = 16.dp, vertical = 28.dp),
            contentAlignment = Alignment.Center
        ) {
            Card(
                shape = RoundedCornerShape(22.dp),
                colors = CardDefaults.cardColors(containerColor = DarkSurface),
                border = BorderStroke(1.dp, BorderColor),
                modifier = Modifier
                    .fillMaxWidth()
                    .widthIn(max = 520.dp)
                    .fillMaxHeight(0.76f)
            ) {
                val captured = uiState.capturedBitmap?.takeIf { !it.isRecycled }
                when {
                    !hasCameraPermission -> {
                        CameraPermissionRequestView(
                            permanentlyDenied = permanentlyDenied && hasRequestedPermission,
                            onGrantClick = {
                                hasRequestedPermission = true
                                permissionLauncher.launch(Manifest.permission.CAMERA)
                            },
                            onOpenSettingsClick = {
                                runCatching {
                                    val intent = Intent(
                                        Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                                        Uri.fromParts("package", context.packageName, null)
                                    ).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                                    context.startActivity(intent)
                                }
                            },
                            onCancelClick = dismissSafely
                        )
                    }

                    captured != null -> {
                        CapturedPhotoPreviewContent(
                            bitmap = captured,
                            onClose = dismissSafely,
                            onRetake = { viewModel.retakePhoto() },
                            onUsePhoto = {
                                viewModel.resetSession()
                                onPhotoCaptured(captured)
                            }
                        )
                    }

                    else -> {
                        CameraViewfinderContent(
                            uiState = uiState,
                            retryCounter = retryCounter,
                            viewModel = viewModel,
                            onDismiss = dismissSafely,
                            onRetryCamera = {
                                viewModel.clearError()
                                retryCounter++
                            },
                            onLaunchSystemCamera = { launchSystemCamera() }
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun CapturedPhotoPreviewContent(
    bitmap: Bitmap,
    onClose: () -> Unit,
    onRetake: () -> Unit,
    onUsePhoto: () -> Unit
) {
    Column(modifier = Modifier.fillMaxSize()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .background(DarkSurface)
                .padding(horizontal = 12.dp, vertical = 6.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                "Photo Preview",
                color = TextPrimary,
                fontSize = 14.sp,
                fontWeight = FontWeight.Bold
            )
            IconButton(
                onClick = onClose,
                modifier = Modifier.testTag("camera_close_button")
            ) {
                Icon(Icons.Default.Close, contentDescription = "Close", tint = Color.White)
            }
        }

        Image(
            bitmap = bitmap.asImageBitmap(),
            contentDescription = "Captured photo preview",
            contentScale = ContentScale.Fit,
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .background(Color.Black)
                .padding(8.dp)
        )

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .background(DarkSurface)
                .padding(horizontal = 14.dp, vertical = 12.dp),
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            OutlinedButton(
                onClick = onRetake,
                modifier = Modifier
                    .weight(1f)
                    .testTag("camera_retake_button")
            ) {
                Icon(Icons.Default.Refresh, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(modifier = Modifier.width(6.dp))
                Text("Retake", fontSize = 12.sp)
            }
            Button(
                onClick = onUsePhoto,
                colors = ButtonDefaults.buttonColors(containerColor = AccentGreen),
                modifier = Modifier
                    .weight(1f)
                    .testTag("camera_use_photo_button")
            ) {
                Icon(Icons.Default.Check, contentDescription = null, tint = Color.White, modifier = Modifier.size(16.dp))
                Spacer(modifier = Modifier.width(6.dp))
                Text("Use Photo", color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
            }
        }
    }
}

@Composable
private fun CameraViewfinderContent(
    uiState: CameraCaptureUiState,
    retryCounter: Int,
    viewModel: CameraCaptureViewModel,
    onDismiss: () -> Unit,
    onRetryCamera: () -> Unit,
    onLaunchSystemCamera: () -> Unit
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current

    var imageCapture by remember { mutableStateOf<ImageCapture?>(null) }
    val captureExecutor = remember { Executors.newSingleThreadExecutor() }

    DisposableEffect(Unit) {
        onDispose {
            runCatching { captureExecutor.shutdown() }
        }
    }

    val previewView = remember {
        PreviewView(context).apply {
            implementationMode = PreviewView.ImplementationMode.COMPATIBLE
            scaleType = PreviewView.ScaleType.FILL_CENTER
        }
    }

    LaunchedEffect(uiState.flashMode, imageCapture) {
        runCatching {
            imageCapture?.flashMode = uiState.flashMode
        }
    }

    DisposableEffect(uiState.lensFacing, retryCounter, lifecycleOwner) {
        var disposed = false
        var boundProvider: ProcessCameraProvider? = null
        imageCapture = null
        viewModel.setCameraCapabilities(isReady = false, hasFlashUnit = false, hasMultipleCameras = true)

        val cameraProviderFuture = runCatching {
            ProcessCameraProvider.getInstance(context)
        }.getOrNull()

        if (cameraProviderFuture == null) {
            viewModel.setError("Camera service unavailable on this device.")
        } else {
            val executor = ContextCompat.getMainExecutor(context)
            cameraProviderFuture.addListener({
                if (disposed) return@addListener
                runCatching {
                    val provider = cameraProviderFuture.get()
                    boundProvider = provider

                    val backAvailable = runCatching {
                        provider.hasCamera(CameraSelector.DEFAULT_BACK_CAMERA)
                    }.getOrDefault(false)
                    val frontAvailable = runCatching {
                        provider.hasCamera(CameraSelector.DEFAULT_FRONT_CAMERA)
                    }.getOrDefault(false)

                    val resolvedLens = when {
                        uiState.lensFacing == CameraSelector.LENS_FACING_BACK && backAvailable ->
                            CameraSelector.LENS_FACING_BACK
                        uiState.lensFacing == CameraSelector.LENS_FACING_FRONT && frontAvailable ->
                            CameraSelector.LENS_FACING_FRONT
                        backAvailable -> CameraSelector.LENS_FACING_BACK
                        frontAvailable -> CameraSelector.LENS_FACING_FRONT
                        else -> null
                    }

                    if (resolvedLens == null) {
                        viewModel.setCameraCapabilities(
                            isReady = false,
                            hasFlashUnit = false,
                            hasMultipleCameras = false
                        )
                        viewModel.setError("No camera found on this device. Try System Camera.")
                        return@addListener
                    }

                    if (resolvedLens != uiState.lensFacing) {
                        viewModel.setLensFacing(resolvedLens)
                    }

                    val preview = Preview.Builder()
                        .build()
                        .also { it.surfaceProvider = previewView.surfaceProvider }

                    val resolutionSelector = ResolutionSelector.Builder()
                        .setAspectRatioStrategy(AspectRatioStrategy.RATIO_4_3_FALLBACK_AUTO_STRATEGY)
                        .setResolutionStrategy(
                            ResolutionStrategy(
                                Size(1920, 1440),
                                ResolutionStrategy.FALLBACK_RULE_CLOSEST_HIGHER_THEN_LOWER
                            )
                        )
                        .build()

                    val capture = ImageCapture.Builder()
                        .setCaptureMode(ImageCapture.CAPTURE_MODE_MINIMIZE_LATENCY)
                        .setResolutionSelector(resolutionSelector)
                        .setFlashMode(ImageCapture.FLASH_MODE_OFF)
                        .build()

                    val selector = CameraSelector.Builder()
                        .requireLensFacing(resolvedLens)
                        .build()

                    provider.unbindAll()
                    val camera = provider.bindToLifecycle(lifecycleOwner, selector, preview, capture)
                    val hasFlash = runCatching { camera.cameraInfo.hasFlashUnit() }.getOrDefault(false)
                    capture.flashMode = if (hasFlash) uiState.flashMode else ImageCapture.FLASH_MODE_OFF
                    imageCapture = capture

                    viewModel.setCameraCapabilities(
                        isReady = true,
                        hasFlashUnit = hasFlash,
                        hasMultipleCameras = backAvailable && frontAvailable
                    )
                }.onFailure { err ->
                    imageCapture = null
                    viewModel.setCameraCapabilities(
                        isReady = false,
                        hasFlashUnit = false,
                        hasMultipleCameras = true
                    )
                    viewModel.setError("Camera unavailable: ${err.localizedMessage ?: "Please try System Camera"}")
                }
            }, executor)
        }

        onDispose {
            disposed = true
            imageCapture = null
            runCatching {
                boundProvider?.unbindAll()
            }
        }
    }

    Column(modifier = Modifier.fillMaxSize()) {
        // Compact Top Camera Controls
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .background(DarkSurface)
                .padding(horizontal = 8.dp, vertical = 4.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconButton(
                onClick = onDismiss,
                modifier = Modifier.testTag("camera_close_button")
            ) {
                Icon(Icons.Default.Close, contentDescription = "Close", tint = Color.White)
            }

            Row(
                horizontalArrangement = Arrangement.spacedBy(2.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButton(
                    onClick = { viewModel.cycleFlashMode() },
                    enabled = uiState.hasFlashUnit && !uiState.isCapturing,
                    modifier = Modifier.testTag("camera_flash_toggle_button")
                ) {
                    val flashIcon = when (uiState.flashMode) {
                        ImageCapture.FLASH_MODE_ON -> Icons.Default.FlashOn
                        ImageCapture.FLASH_MODE_AUTO -> Icons.Default.FlashAuto
                        else -> Icons.Default.FlashOff
                    }
                    Icon(
                        flashIcon,
                        contentDescription = "Flash mode",
                        tint = if (uiState.hasFlashUnit) Color.White else TextSecondary.copy(alpha = 0.45f)
                    )
                }
                IconButton(
                    onClick = { viewModel.toggleGrid() },
                    modifier = Modifier.testTag("camera_grid_toggle_button")
                ) {
                    Icon(
                        imageVector = if (uiState.showGrid) Icons.Default.GridOn else Icons.Default.GridOff,
                        contentDescription = "Toggle Grid",
                        tint = if (uiState.showGrid) SecondaryTeal else Color.White
                    )
                }
                IconButton(
                    onClick = { viewModel.toggleLensFacing() },
                    enabled = uiState.hasMultipleCameras && !uiState.isCapturing,
                    modifier = Modifier.testTag("camera_switch_lens_button")
                ) {
                    Icon(
                        Icons.Default.Cameraswitch,
                        contentDescription = "Switch Lens",
                        tint = if (uiState.hasMultipleCameras) Color.White else TextSecondary.copy(alpha = 0.45f)
                    )
                }
                IconButton(
                    onClick = onLaunchSystemCamera,
                    enabled = !uiState.isCapturing,
                    modifier = Modifier.testTag("camera_system_fallback_top_button")
                ) {
                    Icon(
                        Icons.Default.PhotoCamera,
                        contentDescription = "Use System Camera",
                        tint = SecondaryTeal
                    )
                }
            }
        }

        // Compact Camera Viewfinder Area
        Box(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .background(Color.Black),
            contentAlignment = Alignment.Center
        ) {
            AndroidView(
                factory = { previewView },
                modifier = Modifier
                    .fillMaxSize()
                    .testTag("camera_preview_view")
            )
            if (uiState.showGrid && uiState.errorMessage == null) {
                RuleOfThirdsGrid(modifier = Modifier.fillMaxSize())
            }

            if (uiState.isCapturing) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(Color.Black.copy(alpha = 0.45f)),
                    contentAlignment = Alignment.Center
                ) {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        CircularProgressIndicator(color = SecondaryTeal, modifier = Modifier.size(36.dp))
                        Text(
                            "Processing photo...",
                            color = Color.White,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Medium
                        )
                    }
                }
            }

            if (uiState.errorMessage != null) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(Color.Black.copy(alpha = 0.80f))
                        .padding(20.dp)
                        .testTag("camera_error_banner"),
                    contentAlignment = Alignment.Center
                ) {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Icon(
                            Icons.Default.ErrorOutline,
                            contentDescription = "Camera error",
                            tint = AccentRed,
                            modifier = Modifier.size(38.dp)
                        )
                        Text(
                            text = uiState.errorMessage,
                            color = TextPrimary,
                            fontSize = 13.sp,
                            textAlign = TextAlign.Center
                        )
                        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            OutlinedButton(
                                onClick = onRetryCamera,
                                modifier = Modifier.testTag("camera_retry_button")
                            ) {
                                Text("Retry", fontSize = 12.sp)
                            }
                            Button(
                                onClick = onLaunchSystemCamera,
                                colors = ButtonDefaults.buttonColors(containerColor = PrimaryBlue),
                                modifier = Modifier.testTag("camera_system_fallback_button")
                            ) {
                                Text("System Camera", color = Color.White, fontSize = 12.sp)
                            }
                        }
                    }
                }
            }
        }

        // Compact Bottom Shutter Bar (safely elevated inside centered card above system navigation bar)
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .background(DarkSurface)
                .padding(vertical = 12.dp, horizontal = 20.dp),
            horizontalArrangement = Arrangement.SpaceEvenly,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = if (uiState.lensFacing == CameraSelector.LENS_FACING_BACK) "Back" else "Front",
                color = TextSecondary,
                fontSize = 12.sp,
                fontWeight = FontWeight.Medium
            )

            Box(
                modifier = Modifier
                    .size(60.dp)
                    .clip(CircleShape)
                    .border(3.5.dp, Color.White, CircleShape)
                    .padding(5.dp)
                    .clip(CircleShape)
                    .background(if (uiState.isCapturing) TextSecondary else Color.White)
                    .clickable(enabled = !uiState.isCapturing) {
                        val capture = imageCapture
                        if (capture == null || !uiState.isCameraReady) {
                            viewModel.setError("Camera is not ready yet. Tap Retry or System Camera.")
                            return@clickable
                        }

                        viewModel.setCapturing(true)
                        val isFront = uiState.lensFacing == CameraSelector.LENS_FACING_FRONT

                        val tempFile = runCatching {
                            viewModel.createTempCaptureFile(context)
                        }.getOrNull()

                        if (tempFile != null) {
                            try {
                                val metadata = ImageCapture.Metadata().apply {
                                    isReversedHorizontal = isFront
                                }
                                val outputOptions = ImageCapture.OutputFileOptions.Builder(tempFile)
                                    .setMetadata(metadata)
                                    .build()

                                capture.takePicture(
                                    outputOptions,
                                    captureExecutor,
                                    object : ImageCapture.OnImageSavedCallback {
                                        override fun onImageSaved(outputFileResults: ImageCapture.OutputFileResults) {
                                            viewModel.processSavedCaptureFile(context.applicationContext, tempFile)
                                        }

                                        override fun onError(exception: ImageCaptureException) {
                                            runCatching { tempFile.delete() }
                                            viewModel.setError(
                                                "Capture failed (${exception.imageCaptureError}): ${exception.message ?: "Try System Camera"}"
                                            )
                                        }
                                    }
                                )
                            } catch (t: Throwable) {
                                runCatching { tempFile.delete() }
                                viewModel.setError("Capture failed: ${t.localizedMessage ?: "Try System Camera"}")
                            }
                        } else {
                            try {
                                capture.takePicture(
                                    captureExecutor,
                                    object : ImageCapture.OnImageCapturedCallback() {
                                        override fun onCaptureSuccess(image: androidx.camera.core.ImageProxy) {
                                            viewModel.processCapturedImageProxy(image, isFront)
                                        }

                                        override fun onError(exception: ImageCaptureException) {
                                            viewModel.setError(
                                                "Capture failed: ${exception.message ?: "Try System Camera"}"
                                            )
                                        }
                                    }
                                )
                            } catch (t: Throwable) {
                                viewModel.setError("Capture failed: ${t.localizedMessage ?: "Try System Camera"}")
                            }
                        }
                    }
                    .testTag("camera_shutter_button"),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    Icons.Default.CameraAlt,
                    contentDescription = "Take Photo",
                    tint = DarkBackground,
                    modifier = Modifier.size(24.dp)
                )
            }

            IconButton(
                onClick = { viewModel.toggleLensFacing() },
                enabled = uiState.hasMultipleCameras && !uiState.isCapturing,
                modifier = Modifier.testTag("camera_switch_lens_bottom_button")
            ) {
                Icon(
                    Icons.Default.Cameraswitch,
                    contentDescription = "Switch Lens",
                    tint = if (uiState.hasMultipleCameras) Color.White else TextSecondary.copy(alpha = 0.45f)
                )
            }
        }
    }
}

@Composable
fun RuleOfThirdsGrid(modifier: Modifier = Modifier) {
    Canvas(modifier = modifier) {
        val stroke = 1.dp.toPx()
        val c = Color.White.copy(alpha = 0.35f)
        drawLine(c, Offset(size.width / 3f, 0f), Offset(size.width / 3f, size.height), stroke)
        drawLine(c, Offset(2f * size.width / 3f, 0f), Offset(2f * size.width / 3f, size.height), stroke)
        drawLine(c, Offset(0f, size.height / 3f), Offset(size.width, size.height / 3f), stroke)
        drawLine(c, Offset(0f, 2f * size.height / 3f), Offset(size.width, 2f * size.height / 3f), stroke)
    }
}

@Composable
fun CameraPermissionRequestView(
    permanentlyDenied: Boolean = false,
    onGrantClick: () -> Unit,
    onOpenSettingsClick: () -> Unit = {},
    onCancelClick: () -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(DarkSurface)
            .padding(24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        Icon(
            Icons.Default.CameraAlt,
            contentDescription = null,
            tint = PrimaryBlue,
            modifier = Modifier.size(48.dp)
        )
        Spacer(modifier = Modifier.height(14.dp))
        Text(
            "Camera Permission Required",
            color = TextPrimary,
            fontSize = 16.sp,
            fontWeight = FontWeight.Bold
        )
        Spacer(modifier = Modifier.height(8.dp))
        Text(
            text = if (permanentlyDenied) {
                "Camera permission was denied. Please enable Camera permission in App Settings to take photos."
            } else {
                "Allow camera access to take a photo directly inside Easy Photo Editor."
            },
            color = TextSecondary,
            fontSize = 12.sp,
            textAlign = TextAlign.Center
        )
        Spacer(modifier = Modifier.height(18.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            OutlinedButton(
                onClick = onCancelClick,
                modifier = Modifier.testTag("cancel_camera_permission_button")
            ) {
                Text("Cancel")
            }
            if (permanentlyDenied) {
                Button(
                    onClick = onOpenSettingsClick,
                    colors = ButtonDefaults.buttonColors(containerColor = PrimaryBlue),
                    modifier = Modifier.testTag("open_camera_settings_button")
                ) {
                    Icon(Icons.Default.Settings, contentDescription = null, tint = Color.White, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Open Settings", color = Color.White)
                }
            } else {
                Button(
                    onClick = onGrantClick,
                    colors = ButtonDefaults.buttonColors(containerColor = PrimaryBlue),
                    modifier = Modifier.testTag("grant_camera_permission_button")
                ) {
                    Text("Allow Camera", color = Color.White)
                }
            }
        }
        if (permanentlyDenied) {
            Spacer(modifier = Modifier.height(8.dp))
            TextButton(
                onClick = onGrantClick,
                modifier = Modifier.testTag("retry_camera_permission_button")
            ) {
                Text("Try Request Again", color = SecondaryTeal, fontSize = 12.sp)
            }
        }
    }
}

private tailrec fun Context.findActivity(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.findActivity()
    else -> null
}
