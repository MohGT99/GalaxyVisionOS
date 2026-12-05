package com.galaxyvision.os.ui.home

import android.content.Context
import android.media.AudioManager
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.*
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.galaxyvision.os.performance.MemSnapshot
import com.galaxyvision.os.performance.SystemInfo
import com.galaxyvision.os.spatial.WindowType
import com.galaxyvision.os.ui.Ice
import com.galaxyvision.os.ui.glass
import kotlinx.coroutines.delay

@Composable
fun ControlCenter(os: OsState, accent: Color, opacity: Float) {
    BackHandler(os.controlCenter) { os.controlCenter = false }
    AnimatedVisibility(os.controlCenter, enter = fadeIn() + scaleIn(initialScale = 0.9f), exit = fadeOut() + scaleOut(targetScale = 0.9f)) {
        Box(Modifier.fillMaxSize().background(Color(0x66000000))
            .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) { os.controlCenter = false },
            contentAlignment = Alignment.Center) {
            val ctx = os.ctx
            val audio = remember { ctx.getSystemService(Context.AUDIO_SERVICE) as AudioManager }
            var vol by remember { mutableFloatStateOf(audio.getStreamVolume(AudioManager.STREAM_MUSIC).toFloat() / audio.getStreamMaxVolume(AudioManager.STREAM_MUSIC)) }
            Column(
                Modifier.padding(24.dp).widthIn(max = 420.dp).glass(RoundedCornerShape(32.dp), (opacity + 0.2f))
                    .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) { }.padding(18.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Text("Control Center", color = Ice, fontSize = 18.sp, fontWeight = FontWeight.SemiBold)
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    Tile(Icons.Rounded.PanTool, "Hands", os.prefs.handTracking, accent, Modifier.weight(1f)) { os.setHandTracking(!os.prefs.handTracking) }
                    Tile(Icons.Rounded.Memory, "Low memory", os.prefs.lowMemory, accent, Modifier.weight(1f)) { os.prefs.lowMemory = !os.prefs.lowMemory }
                    Tile(Icons.Rounded.Cameraswitch, if (os.prefs.frontCamera) "Front cam" else "Rear cam", false, accent, Modifier.weight(1f)) { os.prefs.frontCamera = !os.prefs.frontCamera }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    Tile(Icons.Rounded.ViewInAr, "AR", os.mode == Mode.AR, accent, Modifier.weight(1f)) { os.controlCenter = false; os.enter(if (os.mode == Mode.AR) Mode.DESKTOP else Mode.AR) }
                    Tile(Icons.Rounded.Vrpano, "VR", false, accent, Modifier.weight(1f)) { os.controlCenter = false; os.enter(Mode.VR) }
                    Tile(Icons.Rounded.Movie, "Cinema", false, accent, Modifier.weight(1f)) { os.controlCenter = false; os.enter(Mode.CINEMA) }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    Tile(Icons.Rounded.MonitorHeart, "System", false, accent, Modifier.weight(1f)) { os.controlCenter = false; os.wm.open(WindowType.MONITOR) }
                    Tile(Icons.Rounded.Settings, "Settings", false, accent, Modifier.weight(1f)) { os.controlCenter = false; os.wm.open(WindowType.SETTINGS) }
                    Tile(Icons.Rounded.CloseFullscreen, "Close all", false, accent, Modifier.weight(1f)) { os.wm.closeAll(); os.controlCenter = false }
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Rounded.VolumeUp, null, tint = Ice)
                    Slider(vol, {
                        vol = it
                        audio.setStreamVolume(AudioManager.STREAM_MUSIC, (it * audio.getStreamMaxVolume(AudioManager.STREAM_MUSIC)).toInt(), 0)
                    }, Modifier.weight(1f))
                }
                MemoryBar(os)
            }
        }
    }
}

@Composable
private fun Tile(icon: ImageVector, label: String, on: Boolean, accent: Color, modifier: Modifier, onClick: () -> Unit) {
    Column(
        modifier.height(72.dp).background(if (on) accent.copy(alpha = .3f) else Color(0x22FFFFFF), RoundedCornerShape(22.dp)).clickable(onClick = onClick),
        horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center
    ) {
        Icon(icon, label, tint = if (on) accent else Ice, modifier = Modifier.size(26.dp))
        Text(label, color = Ice, fontSize = 11.sp, maxLines = 1)
    }
}

