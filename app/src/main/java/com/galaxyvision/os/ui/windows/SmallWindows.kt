package com.galaxyvision.os.ui.windows

import android.app.Activity
import android.content.Intent
import android.net.Uri
import android.speech.RecognizerIntent
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.background
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.Send
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.galaxyvision.os.ai.Assistant
import com.galaxyvision.os.ai.Command
import com.galaxyvision.os.tracking.TrackerStatus
import com.galaxyvision.os.ui.Ice
import com.galaxyvision.os.ui.home.ChatLine
import com.galaxyvision.os.ui.home.OsState
import kotlinx.coroutines.launch

@Composable
fun AssistantWindow(os: OsState, accent: Color) {
    var input by remember { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    val list = rememberLazyListState()
    LaunchedEffect(os.chat.size) { if (os.chat.isNotEmpty()) list.animateScrollToItem(os.chat.lastIndex) }

    fun submit(text: String) {
        if (text.isBlank() || busy) return
        os.chat.add(ChatLine(true, text))
        val cmd = Assistant.parse(text)
        val local = os.run(cmd)
        if (local != null) { os.chat.add(ChatLine(false, local)); return }
        val chatText = (cmd as Command.Chat).text
        if (Assistant.configured(os.prefs)) {
            busy = true
            scope.launch {
                val ctx = "open windows: ${os.wm.windows.joinToString { it.type.title }}; hand tracking: ${os.prefs.handTracking}"
                val r = Assistant.ask(os.prefs, chatText, ctx)
                os.chat.add(ChatLine(false, r.getOrElse { "AI request failed: ${it.message}" }))
                busy = false
            }
        } else {
            os.chat.add(ChatLine(false, "I can run commands offline (open apps, windows, AR/VR, gesture help). For open-ended chat, add a provider, API key and consent in Settings → AI."))
        }
    }

    val voice = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { res ->
        os.micOn = false
        if (res.resultCode == Activity.RESULT_OK) {
            res.data?.getStringArrayListExtra(RecognizerIntent.EXTRA_RESULTS)?.firstOrNull()?.let { submit(it) }
        }
    }

    Column(Modifier.fillMaxSize()) {
        LazyColumn(Modifier.weight(1f), state = list, verticalArrangement = Arrangement.spacedBy(6.dp)) {
            items(os.chat) { m ->
                Box(Modifier.fillMaxWidth(), contentAlignment = if (m.fromUser) Alignment.CenterEnd else Alignment.CenterStart) {
                    Text(m.text, color = Ice, fontSize = 13.sp,
                        modifier = Modifier.widthIn(max = 280.dp)
                            .background(if (m.fromUser) accent.copy(alpha = .3f) else Color(0x33FFFFFF), RoundedCornerShape(16.dp))
                            .padding(10.dp))
                }
            }
        }
        Row(verticalAlignment = Alignment.CenterVertically) {
            OutlinedTextField(input, { input = it }, Modifier.weight(1f), singleLine = true, placeholder = { Text("Ask or say a command") },
                shape = RoundedCornerShape(22.dp))
            IconButton(onClick = {
                val i = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
                runCatching { os.micOn = true; voice.launch(i) }.onFailure { os.micOn = false; os.notify("No speech recognizer available") }
            }) { Icon(Icons.Rounded.Mic, "Voice", tint = Ice) }
            IconButton(onClick = { submit(input); input = "" }) { Icon(Icons.Rounded.Send, "Send", tint = accent) }
        }
    }
}

@Composable
fun GestureHelpWindow(os: OsState, accent: Color) {
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState())) {
        val status = when {
            !os.prefs.handTracking -> "Hand tracking is off. Tap Hands in the dock to enable it (asks for camera permission)."
            os.trackerStatus == TrackerStatus.ERROR -> "Tracker error: ${os.trackerMessage}"
            os.trackerStatus == TrackerStatus.TRACKING -> "Tracking ${os.handCount} hand(s)" + (if (os.latencyMs > 0) " • ${os.latencyMs} ms" else "")
            else -> "Camera on – show your hand to the ${if (os.prefs.frontCamera) "front" else "rear"} camera."
        }
        Text(status, color = accent, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
        Spacer(Modifier.height(10.dp))
        Text(Assistant.gestureHelpText, color = Ice, fontSize = 13.sp, lineHeight = 19.sp)
        Spacer(Modifier.height(10.dp))
        Text("Tip: good light and a hand ~30–50 cm from the camera work best. Touch always works too.", color = Ice.copy(alpha = .65f), fontSize = 12.sp)
    }
}

@Composable
fun BrowserWindow(accent: Color) {
    var url by remember { mutableStateOf("https://www.google.com") }
    val ctx = androidx.compose.ui.platform.LocalContext.current
    Column(Modifier.fillMaxSize()) {
        Text("Opens the page in your installed browser (Android apps can't embed other browsers' tabs).", color = Ice.copy(alpha = .7f), fontSize = 12.sp)
        Spacer(Modifier.height(10.dp))
        OutlinedTextField(url, { url = it }, label = { Text("Website URL") }, singleLine = true, modifier = Modifier.fillMaxWidth())
        Spacer(Modifier.height(8.dp))
        Button(onClick = {
            val n = if (url.startsWith("http")) url else "https://$url"
            runCatching { ctx.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(n)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
        }) { Text("Open website") }
    }
}
