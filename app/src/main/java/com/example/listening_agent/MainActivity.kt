package com.example.listening_agent

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CloudUpload
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.Icon
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import com.example.listening_agent.ui.history.HistoryScreen
import com.example.listening_agent.ui.home.HomeScreen
import com.example.listening_agent.ui.settings.SettingsScreen
import com.example.listening_agent.ui.theme.Listening_AgentTheme
import com.example.listening_agent.ui.upload.UploadMonitorScreen

private enum class TabScreen(val label: String, val icon: androidx.compose.ui.graphics.vector.ImageVector) {
    HOME("Home", Icons.Filled.Home),
    HISTORY("History", Icons.Filled.History),
    UPLOADS("Uploads", Icons.Filled.CloudUpload),
    SETTINGS("Settings", Icons.Filled.Settings),
}

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            Listening_AgentTheme {
                var currentTab by remember { mutableStateOf(TabScreen.HOME) }

                Scaffold(
                    bottomBar = {
                        NavigationBar {
                            TabScreen.entries.forEach { tab ->
                                NavigationBarItem(
                                    selected = currentTab == tab,
                                    onClick = { currentTab = tab },
                                    icon = { Icon(tab.icon, contentDescription = tab.label) },
                                    label = { Text(tab.label) },
                                )
                            }
                        }
                    },
                ) { innerPadding ->
                    val modifier = Modifier
                        .fillMaxSize()
                        .padding(innerPadding)

                    when (currentTab) {
                        TabScreen.HOME -> HomeScreen(
                            modifier = modifier,
                            onOpenSettings = { currentTab = TabScreen.SETTINGS },
                        )
                        TabScreen.HISTORY -> HistoryScreen(
                            modifier = modifier,
                        )
                        TabScreen.UPLOADS -> UploadMonitorScreen(
                            modifier = modifier,
                        )
                        TabScreen.SETTINGS -> SettingsScreen(
                            modifier = modifier,
                        )
                    }
                }
            }
        }
    }
}
