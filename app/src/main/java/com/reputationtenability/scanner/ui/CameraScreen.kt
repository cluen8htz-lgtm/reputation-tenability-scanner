package com.reputationtenability.scanner.ui

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.net.Uri
import android.os.SystemClock
import android.provider.Settings
import android.util.Size
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.camera.core.Camera
import androidx.camera.core.CameraSelector
import androidx.camera.core.ImageAnalysis
import androidx.camera.core.ImageCapture
import androidx.camera.core.ImageCaptureException
import androidx.camera.core.ImageProxy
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
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.reputationtenability.scanner.doc.DocDetect
import com.reputationtenability.scanner.doc.PageRender
import kotlinx.coroutines.delay
import java.io.File
import java.util.concurrent.Executors
import kotlin.math.hypot

/**
 * RT's own document camera: Single/Multiple, rule-of-thirds grid, gold page outline found live,
 * light and HD toggles, preset tabs, shutter, last-shot thumbnail with page count, and Next.
 */
@Composable
fun CameraScreen(vm: ScannerViewModel, state: UiState) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    fun hasCamera() = ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED
    var granted by remember { mutableStateOf(hasCamera()) }
    var asked by remember { mutableStateOf(false) }
    val askCamera = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { ok -> granted = ok; asked = true }
    LaunchedEffect(Unit) { if (!granted) askCamera.launch(Manifest.permission.CAMERA) }
    LifecycleResumeEffect(Unit) { granted = hasCamera(); onPauseOrDispose { } }

    val googleScanner = rememberDocScanner(vm)
    val importFiles = rememberImporter(vm)
    var confirmClose by remember { mutableStateOf(false) }
    var confirmRetake by remember { mutableStateOf(false) }
    val close: () -> Unit = {
        if (state.shots.isNotEmpty()) confirmClose = true
        if (state.shots.isEmpty()) vm.closeCamera()
    }
    BackHandler { close() }

    if (!granted) {
        Column(
            Modifier.fillMaxSize().background(Color.Black).padding(24.dp),
            verticalArrangement = Arrangement.Center, horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Text("Camera access needed", fontWeight = FontWeight.Bold, fontSize = 22.sp)
            Spacer(Modifier.height(8.dp))
            Text(
                "RT Scanner uses the camera only while this screen is open. Photos stay on your phone until you share them or file them to your portal.",
                color = Muted, textAlign = TextAlign.Center
            )
            Spacer(Modifier.height(20.dp))
            Button(onClick = {
                if (asked) context.startActivity(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.fromParts("package", context.packageName, null)))
                else askCamera.launch(Manifest.permission.CAMERA)
            }, shape = RoundedCornerShape(12.dp)) { Text(if (asked) "Open settings to allow camera" else "Allow camera", fontWeight = FontWeight.Bold) }
            Spacer(Modifier.height(10.dp))
            OutlinedButton(onClick = { googleScanner(state.shotsAppend) }, shape = RoundedCornerShape(12.dp)) { Text("Use Google's scanner instead") }
            TextButton(onClick = vm::closeCamera) { Text("Cancel") }
        }
        return
    }

    var hd by rememberSaveable { mutableStateOf(true) }
    var torch by remember { mutableStateOf(false) }
    var camera by remember { mutableStateOf<Camera?>(null) }
    var capture by remember { mutableStateOf<ImageCapture?>(null) }
    var quad by remember { mutableStateOf<List<Float>?>(null) }
    var frameAspect by remember { mutableStateOf(3f / 4f) }
    var shooting by remember { mutableStateOf(false) }
    var flash by remember { mutableStateOf(false) }
    val previewView = remember {
        PreviewView(context).apply {
            scaleType = PreviewView.ScaleType.FIT_CENTER
            implementationMode = PreviewView.ImplementationMode.COMPATIBLE
        }
    }

    DisposableEffect(hd, lifecycleOwner) {
        val main = ContextCompat.getMainExecutor(context)
        val worker = Executors.newSingleThreadExecutor()
        val future = ProcessCameraProvider.getInstance(context)
        var provider: ProcessCameraProvider? = null
        var disposed = false
        future.addListener({
            if (disposed) return@addListener
            val p = runCatching { future.get() }.getOrElse {
                vm.showError("The camera couldn't start. Use Google's scanner instead.")
                return@addListener
            }
            provider = p
            fun fourByThree() = ResolutionSelector.Builder().setAspectRatioStrategy(AspectRatioStrategy.RATIO_4_3_FALLBACK_AUTO_STRATEGY)
            val preview = Preview.Builder().setResolutionSelector(fourByThree().build()).build()
            preview.setSurfaceProvider(previewView.surfaceProvider)
            val shot = ImageCapture.Builder()
                .setResolutionSelector(
                    fourByThree().setResolutionStrategy(
                        if (hd) ResolutionStrategy.HIGHEST_AVAILABLE_STRATEGY
                        else ResolutionStrategy(Size(1600, 1200), ResolutionStrategy.FALLBACK_RULE_CLOSEST_LOWER_THEN_HIGHER)
                    ).build()
                )
                .setCaptureMode(if (hd) ImageCapture.CAPTURE_MODE_MAXIMIZE_QUALITY else ImageCapture.CAPTURE_MODE_MINIMIZE_LATENCY)
                .build()
            val analysis = ImageAnalysis.Builder()
                .setResolutionSelector(
                    fourByThree().setResolutionStrategy(
                        ResolutionStrategy(Size(640, 480), ResolutionStrategy.FALLBACK_RULE_CLOSEST_HIGHER_THEN_LOWER)
                    ).build()
                )
                .setBackpressureStrategy(ImageAnalysis.STRATEGY_KEEP_ONLY_LATEST)
                .build()
            var last = 0L
            var smoothed: List<Float>? = null
            var misses = 0
            analysis.setAnalyzer(worker) { image ->
                try {
                    val now = SystemClock.elapsedRealtime()
                    if (now - last >= 120) {
                        last = now
                        val rot = image.imageInfo.rotationDegrees
                        val found = findPage(image)?.let { DocDetect.rotateQuad(it, rot) }
                        if (found != null) { smoothed = DocDetect.smooth(smoothed, found); misses = 0 }
                        else if (++misses >= 3) smoothed = null
                        val aspect = if (rot % 180 == 0) image.width.toFloat() / image.height else image.height.toFloat() / image.width
                        val q = smoothed
                        main.execute { if (!disposed) { quad = q; frameAspect = aspect } }
                    }
                } catch (_: Exception) {
                    // A bad frame just means no outline this time.
                } finally {
                    image.close()
                }
            }
            try {
                p.unbindAll()
                camera = p.bindToLifecycle(lifecycleOwner, CameraSelector.DEFAULT_BACK_CAMERA, preview, shot, analysis)
                capture = shot
            } catch (e: Exception) {
                // Some phones can't run three camera streams at once: keep the camera, drop the live outline.
                runCatching {
                    p.unbindAll()
                    camera = p.bindToLifecycle(lifecycleOwner, CameraSelector.DEFAULT_BACK_CAMERA, preview, shot)
                    capture = shot
                }.onFailure { vm.showError("The camera couldn't start. Use Google's scanner instead.") }
            }
        }, main)
        onDispose {
            disposed = true
            provider?.unbindAll()
            camera = null; capture = null; quad = null
            worker.shutdown()
        }
    }
    LaunchedEffect(torch, camera) { camera?.let { if (it.cameraInfo.hasFlashUnit()) it.cameraControl.enableTorch(torch) } }
    LaunchedEffect(flash) { if (flash) { delay(120); flash = false } }

    fun takePhoto() {
        val c = capture ?: return
        if (shooting || vm.cameraRoom() <= 0) return
        shooting = true; flash = true
        val outline = quad
        val file = File(File(context.cacheDir, "pages").apply { mkdirs() }, "cam_${System.currentTimeMillis()}.jpg")
        c.takePicture(
            ImageCapture.OutputFileOptions.Builder(file).build(),
            ContextCompat.getMainExecutor(context),
            object : ImageCapture.OnImageSavedCallback {
                override fun onImageSaved(output: ImageCapture.OutputFileResults) { shooting = false; vm.onCaptured(file, outline) }
                override fun onError(exception: ImageCaptureException) { shooting = false; vm.showError("The photo couldn't be taken. Please try again.") }
            }
        )
    }

    Column(Modifier.fillMaxSize().background(Color.Black)) {
        // Top bar: close · HD · light
        Row(Modifier.fillMaxWidth().padding(horizontal = 4.dp), verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = close) { Icon(Icons.Default.Close, contentDescription = "Close camera", tint = Color.White) }
            Spacer(Modifier.weight(1f))
            TextButton(onClick = { hd = !hd }) {
                Text(if (hd) "HD" else "SD", color = if (hd) Gold else Muted, fontWeight = FontWeight.Bold)
            }
            val hasLight = camera?.cameraInfo?.hasFlashUnit() == true
            IconButton(onClick = { torch = !torch }, enabled = hasLight) {
                Icon(
                    if (torch) RtIcons.FlashOn else RtIcons.FlashOff,
                    contentDescription = if (torch) "Turn light off" else "Turn light on",
                    tint = if (!hasLight) Muted else if (torch) Gold else Color.White
                )
            }
        }

        // Single page | Multiple pages (locked once photos are taken)
        PillRow(ScanMode.entries, state.mode, { it.label }, { if (state.shots.isEmpty()) vm.setMode(it) }, Modifier.align(Alignment.CenterHorizontally))
        Spacer(Modifier.height(8.dp))

        // Viewfinder with grid and the live page outline
        Box(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
            Box(Modifier.aspectRatio(frameAspect)) {
                AndroidView(factory = { previewView }, modifier = Modifier.fillMaxSize())
                Canvas(Modifier.fillMaxSize()) {
                    val grid = Color.White.copy(alpha = 0.3f)
                    for (i in 1..2) {
                        drawLine(grid, Offset(size.width * i / 3f, 0f), Offset(size.width * i / 3f, size.height), 1.dp.toPx())
                        drawLine(grid, Offset(0f, size.height * i / 3f), Offset(size.width, size.height * i / 3f), 1.dp.toPx())
                    }
                    quad?.let { drawPageOutline(it, handles = false) }
                }
                if (flash) Box(Modifier.fillMaxSize().background(Color.White.copy(alpha = 0.6f)))
                Surface(
                    color = Color.Black.copy(alpha = 0.6f), shape = RoundedCornerShape(50),
                    modifier = Modifier.align(Alignment.BottomCenter).padding(bottom = 12.dp)
                ) {
                    Text(
                        when {
                            capture == null -> "Starting camera…"
                            quad != null -> "Page found. Hold still and tap the shutter."
                            else -> "Looking for the page edges…"
                        },
                        color = if (quad != null) Gold else Color.White, fontSize = 13.sp,
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 6.dp)
                    )
                }
            }
        }

        // Preset tabs (camera presets only; Convert file lives on the Scan screen)
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.Center) {
            listOf(Preset.QUICK, Preset.CLEAN).forEach { p ->
                TextButton(onClick = { vm.setPreset(p) }) {
                    Text(p.label, color = if (p == state.preset) Gold else Muted, fontWeight = if (p == state.preset) FontWeight.Bold else FontWeight.Normal)
                }
            }
        }

        // import · shutter · last shot + count + Next
        Row(Modifier.fillMaxWidth().padding(vertical = 10.dp), horizontalArrangement = Arrangement.SpaceEvenly, verticalAlignment = Alignment.CenterVertically) {
            RoundIcon(RtIcons.Photos, "Import photos or a PDF", enabled = !state.busy && !shooting) { importFiles(true) }
            Surface(
                onClick = ::takePhoto, enabled = capture != null && !shooting && !state.busy,
                shape = CircleShape, color = Color.White, border = BorderStroke(5.dp, Gold), modifier = Modifier.size(80.dp)
            ) {
                Box(contentAlignment = Alignment.Center) {
                    if (shooting) CircularProgressIndicator(color = Gold, modifier = Modifier.size(30.dp))
                    else Icon(RtIcons.Camera, contentDescription = "Take photo", tint = Ink, modifier = Modifier.size(30.dp))
                }
            }
            LastShot(vm, state, onRetake = { confirmRetake = true })
        }
        if (state.shots.isEmpty()) {
            TextButton(onClick = { googleScanner(state.shotsAppend) }, modifier = Modifier.align(Alignment.CenterHorizontally)) {
                Text("Use Google's scanner instead", color = Muted, fontSize = 12.sp)
            }
        } else Spacer(Modifier.height(8.dp))
    }

    if (confirmClose) {
        AlertDialog(
            onDismissRequest = { confirmClose = false },
            title = { Text("Discard ${state.shots.size} photo(s)?") },
            text = { Text("They haven't been added to a document yet.") },
            confirmButton = { TextButton(onClick = { confirmClose = false; vm.closeCamera() }) { Text("Discard", color = Bad) } },
            dismissButton = { TextButton(onClick = { confirmClose = false }) { Text("Keep scanning") } }
        )
    }
    if (confirmRetake) {
        AlertDialog(
            onDismissRequest = { confirmRetake = false },
            title = { Text("Retake page ${state.shots.size}?") },
            text = { Text("The last photo is removed so you can take it again.") },
            confirmButton = { TextButton(onClick = { confirmRetake = false; vm.undoLastShot() }) { Text("Retake") } },
            dismissButton = { TextButton(onClick = { confirmRetake = false }) { Text("Keep it") } }
        )
    }
}

