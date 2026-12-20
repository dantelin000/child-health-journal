package com.dantelin.healthjournal.ui

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

private val Green = Color(0xFF326F5B)

private val Light = lightColorScheme(
    primary = Green,
    onPrimary = Color.White,
    primaryContainer = Color(0xFFD5EBE1),
    onPrimaryContainer = Color(0xFF0E2A20),
    background = Color(0xFFF6F8F4),
    surface = Color(0xFFF6F8F4),
)

private val Dark = darkColorScheme(
    primary = Color(0xFF8FD0B5),
    onPrimary = Color(0xFF0E2A20),
    primaryContainer = Color(0xFF1F4A3B),
)

/** Stable colour per family member, chosen from the member id like the web calendar. */
private val MemberPalette = listOf(
    Color(0xFF2E7D6B), Color(0xFFD9534F), Color(0xFF3F6FD8), Color(0xFFE39A1D),
    Color(0xFF8E4FC2), Color(0xFF1B9AAA), Color(0xFFC2507F), Color(0xFF6B8E23),
)

fun memberColor(memberId: Long?): Color =
    if (memberId == null) Color(0xFF8A8F8C) else MemberPalette[((memberId - 1).mod(MemberPalette.size.toLong())).toInt()]

@Composable
fun HealthTheme(content: @Composable () -> Unit) {
    MaterialTheme(colorScheme = if (isSystemInDarkTheme()) Dark else Light, content = content)
}