@Composable
private fun MemoryBar(os: OsState) {
    var m by remember { mutableStateOf<MemSnapshot?>(null) }
    LaunchedEffect(Unit) { while (true) { m = SystemInfo.memory(os.ctx); delay(2000) } }
    m?.let {
        val used = (it.totalMb - it.availMb).toFloat() / it.totalMb.coerceAtLeast(1)
        Text("RAM ${it.totalMb - it.availMb} / ${it.totalMb} MB  •  app ${it.appPssMb} MB", color = Ice.copy(alpha = .8f), fontSize = 12.sp)
        LinearProgressIndicator(progress = { used }, Modifier.fillMaxWidth(), trackColor = Color(0x33FFFFFF))
    }
}

@Composable
fun MonitorWindow(os: OsState, accent: Color) {
    var m by remember { mutableStateOf(SystemInfo.memory(os.ctx)) }
    var temp by remember { mutableStateOf<Float?>(null) }
    LaunchedEffect(Unit) { while (true) { m = SystemInfo.memory(os.ctx); temp = SystemInfo.batteryTempC(os.ctx); delay(1500) } }
    Column(Modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        val used = (m.totalMb - m.availMb).toFloat() / m.totalMb.coerceAtLeast(1)
        Text("System RAM: ${m.totalMb - m.availMb} / ${m.totalMb} MB${if (m.lowMemory) "  ⚠ low" else ""}", color = Ice, fontSize = 13.sp)
        LinearProgressIndicator(progress = { used }, Modifier.fillMaxWidth(), color = if (used > .85f) Color(0xFFFF6B6B) else accent, trackColor = Color(0x33FFFFFF))
        Text("This app: ${m.appPssMb} MB PSS • Java heap ${m.javaHeapMb} MB • native ${m.nativeHeapMb} MB", color = Ice.copy(alpha = .8f), fontSize = 12.sp)
        Text("Battery temperature: ${temp?.let { "%.1f °C".format(it) } ?: "n/a"}", color = Ice.copy(alpha = .8f), fontSize = 12.sp)
        Text("Hand tracking: ${os.trackerStatus}${if (os.latencyMs > 0) " • ${os.latencyMs} ms/frame" else ""}", color = Ice.copy(alpha = .8f), fontSize = 12.sp)
        Text("Camera analysis: ${com.galaxyvision.os.performance.Perf.analysisSize(os.prefs).let { "${it.first}×${it.second}" }} @ ${com.galaxyvision.os.performance.Perf.trackingFps(os.prefs)} FPS", color = Ice.copy(alpha = .8f), fontSize = 12.sp)
        Text("Open windows: ${os.wm.windows.size}", color = Ice.copy(alpha = .8f), fontSize = 12.sp)
        Text("Note: Android does not allow apps to read overall CPU usage.", color = Ice.copy(alpha = .5f), fontSize = 11.sp)
    }
}

/** Boot-style startup animation: expanding rings + title, then fades out. */
@Composable
fun BootScreen(onDone: () -> Unit) {
    val t = remember { Animatable(0f) }
    LaunchedEffect(Unit) { t.animateTo(1f, tween(1800, easing = FastOutSlowInEasing)); delay(250); onDone() }
    Box(Modifier.fillMaxSize().background(Color.Black), contentAlignment = Alignment.Center) {
        Canvas(Modifier.size(220.dp)) {
            val c = Offset(size.width / 2, size.height / 2)
            for (i in 0..2) {
                val p = ((t.value * 1.4f) - i * 0.2f).coerceIn(0f, 1f)
                drawCircle(Color(0xFF8BCBFF).copy(alpha = (1f - p) * 0.8f), radius = size.minDimension / 2 * p, center = c, style = Stroke(width = 4f, cap = StrokeCap.Round))
            }
            drawCircle(Brush.radialGradient(listOf(Color.White, Color(0xFF8BCBFF), Color.Transparent), center = c, radius = 60f * t.value + 4f), radius = 60f * t.value + 4f, center = c)
        }
        Text("GALAXY VISION", color = Ice.copy(alpha = t.value), fontSize = 20.sp, fontWeight = FontWeight.Light, letterSpacing = 6.sp,
            modifier = Modifier.align(Alignment.BottomCenter).padding(bottom = 120.dp))
    }
}
