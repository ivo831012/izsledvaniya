package bg.anastasov.izsledvaniya.apt

import android.util.Size
import androidx.camera.core.Camera
import androidx.camera.core.CameraSelector
import androidx.camera.core.ExperimentalGetImage
import androidx.camera.core.FocusMeteringAction
import androidx.camera.core.ImageAnalysis
import androidx.camera.core.ImageCapture
import androidx.camera.core.ImageCaptureException
import androidx.camera.core.Preview
import androidx.camera.core.resolutionselector.ResolutionSelector
import androidx.camera.core.resolutionselector.ResolutionStrategy
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.view.PreviewView
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import com.google.mlkit.vision.barcode.BarcodeScannerOptions
import com.google.mlkit.vision.barcode.BarcodeScanning
import com.google.mlkit.vision.common.InputImage
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.io.File
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicBoolean
import com.google.mlkit.vision.barcode.common.Barcode as MlBarcode

/**
 * Собственият скенер на аптечката: камерата на живо, ML Kit, код се приема след 3 еднакви прочитания,
 * с вярна контролна цифра; квадратният код (GS1 DataMatrix) е за предпочитане – дава и срока.
 * [onPhoto] true = снимката е в [shot]; false = снимай със системната камера.
 * [onFail] = камерата не тръгна – ползвай скенера на Google.
 */
