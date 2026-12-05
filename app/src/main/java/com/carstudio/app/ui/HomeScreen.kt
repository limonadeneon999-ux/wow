package com.carstudio.app.ui

import android.content.Intent
import android.content.IntentFilter
import android.os.BatteryManager
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import kotlinx.coroutines.delay
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Apps
import androidx.compose.material.icons.rounded.BatteryFull
import androidx.compose.material.icons.rounded.AcUnit
import androidx.compose.material.icons.rounded.Cloud
import androidx.compose.material.icons.rounded.Dehaze
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.Navigation
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.Phone
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.SkipNext
import androidx.compose.material.icons.rounded.SkipPrevious
import androidx.compose.material.icons.rounded.Thunderstorm
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material.icons.rounded.WaterDrop
import androidx.compose.material.icons.rounded.WbCloudy
import androidx.compose.material.icons.rounded.WbSunny
import androidx.compose.material.icons.rounded.Wifi
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.carstudio.app.CarState
import com.carstudio.app.data.AppEntry
import com.carstudio.app.data.DemoApps
import com.carstudio.app.data.MediaRepository
import com.carstudio.app.data.MediaSnapshot
import com.carstudio.app.data.WeatherCodes
import com.carstudio.app.data.WeatherRepository
import com.carstudio.app.data.WeatherSnapshot
import com.carstudio.app.ui.components.AppIcon
import com.carstudio.app.ui.components.GlassCard
import com.carstudio.app.ui.components.StatusPill
import com.carstudio.app.ui.theme.iconShapeFor
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Locale
import kotlin.math.roundToInt

private val NAV_PACKAGES = listOf(
    "com.google.android.apps.maps",
    "com.waze",
    "com.google.android.apps.navigation",
    "org.osmand.plus",
    "com.mapfactor.navigator",
    "com.tomtom.gplay.navapp"
)

private val MUSIC_PACKAGES = listOf(
    "com.google.android.apps.youtube.music",
    "com.spotify.music",
    "com.amazon.mp3",
    "com.deezer.android.player",
    "com.apple.android.music",
    "com.soundcloud.android"
)

@Composable
fun HomeScreen(state: CarState, onOpenSettings: () -> Unit, onOpenApps: () -> Unit = {}) {
    val settings = state.settings
    val apps = if (settings.demoMode) DemoApps.list else state.apps
    val favorites = remember(settings.favorites, apps, settings.maxApps) {
        if (settings.favorites.isEmpty()) {
            apps.take(settings.maxApps)
        } else {
            apps.filter { it.pkg in settings.favorites }
                .take(settings.maxApps)
                .ifEmpty { apps.take(settings.maxApps) }
        }
    }
    val clock = rememberClock(settings.theme.clockStyle == "analog")

    var lastTouch by remember { mutableStateOf(System.currentTimeMillis()) }
    var asleep by remember { mutableStateOf(false) }
    val idleMinutes = settings.screensaverMinutes
    LaunchedEffect(lastTouch, idleMinutes, asleep) {
        if (idleMinutes <= 0 || asleep) return@LaunchedEffect
        delay(idleMinutes * 60_000L)
        asleep = true
    }

    Box(
        Modifier
            .fillMaxSize()
            .pointerInput(Unit) {
                awaitPointerEventScope {
                    while (true) {
                        awaitPointerEvent(PointerEventPass.Initial)
                        lastTouch = System.currentTimeMillis()
                    }
                }
            }
    ) {
        BoxWithConstraints(Modifier.fillMaxSize()) {
            val portrait = maxHeight > maxWidth
            val compact = maxWidth < 700.dp
            val padding = if (compact) 16.dp else 24.dp
            Column(Modifier.fillMaxSize().padding(horizontal = padding, vertical = 16.dp)) {
                Header(
                    clock = clock,
                    state = state,
                    compact = compact,
                    onOpenSettings = onOpenSettings
                )
                Spacer(Modifier.height(if (compact) 10.dp else 14.dp))
                when {
                    portrait -> PortraitLayout(state, favorites, clock, onOpenApps, compact, Modifier.weight(1f))
                    settings.layout == "split" -> SplitLayout(state, favorites, onOpenApps, compact, Modifier.weight(1f))
                    settings.layout == "focus" -> FocusLayout(state, favorites, clock, onOpenApps, compact, Modifier.weight(1f))
                    else -> DashboardLayout(state, favorites, onOpenApps, compact, Modifier.weight(1f))
                }
            }
        }
        AnimatedVisibility(
            visible = asleep,
            enter = fadeIn(),
            exit = fadeOut()
        ) {
            IdleScreen(state, clock) { asleep = false }
        }
    }
}

