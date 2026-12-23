package com.forestry.counter.presentation.components

import android.os.SystemClock
import androidx.lifecycle.Observer
import androidx.camera.core.ZoomState
import com.forestry.counter.domain.location.TreeHeightRules
import android.Manifest
import android.content.pm.PackageManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.camera.core.Camera as CxCamera
import androidx.camera.core.CameraSelector
import androidx.camera.core.Preview
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.view.PreviewView
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.sp
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.core.content.ContextCompat
import com.forestry.counter.R
import com.forestry.counter.domain.location.AngleMeasurement

/** La caméra cadre uniquement la cible. Aucun fichier photo n'est enregistré. */
@Composable
internal fun HeightCameraAimOverlay(
    liveAngle: AngleMeasurement?,
    isBaseAngle: Boolean,
    doubleSight: Boolean,
    target: String,
    distance: String,
    onCapture: (Double) -> Unit,
    onDismiss: () -> Unit,
    onClose: () -> Unit,
    onSensor: () -> Unit,
    onRestart: () -> Unit,
) {
    val context = LocalContext.current

    var permissionGranted by remember {
        mutableStateOf(
            ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA)
                == PackageManager.PERMISSION_GRANTED
        )
    }
    val permLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { permissionGranted = it }

    LaunchedEffect(Unit) {
        if (!permissionGranted) permLauncher.launch(Manifest.permission.CAMERA)
    }

    var camera by remember { mutableStateOf<CxCamera?>(null) }
    var streaming by remember { mutableStateOf(false) }
    var zoom by remember { mutableStateOf<ZoomState?>(null) }

    var captured by remember(isBaseAngle) { mutableStateOf(false) }
    val ready = permissionGranted && camera != null && streaming && !captured
    val stable = ready && TreeHeightRules.canCapture(liveAngle,SystemClock.elapsedRealtimeNanos())
    val dark = Color(0xE00D271E)
    val light = Color(0xFFEBF9E4)
    val hostInsets = WindowInsets.safeDrawing
    Dialog(onDismissRequest = onDismiss, properties = DialogProperties(
        usePlatformDefaultWidth = false, decorFitsSystemWindows = false
    )) {
        val safe = heightWindowInsets(hostInsets, lightNavigation = false)
        Box(Modifier.fillMaxSize().background(Color(0xFF13271F))) {
            if (permissionGranted) {
                CameraPreviewView(Modifier.fillMaxSize(), { camera = it }, { streaming = it }, { zoom = it })
                Canvas(Modifier.fillMaxSize()) {
                    drawRect(Brush.verticalGradient(0f to Color(0xCF061D16),.30f to Color.Transparent,
                        .62f to Color.Transparent,1f to Color(0xF3061D16)))
                    if (streaming) {
                        val unit = 1.dp.toPx()
                        val c = center
                        drawLine(Color.White.copy(alpha=.6f),Offset(0f,c.y),Offset(c.x-58*unit,c.y),unit)
                        drawLine(Color.White.copy(alpha=.6f),Offset(c.x+58*unit,c.y),Offset(size.width,c.y),unit)
                        for (i in -6..6) {
                            val length = when { i==0 -> 24; i%3==0 -> 14; else -> 7 }
                            val y = c.y + i*14*unit
                            drawLine(if (i==0) Color(0xFFD8FF87) else Color.White, Offset(size.width-(14+length)*unit,y),
                                Offset(size.width-14*unit,y), 1.6f*unit)
                        }
                        for (shadow in listOf(true,false)) {
                            val tint = if (shadow) Color.Black.copy(alpha=.65f) else Color.White
                            val w = if (shadow) 4*unit else 2*unit
                            drawCircle(tint,39*unit,style = Stroke(if (shadow) w else unit*1.5f))
                            for (a in listOf(Offset(unit,0f),Offset(-unit,0f),Offset(0f,unit),Offset(0f,-unit))) {
                                drawLine(tint,c+a*24f,c+a*51f,w,StrokeCap.Round)
                                drawLine(if (shadow) tint else Color(0xFFDDFF88),c,c+a*9f,w,StrokeCap.Round)
                            }
                        }
                    }
                }
            }
            BoxWithConstraints(Modifier.fillMaxSize().windowInsetsPadding(safe)) {
                val short = maxHeight < 515.dp
                Column(Modifier.align(Alignment.TopCenter).padding(10.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        CameraCircle(Icons.AutoMirrored.Filled.ArrowBack, stringResource(R.string.field_back),onDismiss)
                        Column(Modifier.weight(1f)) {
                            Text(stringResource(if (isBaseAngle) R.string.field_aim_base else R.string.field_aim_top),
                                color = Color.White, style = MaterialTheme.typography.titleLarge,fontWeight = FontWeight.Bold)
                            Text(target, color = light, style = MaterialTheme.typography.bodySmall, maxLines = 1,
                                overflow = TextOverflow.Ellipsis)
                        }
                        CameraCircle(Icons.Default.Close, stringResource(R.string.field_close), onClose)
                    }
                    if (!short && permissionGranted) {
                        Row(Modifier.align(Alignment.CenterHorizontally).padding(top = 12.dp).background(dark,CircleShape)
                            .padding(4.dp),verticalAlignment = Alignment.CenterVertically) {
                            val steps = if (doubleSight) listOf(R.string.field_top,R.string.field_base,R.string.field_review)
                                else listOf(R.string.field_top,R.string.field_review)
                            steps.forEachIndexed { index, id ->
                                val active = index == if (isBaseAngle) 1 else 0
                                Text((if (isBaseAngle && index==0) "✓ " else "${index+1} ") + stringResource(id),
                                    Modifier.background(if (active) light else Color.Transparent,CircleShape)
                                        .padding(horizontal = 10.dp, vertical = 7.dp),
                                    color = if (active) dark else Color.White, fontWeight = FontWeight.SemiBold,
                                    style = MaterialTheme.typography.labelMedium)
                            }
                        }
                    }
                }
                if (!ready) {
                    Column(Modifier.align(Alignment.Center).widthIn(max=420.dp).padding(horizontal = 22.dp)
                        .background(dark,RoundedCornerShape(22.dp)).verticalScroll(rememberScrollState()).padding(16.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Text(stringResource(if (permissionGranted) R.string.height_camera_wait else R.string.field_cam_denied),
                            color = Color.White, textAlign = TextAlign.Center)
                        if (!permissionGranted) Button(onClick = { permLauncher.launch(Manifest.permission.CAMERA) }) {
                            Text(stringResource(R.string.height_camera_grant))
                        }
                        FilledTonalButton(onClick = onSensor) { Text(stringResource(R.string.field_sensor_only)) }
                    }
                } else {
                    Column(Modifier.align(Alignment.BottomCenter).widthIn(max=530.dp).padding(horizontal = 14.dp,
                        vertical = if (short) 5.dp else 15.dp),horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(if (short) 5.dp else 12.dp)) {
                        if (!short) Text(stringResource(if (isBaseAngle) R.string.field_tip_base else R.string.field_tip_top),
                            modifier = Modifier.background(Color(0x89051C13),RoundedCornerShape(14.dp))
                                .padding(horizontal = 12.dp, vertical = 7.dp),textAlign = TextAlign.Center,
                            color = Color.White,style = MaterialTheme.typography.bodyMedium,fontWeight = FontWeight.SemiBold)
                        Row(Modifier.fillMaxWidth().background(dark,RoundedCornerShape(20.dp))
                            .padding(horizontal = 14.dp,vertical = if(short) 4.dp else 12.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,verticalAlignment = Alignment.CenterVertically) {
                            CameraReading(stringResource(R.string.height_measure_detail_distance),"$distance m")
                            CameraReading(stringResource(R.string.field_angle),
                                liveAngle?.let { String.format("%+.1f°",it.avgPitchDeg) } ?: "—")
                            CameraReading(stringResource(R.string.field_sight),
                                stringResource(if (stable) R.string.field_steady else R.string.field_wait),
                                if (stable) Color(0xFFB7F7BD) else Color(0xFFFFDF94))
                        }
                        Row(Modifier.fillMaxWidth(),horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.CenterVertically) {
                            val z = zoom
                            val ratio = z?.zoomRatio ?: 1f
                            Surface(onClick = {
                                if (z != null) {
                                    val next = if (ratio > 1.01f) 1f else 2f
                                    camera?.cameraControl?.setZoomRatio(next.coerceIn(z.minZoomRatio,z.maxZoomRatio))
                                }
                            }, modifier = Modifier.size(51.dp).testTag("viseur_zoom"), color = dark,
                                enabled = z != null && z.maxZoomRatio > 1f,shape = CircleShape) {
                                Box(contentAlignment = Alignment.Center) {
                                    Text(String.format("%.1f×",ratio),color = Color.White,fontWeight = FontWeight.SemiBold,
                                        style = MaterialTheme.typography.labelMedium)
                                }
                            }
                            Button(
                                onClick = {
                                    if (streaming && !captured && liveAngle != null &&
                                        TreeHeightRules.canCapture(liveAngle,SystemClock.elapsedRealtimeNanos())) {
                                        captured = true
                                        onCapture(liveAngle.avgPitchDeg.toDouble())
                                    }
                                }, enabled = stable,
                                modifier = Modifier.weight(1f).heightIn(min = if(short) 48.dp else 60.dp).testTag("viseur_capture"),
                                colors = ButtonDefaults.buttonColors(containerColor = light,contentColor = dark,
                                    disabledContainerColor = dark,disabledContentColor = Color.LightGray),
                                contentPadding = PaddingValues(horizontal = 6.dp,vertical = 7.dp)
                            ) {
                                Icon(Icons.Default.GpsFixed,null,Modifier.size(20.dp))
                                Spacer(Modifier.width(6.dp))
                                Text(stringResource(if (isBaseAngle) R.string.field_capture_base else R.string.field_capture_top),
                                    fontSize = 16.sp,fontWeight = FontWeight.SemiBold,textAlign = TextAlign.Center)
                            }
                            CameraCircle(Icons.Default.Refresh,stringResource(R.string.field_retake),onRestart)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun CameraCircle(icon: ImageVector, label: String, onClick: () -> Unit) {
    Surface(onClick = onClick, modifier = Modifier.size(48.dp),shape = CircleShape,color = Color(0xD7133025)) {
        Box(contentAlignment = Alignment.Center) { Icon(icon,label,tint = Color.White) }
    }
}

@Composable
private fun CameraReading(label: String, value: String, tint: Color = Color.White) {
    Column {
        Text(label,style = MaterialTheme.typography.labelMedium,color = Color(0xFFD9E7DF))
        Text(value,fontWeight = FontWeight.SemiBold,style = MaterialTheme.typography.titleMedium,color = tint)
    }
}

@Composable
private fun CameraPreviewView(
    modifier: Modifier,
    onCameraReady: (CxCamera?) -> Unit,
    onStream: (Boolean) -> Unit,
    onZoom: (ZoomState?) -> Unit
) {
    val owner = LocalLifecycleOwner.current
    val context = LocalContext.current
    val view = remember(context) {
        PreviewView(context).apply {
            implementationMode = PreviewView.ImplementationMode.COMPATIBLE
            scaleType = PreviewView.ScaleType.FILL_CENTER
        }
    }
    AndroidView(factory = { view }, modifier = modifier)
    DisposableEffect(owner, view) {
        var disposed = false
        var bound: ProcessCameraProvider? = null
        var camera: CxCamera? = null
        val preview = Preview.Builder().build().apply { setSurfaceProvider(view.surfaceProvider) }
        val streamObserver = Observer<PreviewView.StreamState> { onStream(it == PreviewView.StreamState.STREAMING) }
        val zoomObserver = Observer<ZoomState> { onZoom(it) }
        view.previewStreamState.observe(owner, streamObserver)
        val future = ProcessCameraProvider.getInstance(context)
        future.addListener({
            if (!disposed) {
                try {
                    val provider = future.get()
                    val cam = provider.bindToLifecycle(owner, CameraSelector.DEFAULT_BACK_CAMERA, preview)
                    bound = provider
                    camera = cam
                    cam.cameraInfo.zoomState.observe(owner, zoomObserver)
                    onCameraReady(cam)
                } catch (_: Exception) {
                    // L'angle reste accessible en fermant le viseur, même sans caméra utilisable.
                    onStream(false)
                    onCameraReady(null)
                }
            }
        }, ContextCompat.getMainExecutor(context))
        onDispose {
            disposed = true
            view.previewStreamState.removeObserver(streamObserver)
            camera?.cameraInfo?.zoomState?.removeObserver(zoomObserver)
            bound?.unbind(preview)
            onStream(false)
            onCameraReady(null)
            onZoom(null)
        }
    }
}
