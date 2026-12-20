package com.dantelin.healthjournal.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.dantelin.healthjournal.data.Repository
import com.dantelin.healthjournal.i18n.LocalStrings
import com.dantelin.healthjournal.i18n.Strings
import androidx.compose.runtime.CompositionLocalProvider

@Composable
fun App(
    repository: Repository,
    platform: PlatformActions,
    strings: Strings,
    navigator: Navigator = remember { Navigator() },
) = CompositionLocalProvider(LocalStrings provides strings) {
    HealthTheme {
        Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
            when (val screen = navigator.current) {
                Screen.Home -> HomeScreen(repository, navigator)
                is Screen.Edit -> EditScreen(repository, platform, navigator, screen)
                Screen.History -> HistoryScreen(repository, navigator)
                Screen.Sleep -> SleepScreen(repository, navigator)
                Screen.Settings -> SettingsScreen(repository, platform, navigator)
                is Screen.MemberEdit -> MemberEditScreen(repository, navigator, screen.memberId)
                Screen.Transfer -> TransferScreen(platform, navigator)
            }
        }
    }
}

@Composable
fun LockScreen(strings: Strings, onUnlock: () -> Unit) {
    val s = strings
    HealthTheme {
        Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
            Column(
                Modifier.fillMaxSize().padding(32.dp),
                verticalArrangement = Arrangement.Center,
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Icon(Icons.Default.Lock, null, tint = MaterialTheme.colorScheme.primary)
                Text(s.lockedTitle, style = MaterialTheme.typography.titleLarge, modifier = Modifier.padding(16.dp))
                Text(s.lockedBody, style = MaterialTheme.typography.bodyMedium)
                Button(onClick = onUnlock, modifier = Modifier.padding(top = 24.dp)) { Text(s.unlock) }
            }
        }
    }
}
