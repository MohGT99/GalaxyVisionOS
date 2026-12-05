package com.galaxyvision.os.vr

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.*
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
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.foundation.layout.offset
import androidx.media3.common.Player
import com.galaxyvision.os.ui.Ice
import com.galaxyvision.os.ui.home.Mode
import com.galaxyvision.os.ui.home.OsState
import com.galaxyvision.os.ui.windows.PollPlayer
import com.galaxyvision.os.ui.windows.VideoSurface
import com.galaxyvision.os.ui.windows.rememberVideoPicker
import kotlin.math.roundToInt

/**
 * Side-by-side VR cinema for a phone in a DIY headset. Each half is one eye. The virtual screen is
 * world-fixed: head yaw/pitch from the sensors move it in both eyes. No lens-distortion correction.
 */
@Composable
fun VrScreen(os: OsState) {
    val head = remember { HeadTracker(os.ctx) }
    val c = os.cinema
    val pick = rememberVideoPicker(os)
    var hud by remember { mutableStateOf(true) }

    DisposableEffect(Unit) {
        head.start(); c.enableRightEye()
        onDispose { head.stop(); c.disableRightEye() }
    }
    PollPlayer(c)
    BackHandler { os.enter(Mode.DESKTOP) }

    Row(Modifier.fillMaxSize().background(Color.Black)) {
        Eye(os, head, c.player, isRight = false, hud = hud, onToggle = { hud = !hud }, onPick = pick, modifier = Modifier.weight(1f).fillMaxHeight())
        Eye(os, head, c.rightEye, isRight = true, hud = hud, onToggle = { hud = !hud }, onPick = pick, modifier = Modifier.weight(1f).fillMaxHeight())
    }
}

@Composable
private fun Eye(
    os: OsState, head: HeadTracker, player: Player?, isRight: Boolean, hud: Boolean,
    onToggle: () -> Unit, onPick: () -> Unit, modifier: Modifier
) {
    val p = os.prefs
    var size by remember { mutableStateOf(androidx.compose.ui.unit.IntSize.Zero) }
    Box(modifier.clipToBounds().onSizeChanged { size = it }
        .background(Brush.radialGradient(listOf(Color(0xFF0E1A2E), Color.Black)))
        .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null, onClick = onToggle)) {
        val ew = size.width.toFloat(); val eh = size.height.toFloat()
        if (ew > 0f) {
            // distance 0..1 -> scale 1.3..0.6; size slider widens the screen
            val scale = 1.3f - 0.7f * p.screenDistance
            val sw = ew * (0.35f + 0.5f * p.cinemaScreenSize) * scale
            val shh = sw * 9f / 16f
            // IPD: move each eye's image center apart (+) / together (-)
            val ipdShift = (p.ipd - 0.5f) * ew * 0.25f * (if (isRight) 1f else -1f)
            Box(
                Modifier.align(Alignment.Center)
                    .offset { IntOffset((-head.yaw * ew * 0.7f + ipdShift).roundToInt(), (head.pitch * eh * 0.9f).roundToInt()) }
                    .size(with(LocalDensity.current) { sw.toDp() }, with(LocalDensity.current) { shh.toDp() })
                    .clip(RoundedCornerShape(6.dp)).background(Color.Black),
                contentAlignment = Alignment.Center
            ) {
                if (os.cinema.hasMedia && player != null) VideoSurface(player, Modifier.fillMaxSize())
                else Text("Tap, then Open video", color = Ice.copy(alpha = .6f), fontSize = 10.sp)
            }
        }
        // Exit is always visible (dim) in both eyes; back button also exits.
        Icon(Icons.Rounded.Close, "Exit VR", tint = Ice.copy(alpha = if (hud) 0.9f else 0.35f),
            modifier = Modifier.align(Alignment.BottomCenter).padding(bottom = 6.dp).size(40.dp)
                .background(Color(0x44FFFFFF), CircleShape).clickable { os.enter(Mode.DESKTOP) }.padding(8.dp))
        if (hud) {
            Row(Modifier.align(Alignment.TopCenter).padding(top = 10.dp).clip(RoundedCornerShape(20.dp)).background(Color(0x66000000)).padding(horizontal = 6.dp),
                verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(0.dp)) {
                Chip(Icons.Rounded.FolderOpen, onPick)
                Chip(if (os.cinema.isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow) { os.cinema.togglePlay() }
                Chip(Icons.Rounded.Replay10) { os.cinema.seekBy(-10_000) }
                Chip(Icons.Rounded.Forward10) { os.cinema.seekBy(10_000) }
                Chip(Icons.Rounded.CenterFocusStrong) { head.recenter() }
                Chip(Icons.Rounded.ZoomOut) { p.screenDistance = (p.screenDistance + 0.1f).coerceAtMost(1f) }
                Chip(Icons.Rounded.ZoomIn) { p.screenDistance = (p.screenDistance - 0.1f).coerceAtLeast(0f) }
                Chip(Icons.Rounded.UnfoldLess) { p.ipd = (p.ipd - 0.05f).coerceAtLeast(0f) }
                Chip(Icons.Rounded.UnfoldMore) { p.ipd = (p.ipd + 0.05f).coerceAtMost(1f) }
            }
        }
    }
}

@Composable
private fun Chip(icon: androidx.compose.ui.graphics.vector.ImageVector, onClick: () -> Unit) {
    Icon(icon, null, tint = Ice, modifier = Modifier.size(38.dp).clickable(onClick = onClick).padding(8.dp))
}
