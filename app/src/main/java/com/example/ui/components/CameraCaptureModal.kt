package com.example.ui.components

import android.Manifest
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.hardware.display.DisplayManager
import android.util.Log
import android.view.Display
import android.view.Surface
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.camera.core.CameraSelector
import androidx.camera.core.ImageCapture
import androidx.camera.core.ImageCaptureException
import androidx.camera.core.Preview
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.view.PreviewView
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CameraAlt
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.example.audio.SoundEngine
import com.example.core.ImageUtils
import com.example.i18n.AppStrings
import com.example.ui.theme.ChampagneGold
import com.example.ui.theme.IvoryWhite
import com.example.ui.theme.LocalNabraawyColors
import com.example.ui.theme.ObsidianPure
import java.io.File

private const val TAG = "CameraCaptureModal"

@Composable
fun CameraCaptureModal(
    strings: AppStrings,
    soundEngine: SoundEngine,
    onCaptured: (Bitmap) -> Unit,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val palette = LocalNabraawyColors.current

    var hasPermission by remember {
        mutableStateOf(
            ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.CAMERA
            ) == PackageManager.PERMISSION_GRANTED
        )
    }
    var isCapturing by remember { mutableStateOf(false) }
    var cameraError by remember { mutableStateOf<String?>(null) }

    val permissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        hasPermission = granted
    }

    LaunchedEffect(Unit) {
        if (!hasPermission) {
            permissionLauncher.launch(Manifest.permission.CAMERA)
        }
    }

    val displayRotation = remember(context) {
        val dm = context.getSystemService(DisplayManager::class.java)
        dm?.getDisplay(Display.DEFAULT_DISPLAY)?.rotation ?: Surface.ROTATION_0
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(
            usePlatformDefaultWidth = false,
            decorFitsSystemWindows = false
        )
    ) {
        BackHandler { onDismiss() }

        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(ObsidianPure)
                .statusBarsPadding()
                .navigationBarsPadding()
        ) {
            if (!hasPermission) {
                Column(
                    modifier = Modifier
                        .align(Alignment.Center)
                        .padding(24.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    LuxurySectionCard(
                        title = strings.cameraPermissionTitle,
                        icon = Icons.Filled.CameraAlt
                    ) {
                        Text(
                            text = strings.cameraPermissionBody,
                            style = MaterialTheme.typography.bodyLarge,
                            color = palette.secondaryText
                        )
                        Spacer(modifier = Modifier.height(18.dp))
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            LuxuryGoldButton(
                                text = strings.cancelBtn,
                                onClick = onDismiss,
                                soundEngine = soundEngine,
                                isPrimary = false,
                                modifier = Modifier.weight(1f)
                            )
                            LuxuryGoldButton(
                                text = strings.grantPermissionBtn,
                                onClick = { permissionLauncher.launch(Manifest.permission.CAMERA) },
                                soundEngine = soundEngine,
                                isPrimary = true,
                                modifier = Modifier.weight(1f)
                            )
                        }
                    }
                }
            } else {
                val imageCapture = remember(displayRotation) {
                    ImageCapture.Builder()
                        .setCaptureMode(ImageCapture.CAPTURE_MODE_MINIMIZE_LATENCY)
                        .setTargetRotation(displayRotation)
                        .build()
                }
                val previewView = remember {
                    PreviewView(context).apply {
                        implementationMode = PreviewView.ImplementationMode.COMPATIBLE
                        // FIT_CENTER guarantees the EXACT full frame seen in the viewfinder is captured (zero hidden edges/cropping!)
                        scaleType = PreviewView.ScaleType.FIT_CENTER
                    }
                }

                DisposableEffect(lifecycleOwner) {
                    val cameraProviderFuture = ProcessCameraProvider.getInstance(context)
                    val executor = ContextCompat.getMainExecutor(context)
                    cameraProviderFuture.addListener({
                        try {
                            val cameraProvider = cameraProviderFuture.get()
                            val preview = Preview.Builder()
                                .setTargetRotation(displayRotation)
                                .build()
                                .also {
                                    it.surfaceProvider = previewView.surfaceProvider
                                }
                            cameraProvider.unbindAll()
                            cameraProvider.bindToLifecycle(
                                lifecycleOwner,
                                CameraSelector.DEFAULT_BACK_CAMERA,
                                preview,
                                imageCapture
                            )
                        } catch (e: Exception) {
                            Log.e(TAG, "Camera bind failed", e)
                            cameraError = e.localizedMessage
                        }
                    }, executor)

                    onDispose {
                        try {
                            cameraProviderFuture.get().unbindAll()
                        } catch (_: Exception) {
                        }
                    }
                }

                // Clean top-to-bottom column: Top Bar -> Full uncropped Viewfinder near top -> Raised Shutter Button
                Column(
                    modifier = Modifier.fillMaxSize(),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    // 1. Compact Top Bar
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 14.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            text = strings.cameraFrameHint,
                            style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold),
                            color = ChampagneGold,
                            maxLines = 1,
                            modifier = Modifier.weight(1f)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        IconButton(
                            onClick = {
                                soundEngine.playClick()
                                onDismiss()
                            },
                            modifier = Modifier
                                .size(48.dp)
                                .clip(CircleShape)
                                .background(Color(0xFF1B1914))
                                .border(1.dp, ChampagneGold.copy(alpha = 0.6f), CircleShape)
                                .testTag("camera_close_button")
                        ) {
                            Icon(
                                imageVector = Icons.Filled.Close,
                                contentDescription = strings.cancelBtn,
                                tint = IvoryWhite
                            )
                        }
                    }

                    // 2. Full Uncropped Viewfinder positioned right at the top
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .weight(1f)
                            .padding(horizontal = 12.dp)
                            .clip(RoundedCornerShape(22.dp))
                            .background(Color.Black)
                            .border(1.8.dp, ChampagneGold.copy(alpha = 0.78f), RoundedCornerShape(22.dp)),
                        contentAlignment = Alignment.Center
                    ) {
                        AndroidView(
                            factory = { previewView },
                            modifier = Modifier.fillMaxSize()
                        )

                        if (!cameraError.isNullOrBlank()) {
                            Text(
                                text = cameraError.orEmpty(),
                                color = IvoryWhite,
                                style = MaterialTheme.typography.bodyMedium,
                                textAlign = TextAlign.Center,
                                modifier = Modifier
                                    .align(Alignment.Center)
                                    .padding(20.dp)
                                    .background(ObsidianPure.copy(alpha = 0.88f), RoundedCornerShape(12.dp))
                                    .padding(14.dp)
                            )
                        }
                    }

                    // 3. Raised Shutter Area sitting comfortably higher up above the bottom bar
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(top = 18.dp, bottom = 52.dp, start = 24.dp, end = 24.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        LuxuryPressableBox(
                            onClick = {
                                if (isCapturing) return@LuxuryPressableBox
                                isCapturing = true
                                cameraError = null
                                val tempFile = File(context.cacheDir, "nabraawy_cam_${System.currentTimeMillis()}.jpg")
                                val outputOptions = ImageCapture.OutputFileOptions.Builder(tempFile).build()
                                val executor = ContextCompat.getMainExecutor(context)
                                imageCapture.takePicture(
                                    outputOptions,
                                    executor,
                                    object : ImageCapture.OnImageSavedCallback {
                                        override fun onImageSaved(outputFileResults: ImageCapture.OutputFileResults) {
                                            try {
                                                val bmp = ImageUtils.decodeFileToSafeBitmap(tempFile)
                                                if (bmp != null) {
                                                    onCaptured(bmp)
                                                } else {
                                                    cameraError = strings.friendlyErrorGeneric
                                                    isCapturing = false
                                                }
                                            } catch (e: Exception) {
                                                Log.e(TAG, "Captured file decode failed", e)
                                                cameraError = strings.friendlyErrorGeneric
                                                isCapturing = false
                                            } finally {
                                                tempFile.delete()
                                            }
                                        }

                                        override fun onError(exception: ImageCaptureException) {
                                            Log.e(TAG, "Capture error", exception)
                                            tempFile.delete()
                                            cameraError = strings.friendlyErrorGeneric
                                            isCapturing = false
                                        }
                                    }
                                )
                            },
                            soundEngine = soundEngine,
                            enabled = !isCapturing,
                            shape = CircleShape,
                            modifier = Modifier
                                .size(76.dp)
                                .background(ChampagneGold, CircleShape)
                                .border(3.dp, IvoryWhite, CircleShape)
                                .testTag("camera_capture_button")
                        ) {
                            Icon(
                                imageVector = Icons.Filled.CameraAlt,
                                contentDescription = strings.capturePhotoBtn,
                                tint = ObsidianPure,
                                modifier = Modifier
                                    .align(Alignment.Center)
                                    .size(34.dp)
                            )
                        }
                        Spacer(modifier = Modifier.height(8.dp))
                        Text(
                            text = strings.capturePhotoBtn,
                            style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                            color = IvoryWhite
                        )
                    }
                }
            }
        }
    }
}