/**
 * Écran de veille : horloge plein écran, météo et piste en cours, sans aucun
 * bouton. Un simple contact ramène au tableau de bord.
 */
@Composable
internal fun IdleScreen(state: CarState, clock: Calendar, onWake: () -> Unit = {}) {
    val weather = rememberWeather(state)
    val media = rememberMediaSnapshot(state.settings.mediaPackage)
    val onSurface = MaterialTheme.colorScheme.onSurface
    val primary = MaterialTheme.colorScheme.primary

    Box(
        Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background.copy(alpha = 0.97f))
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                onClick = onWake
            ),
        contentAlignment = Alignment.Center
    ) {
        BoxWithConstraints {
            val big = maxWidth > 900.dp
            Column(
                Modifier.fillMaxSize().padding(horizontal = if (big) 96.dp else 32.dp, vertical = 40.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center
            ) {
                Text(
                    greeting(clock).uppercase(),
                    style = MaterialTheme.typography.labelLarge,
                    color = primary,
                    letterSpacing = 6.sp
                )
                Spacer(Modifier.height(if (big) 24.dp else 12.dp))
                Text(
                    formatTime(clock, state.settings.theme.clockStyle),
                    style = MaterialTheme.typography.displayLarge.copy(
                        fontSize = if (big) 190.sp else 104.sp,
                        letterSpacing = (-4).sp
                    ),
                    color = onSurface
                )
                Spacer(Modifier.height(8.dp))
                Text(
                    formatDate(clock),
                    style = if (big) MaterialTheme.typography.headlineSmall
                    else MaterialTheme.typography.titleMedium,
                    color = onSurface.copy(alpha = 0.6f)
                )
                Spacer(Modifier.height(if (big) 40.dp else 20.dp))
                if (weather != null) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        WeatherGlyph(weather.code, if (big) 30.dp else 22.dp)
                        Text(
                            "${weather.temperature.roundToInt()}°",
                            style = MaterialTheme.typography.headlineMedium,
                            color = onSurface
                        )
                        Text(
                            WeatherCodes.label(weather.code),
                            style = MaterialTheme.typography.bodyLarge,
                            color = onSurface.copy(alpha = 0.6f)
                        )
                    }
                }
                if (media != null) {
                    Spacer(Modifier.height(if (big) 28.dp else 16.dp))
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Icon(
                            Icons.Rounded.MusicNote, null,
                            tint = primary.copy(alpha = 0.8f),
                            modifier = Modifier.size(20.dp)
                        )
                        Text(
                            media.title + if (media.artist.isNotBlank()) " · ${media.artist}" else "",
                            style = MaterialTheme.typography.bodyLarge,
                            color = onSurface.copy(alpha = 0.55f),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
                Spacer(Modifier.height(if (big) 56.dp else 28.dp))
                Text(
                    "Touche l'écran pour revenir",
                    style = MaterialTheme.typography.labelMedium,
                    color = onSurface.copy(alpha = 0.3f)
                )
            }
        }
    }
}

/* ------------------------------------------------------------------ */
/* Données d'ambiance                                                  */
/* ------------------------------------------------------------------ */

@Composable
private fun rememberClock(seconds: Boolean): Calendar {
    var now by remember { mutableStateOf(Calendar.getInstance()) }
    LaunchedEffect(seconds) {
        while (true) {
            now = Calendar.getInstance()
            delay(if (seconds) 1000L else 20_000L)
        }
    }
    return now
}

@Composable
private fun rememberBattery(): Int {
    val context = LocalContext.current
    var level by remember { mutableStateOf(-1) }
    LaunchedEffect(Unit) {
        while (true) {
            val intent = context.registerReceiver(null, IntentFilter(Intent.ACTION_BATTERY_CHANGED))
            val raw = intent?.getIntExtra(BatteryManager.EXTRA_LEVEL, -1) ?: -1
            val scale = intent?.getIntExtra(BatteryManager.EXTRA_SCALE, 100) ?: 100
            level = if (raw >= 0 && scale > 0) raw * 100 / scale else -1
            delay(60_000L)
        }
    }
    return level
}

@Composable
private fun rememberWeather(state: CarState): WeatherSnapshot? {
    val context = LocalContext.current
    val repository = remember { WeatherRepository(context) }
    val settings = state.settings
    var snapshot by remember { mutableStateOf(repository.cached()) }

    LaunchedEffect(settings.weatherCity, settings.weatherRefreshMinutes, settings.weatherWifiOnly) {
        while (true) {
            snapshot = repository.cached()
            val allowed = !settings.weatherWifiOnly || WeatherRepository.isWifi(context)
            if (allowed && repository.isStale(snapshot, settings.weatherRefreshMinutes)) {
                repository.refresh(settings.weatherCity)?.let { snapshot = it }
            }
            delay(5 * 60_000L)
        }
    }
    return snapshot
}

