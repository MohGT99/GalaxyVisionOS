package com.galaxyvision.os.ui.windows

import androidx.activity.compose.BackHandler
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.galaxyvision.os.performance.Perf
import com.galaxyvision.os.ui.Accents
import com.galaxyvision.os.ui.Ice
import com.galaxyvision.os.ui.home.Mode
import com.galaxyvision.os.ui.home.OsState

/** Dark cinema room with a large floating screen. Tap to show/hide controls. */
@Composable
fun CinemaFullscreen(os: OsState) {
    val c = os.cinema
    val accent = Accents[os.prefs.accent.coerceIn(0, Accents.lastIndex)]
    val player = remember { c.ensure(Perf.maxVideoHeight(os.prefs)) }
    val pick = rememberVideoPicker(os)
    var hud by remember { mutableStateOf(true) }
    PollPlayer(c)
    BackHandler { os.enter(Mode.DESKTOP) }

    Box(Modifier.fillMaxSize().background(Brush.radialGradient(listOf(Color(0xFF0B1424), Color.Black)))
        .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) { hud = !hud }) {
        BoxWithConstraints(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            val frac = 0.45f + 0.55f * os.prefs.cinemaScreenSize
            val w = maxWidth * frac
            val h = w * 9f / 16f
            val fitH = if (h > maxHeight * 0.9f) maxHeight * 0.9f else h
            Box(Modifier.size(fitH * 16f / 9f, fitH).clip(RoundedCornerShape(10.dp)).background(Color.Black), contentAlignment = Alignment.Center) {
                if (c.hasMedia) VideoSurface(player, Modifier.fillMaxSize())
                else Text("Tap to show controls, then Open", color = Ice.copy(alpha = .6f), fontSize = 12.sp)
            }
        }
        if (hud) {
            Column(Modifier.align(Alignment.BottomCenter).fillMaxWidth().background(Color(0x99000000)).padding(12.dp).navigationBarsPadding()) {
                CinemaControls(os, accent, showSize = true)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilledTonalButton(onClick = pick) { Text("Open video") }
                    FilledTonalButton(onClick = { os.enter(Mode.VR) }, enabled = c.hasMedia) { Text("VR split-screen") }
                    FilledTonalButton(onClick = { os.enter(Mode.DESKTOP) }) { Text("Exit") }
                }
            }
        }
    }
}