@androidx.annotation.OptIn(ExperimentalGetImage::class)
@Composable
fun ScannerScreen(
    shot: File,
    onCode: (String) -> Unit,
    onPhoto: (Boolean) -> Unit,
    onType: () -> Unit,
    onClose: () -> Unit,
    onFail: () -> Unit,
) {
    val ctx = LocalContext.current
    @Suppress("DEPRECATION")
    val owner = androidx.compose.ui.platform.LocalLifecycleOwner.current
    val haptic = LocalHapticFeedback.current
    val scope = rememberCoroutineScope()
    val main = remember { ContextCompat.getMainExecutor(ctx) }
    val preview = remember {
        PreviewView(ctx).apply {
            scaleType = PreviewView.ScaleType.FILL_CENTER
            implementationMode = PreviewView.ImplementationMode.COMPATIBLE
        }
    }
    val done = remember { AtomicBoolean(false) }
    var camera by remember { mutableStateOf<Camera?>(null) }
    var capture by remember { mutableStateOf<ImageCapture?>(null) }
    var torch by remember { mutableStateOf(false) }
    var progress by remember { mutableIntStateOf(0) }
    var locked by remember { mutableStateOf(false) }
    var shooting by remember { mutableStateOf(false) }
    val codeNow by rememberUpdatedState(onCode)
    val failNow by rememberUpdatedState(onFail)

    DisposableEffect(owner) {
        val exec = Executors.newSingleThreadExecutor()
        val scanner = BarcodeScanning.getClient(
            BarcodeScannerOptions.Builder()
                .setBarcodeFormats(MlBarcode.FORMAT_DATA_MATRIX, MlBarcode.FORMAT_EAN_13, MlBarcode.FORMAT_EAN_8, MlBarcode.FORMAT_UPC_A)
                .build()
        )
        val stable = BoxCode.Stable()
        var provider: ProcessCameraProvider? = null
        val future = ProcessCameraProvider.getInstance(ctx)
        future.addListener({
            val p = runCatching { future.get() }.getOrNull()
            if (p == null) { failNow(); return@addListener }
            provider = p
            val sel = ResolutionSelector.Builder()
                .setResolutionStrategy(ResolutionStrategy(Size(1920, 1080), ResolutionStrategy.FALLBACK_RULE_CLOSEST_HIGHER_THEN_LOWER))
                .build()
            val pv = Preview.Builder().build().also { it.setSurfaceProvider(preview.surfaceProvider) }
            val an = ImageAnalysis.Builder().setResolutionSelector(sel)
                .setBackpressureStrategy(ImageAnalysis.STRATEGY_KEEP_ONLY_LATEST).build()
            an.setAnalyzer(exec) { proxy ->
                val img = proxy.image
                if (img == null || done.get()) { proxy.close(); return@setAnalyzer }
                scanner.process(InputImage.fromMediaImage(img, proxy.imageInfo.rotationDegrees))
                    .addOnSuccessListener(exec) { codes ->
                        val got = stable.feed(codes.mapNotNull { b -> b.rawValue?.let { BoxCode.Read(it, b.format == MlBarcode.FORMAT_DATA_MATRIX) } })
                        val pr = stable.progress
                        main.execute { if (!done.get()) progress = pr }
                        if (got != null && done.compareAndSet(false, true)) main.execute {
                            progress = 3; locked = true
                            haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                            scope.launch { delay(320); codeNow(got) }
                        }
                    }
                    .addOnCompleteListener(exec) { proxy.close() }
            }
            val cap = ImageCapture.Builder().setCaptureMode(ImageCapture.CAPTURE_MODE_MINIMIZE_LATENCY).build()
            runCatching { p.unbindAll() }
            val back = CameraSelector.DEFAULT_BACK_CAMERA
            var cam = runCatching { p.bindToLifecycle(owner, back, pv, an, cap) }.getOrNull()
            if (cam != null) capture = cap
            else cam = runCatching { p.unbindAll(); p.bindToLifecycle(owner, back, pv, an) }.getOrNull()
            if (cam == null) { failNow(); return@addListener }
            camera = cam
        }, main)
        onDispose {
            runCatching { provider?.unbindAll() }
            scanner.close()
            exec.shutdown()
        }
    }

    fun shoot() {
        if (shooting) return
        val cap = capture ?: run { onPhoto(false); return }
        shooting = true
        cap.takePicture(ImageCapture.OutputFileOptions.Builder(shot).build(), main, object : ImageCapture.OnImageSavedCallback {
            override fun onImageSaved(o: ImageCapture.OutputFileResults) { done.set(true); onPhoto(true) }
            override fun onError(e: ImageCaptureException) { shooting = false; onPhoto(false) }
        })
    }

    val white = Color.White
    val green = Color(0xFF34C77B)
    val frameCol by animateColorAsState(if (locked) green else white, tween(220), label = "frame")
    val inf = rememberInfiniteTransition(label = "scan")
    val sweep by inf.animateFloat(0f, 1f, infiniteRepeatable(tween(1500, easing = FastOutSlowInEasing), RepeatMode.Reverse), label = "sweep")

    BoxWithConstraints(Modifier.fillMaxSize().background(Color.Black)) {
        val fw = maxWidth * 0.76f
        val fh = fw * 0.74f
        val ft = maxHeight * 0.42f - fh / 2

        AndroidView({ preview }, Modifier.fillMaxSize().pointerInput(Unit) {
            // Докосване = фокус на това място.
            detectTapGestures { o ->
                val pt = preview.meteringPointFactory.createPoint(o.x, o.y)
                camera?.cameraControl?.startFocusAndMetering(
                    FocusMeteringAction.Builder(pt).setAutoCancelDuration(3, TimeUnit.SECONDS).build()
                )
            }
        })

        // Затъмнено около рамката, светли ъгли и линия, която „чете“.
        Canvas(Modifier.fillMaxSize().graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen }) {
            val w = fw.toPx(); val h = fh.toPx()
            val left = (size.width - w) / 2; val top = ft.toPx()
            val r = 26.dp.toPx(); val arm = 34.dp.toPx()
            drawRect(Color.Black.copy(alpha = 0.58f))
            drawRoundRect(Color.Transparent, Offset(left, top), androidx.compose.ui.geometry.Size(w, h), CornerRadius(r), blendMode = BlendMode.Clear)
            drawRoundRect(white.copy(alpha = 0.28f), Offset(left, top), androidx.compose.ui.geometry.Size(w, h), CornerRadius(r), style = Stroke(1.5.dp.toPx()))
            val right = left + w; val bottom = top + h
            val corners = Path().apply {
                moveTo(left, top + arm); lineTo(left, top + r); arcTo(Rect(left, top, left + 2 * r, top + 2 * r), 180f, 90f, false); lineTo(left + arm, top)
                moveTo(right - arm, top); lineTo(right - r, top); arcTo(Rect(right - 2 * r, top, right, top + 2 * r), 270f, 90f, false); lineTo(right, top + arm)
                moveTo(right, bottom - arm); lineTo(right, bottom - r); arcTo(Rect(right - 2 * r, bottom - 2 * r, right, bottom), 0f, 90f, false); lineTo(right - arm, bottom)
                moveTo(left + arm, bottom); lineTo(left + r, bottom); arcTo(Rect(left, bottom - 2 * r, left + 2 * r, bottom), 90f, 90f, false); lineTo(left, bottom - arm)
            }
            drawPath(corners, frameCol, style = Stroke(4.5.dp.toPx(), cap = StrokeCap.Round))
            if (!locked) {
                val pad = 18.dp.toPx()
                val y = top + pad + sweep * (h - 2 * pad)
                drawLine(
                    Brush.horizontalGradient(listOf(Color.Transparent, Color(0xFF6FD3FF), Color.Transparent), left + pad, right - pad),
                    Offset(left + pad, y), Offset(right - pad, y), 2.5.dp.toPx(), StrokeCap.Round
                )
            }
        }

        // Горе: затвори и заглавие – симетрично.
        Row(Modifier.fillMaxWidth().statusBarsPadding().padding(horizontal = 16.dp, vertical = 12.dp), verticalAlignment = Alignment.CenterVertically) {
            CamBtn(Ic.CLOSE, true, onClick = onClose)
            T("Сканирай баркода", 18.sp, white, 800, Modifier.weight(1f), align = TextAlign.Center, maxLines = 1)
            Spacer(Modifier.size(48.dp))
        }

        // Под рамката: какво става.
        Column(
            Modifier.fillMaxWidth().padding(top = ft + fh + 22.dp).padding(horizontal = 32.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                repeat(3) { i ->
                    val on = i < progress
                    val col by animateColorAsState(if (on) (if (locked) green else white) else white.copy(alpha = 0.25f), tween(160), label = "dot$i")
                    Box(Modifier.size(width = if (on) 22.dp else 8.dp, height = 8.dp).clip(CircleShape).background(col))
                }
            }
            Spacer(Modifier.height(12.dp))
            T(when {
                locked -> "Прочетено"
                progress > 0 -> "Задръж така…"
                else -> "Насочи към баркода на кутията"
            }, 17.sp, white, 800, align = TextAlign.Center)
            T("Квадратният код дава и срока на годност. Докосни екрана за фокус.", 13.sp, white.copy(alpha = 0.72f), 500,
                Modifier.padding(top = 4.dp), align = TextAlign.Center)
        }

        // Долу: фенерче · снимай кутията · ръчно.
        Row(
            Modifier.align(Alignment.BottomCenter).fillMaxWidth().navigationBarsPadding().padding(horizontal = 20.dp, vertical = 22.dp),
            verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            val canTorch = camera?.cameraInfo?.hasFlashUnit() == true
            CamBtn(Ic.FLASH, canTorch, on = torch, size = 56) {
                torch = !torch; camera?.cameraControl?.enableTorch(torch)
            }
            Row(
                Modifier.weight(1f).press { shoot() }.height(56.dp).clip(CircleShape).background(white),
                verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.Center
            ) {
                if (shooting) T("Снимам…", 16.sp, Color(0xFF0B2236), 800)
                else { Ico(Ic.CAMERA, Color(0xFF0B2236), 22.dp, 2.2f); Spacer(Modifier.width(8.dp)); T("Снимай кутията", 16.sp, Color(0xFF0B2236), 800, maxLines = 1) }
            }
            CamBtn(Ic.TYPE, true, size = 56, onClick = onType)
        }
    }
}

/** Кръгъл бутон върху камерата: полупрозрачен, светва, когато е включен. */
@Composable
private fun CamBtn(icon: String, enabled: Boolean, on: Boolean = false, size: Int = 48, onClick: () -> Unit) {
    val bg by animateColorAsState(if (on) Color.White else Color.White.copy(alpha = 0.18f), tween(180), label = "cam")
    Box(
        Modifier.press(enabled, onClick = onClick).size(size.dp).clip(CircleShape).background(bg)
            .graphicsLayer { alpha = if (enabled) 1f else 0.4f },
        contentAlignment = Alignment.Center
    ) { Ico(icon, if (on) Color(0xFF0B2236) else Color.White, (size * 0.42f).dp, 2.2f) }
}
