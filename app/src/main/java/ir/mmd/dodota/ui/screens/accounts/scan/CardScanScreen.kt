package ir.mmd.dodota.ui.screens.accounts.scan

import android.Manifest
import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.provider.Settings
import android.view.WindowManager
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.annotation.OptIn
import androidx.camera.core.Camera
import androidx.camera.core.CameraSelector
import androidx.camera.core.ExperimentalGetImage
import androidx.camera.core.ImageAnalysis
import androidx.camera.core.Preview
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.view.PreviewView
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.FlashOff
import androidx.compose.material.icons.filled.FlashOn
import androidx.compose.material.icons.filled.NoPhotography
import androidx.compose.material.icons.filled.PhotoLibrary
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathFillType
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.text.TextRecognition
import com.google.mlkit.vision.text.latin.TextRecognizerOptions
import ir.mmd.dodota.R
import ir.mmd.dodota.ui.glass.Glass
import ir.mmd.dodota.ui.glass.glassPageContainerColor
import ir.mmd.dodota.ui.glass.glassPageContentColor
import kotlinx.coroutines.delay
import java.util.concurrent.Executors
import java.util.concurrent.atomic.AtomicLong

private val ScanSuccessGreen = Color(0xFF22C55E)
private val ScanFrameWhite = Color(0xFFFFFFFF)
private val ScanScrimDark = Color(0x99000000)

