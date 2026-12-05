package com.galaxyvision.os.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape

val Ink = Color(0xFF06101F)
val Ice = Color(0xFFEAF4FF)
val GlassBase = Color(0xFF14233A)
val Accents = listOf(Color(0xFF8BCBFF), Color(0xFFB8A2FF), Color(0xFF7CE0B5), Color(0xFFFFB27A))
val AccentNames = listOf("Ice", "Violet", "Mint", "Amber")

/** Translucent "glass": tinted body + top specular sheen + light edge. (Not a true backdrop blur.) */
fun Modifier.glass(shape: Shape, opacity: Float): Modifier = this
    .clip(shape)
    .background(GlassBase.copy(alpha = opacity.coerceIn(0.15f, 0.95f)))
    .background(Brush.verticalGradient(listOf(Color.White.copy(alpha = 0.14f), Color.Transparent)))
    .border(1.dp, Brush.linearGradient(listOf(Color.White.copy(alpha = 0.38f), Color.White.copy(alpha = 0.06f))), shape)

