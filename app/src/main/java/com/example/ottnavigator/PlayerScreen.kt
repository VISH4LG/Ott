package com.example.ottnavigator

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.content.pm.ActivityInfo
import android.os.Build
import android.view.View
import android.view.WindowManager
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.DefaultDataSource
import androidx.media3.datasource.DefaultHttpDataSource
import androidx.media3.datasource.HttpDataSource
import androidx.media3.exoplayer.DefaultLoadControl
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import androidx.media3.exoplayer.upstream.DefaultLoadErrorHandlingPolicy
import androidx.media3.ui.AspectRatioFrameLayout
import androidx.media3.ui.PlayerView
import kotlinx.coroutines.delay

private fun Context.findActivity(): Activity? {
    var c: Context = this
    while (c is ContextWrapper) {
        if (c is Activity) return c
        c = c.baseContext
    }
    return null
}

@androidx.annotation.OptIn(UnstableApi::class)
@Composable
fun PlayerScreen(channels: List<Channel>, startIndex: Int, onBack: () -> Unit) {
    val ctx = LocalContext.current
    var index by remember { mutableIntStateOf(startIndex) }
    var barVisible by remember { mutableStateOf(true) }
    var resize by remember { mutableIntStateOf(AspectRatioFrameLayout.RESIZE_MODE_FIT) }

    // auto-retry state
    var retryToken by remember { mutableIntStateOf(0) }
    var retryCount by remember { mutableIntStateOf(0) }
    var reconnecting by remember { mutableStateOf(false) }
    var lastError by remember { mutableStateOf<String?>(null) }
    var buffering by remember { mutableStateOf(false) }

    // Full screen + landscape while the player is open
    val activity = ctx.findActivity()
    DisposableEffect(activity) {
        val window = activity?.window
        if (activity == null || window == null) {
            return@DisposableEffect onDispose { }
        }
        val prevOrientation = activity.requestedOrientation
        WindowCompat.setDecorFitsSystemWindows(window, false)
        if (Build.VERSION.SDK_INT >= 28) {
            val lp = window.attributes
            lp.layoutInDisplayCutoutMode =
                WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES
            window.attributes = lp
        }
        val controller = WindowCompat.getInsetsController(window, window.decorView)
        controller.systemBarsBehavior =
            WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
        controller.hide(WindowInsetsCompat.Type.systemBars())
        activity.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE
        onDispose {
            controller.show(WindowInsetsCompat.Type.systemBars())
            WindowCompat.setDecorFitsSystemWindows(window, true)
            activity.requestedOrientation = prevOrientation
        }
    }

    val player = remember {
        val http = DefaultHttpDataSource.Factory()
            .setAllowCrossProtocolRedirects(true)
            .setConnectTimeoutMs(15_000)
            .setReadTimeoutMs(15_000)
            .setUserAgent(USER_AGENT)
        val sourceFactory = DefaultMediaSourceFactory(DefaultDataSource.Factory(ctx, http))
            .setLoadErrorHandlingPolicy(DefaultLoadErrorHandlingPolicy(10))
        val loadControl = DefaultLoadControl.Builder()
            .setBufferDurationsMs(15_000, 50_000, 2_500, 5_000)
            .build()
        ExoPlayer.Builder(ctx)
            .setMediaSourceFactory(sourceFactory)
            .setLoadControl(loadControl)
            .build()
            .apply { playWhenReady = true }
    }

    DisposableEffect(player) {
        val l = object : Player.Listener {
            override fun onPlaybackStateChanged(state: Int) {
                buffering = state == Player.STATE_BUFFERING
                when (state) {
                    Player.STATE_READY -> {
                        retryCount = 0
                        reconnecting = false
                        lastError = null
                    }
                    Player.STATE_ENDED -> {
                        // a live stream that "ends" has dropped: reconnect
                        if (player.duration == C.TIME_UNSET) {
                            retryCount++
                            retryToken++
                        }
                    }
                }
            }

            override fun onPlayerError(e: PlaybackException) {
                if (e.errorCode == PlaybackException.ERROR_CODE_BEHIND_LIVE_WINDOW) {
                    player.seekToDefaultPosition()
                    player.prepare()
                    return
                }
                val c = e.cause
                lastError = if (c is HttpDataSource.InvalidResponseCodeException)
                    "HTTP ${c.responseCode}" else e.errorCodeName
                retryCount++
                retryToken++
            }
        }
        player.addListener(l)
        onDispose { player.removeListener(l); player.release() }
    }

    // load the selected channel
    LaunchedEffect(index) {
        reconnecting = false
        lastError = null
        player.setMediaItem(MediaItem.fromUri(channels[index].url))
        player.prepare()
    }

    // background retry with growing delay
    LaunchedEffect(retryToken) {
        if (retryToken == 0) return@LaunchedEffect
        reconnecting = true
        delay((1500L * retryCount).coerceIn(1000L, 8000L))
        player.setMediaItem(MediaItem.fromUri(channels[index].url))
        player.prepare()
    }

    // stuck buffering for 15s -> reconnect
    LaunchedEffect(buffering, retryToken) {
        if (buffering) {
            delay(15_000)
            retryCount++
            retryToken++
        }
    }

    fun next() { retryCount = 0; retryToken = 0; index = (index + 1) % channels.size }
    fun prev() { retryCount = 0; retryToken = 0; index = (index - 1 + channels.size) % channels.size }

    BackHandler(onBack = onBack)

    Box(
        Modifier.fillMaxSize().background(Color.Black).onPreviewKeyEvent { e ->
            if (e.type == KeyEventType.KeyDown) {
                when (e.nativeKeyEvent.keyCode) {
                    android.view.KeyEvent.KEYCODE_CHANNEL_UP, android.view.KeyEvent.KEYCODE_PAGE_UP -> { next(); true }
                    android.view.KeyEvent.KEYCODE_CHANNEL_DOWN, android.view.KeyEvent.KEYCODE_PAGE_DOWN -> { prev(); true }
                    else -> false
                }
            } else false
        }
    ) {
        AndroidView(
            modifier = Modifier.fillMaxSize(),
            factory = { c ->
                PlayerView(c).apply {
                    this.player = player
                    useController = true
                    keepScreenOn = true
                    setControllerVisibilityListener(PlayerView.ControllerVisibilityListener { v ->
                        barVisible = v == View.VISIBLE
                    })
                }
            },
            update = { it.resizeMode = resize }
        )

        if (barVisible) {
            Row(
                Modifier
                    .fillMaxWidth()
                    .background(Color(0x99000000))
                    .windowInsetsPadding(WindowInsets.displayCutout)
                    .padding(horizontal = 4.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                TextButton(onClick = onBack) { Text("← Back") }
                Text(
                    channels[index].name, color = Color.White, maxLines = 1,
                    overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f)
                )
                TextButton(onClick = {
                    resize = when (resize) {
                        AspectRatioFrameLayout.RESIZE_MODE_FIT -> AspectRatioFrameLayout.RESIZE_MODE_ZOOM
                        AspectRatioFrameLayout.RESIZE_MODE_ZOOM -> AspectRatioFrameLayout.RESIZE_MODE_FILL
                        else -> AspectRatioFrameLayout.RESIZE_MODE_FIT
                    }
                }) {
                    Text(
                        when (resize) {
                            AspectRatioFrameLayout.RESIZE_MODE_FIT -> "Fit"
                            AspectRatioFrameLayout.RESIZE_MODE_ZOOM -> "Zoom"
                            else -> "Stretch"
                        }
                    )
                }
                TextButton(onClick = { prev() }) { Text("Prev") }
                TextButton(onClick = { next() }) { Text("Next") }
            }
        }

        if (reconnecting) {
            Text(
                "Reconnecting… ${lastError ?: ""} (try $retryCount)",
                color = Color.White,
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .padding(bottom = 72.dp)
                    .background(Color(0x99000000))
                    .padding(horizontal = 12.dp, vertical = 6.dp)
            )
        }
    }
}