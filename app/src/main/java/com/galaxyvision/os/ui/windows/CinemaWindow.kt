package com.galaxyvision.os.ui.windows

import android.net.Uri
import android.provider.OpenableColumns
import android.view.LayoutInflater
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.media3.common.Player
import androidx.media3.ui.PlayerView
import com.galaxyvision.os.cinema.CinemaPlayer
import com.galaxyvision.os.performance.Perf
import com.galaxyvision.os.ui.Ice
import com.galaxyvision.os.ui.home.Mode
import com.galaxyvision.os.ui.home.OsState
import kotlinx.coroutines.delay

/** Video surface bound to an ExoPlayer; releases the binding when it leaves composition. */
@Composable
fun VideoSurface(player: Player?, modifier: Modifier = Modifier) {
    AndroidView(
        modifier = modifier,
        factory = { ctx -> PlayerView(ctx).apply { useController = false; setShutterBackgroundColor(android.graphics.Color.BLACK) } },
        update = { it.player = player },
        onRelease = { it.player = null }
    )
}

fun fmt(ms: Long): String { val s = (ms / 1000).coerceAtLeast(0); return "%d:%02d".format(s / 60, s % 60) }

@Composable
fun PollPlayer(c: CinemaPlayer) { LaunchedEffect(Unit) { while (true) { c.poll(); delay(250) } } }

@Composable
fun rememberVideoPicker(os: OsState): () -> Unit {
    val ctx = LocalContext.current
    val l = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri: Uri? ->
        if (uri != null) {
            val name = runCatching {
                ctx.contentResolver.query(uri, null, null, null, null)?.use { c -> if (c.moveToFirst()) c.getString(c.getColumnIndexOrThrow(OpenableColumns.DISPLAY_NAME)) else null }
            }.getOrNull() ?: "Video"
            os.cinema.load(uri, name, Perf.maxVideoHeight(os.prefs))
        }
    }
    return { l.launch(arrayOf("video/*")) }
}

@Composable
fun CinemaControls(os: OsState, accent: Color, showSize: Boolean) {
    val c = os.cinema
    Column {
        Slider(
            value = if (c.durationMs > 0) c.positionMs.toFloat() / c.durationMs else 0f,
            onValueChange = { c.seekTo((it * c.durationMs).toLong()) },
            modifier = Modifier.fillMaxWidth().height(32.dp)
        )
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
            Text("${fmt(c.positionMs)} / ${fmt(c.durationMs)}", color = Ice, fontSize = 11.sp)
            Row(verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClick = { c.seekBy(-10_000) }) { Icon(Icons.Rounded.Replay10, "Back 10s", tint = Ice) }
                IconButton(onClick = { c.togglePlay() }) { Icon(if (c.isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow, "Play/Pause", tint = accent, modifier = Modifier.size(34.dp)) }
                IconButton(onClick = { c.seekBy(10_000) }) { Icon(Icons.Rounded.Forward10, "Forward 10s", tint = Ice) }
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Rounded.VolumeUp, null, tint = Ice, modifier = Modifier.size(18.dp))
                Slider(c.volume, { c.setVol(it) }, Modifier.width(90.dp).height(32.dp))
            }
        }
        if (showSize) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("Screen size", color = Ice.copy(alpha = .7f), fontSize = 11.sp)
                Slider(os.prefs.cinemaScreenSize, { os.prefs.cinemaScreenSize = it }, Modifier.weight(1f).height(32.dp))
            }
        }
    }
}

@Composable
fun CinemaWindow(os: OsState, accent: Color) {
    val c = os.cinema
    val pick = rememberVideoPicker(os)
    var url by remember { mutableStateOf("") }
    // Create the player lazily and keep it (video continues if the window is minimized only if composed).
    val player = remember { c.ensure(Perf.maxVideoHeight(os.prefs)) }
    PollPlayer(c)
    Column(Modifier.fillMaxSize()) {
        Box(Modifier.fillMaxWidth().weight(1f).clip(RoundedCornerShape(16.dp)).background(Color.Black), contentAlignment = Alignment.Center) {
            if (c.hasMedia) VideoSurface(player, Modifier.fillMaxSize())
            else Text("Open a local video or paste a direct video URL", color = Ice.copy(alpha = .6f), fontSize = 12.sp)
        }
        Spacer(Modifier.height(4.dp))
        CinemaControls(os, accent, showSize = false)
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
            FilledTonalButton(onClick = pick, contentPadding = PaddingValues(horizontal = 10.dp)) { Icon(Icons.Rounded.FolderOpen, null); Spacer(Modifier.width(4.dp)); Text("Open", fontSize = 12.sp) }
            FilledTonalButton(onClick = { os.enter(Mode.CINEMA) }, enabled = c.hasMedia, contentPadding = PaddingValues(horizontal = 10.dp)) { Icon(Icons.Rounded.Fullscreen, null); Text("Cinema", fontSize = 12.sp) }
            FilledTonalButton(onClick = { os.enter(Mode.VR) }, enabled = c.hasMedia, contentPadding = PaddingValues(horizontal = 10.dp)) { Icon(Icons.Rounded.Vrpano, null); Text("VR", fontSize = 12.sp) }
        }
        Row(verticalAlignment = Alignment.CenterVertically) {
            OutlinedTextField(url, { url = it }, Modifier.weight(1f), singleLine = true, placeholder = { Text("Direct video URL (https)") })
            TextButton(onClick = {
                if (url.startsWith("http")) c.load(Uri.parse(url), url.substringAfterLast('/'), Perf.maxVideoHeight(os.prefs))
                else os.notify("Enter a full https:// video link")
            }) { Text("Play") }
        }
    }
}
