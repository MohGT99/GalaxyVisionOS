package com.galaxyvision.os.ui.launcher

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.Image
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.galaxyvision.os.ui.Ice
import com.galaxyvision.os.ui.home.OsState

@OptIn(ExperimentalFoundationApi::class, ExperimentalMaterial3Api::class)
@Composable
fun LauncherWindow(os: OsState, accent: Color) {
    LaunchedEffect(Unit) { if (os.apps.isEmpty()) os.loadApps() }
    var query by remember { mutableStateOf("") }
    var cat by remember { mutableStateOf("All") }
    val favs = os.prefs.favorites
    val recents = os.prefs.recents
    val cats = remember(os.apps) { listOf("All", "Favorites", "Recent") + os.apps.map { it.category }.distinct().sorted() }

    val shown = remember(os.apps, query, cat, favs, recents) {
        val base = when (cat) {
            "All" -> os.apps
            "Favorites" -> os.apps.filter { it.pkg in favs }
            "Recent" -> recents.mapNotNull { r -> os.apps.firstOrNull { it.pkg == r } }
            else -> os.apps.filter { it.category == cat }
        }
        if (query.isBlank()) base else base.filter { it.label.contains(query, ignoreCase = true) }
    }

    Column(Modifier.fillMaxSize()) {
        OutlinedTextField(
            value = query, onValueChange = { query = it }, singleLine = true,
            placeholder = { Text("Search apps") }, modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(20.dp)
        )
        LazyRow(Modifier.padding(vertical = 6.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            items(cats) { c -> FilterChip(selected = cat == c, onClick = { cat = c }, label = { Text(c, fontSize = 12.sp) }) }
        }
        if (os.appsLoading) Text("Loading apps…", color = Ice.copy(alpha = .7f))
        else if (shown.isEmpty()) Text(if (cat == "Favorites") "Long-press (or pinch-hold) an app to favorite it." else "No apps found.", color = Ice.copy(alpha = .7f), fontSize = 12.sp)
        LazyVerticalGrid(GridCells.Adaptive(78.dp), Modifier.weight(1f), horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            items(shown, key = { it.pkg }) { app ->
                val icon by produceState<ImageBitmap?>(null, app.pkg) { value = os.repo.icon(app.pkg) }
                Column(
                    Modifier.clip(RoundedCornerShape(18.dp))
                        .combinedClickable(onClick = { os.launchApp(app.pkg) }, onLongClick = { os.repo.toggleFavorite(app.pkg); os.notify(if (app.pkg in os.prefs.favorites) "Added to favorites" else "Removed from favorites") })
                        .padding(6.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Box(Modifier.size(54.dp), contentAlignment = Alignment.Center) {
                        icon?.let { Image(it, app.label, Modifier.fillMaxSize()) }
                        if (app.pkg in favs) Icon(Icons.Rounded.Star, null, tint = accent, modifier = Modifier.align(Alignment.TopEnd).size(16.dp))
                    }
                    Text(app.label, color = Ice, fontSize = 11.sp, maxLines = 1, overflow = TextOverflow.Ellipsis, textAlign = TextAlign.Center)
                }
            }
        }
    }
}
