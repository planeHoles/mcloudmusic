package com.mcloudmusic.app

import android.Manifest
import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import android.util.Base64
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ArrowBack
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import androidx.core.view.WindowCompat
import kotlinx.coroutines.delay
import java.util.Locale

internal enum class AppThemeMode(val key: String, val label: String) {
    DARK("dark", "暮色"),
    LIGHT("light", "晨光"),
    OCEAN("ocean", "海雾"),
}

/** Themes offered in the overflow menu. 海雾 is intentionally no longer listed. */
internal val AppThemeMenuModes: List<AppThemeMode> = listOf(AppThemeMode.DARK, AppThemeMode.LIGHT)

internal var AppThemeModeState by mutableStateOf(AppThemeMode.DARK)

internal fun parseAppTheme(value: String?): AppThemeMode = when (value?.trim()?.lowercase()) {
    "light" -> AppThemeMode.LIGHT
    "ocean" -> AppThemeMode.OCEAN
    else -> AppThemeMode.DARK
}

internal val isLightTheme: Boolean get() = AppThemeModeState == AppThemeMode.LIGHT
internal val isOceanTheme: Boolean get() = AppThemeModeState == AppThemeMode.OCEAN

// Theme palettes are state-backed getters so every existing color reference
// recomposes when the user switches appearance.
internal val Ink: Color
    get() = when (AppThemeModeState) {
        AppThemeMode.LIGHT -> Color(0xFFFFFFFF)
        AppThemeMode.OCEAN -> Color(0xFF061820)
        AppThemeMode.DARK -> Color(0xFF0A0A0C)
    }
internal val InkSurface: Color
    get() = when (AppThemeModeState) {
        AppThemeMode.LIGHT -> Color(0xFFFFFFFF)
        AppThemeMode.OCEAN -> Color(0xFF0B2630)
        AppThemeMode.DARK -> Color(0xFF15151A)
    }
internal val InkRaised: Color
    get() = when (AppThemeModeState) {
        AppThemeMode.LIGHT -> Color(0xFFF2F2F7)
        AppThemeMode.OCEAN -> Color(0xFF123541)
        AppThemeMode.DARK -> Color(0xFF1E1E25)
    }
internal val Accent: Color
    get() = when (AppThemeModeState) {
        AppThemeMode.LIGHT -> Color(0xFFFA2B56)
        AppThemeMode.OCEAN -> Color(0xFF63D8D0)
        AppThemeMode.DARK -> Color(0xFFF2A65A)
    }
internal val OnAccent: Color
    get() = when (AppThemeModeState) {
        AppThemeMode.LIGHT -> Color.White
        AppThemeMode.OCEAN -> Color(0xFF04201F)
        AppThemeMode.DARK -> Color(0xFF1B1208)
    }
internal val AccentEnd: Color
    get() = when (AppThemeModeState) {
        AppThemeMode.LIGHT -> Color(0xFFFF375F)
        AppThemeMode.OCEAN -> Color(0xFF3FAEB2)
        AppThemeMode.DARK -> Color(0xFFE8674F)
    }
internal val Warm: Color
    get() = when (AppThemeModeState) {
        AppThemeMode.LIGHT -> Color(0xFF000000)
        AppThemeMode.OCEAN -> Color(0xFFEAF6F4)
        AppThemeMode.DARK -> Color(0xFFF5F1EB)
    }
internal val Muted: Color
    get() = when (AppThemeModeState) {
        AppThemeMode.LIGHT -> Color(0xFF6E6E73)
        AppThemeMode.OCEAN -> Color(0xFF8CA9AE)
        AppThemeMode.DARK -> Color(0xFFA9A39C)
    }
internal val Good: Color
    get() = when (AppThemeModeState) {
        AppThemeMode.LIGHT -> Color(0xFF34C759)
        AppThemeMode.OCEAN -> Color(0xFF8FE3B0)
        AppThemeMode.DARK -> Color(0xFF9EE6C4)
    }
internal val Bad: Color
    get() = when (AppThemeModeState) {
        AppThemeMode.LIGHT -> Color(0xFFFF3B30)
        AppThemeMode.OCEAN -> Color(0xFFF28B82)
        AppThemeMode.DARK -> Color(0xFFF08A7A)
    }
internal val FieldFill: Color
    get() = when (AppThemeModeState) {
        AppThemeMode.LIGHT -> Color(0xFFF2F2F7)
        AppThemeMode.OCEAN -> Color(0xFF0F2E38)
        AppThemeMode.DARK -> Color(0xFF1C1C1E)
    }
