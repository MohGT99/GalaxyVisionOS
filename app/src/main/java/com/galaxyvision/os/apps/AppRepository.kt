package com.galaxyvision.os.apps

import android.app.ActivityOptions
import android.content.Context
import android.content.Intent
import android.content.pm.ApplicationInfo
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Rect
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import com.galaxyvision.os.data.Prefs
import com.galaxyvision.os.performance.Perf
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

data class AppInfo(val pkg: String, val label: String, val category: String)

class AppRepository(private val ctx: Context, private val prefs: Prefs) {
    private val pm: PackageManager = ctx.packageManager

    /** Uses a <queries> LAUNCHER intent in the manifest (Android 11+ package visibility). */
    suspend fun loadInstalled(): List<AppInfo> = withContext(Dispatchers.IO) {
        val i = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
        pm.queryIntentActivities(i, 0)
            .map { ri ->
                val ai = ri.activityInfo.applicationInfo
                AppInfo(ri.activityInfo.packageName, ri.loadLabel(pm).toString(), categoryName(ai))
            }
            .filter { it.pkg != ctx.packageName }
            .distinctBy { it.pkg }
            .sortedBy { it.label.lowercase() }
    }

    private fun categoryName(ai: ApplicationInfo): String = when (ai.category) {
        ApplicationInfo.CATEGORY_GAME -> "Games"
        ApplicationInfo.CATEGORY_AUDIO, ApplicationInfo.CATEGORY_VIDEO, ApplicationInfo.CATEGORY_IMAGE -> "Media"
        ApplicationInfo.CATEGORY_SOCIAL -> "Social"
        ApplicationInfo.CATEGORY_NEWS -> "News"
        ApplicationInfo.CATEGORY_MAPS -> "Maps"
        ApplicationInfo.CATEGORY_PRODUCTIVITY -> "Productivity"
        else -> if (ai.flags and ApplicationInfo.FLAG_SYSTEM != 0) "System" else "Other"
    }

    suspend fun icon(pkg: String): ImageBitmap? = withContext(Dispatchers.IO) {
        Perf.iconCache.get(pkg)?.let { return@withContext it.asImageBitmap() }
        runCatching {
            val d = pm.getApplicationIcon(pkg)
            val size = if (prefs.lowMemory) 72 else 112
            val bmp = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
            d.setBounds(0, 0, size, size); d.draw(Canvas(bmp))
            Perf.iconCache.put(pkg, bmp)
            bmp.asImageBitmap()
        }.getOrNull()
    }

    /** Launches the real app. Android apps run as separate activities, not inside our windows. */
    fun launch(pkg: String, bounds: Rect? = null): Boolean {
        val intent = pm.getLaunchIntentForPackage(pkg) ?: return false
        intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        return runCatching {
            if (prefs.floatingLaunch && bounds != null) {
                // Only honored by ROMs with freeform windows enabled; otherwise opens full screen.
                ctx.startActivity(intent, ActivityOptions.makeBasic().setLaunchBounds(bounds).toBundle())
            } else ctx.startActivity(intent)
            val r = (listOf(pkg) + prefs.recents.filter { it != pkg }).take(8)
            prefs.recents = r
            true
        }.getOrDefault(false)
    }

    fun toggleFavorite(pkg: String) {
        val f = prefs.favorites.toMutableSet()
        if (!f.add(pkg)) f.remove(pkg)
        prefs.favorites = f
    }

    fun findByName(apps: List<AppInfo>, query: String): AppInfo? {
        val q = query.trim().lowercase()
        return apps.firstOrNull { it.label.lowercase() == q }
            ?: apps.firstOrNull { it.label.lowercase().startsWith(q) }
            ?: apps.firstOrNull { it.label.lowercase().contains(q) }
    }
}
