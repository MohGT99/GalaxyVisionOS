package com.galaxyvision.os.ai

import com.galaxyvision.os.data.Prefs
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL

sealed class Command {
    data class OpenApp(val name: String) : Command()
    data class OpenWindow(val target: String) : Command()   // cinema, settings, apps, gestures, assistant, web
    data class Mode(val mode: String) : Command()           // ar, vr, home
    object GestureHelp : Command()
    object CloseAll : Command()
    data class LowMemory(val on: Boolean) : Command()
    data class Hands(val on: Boolean) : Command()
    data class Chat(val text: String) : Command()
}

/** Works fully offline: local commands are parsed first; a cloud provider is optional and consent-gated. */
object Assistant {
    fun parse(input: String): Command {
        val t = input.trim().lowercase().trimEnd('.', '!', '?')
        fun rest(prefix: String) = t.removePrefix(prefix).trim()
        return when {
            t.startsWith("open ") || t.startsWith("launch ") || t.startsWith("start ") -> {
                val n = rest(t.substringBefore(' '))
                when {
                    n in listOf("settings", "setting") -> Command.OpenWindow("settings")
                    n in listOf("cinema", "video", "videos", "movies") -> Command.OpenWindow("cinema")
                    n in listOf("apps", "launcher", "app launcher") -> Command.OpenWindow("apps")
                    n in listOf("assistant", "chat") -> Command.OpenWindow("assistant")
                    n in listOf("browser", "web", "website") -> Command.OpenWindow("web")
                    n in listOf("gestures", "gesture help") -> Command.OpenWindow("gestures")
                    n in listOf("system", "monitor", "system monitor") -> Command.OpenWindow("system")
                    n in listOf("ar", "ar mode", "passthrough") -> Command.Mode("ar")
                    n in listOf("vr", "vr mode") -> Command.Mode("vr")
                    else -> Command.OpenApp(n)
                }
            }
            "gesture" in t && ("help" in t || "how" in t) -> Command.GestureHelp
            t in listOf("help", "gestures", "how do gestures work") -> Command.GestureHelp
            t.startsWith("close all") || t == "close everything" -> Command.CloseAll
            "low memory" in t || "low-memory" in t -> Command.LowMemory(!("off" in t || "disable" in t))
            "hand tracking" in t && ("on" in t || "enable" in t) -> Command.Hands(true)
            "hand tracking" in t && ("off" in t || "disable" in t) -> Command.Hands(false)
            t in listOf("go home", "home") -> Command.Mode("home")
            else -> Command.Chat(input)
        }
    }

    val gestureHelpText = """Gestures (turn on hand tracking in the dock first):
• Move your index finger – moves the cursor.
• Pinch thumb + index – select / press.
• Pinch and move – drag windows; release to drop.
• Hold an open palm ~0.7 s – open/close the Control Center.
• Swipe an open hand left/right – switch between windows.
• Pinch with both hands and move them apart/together – resize the focused window."""

    fun configured(p: Prefs) = p.aiProvider != "none" && p.apiKey().isNotBlank() && p.aiCloudConsent

    /** Optional cloud call. Sends only the typed text and a short system prompt – never camera data. */
    suspend fun ask(p: Prefs, userText: String, context: String): Result<String> = withContext(Dispatchers.IO) {
        runCatching {
            val sys = "You are the assistant inside Galaxy Vision OS, a spatial launcher for Android. Be brief. Context: $context"
            val anthropic = p.aiProvider == "anthropic"
            val base = p.aiBaseUrl.trimEnd('/')
            val url = URL(if (anthropic) "$base/messages" else "$base/chat/completions")
            val body = if (anthropic) JSONObject()
                .put("model", p.aiModel).put("max_tokens", 400).put("system", sys)
                .put("messages", JSONArray().put(JSONObject().put("role", "user").put("content", userText)))
            else JSONObject().put("model", p.aiModel).put("max_tokens", 400).put("messages", JSONArray()
                .put(JSONObject().put("role", "system").put("content", sys))
                .put(JSONObject().put("role", "user").put("content", userText)))
            val c = url.openConnection() as HttpURLConnection
            c.requestMethod = "POST"; c.connectTimeout = 15000; c.readTimeout = 30000; c.doOutput = true
            c.setRequestProperty("Content-Type", "application/json")
            if (anthropic) { c.setRequestProperty("x-api-key", p.apiKey()); c.setRequestProperty("anthropic-version", "2023-06-01") }
            else c.setRequestProperty("Authorization", "Bearer ${p.apiKey()}")
            c.outputStream.use { it.write(body.toString().toByteArray()) }
            val code = c.responseCode
            val txt = (if (code in 200..299) c.inputStream else c.errorStream).bufferedReader().use { it.readText() }
            if (code !in 200..299) error("HTTP $code: ${txt.take(160)}")
            val j = JSONObject(txt)
            if (anthropic) j.getJSONArray("content").getJSONObject(0).getString("text")
            else j.getJSONArray("choices").getJSONObject(0).getJSONObject("message").getString("content")
        }
    }
}