@Composable
fun CardScanScreen(
    onScanComplete: (ScannedCard) -> Unit,
    onManualEntry: () -> Unit,
    onClose: () -> Unit
) {
    val context = LocalContext.current
    val activity = remember(context) { context.findActivity() }

    // Apply FLAG_SECURE only while scanner screen is active; restore previous state on exit
    DisposableEffect(activity) {
        val window = activity?.window
        val hadSecure = window != null &&
            (window.attributes.flags and WindowManager.LayoutParams.FLAG_SECURE) != 0
        window?.addFlags(WindowManager.LayoutParams.FLAG_SECURE)
        onDispose {
            if (!hadSecure) {
                window?.clearFlags(WindowManager.LayoutParams.FLAG_SECURE)
            }
        }
    }

    BackHandler { onClose() }

    var hasCameraPermission by remember {
        mutableStateOf(
            ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) ==
                PackageManager.PERMISSION_GRANTED
        )
    }
    var cameraUnavailable by remember { mutableStateOf(false) }

    val accumulator = remember { CardScanAccumulator() }
    var progress by remember { mutableStateOf(CardScanProgress()) }
    var scanningBackSide by remember { mutableStateOf(false) }
    var showFlipPrompt by remember { mutableStateOf(false) }
    var flipPromptDismissed by remember { mutableStateOf(false) }
    var elapsedSeconds by remember { mutableIntStateOf(0) }
    var isAnalyzingGallery by remember { mutableStateOf(false) }

    val permissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        hasCameraPermission = granted
    }

    // Request camera permission automatically when entering screen without permission
    LaunchedEffect(Unit) {
        if (!hasCameraPermission) {
            permissionLauncher.launch(Manifest.permission.CAMERA)
        }
    }

    // Track elapsed time for dynamic guidance hints
    LaunchedEffect(hasCameraPermission, cameraUnavailable, progress.isCardConfirmed, scanningBackSide) {
        if (!hasCameraPermission || cameraUnavailable) return@LaunchedEffect
        elapsedSeconds = 0
        while (!progress.isCardConfirmed || scanningBackSide) {
            delay(1000L)
            elapsedSeconds += 1
            if (elapsedSeconds >= 30) break
        }
    }

    // Wait ~1s after card number + expiry are confirmed, then ask whether to scan back side
    LaunchedEffect(progress.hasFrontComplete, flipPromptDismissed, scanningBackSide) {
        if (progress.hasFrontComplete && !flipPromptDismissed && !scanningBackSide) {
            delay(1000L)
            if (!progress.isCvv2Confirmed || !progress.isShebaConfirmed) {
                showFlipPrompt = true
            } else {
                onScanComplete(progress.confirmed)
            }
        }
    }

    // Auto-finish smoothly if all 4 key fields are confirmed while scanning back side
    LaunchedEffect(progress.isCardConfirmed, progress.isExpiryConfirmed, progress.isCvv2Confirmed, progress.isShebaConfirmed) {
        if (progress.isCardConfirmed && progress.isExpiryConfirmed && progress.isCvv2Confirmed && progress.isShebaConfirmed) {
            delay(650L)
            onScanComplete(progress.confirmed)
        }
    }

    val photoPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri: Uri? ->
        if (uri == null) return@rememberLauncherForActivityResult
        isAnalyzingGallery = true
        MlKitCardOcrMapper.recognizeFromUri(
            context = context,
            uri = uri,
            onResult = { parsed ->
                isAnalyzingGallery = false
                if (parsed.hasAnyField) {
                    val updated = accumulator.mergeSingleImage(parsed)
                    progress = updated
                    if (updated.hasFrontComplete) {
                        if (updated.isCvv2Confirmed && updated.isShebaConfirmed) {
                            onScanComplete(updated.confirmed)
                        } else {
                            showFlipPrompt = true
                        }
                    }
                } else {
                    Toast.makeText(
                        context,
                        context.getString(R.string.card_scan_gallery_empty_toast),
                        Toast.LENGTH_SHORT
                    ).show()
                }
            },
            onError = {
                isAnalyzingGallery = false
                Toast.makeText(
                    context,
                    context.getString(R.string.card_scan_gallery_error_toast),
                    Toast.LENGTH_SHORT
                ).show()
            }
        )
    }

    val openGallery: () -> Unit = {
        photoPickerLauncher.launch(
            PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
        )
    }

    val hintText = when {
        scanningBackSide -> stringResource(R.string.card_scan_hint_back)
        !progress.isCardConfirmed && elapsedSeconds >= 15 -> stringResource(R.string.card_scan_hint_timeout)
        !progress.isCardConfirmed && elapsedSeconds >= 9 -> stringResource(R.string.card_scan_hint_rotate)
        !progress.isCardConfirmed && elapsedSeconds >= 5 -> stringResource(R.string.card_scan_hint_light)
        else -> stringResource(R.string.card_scan_hint_steady)
    }

    if (!hasCameraPermission || cameraUnavailable) {
        ScannerFallbackView(
            isCameraUnavailable = cameraUnavailable,
            isAnalyzingGallery = isAnalyzingGallery,
            onRequestPermission = { permissionLauncher.launch(Manifest.permission.CAMERA) },
            onOpenSettings = {
                val intent = Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS).apply {
                    data = Uri.fromParts("package", context.packageName, null)
                }
                context.startActivity(intent)
            },
            onPickFromGallery = openGallery,
            onManualEntry = onManualEntry,
            onDone = if (progress.hasAnyConfirmed) ({ onScanComplete(progress.confirmed) }) else null,
            progress = progress,
            onClose = onClose
        )
        return
    }

    var cameraRef by remember { mutableStateOf<Camera?>(null) }
    var torchEnabled by remember { mutableStateOf(false) }
    val hasFlash = remember(cameraRef) { cameraRef?.cameraInfo?.hasFlashUnit() == true }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black)
    ) {
        CameraXCardPreview(
            modifier = Modifier.fillMaxSize(),
            onFrameParsed = { parsed, hasPartial ->
                val updated = accumulator.addFrame(parsed, hasPartial)
                progress = updated
            },
            onCameraReady = { cam -> cameraRef = cam },
            onCameraError = { cameraUnavailable = true }
        )

        // Card-shaped cutout overlay + corner brackets
        CardScanFrameOverlay(
            isHighlighted = progress.isCardConfirmed,
            modifier = Modifier.fillMaxSize()
        )

        // Top controls bar
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .statusBarsPadding()
                .padding(horizontal = 12.dp, vertical = 10.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Surface(
                shape = CircleShape,
                color = Color.Black.copy(alpha = 0.52f),
                border = BorderStroke(1.dp, Color.White.copy(alpha = 0.18f))
            ) {
                IconButton(
                    onClick = onClose,
                    modifier = Modifier.testTag("card_scan_close_button")
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.ArrowForward,
                        contentDescription = stringResource(R.string.common_cancel),
                        tint = Color.White
                    )
                }
            }

            Surface(
                shape = RoundedCornerShape(18.dp),
                color = Color.Black.copy(alpha = 0.52f),
                border = BorderStroke(1.dp, Color.White.copy(alpha = 0.18f))
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Icon(
                        imageVector = Icons.Default.Shield,
                        contentDescription = null,
                        tint = ScanSuccessGreen,
                        modifier = Modifier.size(16.dp)
                    )
                    Text(
                        text = stringResource(R.string.card_scan_title),
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold,
                        color = Color.White
                    )
                }
            }

            if (hasFlash) {
                Surface(
                    shape = CircleShape,
                    color = if (torchEnabled) ScanSuccessGreen.copy(alpha = 0.85f) else Color.Black.copy(alpha = 0.52f),
                    border = BorderStroke(1.dp, Color.White.copy(alpha = 0.18f))
                ) {
                    IconButton(
                        onClick = {
                            val next = !torchEnabled
                            torchEnabled = next
                            cameraRef?.cameraControl?.enableTorch(next)
                        },
                        modifier = Modifier.testTag("card_scan_torch_button")
                    ) {
                        Icon(
                            imageVector = if (torchEnabled) Icons.Default.FlashOn else Icons.Default.FlashOff,
                            contentDescription = stringResource(
                                if (torchEnabled) R.string.card_scan_torch_off_cd else R.string.card_scan_torch_on_cd
                            ),
                            tint = Color.White
                        )
                    }
                }
            } else {
                Spacer(modifier = Modifier.size(48.dp))
            }
        }

        // Bottom panel: live check chips, guidance hint, and action buttons
        Column(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
                .widthIn(max = 540.dp)
                .navigationBarsPadding()
                .padding(horizontal = 16.dp, vertical = 18.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            // Live confirmed field chips
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally)
            ) {
                ScanFieldChip(stringResource(R.string.card_scan_chip_number), progress.isCardConfirmed)
                ScanFieldChip(stringResource(R.string.card_scan_chip_expiry), progress.isExpiryConfirmed)
                ScanFieldChip(stringResource(R.string.card_scan_chip_cvv2), progress.isCvv2Confirmed)
                ScanFieldChip(stringResource(R.string.card_scan_chip_sheba), progress.isShebaConfirmed)
            }

            // Dynamic guidance hint
            Surface(
                shape = RoundedCornerShape(16.dp),
                color = Color.Black.copy(alpha = 0.62f),
                border = BorderStroke(1.dp, Color.White.copy(alpha = 0.14f))
            ) {
                Column(
                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Text(
                        text = hintText,
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = Color.White,
                        textAlign = TextAlign.Center
                    )
                    Text(
                        text = stringResource(R.string.card_scan_privacy_note),
                        style = MaterialTheme.typography.labelSmall,
                        color = Color.White.copy(alpha = 0.72f),
                        textAlign = TextAlign.Center
                    )
                }
            }

            // Action row
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = Color.White.copy(alpha = 0.16f),
                    border = BorderStroke(1.dp, Color.White.copy(alpha = 0.25f))
                ) {
                    IconButton(
                        onClick = openGallery,
                        enabled = !isAnalyzingGallery,
                        modifier = Modifier
                            .size(52.dp)
                            .testTag("card_scan_gallery_button")
                    ) {
                        if (isAnalyzingGallery) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(20.dp),
                                color = Color.White,
                                strokeWidth = 2.dp
                            )
                        } else {
                            Icon(
                                imageVector = Icons.Default.PhotoLibrary,
                                contentDescription = stringResource(R.string.card_scan_gallery_cd),
                                tint = Color.White
                            )
                        }
                    }
                }

                OutlinedButton(
                    onClick = onManualEntry,
                    shape = RoundedCornerShape(16.dp),
                    border = BorderStroke(1.dp, Color.White.copy(alpha = 0.45f)),
                    colors = ButtonDefaults.outlinedButtonColors(contentColor = Color.White),
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = 50.dp)
                        .testTag("card_scan_manual_button")
                ) {
                    Text(
                        text = stringResource(R.string.card_scan_manual_btn),
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.Bold
                    )
                }

                Button(
                    onClick = { onScanComplete(progress.confirmed) },
                    enabled = progress.hasAnyConfirmed,
                    shape = RoundedCornerShape(16.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = ScanSuccessGreen,
                        contentColor = Color.White,
                        disabledContainerColor = Color.White.copy(alpha = 0.18f),
                        disabledContentColor = Color.White.copy(alpha = 0.5f)
                    ),
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = 50.dp)
                        .testTag("card_scan_done_button")
                ) {
                    Icon(Icons.Default.Check, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = stringResource(R.string.card_scan_done_btn),
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.Bold
                    )
                }
            }
        }

        // Flip-to-back prompt after front side (card number + expiry) is confirmed
        AnimatedVisibility(
            visible = showFlipPrompt,
            enter = fadeIn(),
            exit = fadeOut(),
            modifier = Modifier
                .align(Alignment.Center)
                .padding(horizontal = 24.dp)
        ) {
            Surface(
                shape = RoundedCornerShape(24.dp),
                color = if (Glass.active) Color(0xE6141923) else MaterialTheme.colorScheme.surface.copy(alpha = 0.96f),
                tonalElevation = 8.dp,
                border = BorderStroke(1.dp, ScanSuccessGreen.copy(alpha = 0.55f)),
                modifier = Modifier.widthIn(max = 420.dp)
            ) {
                Column(
                    modifier = Modifier.padding(20.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Surface(
                        shape = CircleShape,
                        color = ScanSuccessGreen.copy(alpha = 0.16f),
                        modifier = Modifier.size(48.dp)
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(Icons.Default.Check, contentDescription = null, tint = ScanSuccessGreen)
                        }
                    }
                    Text(
                        text = stringResource(R.string.card_scan_flip_prompt_title),
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.ExtraBold,
                        color = if (Glass.active) Color.White else MaterialTheme.colorScheme.onSurface,
                        textAlign = TextAlign.Center
                    )
                    Text(
                        text = stringResource(R.string.card_scan_flip_prompt_desc),
                        style = MaterialTheme.typography.bodySmall,
                        color = if (Glass.active) Color.White.copy(alpha = 0.8f) else MaterialTheme.colorScheme.onSurfaceVariant,
                        textAlign = TextAlign.Center
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        OutlinedButton(
                            onClick = {
                                showFlipPrompt = false
                                flipPromptDismissed = true
                                scanningBackSide = true
                            },
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier
                                .weight(1f)
                                .heightIn(min = 48.dp)
                                .testTag("card_scan_flip_yes_button")
                        ) {
                            Text(stringResource(R.string.card_scan_flip_yes_btn), fontWeight = FontWeight.Bold)
                        }
                        Button(
                            onClick = {
                                showFlipPrompt = false
                                onScanComplete(progress.confirmed)
                            },
                            shape = RoundedCornerShape(14.dp),
                            colors = ButtonDefaults.buttonColors(containerColor = ScanSuccessGreen),
                            modifier = Modifier
                                .weight(1f)
                                .heightIn(min = 48.dp)
                                .testTag("card_scan_flip_done_button")
                        ) {
                            Text(stringResource(R.string.card_scan_done_btn), color = Color.White, fontWeight = FontWeight.Bold)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ScanFieldChip(label: String, confirmed: Boolean) {
    Surface(
        shape = RoundedCornerShape(12.dp),
        color = if (confirmed) ScanSuccessGreen.copy(alpha = 0.88f) else Color.Black.copy(alpha = 0.48f),
        border = BorderStroke(
            width = 1.dp,
            color = if (confirmed) ScanSuccessGreen else Color.White.copy(alpha = 0.25f)
        )
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            if (confirmed) {
                Icon(
                    imageVector = Icons.Default.Check,
                    contentDescription = null,
                    tint = Color.White,
                    modifier = Modifier.size(14.dp)
                )
            }
            Text(
                text = if (confirmed) "$label ✓" else label,
                style = MaterialTheme.typography.labelMedium,
                fontWeight = FontWeight.Bold,
                color = Color.White
            )
        }
    }
}

@Composable
private fun CardScanFrameOverlay(
    isHighlighted: Boolean,
    modifier: Modifier = Modifier
) {
    val bracketColor = if (isHighlighted) ScanSuccessGreen else ScanFrameWhite

    Canvas(modifier = modifier) {
        val frameWidth = (size.width * 0.88f).coerceAtMost(size.height * 1.15f)
        val frameHeight = frameWidth / 1.586f
        val left = (size.width - frameWidth) / 2f
        val top = (size.height - frameHeight) / 2f - size.height * 0.04f
        val cornerRadius = 22.dp.toPx()

        val scrimPath = Path().apply {
            fillType = PathFillType.EvenOdd
            addRect(Rect(Offset.Zero, size))
            addRoundRect(
                RoundRect(
                    rect = Rect(Offset(left, top), Size(frameWidth, frameHeight)),
                    cornerRadius = CornerRadius(cornerRadius, cornerRadius)
                )
            )
        }
        drawPath(path = scrimPath, color = ScanScrimDark)

        // Subtle outer border
        drawRoundRect(
            color = bracketColor.copy(alpha = if (isHighlighted) 0.85f else 0.35f),
            topLeft = Offset(left, top),
            size = Size(frameWidth, frameHeight),
            cornerRadius = CornerRadius(cornerRadius, cornerRadius),
            style = Stroke(width = if (isHighlighted) 3.dp.toPx() else 1.5.dp.toPx())
        )

        // Corner brackets for crisp alignment guidance
        val strokePx = 4.dp.toPx()
        val seg = 28.dp.toPx()
        val r = left + frameWidth
        val b = top + frameHeight

        // Top-left
        drawLine(bracketColor, Offset(left, top + seg), Offset(left, top + cornerRadius), strokePx, StrokeCap.Round)
        drawLine(bracketColor, Offset(left + cornerRadius, top), Offset(left + seg, top), strokePx, StrokeCap.Round)
        // Top-right
        drawLine(bracketColor, Offset(r, top + seg), Offset(r, top + cornerRadius), strokePx, StrokeCap.Round)
        drawLine(bracketColor, Offset(r - cornerRadius, top), Offset(r - seg, top), strokePx, StrokeCap.Round)
        // Bottom-left
        drawLine(bracketColor, Offset(left, b - seg), Offset(left, b - cornerRadius), strokePx, StrokeCap.Round)
        drawLine(bracketColor, Offset(left + cornerRadius, b), Offset(left + seg, b), strokePx, StrokeCap.Round)
        // Bottom-right
        drawLine(bracketColor, Offset(r, b - seg), Offset(r, b - cornerRadius), strokePx, StrokeCap.Round)
        drawLine(bracketColor, Offset(r - cornerRadius, b), Offset(r - seg, b), strokePx, StrokeCap.Round)
    }
}

@OptIn(ExperimentalGetImage::class)
@Composable
private fun CameraXCardPreview(
    modifier: Modifier = Modifier,
    onFrameParsed: (ScannedCard, Boolean) -> Unit,
    onCameraReady: (Camera) -> Unit,
    onCameraError: () -> Unit
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val previewView = remember {
        PreviewView(context).apply {
            scaleType = PreviewView.ScaleType.FILL_CENTER
            implementationMode = PreviewView.ImplementationMode.COMPATIBLE
        }
    }
    val latestOnParsed by rememberUpdatedState(onFrameParsed)
    val latestOnReady by rememberUpdatedState(onCameraReady)
    val latestOnError by rememberUpdatedState(onCameraError)

    DisposableEffect(lifecycleOwner) {
        val analysisExecutor = Executors.newSingleThreadExecutor()
        val recognizer = TextRecognition.getClient(TextRecognizerOptions.DEFAULT_OPTIONS)
        val lastAnalyzedMillis = AtomicLong(0L)
        var cameraProvider: ProcessCameraProvider? = null
        var disposed = false

        val providerFuture = ProcessCameraProvider.getInstance(context)
        providerFuture.addListener({
            if (disposed) return@addListener
            try {
                val provider = providerFuture.get()
                cameraProvider = provider

                val preview = Preview.Builder().build().also {
                    it.setSurfaceProvider(previewView.surfaceProvider)
                }

                val analysis = ImageAnalysis.Builder()
                    .setBackpressureStrategy(ImageAnalysis.STRATEGY_KEEP_ONLY_LATEST)
                    .build()

                analysis.setAnalyzer(analysisExecutor) { imageProxy ->
                    val now = System.currentTimeMillis()
                    if (disposed || now - lastAnalyzedMillis.get() < 160L) {
                        imageProxy.close()
                        return@setAnalyzer
                    }
                    val mediaImage = imageProxy.image
                    if (mediaImage == null) {
                        imageProxy.close()
                        return@setAnalyzer
                    }
                    lastAnalyzedMillis.set(now)

                    val rotation = imageProxy.imageInfo.rotationDegrees
                    val inputImage = InputImage.fromMediaImage(mediaImage, rotation)
                    val uprightWidth = if (rotation == 90 || rotation == 270) imageProxy.height else imageProxy.width
                    val uprightHeight = if (rotation == 90 || rotation == 270) imageProxy.width else imageProxy.height
                    val roi = MlKitCardOcrMapper.computeCardRoi(uprightWidth, uprightHeight)

                    recognizer.process(inputImage)
                        .addOnSuccessListener { visionText ->
                            if (disposed) return@addOnSuccessListener
                            val blocks = MlKitCardOcrMapper.toOcrBlocks(visionText, roi)
                            val parsed = CardTextParser.parse(
                                blocks = blocks,
                                knownBinPrefixes = MlKitCardOcrMapper.knownBinPrefixes,
                                rotationDegrees = rotation
                            )
                            val hasPartial = !parsed.hasCardNumber && CardTextParser.containsPartialCardDigits(blocks)
                            latestOnParsed(parsed, hasPartial)
                        }
                        .addOnCompleteListener {
                            imageProxy.close()
                        }
                }

                val selector = when {
                    provider.hasCamera(CameraSelector.DEFAULT_BACK_CAMERA) -> CameraSelector.DEFAULT_BACK_CAMERA
                    provider.hasCamera(CameraSelector.DEFAULT_FRONT_CAMERA) -> CameraSelector.DEFAULT_FRONT_CAMERA
                    else -> null
                }
                if (selector == null) {
                    latestOnError()
                    return@addListener
                }

                provider.unbindAll()
                val camera = provider.bindToLifecycle(lifecycleOwner, selector, preview, analysis)
                latestOnReady(camera)
            } catch (_: Throwable) {
                if (!disposed) {
                    latestOnError()
                }
            }
        }, ContextCompat.getMainExecutor(context))

        onDispose {
            disposed = true
            try {
                cameraProvider?.unbindAll()
            } catch (_: Throwable) {
                // Safe cleanup
            }
            try {
                recognizer.close()
            } catch (_: Throwable) {
                // Safe cleanup
            }
            analysisExecutor.shutdown()
        }
    }

    AndroidView(
        factory = { previewView },
        modifier = modifier
    )
}

@Composable
private fun ScannerFallbackView(
    isCameraUnavailable: Boolean,
    isAnalyzingGallery: Boolean,
    onRequestPermission: () -> Unit,
    onOpenSettings: () -> Unit,
    onPickFromGallery: () -> Unit,
    onManualEntry: () -> Unit,
    onDone: (() -> Unit)?,
    progress: CardScanProgress,
    onClose: () -> Unit
) {
    Scaffold(
        containerColor = glassPageContainerColor(),
        contentColor = glassPageContentColor(),
        topBar = {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .statusBarsPadding()
                    .padding(horizontal = 8.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButton(onClick = onClose) {
                    Icon(
                        imageVector = Icons.Default.Close,
                        contentDescription = stringResource(R.string.common_cancel)
                    )
                }
                Spacer(modifier = Modifier.width(4.dp))
                Text(
                    text = stringResource(R.string.card_scan_title),
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold
                )
            }
        }
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .padding(24.dp)
                .widthIn(max = 460.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center
        ) {
            Surface(
                shape = CircleShape,
                color = MaterialTheme.colorScheme.primary.copy(alpha = 0.14f),
                modifier = Modifier.size(72.dp)
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        imageVector = Icons.Default.NoPhotography,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(36.dp)
                    )
                }
            }
            Spacer(modifier = Modifier.height(18.dp))
            Text(
                text = stringResource(
                    if (isCameraUnavailable) R.string.card_scan_no_camera_title
                    else R.string.card_scan_permission_title
                ),
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.ExtraBold,
                textAlign = TextAlign.Center
            )
            Spacer(modifier = Modifier.height(8.dp))
            Text(
                text = stringResource(
                    if (isCameraUnavailable) R.string.card_scan_no_camera_desc
                    else R.string.card_scan_permission_desc
                ),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center
            )
            if (progress.hasAnyConfirmed) {
                Spacer(modifier = Modifier.height(16.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    if (progress.isCardConfirmed) ScanFieldChip(stringResource(R.string.card_scan_chip_number), true)
                    if (progress.isExpiryConfirmed) ScanFieldChip(stringResource(R.string.card_scan_chip_expiry), true)
                    if (progress.isCvv2Confirmed) ScanFieldChip(stringResource(R.string.card_scan_chip_cvv2), true)
                    if (progress.isShebaConfirmed) ScanFieldChip(stringResource(R.string.card_scan_chip_sheba), true)
                }
            }
            Spacer(modifier = Modifier.height(24.dp))
            if (!isCameraUnavailable) {
                Button(
                    onClick = onRequestPermission,
                    shape = RoundedCornerShape(16.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 50.dp)
                ) {
                    Text(stringResource(R.string.card_scan_permission_allow_btn), fontWeight = FontWeight.Bold)
                }
                Spacer(modifier = Modifier.height(10.dp))
                OutlinedButton(
                    onClick = onOpenSettings,
                    shape = RoundedCornerShape(16.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp)
                ) {
                    Text(stringResource(R.string.card_scan_permission_settings_btn), fontWeight = FontWeight.Bold)
                }
                Spacer(modifier = Modifier.height(10.dp))
            }
            Button(
                onClick = onPickFromGallery,
                enabled = !isAnalyzingGallery,
                shape = RoundedCornerShape(16.dp),
                colors = if (isCameraUnavailable) ButtonDefaults.buttonColors() else ButtonDefaults.filledTonalButtonColors(),
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 48.dp)
                    .testTag("card_scan_fallback_gallery_button")
            ) {
                Icon(Icons.Default.PhotoLibrary, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(modifier = Modifier.width(8.dp))
                Text(stringResource(R.string.card_scan_gallery_btn), fontWeight = FontWeight.Bold)
            }
            if (onDone != null) {
                Spacer(modifier = Modifier.height(10.dp))
                Button(
                    onClick = onDone,
                    shape = RoundedCornerShape(16.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = ScanSuccessGreen),
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp)
                ) {
                    Text(stringResource(R.string.card_scan_done_btn), color = Color.White, fontWeight = FontWeight.Bold)
                }
            }
            Spacer(modifier = Modifier.height(10.dp))
            TextButton(
                onClick = onManualEntry,
                modifier = Modifier.heightIn(min = 48.dp)
            ) {
                Text(stringResource(R.string.card_scan_manual_btn), fontWeight = FontWeight.Bold)
            }
        }
    }
}

private tailrec fun Context.findActivity(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.findActivity()
    else -> null
}
