package com.aring.movil.camera

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.net.Uri
import java.io.FileOutputStream
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.camera.core.CameraSelector
import androidx.camera.core.Camera
import androidx.camera.core.ImageCapture
import androidx.camera.core.ImageCaptureException
import androidx.camera.core.Preview
import androidx.camera.core.ZoomState
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.view.PreviewView
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.FlashOff
import androidx.compose.material.icons.filled.FlashOn
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.Observer
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import com.aring.movil.ui.panel.common.PrimaryButton
import com.aring.movil.ui.theme.RojoError
import com.aring.movil.ui.theme.AzulAccion

private fun hasCameraPermission(context: Context): Boolean =
    ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) ==
        PackageManager.PERMISSION_GRANTED

@Composable
fun CameraScreen(onDone: () -> Unit) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val request = PhotoBus.request.value

    var granted by remember { mutableStateOf(hasCameraPermission(context)) }
    val permissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted = it }

    var captureError by remember { mutableStateOf<String?>(null) }
    var flashOn by remember { mutableStateOf(false) }
    var capturing by remember { mutableStateOf(false) }
    var zoomRatio by remember { mutableStateOf(1f) }
    var minimumZoom by remember { mutableStateOf(1f) }
    var maximumZoom by remember { mutableStateOf(1f) }
    val coroutineScope = rememberCoroutineScope()

    val galleryLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.GetContent()
    ) { uri: Uri? ->
        if (uri != null) {
            capturing = true
            captureError = null
            coroutineScope.launch {
                val importedFile = withContext(Dispatchers.IO) {
                    runCatching {
                        val file = PhotoStorage.newPhotoFile(context)
                        try {
                            val input = context.contentResolver.openInputStream(uri)
                                ?: error("No se pudo leer la imagen seleccionada")
                            input.use { source ->
                                FileOutputStream(file).use { destination -> source.copyTo(destination) }
                            }
                            file
                        } catch (error: Exception) {
                            file.delete()
                            throw error
                        }
                    }.getOrNull()
                }
                capturing = false
                if (importedFile != null) {
                    PhotoBus.deliverResult(importedFile.absolutePath)
                    onDone()
                } else {
                    captureError = "No se pudo cargar la fotografía seleccionada"
                }
            }
        }
    }

    val previewView = remember { PreviewView(context) }
    val imageCaptureRef = remember { arrayOfNulls<ImageCapture>(1) }
    val cameraRef = remember { arrayOfNulls<Camera>(1) }
    val cameraProviderFuture = remember { ProcessCameraProvider.getInstance(context) }

    fun cambiarZoom(valor: Float) {
        val camera = cameraRef[0] ?: return
        val zoom = camera.cameraInfo.zoomState.value
        val minimo = zoom?.minZoomRatio ?: minimumZoom
        val maximo = zoom?.maxZoomRatio ?: maximumZoom
        val limitado = valor.coerceIn(minimo, maximo)
        zoomRatio = limitado
        camera.cameraControl.setZoomRatio(limitado)
    }

    DisposableEffect(lifecycleOwner, granted) {
        var zoomObserver: Observer<ZoomState>? = null
        if (granted) {
            val listener = Runnable {
                runCatching {
                    val provider = cameraProviderFuture.get()
                    val preview = Preview.Builder().build().also {
                        it.setSurfaceProvider(previewView.surfaceProvider)
                    }
                    val imageCapture = ImageCapture.Builder()
                        .setCaptureMode(ImageCapture.CAPTURE_MODE_MINIMIZE_LATENCY)
                        .build()
                    imageCaptureRef[0] = imageCapture
                    provider.unbindAll()
                    val camera = provider.bindToLifecycle(
                        lifecycleOwner,
                        CameraSelector.DEFAULT_BACK_CAMERA,
                        preview,
                        imageCapture
                    )
                    cameraRef[0] = camera
                    zoomObserver = Observer { state ->
                        minimumZoom = state.minZoomRatio
                        maximumZoom = state.maxZoomRatio
                        zoomRatio = state.zoomRatio
                    }
                    camera.cameraInfo.zoomState.observe(lifecycleOwner, zoomObserver!!)
                }.onFailure {
                    captureError = "No se pudo iniciar la cámara"
                }
            }
            cameraProviderFuture.addListener(listener, ContextCompat.getMainExecutor(context))
        }
        onDispose {
            zoomObserver?.let { cameraRef[0]?.cameraInfo?.zoomState?.removeObserver(it) }
            cameraRef[0] = null
            imageCaptureRef[0] = null
            runCatching { cameraProviderFuture.get().unbindAll() }
        }
    }

    fun takePicture() {
        if (capturing) return
        val imageCapture = imageCaptureRef[0] ?: return
        capturing = true
        captureError = null
        imageCapture.flashMode = if (flashOn) ImageCapture.FLASH_MODE_ON else ImageCapture.FLASH_MODE_OFF
        val file = PhotoStorage.newPhotoFile(context)
        val output = ImageCapture.OutputFileOptions.Builder(file).build()
        imageCapture.takePicture(
            output,
            ContextCompat.getMainExecutor(context),
            object : ImageCapture.OnImageSavedCallback {
                override fun onImageSaved(outputFileResults: ImageCapture.OutputFileResults) {
                    capturing = false
                    PhotoBus.deliverResult(file.absolutePath)
                    onDone()
                }

                override fun onError(exception: ImageCaptureException) {
                    capturing = false
                    captureError = "Error al capturar la fotografía"
                }
            }
        )
    }

    BackHandler(onBack = onDone)

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black)
    ) {
        AndroidView(
            factory = { previewView },
            modifier = Modifier
                .fillMaxSize()
                .pointerInput(cameraProviderFuture) {
                    detectTransformGestures { _, _, factor, _ ->
                        if (factor != 1f) {
                            val actual = cameraRef[0]?.cameraInfo?.zoomState?.value?.zoomRatio ?: zoomRatio
                            cambiarZoom(actual * factor)
                        }
                    }
                }
        )

        if (request != null) {
            Surface(
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .statusBarsPadding()
                    .padding(top = 12.dp),
                color = Color.Black.copy(alpha = 0.45f),
                shape = RoundedCornerShape(20.dp)
            ) {
                Text(
                    text = "Fotografía: ${request.label}",
                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp),
                    color = Color.White,
                    fontSize = 13.sp
                )
            }
        }

        IconButton(
            onClick = onDone,
            modifier = Modifier
                .align(Alignment.TopEnd)
                .statusBarsPadding()
                .padding(8.dp)
        ) {
            Icon(
                imageVector = Icons.Rounded.Close,
                contentDescription = "Cancelar",
                tint = Color.White
            )
        }

        if (captureError != null) {
            Surface(
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .statusBarsPadding()
                    .padding(top = 64.dp),
                color = RojoError.copy(alpha = 0.85f),
                shape = RoundedCornerShape(12.dp)
            ) {
                Text(
                    text = captureError ?: "",
                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp),
                    color = Color.White,
                    fontSize = 13.sp
                )
            }
        }

        when {
            !granted -> {
                Column(
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .fillMaxWidth()
                        .navigationBarsPadding()
                        .padding(24.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Text(
                        "Permiso de cámara requerido para continuar",
                        color = Color.White,
                        fontSize = 15.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                    Spacer(Modifier.size(16.dp))
                    PrimaryButton("Solicitar permiso", containerColor = AzulAccion) {
                        permissionLauncher.launch(Manifest.permission.CAMERA)
                    }
                    Spacer(Modifier.size(8.dp))
                    TextButton(onClick = { galleryLauncher.launch("image/*") }) {
                        Text("Elegir de galería", color = Color(0xFF90CAF9))
                    }
                    Spacer(Modifier.size(8.dp))
                    TextButton(onClick = onDone) {
                        Text("Cancelar", color = RojoError)
                    }
                }
            }

            else -> {
                Column(
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .fillMaxWidth()
                        .navigationBarsPadding()
                        .padding(horizontal = 18.dp, vertical = 12.dp)
                        .clip(RoundedCornerShape(18.dp))
                        .background(Color.Black.copy(alpha = 0.52f))
                        .padding(horizontal = 14.dp, vertical = 10.dp)
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text("Zoom", color = Color.White, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                        Spacer(Modifier.weight(1f))
                        Text(
                            String.format(java.util.Locale.ROOT, "%.1f×", zoomRatio),
                            color = Color.White,
                            fontSize = 14.sp,
                            fontWeight = FontWeight.Bold
                        )
                    }
                    if (maximumZoom > minimumZoom) {
                        Slider(
                            value = zoomRatio.coerceIn(minimumZoom, maximumZoom),
                            onValueChange = ::cambiarZoom,
                            valueRange = minimumZoom..maximumZoom,
                            enabled = !capturing,
                            colors = SliderDefaults.colors(
                                thumbColor = AzulAccion,
                                activeTrackColor = AzulAccion,
                                inactiveTrackColor = Color.White.copy(alpha = 0.48f)
                            )
                        )
                    } else {
                        Text("El dispositivo no ofrece zoom adicional", color = Color.White.copy(alpha = 0.78f), fontSize = 11.sp)
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        TextButton(
                            onClick = { galleryLauncher.launch("image/*") },
                            enabled = !capturing
                        ) {
                            Text("Galería", color = Color(0xFF90CAF9))
                        }
                        Box(
                            modifier = Modifier
                                .size(66.dp)
                                .clip(CircleShape)
                                .background(Color.White)
                                .border(4.dp, AzulAccion, CircleShape)
                                .clickable(enabled = !capturing) { takePicture() },
                            contentAlignment = Alignment.Center
                        ) {
                            if (capturing) {
                                androidx.compose.material3.CircularProgressIndicator(
                                    modifier = Modifier.size(32.dp),
                                    color = AzulAccion,
                                    strokeWidth = 3.dp
                                )
                            } else {
                                Box(
                                    modifier = Modifier
                                        .size(52.dp)
                                        .clip(CircleShape)
                                        .background(Color(0xFF90CAF9))
                                )
                            }
                        }
                        IconButton(
                            onClick = { flashOn = !flashOn },
                            modifier = Modifier.size(48.dp)
                        ) {
                            Icon(
                                imageVector = if (flashOn) Icons.Filled.FlashOn else Icons.Filled.FlashOff,
                                contentDescription = if (flashOn) "Apagar flash" else "Encender flash",
                                tint = if (flashOn) Color(0xFFFFD54F) else Color.White
                            )
                        }
                    }
                }
            }
        }
    }
}
