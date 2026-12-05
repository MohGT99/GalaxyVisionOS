package com.galaxyvision.os.ui.home

import android.content.Context
import android.graphics.Rect
import androidx.camera.view.PreviewView
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.galaxyvision.os.ai.Assistant
import com.galaxyvision.os.ai.Command
import com.galaxyvision.os.apps.AppInfo
import com.galaxyvision.os.apps.AppRepository
import com.galaxyvision.os.cinema.CinemaPlayer
import com.galaxyvision.os.data.Prefs
import com.galaxyvision.os.spatial.SpatialWindowManager
import com.galaxyvision.os.spatial.WindowType
import com.galaxyvision.os.tracking.TrackerStatus

enum class Mode { DESKTOP, AR, VR, CINEMA }

class Notice(val id: Int, val text: String)
class ChatLine(val fromUser: Boolean, val text: String)

/** Single source of UI truth, shared by all windows. Lives as long as the Activity. */
class OsState(val ctx: Context) {
    val prefs = Prefs(ctx)
    val wm = SpatialWindowManager()
    val repo = AppRepository(ctx, prefs)
    val cinema = CinemaPlayer(ctx)

    var mode by mutableStateOf(Mode.DESKTOP)
    var dockVisible by mutableStateOf(true)
    var controlCenter by mutableStateOf(false)

    var cursorX by mutableFloatStateOf(0f)
    var cursorY by mutableFloatStateOf(0f)
    var cursorVisible by mutableStateOf(false)
    var cursorPinching by mutableStateOf(false)

    var trackerStatus by mutableStateOf(TrackerStatus.OFF)
    var trackerMessage by mutableStateOf("")
    var handCount by mutableIntStateOf(0)
    var latencyMs by mutableIntStateOf(0)

    var cameraOn by mutableStateOf(false)
    var micOn by mutableStateOf(false)
    var hasCameraPermission by mutableStateOf(false)
    var previewView: PreviewView? by mutableStateOf(null)

    var apps by mutableStateOf<List<AppInfo>>(emptyList())
    var appsLoading by mutableStateOf(false)

    val notices = mutableStateListOf<Notice>()
    val chat = mutableStateListOf(ChatLine(false, "Hi! Try “open settings”, “open cinema”, “open <app name>”, or “gesture help”."))
    private var noticeId = 0

    // Hooks set by MainActivity (permission flows live in the Activity)
    var requestCamera: (onResult: (Boolean) -> Unit) -> Unit = { it(false) }
    var onModeChanged: (Mode) -> Unit = {}

    fun notify(text: String) {
        notices.add(Notice(++noticeId, text))
        if (notices.size > 3) notices.removeAt(0)
    }

    suspend fun loadApps() {
        appsLoading = true
        apps = repo.loadInstalled()
        appsLoading = false
    }

    fun setHandTracking(on: Boolean) {
        if (!on) { prefs.handTracking = false; notify("Hand tracking off – camera released"); return }
        if (hasCameraPermission) { prefs.handTracking = true; notify("Hand tracking on. Camera frames are processed on-device only.") }
        else requestCamera { ok ->
            if (ok) { prefs.handTracking = true; notify("Hand tracking on. Camera frames are processed on-device only.") }
            else notify("Camera permission denied – hand tracking unavailable")
        }
    }

    fun enter(m: Mode) {
        if (m == Mode.AR && !hasCameraPermission) {
            requestCamera { ok -> if (ok) enter(Mode.AR) else notify("AR needs camera permission") }
            return
        }
        mode = m
        onModeChanged(m)
    }

    fun launchApp(pkg: String) {
        val f = wm.focused()
        val r = if (f != null) Rect(f.x.toInt(), f.y.toInt(), (f.x + f.w).toInt(), (f.y + f.h).toInt()) else null
        val ok = repo.launch(pkg, r)
        notify(if (ok) "Opening ${apps.firstOrNull { it.pkg == pkg }?.label ?: pkg}" else "Can't launch that app")
    }

    /** Executes a parsed assistant command; returns text to show in chat. */
    fun run(cmd: Command): String? = when (cmd) {
        is Command.OpenApp -> {
            val a = repo.findByName(apps, cmd.name)
            if (a == null) "I couldn't find an installed app called “${cmd.name}”."
            else { launchApp(a.pkg); "Opening ${a.label}." }
        }
        is Command.OpenWindow -> {
            val t = when (cmd.target) {
                "settings" -> WindowType.SETTINGS; "cinema" -> WindowType.CINEMA
                "assistant" -> WindowType.ASSISTANT; "web" -> WindowType.BROWSER
                "gestures" -> WindowType.GESTURES; "system" -> WindowType.MONITOR; else -> WindowType.LAUNCHER
            }
            wm.open(t); "Opened ${t.title}."
        }
        is Command.Mode -> {
            when (cmd.mode) { "ar" -> enter(Mode.AR); "vr" -> enter(Mode.VR); else -> enter(Mode.DESKTOP) }
            "Switching to ${cmd.mode.uppercase()}."
        }
        Command.GestureHelp -> Assistant.gestureHelpText
        Command.CloseAll -> { wm.closeAll(); "Closed all windows." }
        is Command.LowMemory -> { prefs.lowMemory = cmd.on; "Low-memory mode ${if (cmd.on) "on" else "off"}." }
        is Command.Hands -> { setHandTracking(cmd.on); "Hand tracking ${if (cmd.on) "requested" else "off"}." }
        is Command.Chat -> null
    }
}
