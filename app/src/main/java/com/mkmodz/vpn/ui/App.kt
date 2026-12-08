package com.mkmodz.vpn.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.lifecycle.viewmodel.compose.viewModel

enum class Screen { Home, Servers, Settings }

@Composable
fun App(vm: AppViewModel = viewModel()) {
    var screen by rememberSaveable { mutableStateOf(Screen.Home) }
    BackHandler(screen != Screen.Home) { screen = Screen.Home }
    Box(
        Modifier.fillMaxSize()
            .background(Brush.verticalGradient(listOf(Color(0xFF14110A), Bg, Bg)))
            .systemBarsPadding()
    ) {
        when (screen) {
            Screen.Home -> HomeScreen(vm, { screen = Screen.Servers }, { screen = Screen.Settings })
            Screen.Servers -> ServersScreen(vm) { screen = Screen.Home }
            Screen.Settings -> SettingsScreen(vm) { screen = Screen.Home }
        }
    }
}