/** Last photo with a page-count badge, and Next. Empty space before the first photo. */
@Composable
private fun LastShot(vm: ScannerViewModel, state: UiState, onRetake: () -> Unit) {
    val last = state.shots.lastOrNull()
    if (last == null) { Spacer(Modifier.size(64.dp)); return }
    val thumb by produceState<Bitmap?>(initialValue = null, last.uri) { value = runCatching { vm.thumbnail(last.uri) }.getOrNull() }
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Box {
            Surface(
                onClick = onRetake, shape = RoundedCornerShape(8.dp), color = Card,
                border = BorderStroke(2.dp, Color.White), modifier = Modifier.size(52.dp)
            ) {
                thumb?.let { Image(it.asImageBitmap(), contentDescription = "Last photo. Tap to retake.", contentScale = ContentScale.Crop) }
            }
            Surface(shape = CircleShape, color = Gold, modifier = Modifier.align(Alignment.TopEnd).offset(x = 8.dp, y = (-8).dp).size(22.dp)) {
                Box(contentAlignment = Alignment.Center) { Text("${state.shots.size}", color = Ink, fontSize = 12.sp, fontWeight = FontWeight.Bold) }
            }
        }
        Spacer(Modifier.height(6.dp))
        Surface(onClick = vm::finishCapture, enabled = !state.busy, shape = RoundedCornerShape(50), color = Gold) {
            Text("Next ›", color = Ink, fontWeight = FontWeight.Bold, fontSize = 13.sp, modifier = Modifier.padding(horizontal = 12.dp, vertical = 4.dp))
        }
    }
}

