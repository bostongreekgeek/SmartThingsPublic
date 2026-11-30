package com.keepgoing.app.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.ui.graphics.Color

/** Original Keep going palette. Each color has a soft light tone and a deep, low-glare dark tone. */
enum class NoteColor(val displayName: String, val light: Color, val dark: Color) {
    Default("Default", Color.Unspecified, Color.Unspecified),
    Rose("Rose", Color(0xFFF8BCB4), Color(0xFF6B2730)),
    Tangerine("Tangerine", Color(0xFFF9C99A), Color(0xFF6A3B1D)),
    Sunflower("Sunflower", Color(0xFFFFF0A8), Color(0xFF665019)),
    Mint("Mint", Color(0xFFD7F1C8), Color(0xFF2F4C34)),
    Teal("Teal", Color(0xFFB8E4D9), Color(0xFF1F5650)),
    Sky("Sky", Color(0xFFD3E8F4), Color(0xFF2B5367)),
    Ocean("Ocean", Color(0xFFB3CCEA), Color(0xFF2E405E)),
    Lavender("Lavender", Color(0xFFDCCBEF), Color(0xFF4A3862)),
    Blush("Blush", Color(0xFFF6DEE5), Color(0xFF5C3446)),
    Sand("Sand", Color(0xFFEEE4D0), Color(0xFF4C4436)),
    Graphite("Graphite", Color(0xFFE2E3E6), Color(0xFF2F3034));

    companion object {
        fun of(name: String?): NoteColor = entries.firstOrNull { it.name == name } ?: Default
    }
}

@Composable
@ReadOnlyComposable
fun NoteColor.containerColor(): Color = when {
    this == NoteColor.Default -> MaterialTheme.colorScheme.surface
    LocalDarkTheme.current -> dark
    else -> light
}

/** Swatch color used in color pickers (Default shows the surface). */
@Composable
@ReadOnlyComposable
fun NoteColor.swatch(): Color = if (this == NoteColor.Default) MaterialTheme.colorScheme.surfaceContainerHighest
else if (LocalDarkTheme.current) dark else light