@Composable
private fun rememberMediaSnapshot(preferred: String = ""): MediaSnapshot? {
    val context = LocalContext.current
    var snapshot by remember { mutableStateOf<MediaSnapshot?>(null) }
    LaunchedEffect(preferred) {
        while (true) {
            snapshot = withContext(Dispatchers.IO) { MediaRepository.snapshot(context, preferred) }
            delay(if (snapshot?.playing == true) 1000L else 2500L)
        }
    }
    return snapshot
}

private fun formatTime(clock: Calendar, style: String): String {
    val pattern = if (style == "minimal") "H:mm" else "HH:mm"
    return SimpleDateFormat(pattern, Locale.FRANCE).format(clock.time)
}

private fun formatDate(clock: Calendar): String =
    SimpleDateFormat("EEEE d MMMM", Locale.FRANCE)
        .format(clock.time)
        .replaceFirstChar { it.uppercase() }

private fun greeting(clock: Calendar): String = when (clock.get(Calendar.HOUR_OF_DAY)) {
    in 5..11 -> "Bonjour"
    in 12..17 -> "Bon après-midi"
    in 18..22 -> "Bonsoir"
    else -> "Bonne nuit"
}

private fun formatDuration(ms: Long): String {
    if (ms <= 0) return "--:--"
    val total = ms / 1000
    return "%d:%02d".format(total / 60, total % 60)
}

/* ------------------------------------------------------------------ */
/* En-tête                                                             */
/* ------------------------------------------------------------------ */

@Composable
private fun Header(clock: Calendar, state: CarState, compact: Boolean, onOpenSettings: () -> Unit) {
    val settings = state.settings
    val onSurface = MaterialTheme.colorScheme.onSurface
    val battery = rememberBattery()
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        if (settings.showClock) {
            Column {
                Text(
                    greeting(clock).uppercase(),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.primary,
                    letterSpacing = 2.4.sp
                )
                Text(
                    formatTime(clock, settings.theme.clockStyle),
                    style = (if (compact) MaterialTheme.typography.displaySmall
                    else MaterialTheme.typography.displayMedium)
                        .copy(fontFeatureSettings = if (settings.theme.tabular) "tnum" else null),
                    color = onSurface
                )
                Text(
                    formatDate(clock),
                    style = MaterialTheme.typography.bodyMedium,
                    color = onSurface.copy(alpha = 0.55f)
                )
            }
        }
        Spacer(Modifier.weight(1f))
        Row(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            if (!compact) {
                StatusPill(Icons.Rounded.Wifi, "AA")
            }
            StatusPill(Icons.Rounded.BatteryFull, if (battery >= 0) "$battery %" else "—")
            Box(
                Modifier
                    .size(48.dp)
                    .clip(CircleShape)
                    .background(onSurface.copy(alpha = 0.06f))
                    .border(1.dp, onSurface.copy(alpha = 0.10f), CircleShape)
                    .clickable(onClick = onOpenSettings),
                contentAlignment = Alignment.Center
            ) {
                Icon(Icons.Rounded.Tune, contentDescription = "Réglages")
            }
        }
    }
}

/* ------------------------------------------------------------------ */
/* Dispositions                                                        */
/* ------------------------------------------------------------------ */

@Composable
private fun DashboardLayout(
    state: CarState,
    apps: List<AppEntry>,
    onOpenApps: () -> Unit,
    compact: Boolean,
    modifier: Modifier
) {
    val settings = state.settings
    BoxWithConstraints(modifier) {
        val short = maxHeight < 560.dp
        Column(Modifier.fillMaxSize()) {
        if (settings.showMedia || settings.showWeather) {
            Row(
                Modifier.fillMaxWidth().height(if (short) 144.dp else 212.dp),
                horizontalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                when {
                    settings.showMedia && settings.showWeather -> {
                        MediaPanel(state, Modifier.weight(1.7f).fillMaxHeight())
                        WeatherPanel(state, Modifier.weight(1f).fillMaxHeight())
                    }
                    settings.showMedia -> MediaPanel(state, Modifier.fillMaxSize())
                    else -> WeatherPanel(state, Modifier.fillMaxSize())
                }
            }
            Spacer(Modifier.height(14.dp))
        }
        AppsPanel(
            state, apps,
            columns = if (compact) 3 else 4,
            verticalTiles = compact,
            dense = short,
            modifier = Modifier.weight(1f)
        )
        if (settings.showActions) {
            Spacer(Modifier.height(if (short) 8.dp else 12.dp))
            DockBar(state, onOpenApps)
        }
        }
    }
}