/** Downsample the camera's brightness plane to ~200 px and look for a page. Corners are in buffer orientation. */
private fun findPage(image: ImageProxy): List<Float>? {
    val plane = image.planes.firstOrNull() ?: return null
    val buf = plane.buffer
    val rowStride = plane.rowStride; val pixStride = plane.pixelStride
    val step = maxOf(1, maxOf(image.width, image.height) / 200)
    val w = image.width / step; val h = image.height / step
    if (w < 8 || h < 8) return null
    val gray = IntArray(w * h)
    for (y in 0 until h) {
        val row = y * step * rowStride
        for (x in 0 until w) gray[y * w + x] = buf.get(row + x * step * pixStride).toInt() and 0xFF
    }
    return DocDetect.detectQuad(gray, w, h)
}

/** Gold page outline (normalised quad) over the current draw area. */
internal fun DrawScope.drawPageOutline(q: List<Float>, handles: Boolean) {
    val pts = (0 until 4).map { Offset(q[2 * it] * size.width, q[2 * it + 1] * size.height) }
    val path = Path().apply { moveTo(pts[0].x, pts[0].y); for (i in 1..3) lineTo(pts[i].x, pts[i].y); close() }
    drawPath(path, Gold.copy(alpha = 0.16f))
    drawPath(path, Gold, style = Stroke(width = 3.dp.toPx()))
    if (handles) pts.forEach { drawCircle(Gold, 12.dp.toPx(), it); drawCircle(Color.White, 4.dp.toPx(), it) }
}

