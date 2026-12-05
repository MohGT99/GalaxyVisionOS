package com.galaxyvision.os.ui.settings

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.galaxyvision.os.performance.SystemInfo
import com.galaxyvision.os.spatial.WindowType
import com.galaxyvision.os.ui.AccentNames
import com.galaxyvision.os.ui.Accents
import com.galaxyvision.os.ui.Ice
import com.galaxyvision.os.ui.home.Mode
import com.galaxyvision.os.ui.home.OsState

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun SettingsWindow(os: OsState, accent: Color) {
    val p = os.prefs
    var apiKey by remember { mutableStateOf("") }
    var confirmReset by remember { mutableStateOf(false) }

    LazyColumn(Modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        item { Header("Hand tracking") }
        item { SwitchRow("Hand tracking (uses camera)", p.handTracking) { os.setHandTracking(it) } }
        item { SliderRow("Gesture sensitivity", p.sensitivity) { p.sensitivity = it } }
        item { ChipsRow("Camera", listOf("Front", "Rear"), if (p.frontCamera) 0 else 1) { p.frontCamera = it == 0 } }
        item { ChipsRow("Tracking FPS", listOf("15", "24", "30"), listOf(15, 24, 30).indexOf(p.trackingFps).coerceAtLeast(0)) { p.trackingFps = listOf(15, 24, 30)[it] } }
        item { ChipsRow("Camera resolution", listOf("320×240", "480×360", "640×480"), p.cameraRes, enabled = !p.lowMemory) { p.cameraRes = it } }
        item { SwitchRow("Show hand cursor", p.showCursor) { p.showCursor = it } }

        item { Header("Performance") }
        item { SwitchRow("Low-memory mode (320×240, ≤24 FPS, short animations, 720p video)", p.lowMemory) { p.lowMemory = it } }
        item { SwitchRow("Try floating launch for apps (needs freeform windows)", p.floatingLaunch) { p.floatingLaunch = it } }

        item { Header("Modes") }
        item {
            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                FilledTonalButton({ os.enter(Mode.AR) }) { Text("AR mode") }
                FilledTonalButton({ os.enter(Mode.VR) }) { Text("VR mode") }
                FilledTonalButton({ os.enter(Mode.CINEMA) }) { Text("Cinema") }
                FilledTonalButton({ os.wm.open(WindowType.MONITOR) }) { Text("System monitor") }
            }
        }
        item { SliderRow("AR interface opacity", p.arOpacity) { p.arOpacity = it } }
        item { SliderRow("VR IPD spacing", p.ipd) { p.ipd = it } }
        item { SliderRow("VR screen distance", p.screenDistance) { p.screenDistance = it } }
        item { SliderRow("Cinema screen size", p.cinemaScreenSize) { p.cinemaScreenSize = it } }

        item { Header("Appearance & sound") }
        item { SliderRow("Glass opacity", p.glassOpacity) { p.glassOpacity = it } }
        item { ChipsRow("Accent", AccentNames, p.accent) { p.accent = it } }
        item { SwitchRow("UI sounds", p.uiSounds) { p.uiSounds = it } }

        item { Header("Assistant (optional)") }
        item { ChipsRow("Provider", listOf("None", "OpenAI-compatible", "Anthropic"), listOf("none", "openai", "anthropic").indexOf(p.aiProvider).coerceAtLeast(0)) {
            p.aiProvider = listOf("none", "openai", "anthropic")[it]
            p.aiBaseUrl = if (it == 2) "https://api.anthropic.com/v1" else if (it == 1) "https://api.openai.com/v1" else p.aiBaseUrl
            p.aiModel = if (it == 2) "claude-sonnet-4-5" else if (it == 1) "gpt-4o-mini" else p.aiModel
        } }
        item { OutlinedTextField(p.aiBaseUrl, { p.aiBaseUrl = it }, Modifier.fillMaxWidth(), label = { Text("API endpoint (https)") }, singleLine = true) }
        item { OutlinedTextField(p.aiModel, { p.aiModel = it }, Modifier.fillMaxWidth(), label = { Text("Model") }, singleLine = true) }
        item {
            OutlinedTextField(apiKey, { apiKey = it }, Modifier.fillMaxWidth(), label = { Text(if (p.apiKey().isNotBlank()) "API key (saved – type to replace)" else "API key") },
                singleLine = true, visualTransformation = PasswordVisualTransformation())
        }
        item {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Button({ if (p.secureStorageAvailable) { p.setApiKey(apiKey.trim()); apiKey = ""; os.notify("API key saved (encrypted)") } else os.notify("Secure storage unavailable on this device") }) { Text("Save key") }
                OutlinedButton({ p.setApiKey(""); os.notify("API key removed") }) { Text("Remove key") }
            }
        }
        item { SwitchRow("I consent to sending my typed assistant messages to this provider", p.aiCloudConsent) { p.aiCloudConsent = it } }

        item { Header("Privacy") }
        item { Note("Hand tracking runs on-device with MediaPipe. Camera frames are never saved or uploaded. The camera starts only after you enable Hands or AR, and the CAM indicator shows whenever it is active. The assistant sends only text you type, and only with consent above.") }

        item { Header("Device") }
        item { Column { SystemInfo.deviceLines(os.ctx).forEach { Note(it) } } }

        item { Header("About") }
        item { Note("Galaxy Vision OS 0.2.0. Windows here are in-app Compose windows. Apps from the launcher open as normal Android apps; Android does not let this app float or control other apps' windows without special system permissions.") }
        item {
            if (!confirmReset) OutlinedButton({ confirmReset = true }) { Text("Reset all settings") }
            else Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                Text("Really reset?", color = Ice)
                Button({ p.resetAll(); confirmReset = false; os.notify("Settings reset – restart the app to apply everything") }) { Text("Yes, reset") }
                TextButton({ confirmReset = false }) { Text("Cancel") }
            }
        }
        item { Spacer(Modifier.height(30.dp)) }
    }
}

@Composable private fun Header(t: String) { Text(t.uppercase(), color = Ice.copy(alpha = .6f), fontSize = 11.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(top = 10.dp)) }
@Composable private fun Note(t: String) { Text(t, color = Ice.copy(alpha = .75f), fontSize = 12.sp, lineHeight = 17.sp) }

@Composable
private fun SwitchRow(label: String, v: Boolean, onChange: (Boolean) -> Unit) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Text(label, color = Ice, fontSize = 13.sp, modifier = Modifier.weight(1f))
        Switch(v, onChange)
    }
}

@Composable
private fun SliderRow(label: String, v: Float, onChange: (Float) -> Unit) {
    Column { Text(label, color = Ice, fontSize = 13.sp); Slider(v, onChange, Modifier.height(32.dp)) }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ChipsRow(label: String, options: List<String>, selected: Int, enabled: Boolean = true, onSelect: (Int) -> Unit) {
    Column {
        Text(label, color = Ice, fontSize = 13.sp)
        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            options.forEachIndexed { i, o -> FilterChip(selected == i, { onSelect(i) }, label = { Text(o, fontSize = 12.sp) }, enabled = enabled) }
        }
    }
}