@Composable
private fun SplitLayout(
    state: CarState,
    apps: List<AppEntry>,
    onOpenApps: () -> Unit,
    compact: Boolean,
    modifier: Modifier
) {
    val settings = state.settings
    Row(modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(14.dp)) {
        Column(Modifier.weight(1.45f).fillMaxHeight()) {
            AppsPanel(
                state, apps,
                columns = if (compact) 2 else 3,
                verticalTiles = compact,
                modifier = Modifier.weight(1f)
            )
            if (settings.showActions) {
                Spacer(Modifier.height(12.dp))
                DockBar(state, onOpenApps)
            }
        }
        Column(Modifier.weight(1f).fillMaxHeight()) {
            if (settings.showWeather) {
                WeatherPanel(state, Modifier.fillMaxWidth().height(212.dp))
            }
            if (settings.showMedia) {
                Spacer(Modifier.height(14.dp))
                MediaPanel(state, Modifier.fillMaxWidth().weight(1f))
            }
        }
    }
}

@Composable
private fun FocusLayout(
    state: CarState,
    apps: List<AppEntry>,
    clock: Calendar,
    onOpenApps: () -> Unit,
    compact: Boolean,
    modifier: Modifier
) {
    val settings = state.settings
    Column(modifier) {
        Row(
            Modifier.fillMaxWidth().height(232.dp),
            horizontalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            HeroClock(clock, state, Modifier.weight(1.3f).fillMaxHeight())
            if (settings.showWeather) {
                WeatherPanel(state, Modifier.weight(0.9f).fillMaxHeight())
            }
        }
        if (settings.showMedia) {
            Spacer(Modifier.height(14.dp))
            MediaPanel(state, Modifier.fillMaxWidth().height(196.dp))
        }
        Spacer(Modifier.height(14.dp))
        AppsPanel(
            state, apps,
            columns = if (compact) 3 else 4,
            verticalTiles = compact,
            modifier = Modifier.weight(1f)
        )
        if (settings.showActions) {
            Spacer(Modifier.height(12.dp))
            DockBar(state, onOpenApps)
        }
    }
}

@Composable
private fun PortraitLayout(
    state: CarState,
    apps: List<AppEntry>,
    clock: Calendar,
    onOpenApps: () -> Unit,
    compact: Boolean,
    modifier: Modifier
) {
    val settings = state.settings
    Column(modifier) {
        if (settings.showMedia) {
            MediaPanel(state, Modifier.fillMaxWidth().height(196.dp))
            Spacer(Modifier.height(10.dp))
        }
        if (settings.showWeather) {
            WeatherPanel(state, Modifier.fillMaxWidth().height(182.dp))
            Spacer(Modifier.height(10.dp))
        }
        AppsPanel(
            state, apps,
            columns = 3,
            verticalTiles = true,
            modifier = Modifier.weight(1f)
        )
        if (settings.showActions) {
            Spacer(Modifier.height(10.dp))
            DockBar(state, onOpenApps)
        }
    }
}

/* ------------------------------------------------------------------ */
/* Horloge héros                                                       */
/* ------------------------------------------------------------------ */

@Composable
private fun HeroClock(clock: Calendar, state: CarState, modifier: Modifier = Modifier) {
    val settings = state.settings
    val onSurface = MaterialTheme.colorScheme.onSurface
    GlassCard(modifier, contentPadding = PaddingValues(26.dp)) {
        Text(
            greeting(clock).uppercase(),
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.primary,
            letterSpacing = 2.4.sp
        )
        Spacer(Modifier.height(6.dp))
        Text(
            formatTime(clock, settings.theme.clockStyle),
            style = MaterialTheme.typography.displayLarge
                .copy(fontFeatureSettings = if (settings.theme.tabular) "tnum" else null),
            color = onSurface
        )
        Spacer(Modifier.height(4.dp))
        Text(formatDate(clock), style = MaterialTheme.typography.bodyLarge, color = onSurface.copy(alpha = 0.6f))
        Spacer(Modifier.weight(1f))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            StatusPill(Icons.Rounded.Wifi, "Android Auto")
            StatusPill(Icons.Rounded.BatteryFull, "${rememberBattery()} %")
        }
    }
}

/* ------------------------------------------------------------------ */
/* Média                                                               */
/* ------------------------------------------------------------------ */