/** Full-screen corner editor: drag the four gold dots onto the page corners, or auto-detect them. */
@Composable
fun CornerEditor(vm: ScannerViewModel, page: DocPage, onApply: (List<Float>?) -> Unit, onCancel: () -> Unit) {
    val bitmap by produceState<Bitmap?>(initialValue = null, page.uri) { value = runCatching { vm.original(page) }.getOrNull() }
    var quad by remember(page.uri) { mutableStateOf(page.quad ?: DocDetect.FULL) }
    var hint by remember { mutableStateOf("Drag the gold dots onto the corners of the page.") }
    Dialog(onDismissRequest = onCancel, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Surface(Modifier.fillMaxSize(), color = Ink) {
            Column(Modifier.fillMaxSize().padding(16.dp)) {
                Text("Adjust corners", fontWeight = FontWeight.Bold, fontSize = 18.sp)
                Text(hint, color = Muted, fontSize = 13.sp)
                Spacer(Modifier.height(10.dp))
                Box(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
                    val bmp = bitmap
                    if (bmp == null) CircularProgressIndicator(color = Gold)
                    else {
                        val image = remember(bmp) { bmp.asImageBitmap() }
                        Box(Modifier.padding(12.dp).aspectRatio(bmp.width.toFloat() / bmp.height)) {
                            Image(image, contentDescription = "Page photo", contentScale = ContentScale.FillBounds, modifier = Modifier.fillMaxSize())
                            CornerHandles(quad) { quad = it }
                        }
                    }
                }
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.Center) {
                    TextButton(onClick = {
                        val bmp = bitmap ?: return@TextButton
                        val (g, w, h) = PageRender.grayFrame(bmp)
                        val found = DocDetect.detectQuad(g, w, h)
                        hint = if (found != null) "Edges found. Fine-tune if needed, then Apply."
                        else "No page edges found. A darker background helps; or drag the dots by hand."
                        if (found != null) quad = found
                    }) { Text("Auto-detect") }
                    TextButton(onClick = { quad = DocDetect.FULL }) { Text("Whole photo") }
                }
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    OutlinedButton(onClick = onCancel, modifier = Modifier.weight(1f), shape = RoundedCornerShape(12.dp)) { Text("Cancel") }
                    Button(onClick = { onApply(quad) }, modifier = Modifier.weight(1f), shape = RoundedCornerShape(12.dp)) { Text("Apply", fontWeight = FontWeight.Bold) }
                }
            }
        }
    }
}

