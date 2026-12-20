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

@Composable
fun App(repository: Repository, platform: PlatformActions, navigator: Navigator = remember { Navigator() }) {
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
fun LockScreen(onUnlock: () -> Unit) {
    HealthTheme {
        Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
            Column(
                Modifier.fillMaxSize().padding(32.dp),
                verticalArrangement = Arrangement.Center,
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Icon(Icons.Default.Lock, null, tint = MaterialTheme.colorScheme.primary)
                Text("家庭健康记录已锁定", style = MaterialTheme.typography.titleLarge, modifier = Modifier.padding(16.dp))
                Text("用指纹、面容或手机锁屏密码解锁。", style = MaterialTheme.typography.bodyMedium)
                Button(onClick = onUnlock, modifier = Modifier.padding(top = 24.dp)) { Text("解锁") }
            }
        }
    }
}