@Composable
private fun MediaPanel(state: CarState, modifier: Modifier = Modifier) {
    val context = LocalContext.current
    val preferredPlayer = state.settings.mediaPackage
    val media = rememberMediaSnapshot(preferredPlayer)
    val hasAccess = remember { MediaRepository.hasAccess(context) }

    BoxWithConstraints(modifier) {
        val narrow = maxWidth < 520.dp
        val artSize = if (narrow) 96.dp else (maxHeight - 40.dp).coerceIn(72.dp, 168.dp)
        val compactHeight = maxHeight < 190.dp
        GlassCard(Modifier.fillMaxSize(), contentPadding = PaddingValues(18.dp)) {
            Row(Modifier.fillMaxSize(), verticalAlignment = Alignment.CenterVertically) {
                MediaArt(media, artSize)
                Spacer(Modifier.width(if (narrow) 14.dp else 20.dp))
                Column(Modifier.weight(1f).fillMaxHeight()) {
                    MediaText(
                        media, hasAccess,
                        alignCenter = false,
                        compact = compactHeight
                    )
                    Spacer(Modifier.weight(1f))
                    if ((media?.durationMs ?: 0L) > 0L) {
                        ProgressBlock(media, state)
                    } else if (media != null) {
                        Text(
                            "Durée inconnue (flux en direct)",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.35f)
                        )
                    }
                    MediaControls(media, preferredPlayer)
                }
            }
        }
    }
}