@Composable
private fun CornerHandles(quad: List<Float>, onChange: (List<Float>) -> Unit) {
    val current by rememberUpdatedState(quad)
    val change by rememberUpdatedState(onChange)
    var active by remember { mutableIntStateOf(-1) }
    val grab = with(LocalDensity.current) { 44.dp.toPx() }
    Canvas(
        Modifier.fillMaxSize().pointerInput(Unit) {
            detectDragGestures(
                onDragStart = { p ->
                    val q = current
                    var best = -1; var bestD = grab
                    for (i in 0 until 4) {
                        val d = hypot(q[2 * i] * size.width - p.x, q[2 * i + 1] * size.height - p.y)
                        if (d < bestD) { bestD = d; best = i }
                    }
                    active = best
                },
                onDragEnd = { active = -1 },
                onDragCancel = { active = -1 },
                onDrag = { pointer, delta ->
                    val i = active
                    if (i >= 0 && size.width > 0 && size.height > 0) {
                        pointer.consume()
                        val q = current.toMutableList()
                        q[2 * i] = (q[2 * i] + delta.x / size.width).coerceIn(0f, 1f)
                        q[2 * i + 1] = (q[2 * i + 1] + delta.y / size.height).coerceIn(0f, 1f)
                        change(q)
                    }
                }
            )
        }
    ) { drawPageOutline(quad, handles = true) }
}
