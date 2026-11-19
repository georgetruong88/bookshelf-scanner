package com.bookshelfscanner.ui.camera

import android.Manifest
import android.content.Context
import android.graphics.Bitmap
import android.graphics.Matrix
import android.util.Log
import androidx.camera.core.*
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.view.PreviewView
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CameraAlt
import androidx.compose.material.icons.filled.LibraryBooks
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLifecycleOwner
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import com.bookshelfscanner.ui.ScanViewModel
import com.google.accompanist.permissions.ExperimentalPermissionsApi
import com.google.accompanist.permissions.isGranted
import com.google.accompanist.permissions.rememberPermissionState
import java.util.concurrent.Executors

// Shared between the on-screen guide overlay and the actual capture crop, so
// what the user frames in the box is exactly what gets processed.
private const val GUIDE_WIDTH_FRACTION = 0.92f
private const val GUIDE_HEIGHT_FRACTION = 0.35f

@OptIn(ExperimentalPermissionsApi::class, ExperimentalMaterial3Api::class)
@Composable
fun CameraScreen(
    viewModel: ScanViewModel,
    onCaptured: () -> Unit,
    onOpenLibrary: () -> Unit
) {
    val cameraPermission = rememberPermissionState(Manifest.permission.CAMERA)
    val captureAction = remember { mutableStateOf<(() -> Unit)?>(null) }
    var isCapturing by remember { mutableStateOf(false) }

    LaunchedEffect(Unit) {
        if (!cameraPermission.status.isGranted) cameraPermission.launchPermissionRequest()
    }

    Box(modifier = Modifier.fillMaxSize().background(Color.Black)) {
        if (cameraPermission.status.isGranted) {
            CameraPreview(
                modifier = Modifier.fillMaxSize(),
                onCaptureReady = { action -> captureAction.value = action },
                onCapture = { bitmap ->
                    isCapturing = false
                    viewModel.onPhotoCaptured(bitmap)
                    onCaptured()
                }
            )
        } else {
            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text("Camera permission required", color = Color.White)
                    Spacer(Modifier.height(12.dp))
                    Button(onClick = { cameraPermission.launchPermissionRequest() }) {
                        Text("Grant Permission")
                    }
                }
            }
        }

        ShelfFrameOverlay(modifier = Modifier.fillMaxSize())

        TopAppBar(
            title = { Text("Scan a shelf", color = Color.White, fontWeight = FontWeight.SemiBold) },
            actions = {
                IconButton(onClick = onOpenLibrary) {
                    Icon(Icons.Default.LibraryBooks, contentDescription = "My Library", tint = Color.White)
                }
            },
            colors = TopAppBarDefaults.topAppBarColors(containerColor = Color.Transparent)
        )

        Column(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
                .background(Color.Black.copy(alpha = 0.55f))
                .padding(vertical = 16.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Text(
                "Fill the frame with one shelf row, spines upright",
                color = Color.White.copy(alpha = 0.8f),
                fontSize = 13.sp
            )
            Box(
                modifier = Modifier
                    .size(72.dp)
                    .clip(CircleShape)
                    .background(Color.White)
                    .border(3.dp, Color.Gray, CircleShape)
                    .clickable(enabled = !isCapturing && captureAction.value != null) {
                        isCapturing = true
                        captureAction.value?.invoke()
                    },
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    Icons.Default.CameraAlt,
                    contentDescription = "Take photo",
                    tint = Color.DarkGray,
                    modifier = Modifier.size(32.dp)
                )
            }
        }
    }
}