@Composable
private fun MediaText(
    media: MediaSnapshot?,
    hasAccess: Boolean,
    alignCenter: Boolean,
    compact: Boolean
) {
    val onSurface = MaterialTheme.colorScheme.onSurface
    val context = LocalContext.current
    Column(horizontalAlignment = if (alignCenter) Alignment.CenterHorizontally else Alignment.Start) {
        Text(
            (media?.player?.uppercase() ?: "LECTEUR").ifBlank { "LECTEUR" },
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.primary,
            letterSpacing = 2.2.sp,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
        Spacer(Modifier.height(4.dp))
        Text(
            media?.title ?: "Aucun média",
            style = MaterialTheme.typography.titleLarge,
            color = if (media != null) onSurface else onSurface.copy(alpha = 0.55f),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
        if (!compact) {
            Text(
                media?.artist?.takeIf { it.isNotBlank() }
                    ?: if (hasAccess) "Lance une app de musique pour démarrer"
                    else "Autorise l'accès aux notifications",
                style = MaterialTheme.typography.bodySmall,
                color = onSurface.copy(alpha = 0.55f),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
        if (!compact && media == null && !hasAccess) {
            Spacer(Modifier.height(6.dp))
            Text(
                "Ouvrir les réglages d'accès",
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.primary,
                modifier = Modifier.clickable { MediaRepository.openAccessSettings(context) }
            )
        }
    }
}

@Composable
private fun ProgressBlock(media: MediaSnapshot?, state: CarState) {
    val context = LocalContext.current
    var drag by remember { mutableStateOf<Float?>(null) }
    val progress = drag ?: media?.progress ?: 0f
    val duration = media?.durationMs ?: 0L
    Row(verticalAlignment = Alignment.CenterVertically) {
        Text(
            formatDuration(if (duration > 0) (progress * duration).toLong() else 0L),
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.45f)
        )
        Slider(
            value = progress,
            onValueChange = { if (media != null && duration > 0) drag = it },
            onValueChangeFinished = {
                val target = drag
                if (target != null && duration > 0) {
                    MediaRepository.seekTo(context, (target * duration).toLong(), state.settings.mediaPackage)
                }
                drag = null
            },
            enabled = media != null && duration > 0,
            modifier = Modifier.weight(1f).padding(horizontal = 8.dp),
            colors = SliderDefaults.colors(
                thumbColor = MaterialTheme.colorScheme.primary,
                activeTrackColor = MaterialTheme.colorScheme.primary,
                inactiveTrackColor = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.12f)
            )
        )
        Text(
            formatDuration(duration),
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.45f)
        )
    }
}

@Composable
private fun MediaControls(media: MediaSnapshot?, preferred: String = "") {
    val context = LocalContext.current
    val enabled = media != null
    Row(verticalAlignment = Alignment.CenterVertically) {
        IconButton(
            onClick = { MediaRepository.previous(context, preferred) },
            enabled = enabled
        ) {
            Icon(Icons.Rounded.SkipPrevious, contentDescription = "Précédent")
        }
        Spacer(Modifier.width(6.dp))
        Box(
            Modifier
                .size(54.dp)
                .clip(CircleShape)
                .background(
                    if (enabled) MaterialTheme.colorScheme.primary
                    else MaterialTheme.colorScheme.onSurface.copy(alpha = 0.12f)
                )
                .clickable(enabled = enabled) { MediaRepository.playPause(context, preferred) },
            contentAlignment = Alignment.Center
        ) {
            Icon(
                if (media?.playing == true) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                contentDescription = if (media?.playing == true) "Pause" else "Lecture",
                tint = if (enabled) MaterialTheme.colorScheme.onPrimary
                else MaterialTheme.colorScheme.onSurface.copy(alpha = 0.4f),
                modifier = Modifier.size(30.dp)
            )
        }
        Spacer(Modifier.width(6.dp))
        IconButton(
            onClick = { MediaRepository.next(context, preferred) },
            enabled = enabled
        ) {
            Icon(Icons.Rounded.SkipNext, contentDescription = "Suivant")
        }
    }
}

@Composable
private fun MediaArt(media: MediaSnapshot?, size: Dp) {
    val lightSurface = MaterialTheme.colorScheme.surface.luminance() > 0.5f
    val brush = if (lightSurface) {
        Brush.linearGradient(
            listOf(
                MaterialTheme.colorScheme.primary.copy(alpha = 0.14f),
                MaterialTheme.colorScheme.secondary.copy(alpha = 0.22f)
            )
        )
    } else {
        Brush.linearGradient(
            listOf(
                lerp(MaterialTheme.colorScheme.primary, Color.White, 0.12f),
                MaterialTheme.colorScheme.primary,
                lerp(MaterialTheme.colorScheme.primary, MaterialTheme.colorScheme.secondary, 0.55f)
            )
        )
    }
    Box(
        Modifier
            .size(size)
            .clip(MaterialTheme.shapes.large)
            .background(brush),
        contentAlignment = Alignment.Center
    ) {
        val art = media?.art
        if (art != null) {
            Image(
                bitmap = art,
                contentDescription = "Pochette",
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize()
            )
        } else {
            Icon(
                Icons.Rounded.MusicNote, null,
                tint = if (lightSurface) MaterialTheme.colorScheme.primary.copy(alpha = 0.75f)
                else MaterialTheme.colorScheme.onPrimary.copy(alpha = 0.8f),
                modifier = Modifier.size(size * 0.34f)
            )
        }
    }
}

/* ------------------------------------------------------------------ */
/* Météo                                                               */
/* ------------------------------------------------------------------ */

@Composable
private fun WeatherPanel(state: CarState, modifier: Modifier = Modifier) {
    val weather = rememberWeather(state)
    val onSurface = MaterialTheme.colorScheme.onSurface
    GlassCard(modifier, contentPadding = PaddingValues(18.dp)) {
        BoxWithConstraints {
            val tight = maxHeight < 175.dp
            val roomy = maxHeight > 190.dp && state.settings.weatherDaily
            Column(Modifier.fillMaxSize()) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    Icons.Rounded.Cloud, null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(17.dp)
                )
                Spacer(Modifier.width(7.dp))
                Text(
                    "MÉTÉO",
                    style = MaterialTheme.typography.labelSmall,
                    color = onSurface.copy(alpha = 0.6f),
                    letterSpacing = 2.sp
                )
                Spacer(Modifier.weight(1f))
                Text(
                    weather?.city ?: "—",
                    style = MaterialTheme.typography.labelSmall,
                    color = onSurface.copy(alpha = 0.4f),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            Spacer(Modifier.height(6.dp))
            Row(verticalAlignment = Alignment.Bottom) {
                Text(
                    if (weather != null) "${weather.temperature.roundToInt()}°" else "--°",
                    style = if (tight) MaterialTheme.typography.headlineMedium
                    else MaterialTheme.typography.displaySmall,
                    color = if (weather != null) onSurface else onSurface.copy(alpha = 0.45f)
                )
                Spacer(Modifier.width(12.dp))
                Column(Modifier.padding(bottom = 6.dp)) {
                    Text(
                        if (weather != null) WeatherCodes.label(weather.code) else "À connecter",
                        style = MaterialTheme.typography.bodyMedium,
                        color = onSurface.copy(alpha = 0.75f),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        if (weather?.maxToday != null && weather.minToday != null) {
                            "max ${weather.maxToday.roundToInt()}° · min ${weather.minToday.roundToInt()}°"
                        } else if (weather != null) {
                            "ressenti ${weather.apparent.roundToInt()}°"
                        } else {
                            "Réglages → Météo"
                        },
                        style = MaterialTheme.typography.labelSmall,
                        color = onSurface.copy(alpha = 0.42f),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
            Spacer(Modifier.weight(1f))
            val hourly = weather?.hourly.orEmpty()
            if (hourly.isNotEmpty()) {
                Row(
                    Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    hourly.take(4).forEach { hour ->
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            WeatherGlyph(hour.code, 22.dp)
                            Text(
                                "${hour.temperature.roundToInt()}°",
                                style = MaterialTheme.typography.labelLarge,
                                color = onSurface
                            )
                            Text(
                                hour.label,
                                style = MaterialTheme.typography.labelSmall,
                                color = onSurface.copy(alpha = 0.4f)
                            )
                        }
                    }
                }
            } else {
                Text(
                    weather?.let { "Mis à jour à ${SimpleDateFormat("HH:mm", Locale.FRANCE).format(it.updatedAt)}" }
                        ?: "Actualise quand le réseau le permet",
                    style = MaterialTheme.typography.labelSmall,
                    color = onSurface.copy(alpha = 0.4f)
                )
            }
            val days = weather?.daily.orEmpty()
            if (roomy && days.isNotEmpty()) {
                Spacer(Modifier.height(10.dp))
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    days.take(3).forEach { day ->
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(5.dp)
                        ) {
                            WeatherGlyph(day.code, 16.dp)
                            Text(
                                day.label,
                                style = MaterialTheme.typography.labelSmall,
                                color = onSurface.copy(alpha = 0.45f)
                            )
                            Text(
                                "${day.max.roundToInt()}°",
                                style = MaterialTheme.typography.labelLarge,
                                color = onSurface
                            )
                            Text(
                                "${day.min.roundToInt()}°",
                                style = MaterialTheme.typography.labelSmall,
                                color = onSurface.copy(alpha = 0.4f)
                            )
                        }
                    }
                }
            }
            }
        }
    }
}

