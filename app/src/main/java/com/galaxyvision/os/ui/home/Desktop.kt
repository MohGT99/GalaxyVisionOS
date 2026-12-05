package com.galaxyvision.os.ui.home

import android.content.Context
import android.os.BatteryManager
import androidx.camera.view.PreviewView
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import com.galaxyvision.os.spatial.WindowType
import com.galaxyvision.os.tracking.TrackerStatus
import com.galaxyvision.os.ui.*
import com.galaxyvision.os.ui.launcher.LauncherWindow
import com.galaxyvision.os.ui.settings.SettingsWindow
import com.galaxyvision.os.ui.windows.*
import kotlinx.coroutines.delay
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun Desktop(os: OsState, ar: Boolean, onScreenSize: (Float, Float) -> Unit) {
    val opacity = if (ar) os.prefs.arOpacity else os.prefs.glassOpacity
    val accent = Accents[os.prefs.accent.coerceIn(0, Accents.lastIndex)]
    Box(
        Modifier.fillMaxSize().onSizeChanged { os.wm.setScreen(it.width.toFloat(), it.height.toFloat()); onScreenSize(it.width.toFloat(), it.height.toFloat()) }
    ) {
        if (ar) ArBackground(os) else Backdrop(accent)

        StatusBar(os, accent)

        // windows, ordered by z
        os.wm.windows.filter { !it.minimized }.sortedBy { it.z }.forEach { w ->
            key(w.id) {
                WindowFrame(os, w, opacity) {
                    when (w.type) {
                        WindowType.LAUNCHER -> LauncherWindow(os, accent)
                        WindowType.CINEMA -> com.galaxyvision.os.ui.windows.CinemaWindow(os, accent)
                        WindowType.ASSISTANT -> AssistantWindow(os, accent)
                        WindowType.SETTINGS -> SettingsWindow(os, accent)
                        WindowType.GESTURES -> GestureHelpWindow(os, accent)
                        WindowType.BROWSER -> BrowserWindow(accent)
                        WindowType.MONITOR -> MonitorWindow(os, accent)
                    }
                }
            }
        }

        if (os.wm.windows.isEmpty()) {
            Column(Modifier.align(Alignment.Center).padding(32.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                Text("Good evening", color = Ice.copy(alpha = .7f), fontSize = 15.sp)
                Text("What would you like to explore?", color = Ice, fontSize = 24.sp, fontWeight = FontWeight.SemiBold)
                Spacer(Modifier.height(8.dp))
                Text("Open Apps from the dock. Turn on Hands to pinch, drag and swipe.", color = Ice.copy(alpha = .6f), fontSize = 12.sp)
            }
        }

        Column(Modifier.align(Alignment.BottomCenter).navigationBarsPadding().padding(bottom = 10.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            // minimized windows tray
            val mins = os.wm.windows.filter { it.minimized }
            if (mins.isNotEmpty()) {
                Row(Modifier.padding(bottom = 8.dp).glass(RoundedCornerShape(20.dp), opacity).padding(6.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    mins.forEach { m ->
                        Text(m.type.title, color = Ice, fontSize = 12.sp,
                            modifier = Modifier.clip(RoundedCornerShape(16.dp)).clickable { os.wm.restore(m) }.padding(horizontal = 12.dp, vertical = 9.dp))
                    }
                }
            }
            AnimatedVisibility(os.dockVisible, enter = slideInVertically { it } + fadeIn(), exit = slideOutVertically { it } + fadeOut()) {
                Dock(os, accent, opacity)
            }
            if (!os.dockVisible) {
                Text("Show dock", color = Ice.copy(alpha = .8f), fontSize = 12.sp,
                    modifier = Modifier.clip(RoundedCornerShape(16.dp)).background(Color(0x44FFFFFF)).clickable { os.dockVisible = true }.padding(horizontal = 14.dp, vertical = 10.dp))
            }
        }

        ControlCenter(os, accent, opacity)
        Notices(os, opacity)
        HandCursor(os, accent)
    }
}

private fun Modifier.clip(RoundedCornerShape(16.dp)) = this.then(Modifier.background(Color.Transparent, RoundedCornerShape(16.dp)))

@Composable
private fun Backdrop(accent: Color) {
    Box(Modifier.fillMaxSize().background(Brush.linearGradient(listOf(Color(0xFF06101F), Color(0xFF152A42), Color(0xFF07101C))))) {
        Box(Modifier.align(Alignment.TopStart).padding(start = 35.dp, top = 90.dp).size(170.dp).background(accent.copy(alpha = .13f), CircleShape))
        Box(Modifier.align(Alignment.BottomEnd).padding(end = 25.dp, bottom = 130.dp).size(220.dp).background(Color(0x222F78B8), CircleShape))
    }
}

@Composable
fun ArBackground(os: OsState) {
    AndroidView(
        modifier = Modifier.fillMaxSize().background(Color.Black),
        factory = { ctx ->
            PreviewView(ctx).apply {
                scaleType = PreviewView.ScaleType.FILL_CENTER
                implementationMode = PreviewView.ImplementationMode.COMPATIBLE
                os.previewView = this
            }
        },
        onRelease = { if (os.previewView === it) os.previewView = null }
    )
}

@Composable
private fun StatusBar(os: OsState, accent: Color) {
    val ctx = os.ctx
    var time by remember { mutableStateOf("") }
    var battery by remember { mutableIntStateOf(-1) }
    LaunchedEffect(Unit) {
        val fmt = SimpleDateFormat("HH:mm", Locale.getDefault())
        val bm = ctx.getSystemService(Context.BATTERY_SERVICE) as BatteryManager
        while (true) {
            time = fmt.format(Date()); battery = bm.getIntProperty(BatteryManager.BATTERY_PROPERTY_CAPACITY)
            delay(20_000)
        }
    }
    Row(
        Modifier.fillMaxWidth().statusBarsPadding().padding(horizontal = 16.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text("◉ GALAXY VISION", color = Ice, fontSize = 13.sp, fontWeight = FontWeight.Bold)
        Spacer(Modifier.weight(1f))
        val st = when {
            !os.prefs.handTracking -> "Hands off" to Color.Gray
            os.trackerStatus == TrackerStatus.TRACKING -> (if (os.cursorPinching) "Pinch" else "${os.handCount} hand${if (os.handCount > 1) "s" else ""}") to accent
            os.trackerStatus == TrackerStatus.NO_HAND -> "No hand" to Color(0xFFFFD166)
            os.trackerStatus == TrackerStatus.ERROR -> "Tracker error" to Color(0xFFFF6B6B)
            else -> "Starting…" to Color(0xFFFFD166)
        }
        Dot(st.second); Text(" ${st.first}", color = Ice, fontSize = 11.sp)
        if (os.cameraOn) { Spacer(Modifier.width(10.dp)); Dot(Color(0xFF30D158)); Text(" CAM", color = Ice, fontSize = 11.sp) }
        if (os.micOn) { Spacer(Modifier.width(10.dp)); Dot(Color(0xFFFF9F0A)); Text(" MIC", color = Ice, fontSize = 11.sp) }
        Spacer(Modifier.width(12.dp))
        Text(if (battery >= 0) "$battery%  $time" else time, color = Ice.copy(alpha = .85f), fontSize = 12.sp)
    }
}

@Composable private fun Dot(c: Color) { Box(Modifier.size(8.dp).background(c, CircleShape)) }

@Composable
private fun Dock(os: OsState, accent: Color, opacity: Float) {
    Row(
        Modifier.padding(horizontal = 8.dp).glass(RoundedCornerShape(30.dp), opacity)
            .horizontalScroll(rememberScrollState()).padding(horizontal = 8.dp, vertical = 8.dp),
        horizontalArrangement = Arrangement.spacedBy(2.dp), verticalAlignment = Alignment.CenterVertically
    ) {
        DockItem(Icons.Rounded.Apps, "Apps", accent) { os.wm.open(WindowType.LAUNCHER) }
        DockItem(Icons.Rounded.PlayCircle, "Cinema", accent) { os.wm.open(WindowType.CINEMA) }
        DockItem(Icons.Rounded.AutoAwesome, "Ask", accent) { os.wm.open(WindowType.ASSISTANT) }
        DockItem(Icons.Rounded.Language, "Web", accent) { os.wm.open(WindowType.BROWSER) }
        DockItem(Icons.Rounded.ViewInAr, "AR", accent, selected = os.mode == Mode.AR) {
            os.enter(if (os.mode == Mode.AR) Mode.DESKTOP else Mode.AR)
        }
        DockItem(Icons.Rounded.Vrpano, "VR", accent) { os.enter(Mode.VR) }
        DockItem(Icons.Rounded.PanTool, "Hands", accent, selected = os.prefs.handTracking) { os.setHandTracking(!os.prefs.handTracking) }
        DockItem(Icons.Rounded.Settings, "Settings", accent) { os.wm.open(WindowType.SETTINGS) }
        DockItem(Icons.Rounded.ExpandMore, "Hide", accent) { os.dockVisible = false }
    }
}

@Composable
private fun DockItem(icon: ImageVector, label: String, accent: Color, selected: Boolean = false, onClick: () -> Unit) {
    Column(
        Modifier.width(42.dp).height(54.dp).background(if (selected) accent.copy(alpha = .25f) else Color.Transparent, RoundedCornerShape(16.dp))
            .clickable(onClick = onClick),
        horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center
    ) {
        Icon(icon, label, tint = if (selected) accent else Ice, modifier = Modifier.size(24.dp))
        Text(label, color = Ice.copy(alpha = .8f), fontSize = 9.sp, maxLines = 1)
    }
}

@Composable
private fun Notices(os: OsState, opacity: Float) {
    Column(Modifier.fillMaxWidth().statusBarsPadding().padding(top = 34.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        os.notices.toList().forEach { n ->
            key(n.id) {
                var vis by remember { mutableStateOf(false) }
                LaunchedEffect(Unit) { vis = true; delay(3200); vis = false; delay(350); os.notices.remove(n) }
                AnimatedVisibility(vis, enter = slideInVertically { -it } + fadeIn(), exit = fadeOut()) {
                    Text(n.text, color = Ice, fontSize = 12.sp,
                        modifier = Modifier.padding(top = 6.dp, start = 24.dp, end = 24.dp).glass(RoundedCornerShape(22.dp), (opacity + 0.2f)).padding(horizontal = 16.dp, vertical = 10.dp))
                }
            }
        }
    }
}

@Composable
private fun HandCursor(os: OsState, accent: Color) {
    if (!os.cursorVisible || !os.prefs.showCursor) return
    Canvas(Modifier.fillMaxSize()) {
        val c = Offset(os.cursorX, os.cursorY)
        val p = os.cursorPinching
        drawCircle(accent.copy(alpha = .22f), radius = if (p) 26f else 34f, center = c)
        drawCircle(Color.White.copy(alpha = .9f), radius = if (p) 14f else 22f, center = c, style = androidx.compose.ui.graphics.drawscope.Stroke(width = 3f))
        drawCircle(if (p) accent else Color.White, radius = if (p) 10f else 5f, center = c)
    }
}
