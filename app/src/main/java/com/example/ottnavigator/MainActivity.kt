package com.example.ottnavigator

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.lifecycle.viewmodel.compose.viewModel

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        setContent {
            MaterialTheme(colorScheme = darkColorScheme()) {
                Surface(modifier = Modifier.fillMaxSize()) {
                    App()
                }
            }
        }
    }
}

@Composable
fun App(vm: MainViewModel = viewModel()) {
    var playing by remember {
        mutableStateOf<Pair<List<Channel>, Int>?>(null)
    }

    val currentPlayback = playing

    if (currentPlayback == null) {
        HomeScreen(
            vm = vm,
            onChannelSelected = { channels, selectedIndex ->
                playing = channels to selectedIndex
            }
        )
    } else {
        PlayerScreen(
            channels = currentPlayback.first,
            initialIndex = currentPlayback.second,
            onBack = {
                playing = null
            }
        )
    }
}