private fun weatherIcon(code: Int): androidx.compose.ui.graphics.vector.ImageVector = when (code) {
    0 -> Icons.Rounded.WbSunny
    1, 2 -> Icons.Rounded.WbCloudy
    3 -> Icons.Rounded.Cloud
    45, 48 -> Icons.Rounded.Dehaze
    51, 53, 55, 56, 57, 61, 63, 65, 66, 67 -> Icons.Rounded.WaterDrop
    71, 73, 75, 77, 85, 86 -> Icons.Rounded.AcUnit
    80, 81, 82 -> Icons.Rounded.WaterDrop
    95, 96, 99 -> Icons.Rounded.Thunderstorm
    else -> Icons.Rounded.Cloud
}

@Composable
private fun WeatherGlyph(code: Int, size: Dp) {
    Icon(
        weatherIcon(code), null,
        tint = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.8f),
        modifier = Modifier.size(size)
    )
}

/* ------------------------------------------------------------------ */
/* Applications                                                        */
/* ------------------------------------------------------------------ */

@Composable
private fun AppsPanel(
    state: CarState,
    apps: List<AppEntry>,
    columns: Int,
    verticalTiles: Boolean = false,
    dense: Boolean = false,
    modifier: Modifier = Modifier
) {
    val onSurface = MaterialTheme.colorScheme.onSurface
    val iconSize = (52.dp * state.settings.theme.iconSize.coerceIn(0.7f, 1.4f))
    BoxWithConstraints(modifier) {
        val rows = if (apps.isEmpty()) 0 else (apps.size + columns - 1) / columns
        val tileHeight = when {
            dense -> 44.dp
            verticalTiles -> 86.dp
            else -> 64.dp
        }
        val fits = tileHeight * rows <= maxHeight - 66.dp
        GlassCard(Modifier.fillMaxSize(), contentPadding = PaddingValues(16.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    "APPLICATIONS",
                    style = MaterialTheme.typography.labelSmall,
                    color = onSurface.copy(alpha = 0.6f),
                    letterSpacing = 2.sp
                )
                Spacer(Modifier.weight(1f))
                Text(
                    "${apps.size}",
                    style = MaterialTheme.typography.labelSmall,
                    color = onSurface.copy(alpha = 0.35f)
                )
            }
            Spacer(Modifier.height(6.dp))
            if (apps.isEmpty()) {
                Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    Text(
                        "Aucune application détectée",
                        style = MaterialTheme.typography.bodyMedium,
                        color = onSurface.copy(alpha = 0.45f)
                    )
                }
            } else {
                LazyVerticalGrid(
                    columns = GridCells.Fixed(columns),
                    modifier = Modifier.weight(1f).fillMaxWidth(),
                    userScrollEnabled = !fits,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = if (fits) {
                        Arrangement.SpaceEvenly
                    } else {
                        Arrangement.spacedBy(6.dp)
                    }
                ) {
                    items(apps) { app ->
                        LauncherTile(app, state, iconSize, verticalTiles, dense)
                    }
                }
                Spacer(Modifier.height(6.dp))
                if (!dense) Text(
                    "Appui long sur une application pour l'épingler",
                    style = MaterialTheme.typography.labelSmall,
                    color = onSurface.copy(alpha = 0.3f)
                )
            }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun LauncherTile(
    app: AppEntry,
    state: CarState,
    iconSize: Dp,
    vertical: Boolean,
    dense: Boolean
) {
    val favorite = app.pkg in state.settings.favorites
    val shape = iconShapeFor(state.settings.theme.iconShape, state.settings.theme.corner)
    val size = if (dense) 36.dp else iconSize
    val click = Modifier
        .fillMaxWidth()
        .clip(MaterialTheme.shapes.medium)
        .combinedClickable(
            onClick = { state.launch(app.pkg) },
            onLongClick = { state.toggleFavorite(app.pkg) }
        )
    if (vertical) {
        Column(
            click.padding(vertical = if (dense) 2.dp else 6.dp, horizontal = 2.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            AppIcon(app = app, size = size * 0.86f, shape = shape, favorite = favorite)
            Spacer(Modifier.height(5.dp))
            Text(
                app.label,
                style = if (dense) MaterialTheme.typography.labelSmall
                else MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.9f),
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
                textAlign = TextAlign.Center
            )
        }
    } else {
        Row(
            click.padding(vertical = if (dense) 2.dp else 6.dp, horizontal = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.Center
        ) {
            AppIcon(app = app, size = size, shape = shape, favorite = favorite)
            Spacer(Modifier.width(12.dp))
            Text(
                app.label,
                style = if (dense) MaterialTheme.typography.labelSmall
                else MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.92f),
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

/* ------------------------------------------------------------------ */
/* Dock                                                                */
/* ------------------------------------------------------------------ */

@Composable
private fun DockBar(state: CarState, onOpenApps: () -> Unit) {
    BoxWithConstraints(Modifier.fillMaxWidth()) {
        val compact = maxWidth < 620.dp
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.Center) {
            GlassCard(contentPadding = PaddingValues(6.dp)) {
                Row(horizontalArrangement = Arrangement.spacedBy(if (compact) 4.dp else 6.dp)) {
                    DockItem(Icons.Rounded.Navigation, "Navigation", "Nav.", true, compact) {
                        if (!state.launchFirst(NAV_PACKAGES)) onOpenApps()
                    }
                    DockItem(Icons.Rounded.MusicNote, "Musique", "Musique", false, compact) {
                        if (!state.launchFirst(MUSIC_PACKAGES)) onOpenApps()
                    }
                    DockItem(Icons.Rounded.Phone, "Téléphone", "Appel", false, compact) {
                        if (!state.dial()) onOpenApps()
                    }
                    DockItem(Icons.Rounded.Apps, "Toutes les apps", "Apps", false, compact, onOpenApps)
                }
            }
        }
    }
}

@Composable
private fun DockItem(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    label: String,
    shortLabel: String,
    active: Boolean,
    compact: Boolean,
    onClick: () -> Unit
) {
    val onSurface = MaterialTheme.colorScheme.onSurface
    val base = Modifier
        .clip(MaterialTheme.shapes.medium)
        .background(
            if (active) MaterialTheme.colorScheme.primary.copy(alpha = 0.16f)
            else Color.Transparent
        )
        .border(
            1.dp,
            if (active) MaterialTheme.colorScheme.primary.copy(alpha = 0.35f)
            else Color.Transparent,
            MaterialTheme.shapes.medium
        )
        .clickable(onClick = onClick)
        .height(56.dp)
    if (compact) {
        Column(
            base.width(64.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center
        ) {
            Icon(
                icon, contentDescription = label,
                tint = if (active) MaterialTheme.colorScheme.primary else onSurface.copy(alpha = 0.65f),
                modifier = Modifier.size(19.dp)
            )
            Text(
                shortLabel,
                style = MaterialTheme.typography.labelSmall.copy(fontSize = 9.sp),
                color = if (active) MaterialTheme.colorScheme.primary
                else onSurface.copy(alpha = 0.55f),
                maxLines = 1
            )
        }
    } else {
        Row(
            base.padding(horizontal = 18.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Icon(
                icon, null,
                tint = if (active) MaterialTheme.colorScheme.primary else onSurface.copy(alpha = 0.6f),
                modifier = Modifier.size(20.dp)
            )
            Text(
                label,
                style = MaterialTheme.typography.labelLarge,
                color = if (active) onSurface else onSurface.copy(alpha = 0.7f),
                maxLines = 1
            )
        }
    }
}