internal val Hairline: Color
    get() = if (isLightTheme) Color(0xFF3C3C43).copy(alpha = 0.12f) else Color.White.copy(alpha = 0.09f)
internal val HeroStart: Color
    get() = when (AppThemeModeState) {
        AppThemeMode.LIGHT -> Color(0xFFF7F7F9)
        AppThemeMode.OCEAN -> Color(0xFF0A303B)
        AppThemeMode.DARK -> Color(0xFF2B1C17)
    }
internal val HeroMid: Color
    get() = when (AppThemeModeState) {
        AppThemeMode.LIGHT -> Color(0xFFFAFAFC)
        AppThemeMode.OCEAN -> Color(0xFF0A2933)
        AppThemeMode.DARK -> Color(0xFF1C1518)
    }

class MainActivity : ComponentActivity() {
    private lateinit var settings: SettingsStore
    private lateinit var playerConnection: PlayerConnection

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        settings = SettingsStore(this)
        if (BuildConfig.DEBUG) {
            // Debug-only emulator harness: inject a real Quark cookie without
            // logging it or shipping it in a release build.
            val devCookie = intent.getStringExtra("dev_quark_cookie") ?: intent.getStringExtra("dev_quark_cookie_b64")
                ?.let { encoded -> runCatching { String(Base64.decode(encoded, Base64.NO_WRAP), Charsets.UTF_8) }.getOrNull() }
            if (!devCookie.isNullOrBlank()) {
                settings.quarkCookie = devCookie
                intent.removeExtra("dev_quark_cookie")
                intent.removeExtra("dev_quark_cookie_b64")
                QuarkLibraryController.reload(this)
                QuarkVideoController.reload(this)
            }
            val devTheme = intent.getStringExtra("dev_theme")
            if (devTheme != null) {
                settings.themeMode = parseAppTheme(devTheme).key
                intent.removeExtra("dev_theme")
            }
            val devSwipeStyle = intent.getStringExtra("dev_swipe_style")
            if (devSwipeStyle != null) {
                SwipeGlassStyleOverride = when (devSwipeStyle.lowercase()) {
                    "clear" -> SwipeGlassStyle.CLEAR
                    "shimmer" -> SwipeGlassStyle.SHIMMER
                    "frost" -> SwipeGlassStyle.FROST
                    "drop" -> SwipeGlassStyle.DROP
                    else -> null
                }
                intent.removeExtra("dev_swipe_style")
            }
        }
        AppThemeModeState = parseAppTheme(settings.themeMode)
        SwipeGlassStyleState = parseSwipeGlassStyle(settings.deleteGlassStyle)
        WindowCompat.getInsetsController(window, window.decorView).apply {
            isAppearanceLightStatusBars = isLightTheme
            isAppearanceLightNavigationBars = isLightTheme
        }
        playerConnection = PlayerConnection(this)
        if (Build.VERSION.SDK_INT >= 33 &&
            ContextCompat.checkSelfPermission(this, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        ) {
            requestPermissions(arrayOf(Manifest.permission.POST_NOTIFICATIONS), 1001)
        }
        setContent {
            MCloudTheme {
                MCloudRoot(playerConnection)
            }
        }
    }

    override fun onStart() {
        super.onStart()
        playerConnection.connect()
    }

    override fun onStop() {
        super.onStop()
        playerConnection.disconnect()
    }
}

@Composable
internal fun MCloudTheme(content: @Composable () -> Unit) {
    val light = isLightTheme
    val scheme = if (light) {
        lightColorScheme(
            primary = Accent,
            onPrimary = OnAccent,
            background = Ink,
            onBackground = Warm,
            surface = InkSurface,
            onSurface = Warm,
            surfaceVariant = InkRaised,
            onSurfaceVariant = Muted,
            error = Bad,
        )
    } else {
        darkColorScheme(
            primary = Accent,
            onPrimary = OnAccent,
            background = Ink,
            onBackground = Warm,
            surface = InkSurface,
            onSurface = Warm,
            surfaceVariant = InkRaised,
            onSurfaceVariant = Muted,
            error = Bad,
        )
    }
    val view = LocalView.current
    SideEffect {
        val window = view.context.findActivity()?.window ?: return@SideEffect
        WindowCompat.getInsetsController(window, view).apply {
            isAppearanceLightStatusBars = light
            isAppearanceLightNavigationBars = light
        }
    }
    MaterialTheme(colorScheme = scheme, content = content)
}