@Composable
private fun CameraPreview(
    modifier: Modifier,
    onCaptureReady: ((() -> Unit)) -> Unit,
    onCapture: (Bitmap) -> Unit
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val executor = remember { Executors.newSingleThreadExecutor() }
    val mainExecutor = remember { ContextCompat.getMainExecutor(context) }
    var imageCapture: ImageCapture? by remember { mutableStateOf(null) }

    LaunchedEffect(imageCapture) {
        imageCapture?.let { capture ->
            onCaptureReady {
                capture.takePicture(executor, object : ImageCapture.OnImageCapturedCallback() {
                    override fun onCaptureSuccess(image: ImageProxy) {
                        val raw = image.toBitmap()
                        val degrees = image.imageInfo.rotationDegrees
                        image.close()
                        val bitmap = if (degrees != 0) {
                            val m = Matrix().apply { postRotate(degrees.toFloat()) }
                            Bitmap.createBitmap(raw, 0, 0, raw.width, raw.height, m, true)
                        } else raw
                        // Only process what the user framed in the guide box, so a shot of a
                        // tall multi-shelf bookcase doesn't get treated as a single shelf row.
                        val cropped = cropToGuideBox(bitmap)
                        // Callback runs on the capture executor's background thread;
                        // onCapture triggers Compose navigation, which requires main thread.
                        mainExecutor.execute { onCapture(cropped) }
                    }

                    override fun onError(ex: ImageCaptureException) {
                        Log.e("CameraPreview", "Capture failed", ex)
                    }
                })
            }
        }
    }

    AndroidView(
        modifier = modifier,
        factory = { ctx ->
            val previewView = PreviewView(ctx)
            bindCamera(ctx, lifecycleOwner, previewView) { capture -> imageCapture = capture }
            previewView
        }
    )
}

private fun bindCamera(
    context: Context,
    lifecycleOwner: androidx.lifecycle.LifecycleOwner,
    previewView: PreviewView,
    onCapture: (ImageCapture) -> Unit
) {
    val mainExecutor = ContextCompat.getMainExecutor(context)
    val future = ProcessCameraProvider.getInstance(context)
    future.addListener({
        val provider = future.get()

        val preview = Preview.Builder().build().also {
            it.setSurfaceProvider(previewView.surfaceProvider)
        }

        // MAXIMIZE_QUALITY: waits for AE to settle before capturing, avoiding dark shots.
        val capture = ImageCapture.Builder()
            .setCaptureMode(ImageCapture.CAPTURE_MODE_MAXIMIZE_QUALITY)
            .build()

        try {
            provider.unbindAll()
            val camera = provider.bindToLifecycle(
                lifecycleOwner,
                CameraSelector.DEFAULT_BACK_CAMERA,
                preview,
                capture
            )

            previewView.post {
                if (previewView.width > 0 && previewView.height > 0) {
                    val point = previewView.meteringPointFactory
                        .createPoint(previewView.width / 2f, previewView.height / 2f)
                    val action = FocusMeteringAction.Builder(
                        point,
                        FocusMeteringAction.FLAG_AF or FocusMeteringAction.FLAG_AE or FocusMeteringAction.FLAG_AWB
                    ).build()
                    camera.cameraControl.startFocusAndMetering(action)
                }
            }

            onCapture(capture)
        } catch (e: Exception) {
            Log.e("CameraPreview", "Use case binding failed", e)
        }
    }, mainExecutor)
}

@Composable
private fun ShelfFrameOverlay(modifier: Modifier) {
    Box(modifier = modifier, contentAlignment = Alignment.Center) {
        Box(
            modifier = Modifier
                .fillMaxWidth(GUIDE_WIDTH_FRACTION)
                .fillMaxHeight(GUIDE_HEIGHT_FRACTION)
                .border(2.dp, Color.White.copy(alpha = 0.6f), RoundedCornerShape(8.dp))
        )
    }
}

private fun cropToGuideBox(bitmap: Bitmap): Bitmap {
    val cropWidth = (bitmap.width * GUIDE_WIDTH_FRACTION).toInt().coerceIn(1, bitmap.width)
    val cropHeight = (bitmap.height * GUIDE_HEIGHT_FRACTION).toInt().coerceIn(1, bitmap.height)
    val left = (bitmap.width - cropWidth) / 2
    val top = (bitmap.height - cropHeight) / 2
    return Bitmap.createBitmap(bitmap, left, top, cropWidth, cropHeight)
}
