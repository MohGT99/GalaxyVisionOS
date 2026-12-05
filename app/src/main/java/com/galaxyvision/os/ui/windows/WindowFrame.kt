package com.galaxyvision.os.ui.windows

import androidx.compose.animation.core.snap
import androidx.compose.animation.core.tween
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.clickable
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.DragHandle
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.galaxyvision.os.performance.Perf
import com.galaxyvision.os.spatial.SpatialWindow
import com.galaxyvision.os.ui.Ice
import com.galaxyvision.os.ui.glass
import com.galaxyvision.os.ui.home.OsState
import kotlinx.coroutines.delay
import kotlin.math.roundToInt

@Composable
fun WindowFrame(os: OsState, w: SpatialWindow, opacity: Float, content: @Composable () -> Unit) {
    val dens = LocalDensity.current
    val ms = Perf.animMillis(os.prefs)
    val spec = if (w.dragging) snap<Float>() else tween<Float>(ms)
    val ax by animateFloatAsState(w.x, spec, label = "x")
    val ay by animateFloatAsState(w.y, spec, label = "y")
    val aw by animateFloatAsState(w.w, if (w.dragging) snap() else tween(ms), label = "w")
    val ah by animateFloatAsState(w.h, if (w.dragging) snap() else tween(ms), label = "h")

    var shown by remember { mutableStateOf(false) }
    var closing by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) { shown = true }
    LaunchedEffect(closing) { if (closing) { delay(ms.toLong()); os.wm.close(w) } }
    val appear by animateFloatAsState(if (shown && !closing) 1f else 0f, tween(ms), label = "appear")
    val focused = os.wm.focusedId == w.id
    val shape = RoundedCornerShape(if (w.maximized) 0.dp else 28.dp)

    Box(
        Modifier
            .offset { IntOffset(ax.roundToInt(), ay.roundToInt()) }
            .size(with(dens) { aw.toDp() }, with(dens) { ah.toDp() })
            .graphicsLayer {
                val s = 0.88f + 0.12f * appear
                scaleX = s; scaleY = s; alpha = appear * (if (focused) 1f else 0.92f)
                shadowElevation = if (focused) 36f else 14f
                this.shape = shape; clip = false
            }
            .glass(shape, opacity)
            // dynamic lighting: a soft highlight follows the hand cursor across the glass
            .drawBehind {
                if (os.cursorVisible) {
                    val c = Offset(os.cursorX - w.x, os.cursorY - w.y)
                    drawCircle(
                        Brush.radialGradient(listOf(Color.White.copy(alpha = 0.16f), Color.Transparent), center = c, radius = 280f),
                        radius = 280f, center = c
                    )
                }
            }
            .pointerInput(Unit) { // bring to front on any press, without consuming it
                awaitPointerEventScope {
                    while (true) {
                        val e = awaitPointerEvent(PointerEventPass.Initial)
                        if (e.type == PointerEventType.Press) os.wm.focus(w)
                    }
                }
            }
    ) {
        Column(Modifier.fillMaxSize()) {
            // ---- title bar: drag handle + window controls ----
            Row(
                Modifier.fillMaxWidth().height(48.dp)
                    .pointerInput(Unit) {
                        detectDragGestures(
                            onDragStart = { w.dragging = true; os.wm.focus(w) },
                            onDragEnd = { w.dragging = false },
                            onDragCancel = { w.dragging = false }
                        ) { change, drag -> change.consume(); os.wm.move(w, drag.x, drag.y) }
                    }
                    .padding(horizontal = 10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                TrafficLight(Color(0xFFFF5F57)) { closing = true }
                Spacer(Modifier.width(8.dp))
                TrafficLight(Color(0xFFFEBC2E)) { os.wm.minimize(w) }
                Spacer(Modifier.width(8.dp))
                TrafficLight(Color(0xFF28C840)) { os.wm.toggleMaximize(w) }
                Spacer(Modifier.weight(1f))
                Text(w.type.title, color = Ice, fontWeight = FontWeight.SemiBold, fontSize = 15.sp)
                Spacer(Modifier.weight(1f))
                Icon(Icons.Rounded.DragHandle, null, tint = Ice.copy(alpha = 0.5f))
            }
            Box(Modifier.weight(1f).fillMaxWidth().padding(start = 12.dp, end = 12.dp, bottom = 12.dp)) { content() }
        }
        // ---- resize handle (bottom-right) ----
        if (!w.maximized) {
            Box(
                Modifier.align(Alignment.BottomEnd).size(44.dp)
                    .pointerInput(Unit) {
                        detectDragGestures(
                            onDragStart = { w.dragging = true; os.wm.focus(w) },
                            onDragEnd = { w.dragging = false },
                            onDragCancel = { w.dragging = false }
                        ) { change, drag -> change.consume(); os.wm.resize(w, drag.x, drag.y) }
                    },
                contentAlignment = Alignment.BottomEnd
            ) {
                Box(Modifier.padding(10.dp).size(14.dp).background(Ice.copy(alpha = 0.45f), RoundedCornerShape(topStart = 14.dp, topEnd = 2.dp, bottomStart = 2.dp, bottomEnd = 8.dp)))
            }
        }
    }
}

@Composable
private fun TrafficLight(color: Color, onClick: () -> Unit) {
    // 34dp touch target (big enough for hand-cursor pinch), 16dp visual dot
    Box(Modifier.size(34.dp).clickable(onClick = onClick), contentAlignment = Alignment.Center) {
        Box(Modifier.size(16.dp).background(color, CircleShape))
    }
}