internal tailrec fun Context.findActivity(): Activity? = when (this) {
    is Activity -> this
    else -> if (this is ContextWrapper) baseContext.findActivity() else null
}

@Composable
private fun MCloudRoot(playerConnection: PlayerConnection) {
    var showNowPlaying by remember { mutableStateOf(false) }
    var selectedTab by remember { mutableStateOf(MainTab.MUSIC) }
    var playerState by remember { mutableStateOf(playerConnection.snapshot()) }
    val musicNav = remember { MusicNavigationState() }
    val videoNav = remember { VideoNavigationState() }

    DisposableEffect(playerConnection) {
        playerConnection.onUpdate = { playerState = it }
        onDispose { playerConnection.onUpdate = null }
    }
    LaunchedEffect(playerConnection) {
        while (true) {
            playerState = playerConnection.snapshot()
            delay(500)
        }
    }

    val current = playerState
    when {
        showNowPlaying && current.title != null -> NowPlayingScreen(
            state = current,
            onClose = { showNowPlaying = false },
            onToggle = { playerConnection.toggle() },
            onNext = { playerConnection.next() },
            onPrevious = { playerConnection.previous() },
            onSeek = { playerConnection.seekTo(it) },
        )
        selectedTab == MainTab.VIDEO -> QuarkVideoRoot(
            playerState = current,
            selectedTab = selectedTab,
            onTabSelected = { selectedTab = it },
            onTogglePlay = { playerConnection.toggle() },
            onOpenNowPlaying = { showNowPlaying = true },
            nav = videoNav,
        )
        else -> QuarkRoot(
            playerState = current,
            selectedTab = selectedTab,
            onTabSelected = { selectedTab = it },
            onPlay = { songs, index -> playerConnection.play(songs, index) },
            onTogglePlay = { playerConnection.toggle() },
            onOpenNowPlaying = { showNowPlaying = true },
            nav = musicNav,
        )
    }
}

@Composable
internal fun MCloudTopBar(
    statusText: String,
    statusOk: Boolean,
    onBack: (() -> Unit)? = null,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .statusBarsPadding()
            .padding(horizontal = 18.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (onBack != null) {
            IconButton(onClick = onBack) {
                Icon(Icons.Rounded.ArrowBack, contentDescription = "返回", tint = Warm)
            }
        } else {
            Row(verticalAlignment = Alignment.CenterVertically) {
                BrandMark(modifier = Modifier.size(28.dp))
                Spacer(Modifier.width(9.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        "Quark",
                        color = Warm,
                        fontSize = 20.sp,
                        fontWeight = FontWeight.SemiBold,
                        letterSpacing = (-0.6).sp,
                    )
                    Text(
                        "Media",
                        color = Accent,
                        fontSize = 20.sp,
                        fontWeight = FontWeight.Medium,
                        letterSpacing = (-0.4).sp,
                    )
                }
            }
        }
        Spacer(Modifier.weight(1f))
        StatusPill(statusText, statusOk)
    }
}

@Composable
internal fun StatusPill(text: String, ok: Boolean) {
    Surface(
        shape = RoundedCornerShape(999.dp),
        color = InkSurface,
        border = BorderStroke(1.dp, Hairline),
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 7.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(
                modifier = Modifier
                    .size(7.dp)
                    .clip(CircleShape)
                    .background(if (ok) Good else Accent),
            )
            Spacer(Modifier.width(7.dp))
            Text(text, color = Warm, fontSize = 11.sp, fontWeight = FontWeight.Medium)
        }
    }
}

@Composable
internal fun ErrorCard(message: String) {
    Surface(
        shape = RoundedCornerShape(16.dp),
        color = Bad.copy(alpha = 0.08f),
        border = BorderStroke(1.dp, Bad.copy(alpha = 0.25f)),
    ) {
        Row(modifier = Modifier.fillMaxWidth().padding(14.dp), verticalAlignment = Alignment.Top) {
            Icon(Icons.Rounded.ErrorOutline, contentDescription = null, tint = Bad, modifier = Modifier.size(20.dp))
            Spacer(Modifier.width(10.dp))
            Text(message, color = if (isLightTheme) Color(0xFF8E2F25) else Color(0xFFF7B4A8), fontSize = 13.sp, lineHeight = 19.sp)
        }
    }
}

internal fun formatDuration(seconds: Int): String {
    if (seconds <= 0) return "0:00"
    val minutes = seconds / 60
    return String.format(Locale.US, "%d:%02d", minutes, seconds % 60)
}
