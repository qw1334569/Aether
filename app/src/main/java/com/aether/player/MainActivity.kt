package com.aether.player

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.media.MediaMetadataRetriever
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.compose.BackHandler
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.*
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.graphics.*
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import androidx.media3.common.Player
import com.aether.player.data.AudioSort
import com.aether.player.data.AudioTrack
import com.aether.player.data.LocalAudioRepository
import com.aether.player.playback.AudioPlayer
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlin.math.roundToInt

private val Background = Color(0xFF080B15)
private val Glass = Color(0xFF202C43)
private val Accent = Color(0xFFAAC4FF)
private val SecondaryAccent = Color(0xFFBBA8FF)

enum class SongDensity(
    val label: String,
    val artworkSize: Int,
    val rowPadding: Int
) {
    COMPACT("紧凑", 46, 8),
    STANDARD("标准", 58, 12),
    RELAXED("宽松", 70, 16)
}

enum class ThemePreset(val label: String) {
    OCEAN("深海蓝"),
    PURPLE("极夜紫"),
    BLACK("纯粹黑"),
    GREEN("翡翠绿")
}

enum class DividerStyle(val label: String) {
    SOLID("实线"),
    DASHED("虚线"),
    DOTTED("点线"),
    FADE("渐隐线")
}

enum class AnimationSpeed(
    val label: String,
    val multiplier: Float
) {
    SLOW("慢速 0.5x", 0.5f),
    SOFT("柔和 0.75x", 0.75f),
    STANDARD("标准 1.0x", 1f),
    FAST("快速 1.25x", 1.25f),
    VERY_FAST("极速 1.5x", 1.5f)
}

data class ListSettings(
    val density: SongDensity = SongDensity.STANDARD,
    val rowSpacing: Float = 8f,
    val artworkSpacing: Float = 12f,
    val sidePadding: Float = 4f,
    val textSpacing: Float = 4f,
    val dividerEnabled: Boolean = true,
    val dividerStyle: DividerStyle = DividerStyle.SOLID,
    val dividerThickness: Float = 1f,
    val dividerAlpha: Float = 0.12f,
    val theme: ThemePreset = ThemePreset.OCEAN,
    val customAccent: String = "",
    val animationSpeed: AnimationSpeed = AnimationSpeed.STANDARD
)

data class AetherColors(
    val background: Color,
    val panel: Color,
    val accent: Color,
    val secondary: Color,
    val text: Color,
    val secondaryText: Color
)

private fun getThemeColors(settings: ListSettings): AetherColors {
    val preset = when (settings.theme) {
        ThemePreset.OCEAN -> AetherColors(
            Color(0xFF080B15),
            Color(0xFF202C43),
            Color(0xFFAAC4FF),
            Color(0xFFBBA8FF),
            Color.White,
            Color(0xFFB8C0D0)
        )
        ThemePreset.PURPLE -> AetherColors(
            Color(0xFF100B1C),
            Color(0xFF30213F),
            Color(0xFFD0B3FF),
            Color(0xFFEEA9E8),
            Color.White,
            Color(0xFFD0C1DA)
        )
        ThemePreset.BLACK -> AetherColors(
            Color(0xFF050505),
            Color(0xFF1B1B1B),
            Color(0xFFE0E0E0),
            Color(0xFF9E9E9E),
            Color.White,
            Color(0xFFAAAAAA)
        )
        ThemePreset.GREEN -> AetherColors(
            Color(0xFF07140F),
            Color(0xFF18352A),
            Color(0xFF8BE0B0),
            Color(0xFFB3E6A0),
            Color.White,
            Color(0xFFB6D0C0)
        )
    }

    val custom = settings.customAccent.trim()
    val customColor = try {
        if (custom.matches(Regex("^#([0-9A-Fa-f]{6})$"))) {
            Color(android.graphics.Color.parseColor(custom))
        } else {
            null
        }
    } catch (_: Exception) {
        null
    }

    return if (customColor != null) {
        preset.copy(accent = customColor)
    } else {
        preset
    }
}

private fun loadSettings(context: Context): ListSettings {
    val p = context.getSharedPreferences(
        "aether_settings",
        Context.MODE_PRIVATE
    )

    return ListSettings(
        density = runCatching {
            SongDensity.valueOf(
                p.getString("density", "STANDARD")!!
            )
        }.getOrDefault(SongDensity.STANDARD),
        rowSpacing = p.getFloat("rowSpacing", 8f),
        artworkSpacing = p.getFloat("artworkSpacing", 12f),
        sidePadding = p.getFloat("sidePadding", 4f),
        textSpacing = p.getFloat("textSpacing", 4f),
        dividerEnabled = p.getBoolean("dividerEnabled", true),
        dividerStyle = runCatching {
            DividerStyle.valueOf(
                p.getString("dividerStyle", "SOLID")!!
            )
        }.getOrDefault(DividerStyle.SOLID),
        dividerThickness = p.getFloat("dividerThickness", 1f),
        dividerAlpha = p.getFloat("dividerAlpha", 0.12f),
        theme = runCatching {
            ThemePreset.valueOf(
                p.getString("theme", "OCEAN")!!
            )
        }.getOrDefault(ThemePreset.OCEAN),
        customAccent = p.getString("customAccent", "") ?: "",
        animationSpeed = runCatching {
            AnimationSpeed.valueOf(
                p.getString("animationSpeed", "STANDARD")!!
            )
        }.getOrDefault(AnimationSpeed.STANDARD)
    )
}

private fun saveSettings(context: Context, s: ListSettings) {
    context.getSharedPreferences(
        "aether_settings",
        Context.MODE_PRIVATE
    ).edit().apply {
        putString("density", s.density.name)
        putFloat("rowSpacing", s.rowSpacing)
        putFloat("artworkSpacing", s.artworkSpacing)
        putFloat("sidePadding", s.sidePadding)
        putFloat("textSpacing", s.textSpacing)
        putBoolean("dividerEnabled", s.dividerEnabled)
        putString("dividerStyle", s.dividerStyle.name)
        putFloat("dividerThickness", s.dividerThickness)
        putFloat("dividerAlpha", s.dividerAlpha)
        putString("theme", s.theme.name)
        putString("customAccent", s.customAccent)
        putString("animationSpeed", s.animationSpeed.name)
        apply()
    }
}

class MainActivity : ComponentActivity() {

    private lateinit var audioPlayer: AudioPlayer
    private var hasAudioPermission by mutableStateOf(false)

    private val permissionLauncher =
        registerForActivityResult(
            ActivityResultContracts.RequestPermission()
        ) {
            hasAudioPermission = it
        }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        audioPlayer = AudioPlayer(this)

        val permission = if (Build.VERSION.SDK_INT >= 33) {
            Manifest.permission.READ_MEDIA_AUDIO
        } else {
            Manifest.permission.READ_EXTERNAL_STORAGE
        }

        hasAudioPermission =
            ContextCompat.checkSelfPermission(
                this,
                permission
            ) == PackageManager.PERMISSION_GRANTED

        setContent {
            AetherApp(
                hasAudioPermission = hasAudioPermission,
                audioPlayer = audioPlayer,
                onRequestPermission = {
                    permissionLauncher.launch(permission)
                }
            )
        }
    }

    override fun onDestroy() {
        if (::audioPlayer.isInitialized) {
            audioPlayer.release()
        }
        super.onDestroy()
    }
}

@Composable
fun AetherApp(
    hasAudioPermission: Boolean,
    audioPlayer: AudioPlayer,
    onRequestPermission: () -> Unit
) {
    val context = LocalContext.current
    val density = LocalDensity.current

    var settings by remember {
        mutableStateOf(loadSettings(context))
    }

    val animationMultiplier = settings.animationSpeed.multiplier

    var page by remember { mutableStateOf("本地") }
    var currentSong by remember { mutableStateOf<AudioTrack?>(null) }
    var isPlaying by remember { mutableStateOf(false) }

    var currentPlaylist by remember {
        mutableStateOf<List<AudioTrack>>(emptyList())
    }

    val latestPlaylist by rememberUpdatedState(currentPlaylist)

    DisposableEffect(audioPlayer) {
        val listener = object : Player.Listener {
            override fun onMediaItemTransition(
                mediaItem: androidx.media3.common.MediaItem?,
                reason: Int
            ) {
                val index = audioPlayer.exoPlayer.currentMediaItemIndex
                currentSong = latestPlaylist.getOrNull(index)
            }

            override fun onIsPlayingChanged(playing: Boolean) {
                isPlaying = playing
            }

            override fun onPlaybackStateChanged(playbackState: Int) {
                isPlaying = audioPlayer.isPlaying()
            }
        }

        audioPlayer.addListener(listener)
        isPlaying = audioPlayer.isPlaying()

        onDispose {
            audioPlayer.removeListener(listener)
        }
    }

    var headerCollapse by remember {
        mutableFloatStateOf(0f)
    }

    var capsuleExpansion by remember {
        mutableFloatStateOf(0f)
    }

    var capsuleIsDragging by remember {
        mutableStateOf(false)
    }

    var sharedArtworkTransition by remember {
        mutableStateOf(false)
    }

    var capsuleArtworkRect by remember {
        mutableStateOf<Rect?>(null)
    }

    var playerArtworkRect by remember {
        mutableStateOf<Rect?>(null)
    }

    var capsuleArtwork by remember {
        mutableStateOf<Bitmap?>(null)
    }

    val animatedCapsuleExpansion by animateFloatAsState(
        targetValue = capsuleExpansion,
        animationSpec = spring(
            dampingRatio = 0.78f,
            stiffness = 240f * animationMultiplier * animationMultiplier
        ),
        label = "capsuleExpansion"
    )

    val displayedCapsuleExpansion = (
        if (capsuleIsDragging) {
            capsuleExpansion
        } else {
            animatedCapsuleExpansion
        }
    ).coerceIn(0f, 1f)

    LaunchedEffect(
        page,
        sharedArtworkTransition,
        capsuleExpansion,
        capsuleIsDragging,
        animatedCapsuleExpansion
    ) {
        if (!sharedArtworkTransition) {
            return@LaunchedEffect
        }

        if (page == "播放") {
            if (displayedCapsuleExpansion >= 0.98f) {
                delay((700 / animationMultiplier).toLong())
                sharedArtworkTransition = false
            }
        } else if (
            page == "本地" &&
            !capsuleIsDragging &&
            capsuleExpansion <= 0.001f &&
            animatedCapsuleExpansion <= 0.001f
        ) {
            delay((450 / animationMultiplier).toLong())
            sharedArtworkTransition = false
        }
    }

    val animatedCollapse by animateFloatAsState(
        targetValue = headerCollapse,
        animationSpec = spring(
            dampingRatio = 0.85f,
            stiffness = 280f * animationMultiplier * animationMultiplier
        ),
        label = "headerCollapse"
    )

    val headerHeight = 48f - 14f * animatedCollapse
    val headerTitleSize = 15f - 3.5f * animatedCollapse
    val headerButtonSize = 14f - 2f * animatedCollapse
    val headerSpacing = 12f - 6f * animatedCollapse

    val colors = remember(settings) {
        getThemeColors(settings)
    }

    fun updateSettings(newSettings: ListSettings) {
        settings = newSettings
        saveSettings(context, newSettings)
    }

    BackHandler(enabled = page != "本地") {
        page = "本地"
        headerCollapse = 0f
        capsuleExpansion = 0f
        capsuleIsDragging = false
        sharedArtworkTransition = false
    }

    MaterialTheme(
        colorScheme = darkColorScheme(
            background = colors.background,
            surface = colors.panel,
            primary = colors.accent,
            onBackground = colors.text,
            onSurface = colors.text
        )
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(
                    Brush.verticalGradient(
                        listOf(
                            colors.panel.copy(alpha = 0.9f),
                            colors.background
                        )
                    )
                )
        ) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(
                        horizontal = 10.dp,
                        vertical = 14.dp
                    )
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(headerHeight.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    if (page == "本地") {
                        Text(
                            "AETHER",
                            color = colors.accent,
                            fontSize = headerTitleSize.sp,
                            letterSpacing = (5f - 2f * animatedCollapse).sp,
                            fontWeight = FontWeight.Bold
                        )

                        TextButton(
                            onClick = {
                                page = "设置"
                                headerCollapse = 0f
                                sharedArtworkTransition = false
                            },
                            contentPadding = PaddingValues(
                                horizontal = 10.dp,
                                vertical = 0.dp
                            )
                        ) {
                            Text(
                                "⚙ 设置",
                                color = colors.accent,
                                fontSize = headerButtonSize.sp
                            )
                        }
                    } else {
                        TextButton(
                            onClick = {
                                page = "本地"
                                headerCollapse = 0f
                                capsuleExpansion = 0f
                                capsuleIsDragging = false
                                sharedArtworkTransition = false
                            }
                        ) {
                            Text(
                                "‹ 返回",
                                color = colors.accent
                            )
                        }

                        Text(
                            if (page == "播放") "正在播放" else "设置",
                            color = colors.text,
                            fontWeight = FontWeight.Bold
                        )

                        Spacer(Modifier.width(56.dp))
                    }
                }

                Spacer(Modifier.height(headerSpacing.dp))

                Box(
                    Modifier.weight(1f)
                ) {
                    Crossfade(
                        targetState = page,
                        animationSpec = tween(
                            durationMillis = (360 / animationMultiplier).roundToInt(),
                            easing = FastOutSlowInEasing
                        ),
                        label = "aetherPageTransition"
                    ) { targetPage ->
                        when (targetPage) {
                            "本地" -> Box(
                                modifier = Modifier.fillMaxSize()
                            ) {
                                LocalPage(
                                    hasAudioPermission = hasAudioPermission,
                                    onRequestPermission = onRequestPermission,
                                    settings = settings,
                                    colors = colors,
                                    bottomInset = if (currentSong != null) {
                                        104.dp
                                    } else {
                                        20.dp
                                    },
                                    onScrollDelta = { delta ->
                                        headerCollapse = (
                                            headerCollapse - delta / 180f
                                        ).coerceIn(0f, 1f)
                                    },
                                    onPlaySong = { songs, index ->
                                        if (index in songs.indices) {
                                            currentPlaylist = songs
                                            currentSong = songs[index]

                                            audioPlayer.playPlaylist(
                                                songs.map { it.uri },
                                                index
                                            )

                                            sharedArtworkTransition = false
                                            page = "播放"
                                            headerCollapse = 0f
                                            capsuleExpansion = 0f
                                            capsuleIsDragging = false
                                        }
                                    }
                                )

                                if (currentSong != null) {
                                    Box(
                                        modifier = Modifier
                                            .align(Alignment.BottomCenter)
                                            .fillMaxWidth()
                                            .padding(
                                                horizontal = 4.dp,
                                                vertical = 8.dp
                                            )
                                    ) {
                                        PlaybackCapsule(
                                            song = currentSong,
                                            isPlaying = isPlaying,
                                            audioPlayer = audioPlayer,
                                            onOpenPlayer = {
                                                sharedArtworkTransition = false
                                                capsuleExpansion = 0f
                                                capsuleIsDragging = false
                                                page = "播放"
                                                headerCollapse = 0f
                                            },
                                            onDragProgress = { progress ->
                                                capsuleIsDragging = true
                                                capsuleExpansion = progress

                                                if (progress > 0.001f) {
                                                    sharedArtworkTransition = true
                                                }
                                            },
                                            onDragEnd = { shouldExpand ->
                                                capsuleIsDragging = false

                                                if (shouldExpand) {
                                                    capsuleExpansion = 1f
                                                    page = "播放"
                                                    headerCollapse = 0f
                                                } else {
                                                    capsuleExpansion = 0f
                                                }
                                            },
                                            onArtworkReady = { bitmap ->
                                                capsuleArtwork = bitmap
                                            },
                                            onArtworkPosition = { rect ->
                                                capsuleArtworkRect = rect
                                            }
                                        )
                                    }
                                }
                            }

                            "播放" -> PlayerPage(
                                song = currentSong,
                                isPlaying = isPlaying,
                                colors = colors,
                                animationMultiplier = animationMultiplier,
                                onToggle = {
                                    audioPlayer.togglePlayPause()
                                },
                                onNext = {
                                    audioPlayer.next()
                                },
                                onPrevious = {
                                    audioPlayer.previous()
                                },
                                onClose = {
                                    page = "本地"
                                    headerCollapse = 0f
                                    capsuleExpansion = 0f
                                    capsuleIsDragging = false
                                    sharedArtworkTransition = false
                                },
                                onArtworkPosition = { rect ->
                                    playerArtworkRect = rect
                                },
                                artworkAlpha = if (
                                    sharedArtworkTransition
                                ) 0f else 1f
                            )

                            "设置" -> SettingsPage(
                                settings = settings,
                                colors = colors,
                                onChange = ::updateSettings
                            )
                        }
                    }
                }
            }

            if (
                page == "本地" &&
                currentSong != null &&
                displayedCapsuleExpansion > 0.001f
            ) {
                val expansion = displayedCapsuleExpansion

                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(
                            Color.Black.copy(
                                alpha = 0.62f * expansion
                            )
                        )
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .graphicsLayer {
                                alpha = expansion
                                scaleX = 1f
                                scaleY = 1f
                                translationY = 0f
                            },
                        contentAlignment = Alignment.Center
                    ) {
                        PlayerPage(
                            song = currentSong,
                            isPlaying = isPlaying,
                            colors = colors,
                            animationMultiplier = animationMultiplier,
                            onToggle = {
                                audioPlayer.togglePlayPause()
                            },
                            onNext = {
                                audioPlayer.next()
                            },
                            onPrevious = {
                                audioPlayer.previous()
                            },
                            onClose = {
                                capsuleExpansion = 0f
                                capsuleIsDragging = false
                                page = "本地"
                                headerCollapse = 0f
                                sharedArtworkTransition = false
                            },
                            onArtworkPosition = { rect ->
                                playerArtworkRect = rect
                            },
                            artworkAlpha = 0f
                        )
                    }
                }
            }

            if (
                sharedArtworkTransition &&
                capsuleArtwork != null &&
                capsuleArtworkRect != null &&
                playerArtworkRect != null &&
                (page == "本地" || page == "播放")
            ) {
                val start = capsuleArtworkRect!!
                val end = playerArtworkRect!!

                val progress = displayedCapsuleExpansion.coerceIn(0f, 1f)

                val left = start.left + (end.left - start.left) * progress
                val top = start.top + (end.top - start.top) * progress
                val width = start.width + (end.width - start.width) * progress
                val height = start.height + (end.height - start.height) * progress

                val corner = 12f + 12f * progress

                Image(
                    bitmap = capsuleArtwork!!.asImageBitmap(),
                    contentDescription = "专辑封面过渡",
                    modifier = Modifier
                        .offset {
                            IntOffset(
                                left.roundToInt(),
                                top.roundToInt()
                            )
                        }
                        .size(
                            with(density) { width.toDp() },
                            with(density) { height.toDp() }
                        )
                        .graphicsLayer {
                            shape = RoundedCornerShape(corner.dp)
                            clip = true
                        },
                    contentScale = ContentScale.Crop
                )
            }
        }
    }
}

@Composable
fun LocalPage(
    hasAudioPermission: Boolean,
    onRequestPermission: () -> Unit,
    settings: ListSettings,
    colors: AetherColors,
    bottomInset: androidx.compose.ui.unit.Dp = 20.dp,
    onScrollDelta: (Float) -> Unit,
    onPlaySong: (List<AudioTrack>, Int) -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    var songs by remember {
        mutableStateOf<List<AudioTrack>>(emptyList())
    }

    var isLoading by remember {
        mutableStateOf(false)
    }

    var errorMessage by remember {
        mutableStateOf<String?>(null)
    }

    var selectedSort by remember {
        mutableStateOf(AudioSort.DATE_MODIFIED)
    }

    var ascending by remember {
        mutableStateOf(false)
    }

    var sortExpanded by remember {
        mutableStateOf(false)
    }

    val currentOnScrollDelta by rememberUpdatedState(onScrollDelta)

    val nestedScrollConnection = remember {
        object : androidx.compose.ui.input.nestedscroll.NestedScrollConnection {
            override fun onPreScroll(
                available: Offset,
                source: androidx.compose.ui.input.nestedscroll.NestedScrollSource
            ): Offset {
                currentOnScrollDelta(available.y)
                return Offset.Zero
            }
        }
    }

    LaunchedEffect(
        hasAudioPermission,
        selectedSort,
        ascending
    ) {
        if (hasAudioPermission) {
            isLoading = true
            errorMessage = null

            try {
                songs = LocalAudioRepository(context).getSongs(
                    selectedSort,
                    ascending
                )
            } catch (e: Exception) {
                errorMessage = e.message ?: "读取音乐失败"
            }

            isLoading = false
        } else {
            songs = emptyList()
        }
    }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .nestedScroll(nestedScrollConnection),
        contentPadding = PaddingValues(
            bottom = bottomInset + 20.dp
        )
    ) {
        item {
            Text(
                "你的音乐",
                fontSize = 30.sp,
                fontWeight = FontWeight.Bold,
                color = colors.text
            )

            Spacer(Modifier.height(6.dp))

            Text(
                "LOCAL MUSIC LIBRARY",
                fontSize = 10.sp,
                letterSpacing = 2.sp,
                color = colors.secondaryText
            )

            Spacer(Modifier.height(18.dp))
        }

        if (!hasAudioPermission) {
            item {
                GlassPanel(colors) {
                    Column(
                        Modifier
                            .fillMaxWidth()
                            .padding(24.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Text("♫", fontSize = 48.sp, color = colors.accent)
                        Text("需要访问本地音乐", color = colors.text)
                        Spacer(Modifier.height(16.dp))
                        Button(onClick = onRequestPermission) {
                            Text("授权访问音乐")
                        }
                    }
                }
            }
        } else {
            item {
                Row(
                    Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        "${songs.size} 首歌曲",
                        color = colors.secondaryText,
                        fontSize = 13.sp
                    )

                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Box {
                            TextButton(onClick = { sortExpanded = true }) {
                                Text(
                                    when (selectedSort) {
                                        AudioSort.DATE_MODIFIED -> "修改时间"
                                        AudioSort.DATE_ADDED -> "添加时间"
                                        AudioSort.TITLE -> "歌曲名称"
                                        AudioSort.ARTIST -> "艺术家"
                                        AudioSort.ALBUM -> "专辑"
                                        AudioSort.DURATION -> "时长"
                                    },
                                    color = colors.accent
                                )
                            }

                            DropdownMenu(
                                expanded = sortExpanded,
                                onDismissRequest = { sortExpanded = false }
                            ) {
                                AudioSort.values().forEach { sort ->
                                    DropdownMenuItem(
                                        text = {
                                            Text(
                                                when (sort) {
                                                    AudioSort.DATE_MODIFIED -> "修改时间"
                                                    AudioSort.DATE_ADDED -> "添加时间"
                                                    AudioSort.TITLE -> "歌曲名称"
                                                    AudioSort.ARTIST -> "艺术家"
                                                    AudioSort.ALBUM -> "专辑"
                                                    AudioSort.DURATION -> "时长"
                                                }
                                            )
                                        },
                                        onClick = {
                                            selectedSort = sort
                                            sortExpanded = false
                                        }
                                    )
                                }
                            }
                        }

                        TextButton(onClick = { ascending = !ascending }) {
                            Text(
                                if (ascending) "正序 ↑" else "倒序 ↓",
                                color = colors.accent
                            )
                        }
                    }
                }

                Spacer(Modifier.height(8.dp))
            }

            when {
                isLoading -> {
                    item {
                        Text("正在扫描本地音乐…", color = colors.secondaryText)
                    }
                }

                errorMessage != null -> {
                    item {
                        Text(
                            "读取失败：$errorMessage",
                            color = Color(0xFFFF9999)
                        )
                    }
                }

                songs.isEmpty() -> {
                    item {
                        GlassPanel(colors) {
                            Column(
                                Modifier
                                    .fillMaxWidth()
                                    .padding(24.dp),
                                horizontalAlignment = Alignment.CenterHorizontally
                            ) {
                                Text("♫", fontSize = 42.sp, color = colors.accent)
                                Text("暂未找到本地歌曲", color = colors.text)
                                Text(
                                    "请检查手机中是否存有音乐文件",
                                    color = colors.secondaryText,
                                    fontSize = 12.sp
                                )
                            }
                        }
                    }
                }

                else -> {
                    items(
                        items = songs,
                        key = { it.id }
                    ) { song ->
                        val index = songs.indexOf(song)

                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(
                                    horizontal = settings.sidePadding.dp
                                )
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable {
                                        onPlaySong(songs, index)
                                    }
                                    .padding(
                                        vertical = settings.rowSpacing.dp
                                    ),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                SongArtwork(
                                    song = song,
                                    size = settings.density.artworkSize.dp,
                                    colors = colors
                                )

                                Spacer(
                                    Modifier.width(settings.artworkSpacing.dp)
                                )

                                Column(Modifier.weight(1f)) {
                                    Text(
                                        song.title,
                                        color = colors.text,
                                        fontSize = 14.sp,
                                        fontWeight = FontWeight.Medium,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )

                                    Spacer(
                                        Modifier.height(settings.textSpacing.dp)
                                    )

                                    Text(
                                        "${song.artist} · ${song.album}",
                                        color = colors.secondaryText,
                                        fontSize = 11.sp,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }

                                Spacer(Modifier.width(8.dp))

                                Text(
                                    formatDuration(song.duration),
                                    color = colors.secondaryText,
                                    fontSize = 11.sp
                                )
                            }

                            if (settings.dividerEnabled) {
                                SongDivider(settings, colors)
                            }
                        }
                    }
                }
            }

            item {
                Spacer(Modifier.height(8.dp))

                TextButton(
                    onClick = {
                        scope.launch {
                            isLoading = true

                            try {
                                songs = LocalAudioRepository(context).getSongs(
                                    selectedSort,
                                    ascending
                                )
                                errorMessage = null
                            } catch (e: Exception) {
                                errorMessage = e.message ?: "扫描失败"
                            }

                            isLoading = false
                        }
                    },
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text("重新扫描音乐", color = colors.accent)
                }
            }
        }
    }
}

@Composable
fun SongDivider(
    settings: ListSettings,
    colors: AetherColors
) {
    val alpha = settings.dividerAlpha.coerceIn(0f, 1f)
    val thickness = settings.dividerThickness.coerceAtLeast(0.5f)

    Canvas(
        modifier = Modifier
            .fillMaxWidth()
            .height((thickness + 4f).dp)
    ) {
        val y = size.height / 2f

        val pathEffect = when (settings.dividerStyle) {
            DividerStyle.SOLID -> null
            DividerStyle.DASHED -> PathEffect.dashPathEffect(floatArrayOf(16f, 9f))
            DividerStyle.DOTTED -> PathEffect.dashPathEffect(floatArrayOf(2f, 8f))
            DividerStyle.FADE -> null
        }

        if (settings.dividerStyle == DividerStyle.FADE) {
            drawLine(
                brush = Brush.horizontalGradient(
                    listOf(
                        Color.Transparent,
                        colors.accent.copy(alpha = alpha),
                        Color.Transparent
                    )
                ),
                start = Offset(0f, y),
                end = Offset(size.width, y),
                strokeWidth = thickness
            )
        } else {
            drawLine(
                color = colors.accent.copy(alpha = alpha),
                start = Offset(0f, y),
                end = Offset(size.width, y),
                strokeWidth = thickness,
                pathEffect = pathEffect
            )
        }
    }
}

@Composable
fun SongArtwork(
    song: AudioTrack,
    size: androidx.compose.ui.unit.Dp,
    colors: AetherColors
) {
    val context = LocalContext.current

    val artwork by produceState<Bitmap?>(
        initialValue = null,
        key1 = song.uri
    ) {
        value = withContext(Dispatchers.IO) {
            val retriever = MediaMetadataRetriever()

            try {
                retriever.setDataSource(context, song.uri)
                val picture = retriever.embeddedPicture

                if (picture != null) {
                    BitmapFactory.decodeByteArray(picture, 0, picture.size)
                } else {
                    null
                }
            } catch (_: Exception) {
                null
            } finally {
                try {
                    retriever.release()
                } catch (_: Exception) {
                }
            }
        }
    }

    Crossfade(
        targetState = artwork,
        animationSpec = tween(350),
        label = "songArtwork"
    ) { bitmap ->
        if (bitmap != null) {
            Image(
                bitmap = bitmap.asImageBitmap(),
                contentDescription = "专辑封面",
                modifier = Modifier
                    .size(size)
                    .clip(RoundedCornerShape(12.dp)),
                contentScale = ContentScale.Crop
            )
        } else {
            Box(
                modifier = Modifier
                    .size(size)
                    .clip(RoundedCornerShape(12.dp))
                    .background(
                        Brush.linearGradient(
                            listOf(
                                colors.accent.copy(alpha = 0.35f),
                                colors.secondary.copy(alpha = 0.25f)
                            )
                        )
                    ),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    "♫",
                    color = colors.accent,
                    fontSize = 22.sp
                )
            }
        }
    }
}

@Composable
fun SettingsPage(
    settings: ListSettings,
    colors: AetherColors,
    onChange: (ListSettings) -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
    ) {
        Text(
            "个性化设置",
            fontSize = 28.sp,
            fontWeight = FontWeight.Bold,
            color = colors.text
        )

        Spacer(Modifier.height(8.dp))

        Text(
            "让 Aether 按照你的喜好呈现",
            color = colors.secondaryText,
            fontSize = 13.sp
        )

        Spacer(Modifier.height(20.dp))

        GlassPanel(colors) {
            Column(
                Modifier
                    .fillMaxWidth()
                    .padding(18.dp)
            ) {
                Text(
                    "动画速度",
                    color = colors.text,
                    fontSize = 18.sp,
                    fontWeight = FontWeight.Bold
                )

                Spacer(Modifier.height(6.dp))

                Text(
                    "调整胶囊展开、封面移动、页面切换和标题栏动画速度。",
                    color = colors.secondaryText,
                    fontSize = 12.sp
                )

                Spacer(Modifier.height(12.dp))

                AnimationSpeed.values().forEach { option ->
                    Row(
                        Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(12.dp))
                            .clickable {
                                onChange(
                                    settings.copy(animationSpeed = option)
                                )
                            }
                            .padding(10.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(Modifier.weight(1f)) {
                            Text(
                                option.label,
                                color = colors.text
                            )

                            Text(
                                when (option) {
                                    AnimationSpeed.SLOW -> "最舒缓，动画持续时间更长"
                                    AnimationSpeed.SOFT -> "柔和自然，推荐选择"
                                    AnimationSpeed.STANDARD -> "默认动画速度"
                                    AnimationSpeed.FAST -> "更快速地完成过渡"
                                    AnimationSpeed.VERY_FAST -> "尽可能快速完成过渡"
                                },
                                color = colors.secondaryText,
                                fontSize = 11.sp
                            )
                        }

                        RadioButton(
                            selected = settings.animationSpeed == option,
                            onClick = {
                                onChange(
                                    settings.copy(animationSpeed = option)
                                )
                            }
                        )
                    }
                }
            }
        }

        Spacer(Modifier.height(16.dp))

        GlassPanel(colors) {
            Column(
                Modifier
                    .fillMaxWidth()
                    .padding(18.dp)
            ) {
                Text(
                    "歌曲列表大小",
                    color = colors.text,
                    fontSize = 18.sp,
                    fontWeight = FontWeight.Bold
                )

                Spacer(Modifier.height(12.dp))

                SongDensity.values().forEach { option ->
                    Row(
                        Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(12.dp))
                            .clickable {
                                onChange(settings.copy(density = option))
                            }
                            .padding(10.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(Modifier.weight(1f)) {
                            Text(option.label, color = colors.text)

                            Text(
                                when (option) {
                                    SongDensity.COMPACT -> "显示更多歌曲"
                                    SongDensity.STANDARD -> "平衡显示"
                                    SongDensity.RELAXED -> "更大封面和行高"
                                },
                                color = colors.secondaryText,
                                fontSize = 11.sp
                            )
                        }

                        RadioButton(
                            selected = settings.density == option,
                            onClick = {
                                onChange(settings.copy(density = option))
                            }
                        )
                    }
                }
            }
        }

        Spacer(Modifier.height(16.dp))

        GlassPanel(colors) {
            Column(
                Modifier
                    .fillMaxWidth()
                    .padding(18.dp)
            ) {
                Text(
                    "列表布局与间距",
                    color = colors.text,
                    fontSize = 18.sp,
                    fontWeight = FontWeight.Bold
                )

                Spacer(Modifier.height(8.dp))

                SettingSlider(
                    "歌曲行间距",
                    settings.rowSpacing,
                    0f,
                    24f,
                    "dp"
                ) {
                    onChange(settings.copy(rowSpacing = it))
                }

                SettingSlider(
                    "封面与文字间距",
                    settings.artworkSpacing,
                    0f,
                    32f,
                    "dp"
                ) {
                    onChange(settings.copy(artworkSpacing = it))
                }

                SettingSlider(
                    "列表左右边距",
                    settings.sidePadding,
                    0f,
                    32f,
                    "dp"
                ) {
                    onChange(settings.copy(sidePadding = it))
                }

                SettingSlider(
                    "歌曲信息间距",
                    settings.textSpacing,
                    0f,
                    16f,
                    "dp"
                ) {
                    onChange(settings.copy(textSpacing = it))
                }
            }
        }

        Spacer(Modifier.height(16.dp))

        GlassPanel(colors) {
            Column(
                Modifier
                    .fillMaxWidth()
                    .padding(18.dp)
            ) {
                Text(
                    "歌曲分隔线",
                    color = colors.text,
                    fontSize = 18.sp,
                    fontWeight = FontWeight.Bold
                )

                Row(
                    Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("显示分隔线", color = colors.secondaryText)

                    Switch(
                        checked = settings.dividerEnabled,
                        onCheckedChange = {
                            onChange(settings.copy(dividerEnabled = it))
                        }
                    )
                }

                if (settings.dividerEnabled) {
                    Spacer(Modifier.height(8.dp))

                    Text("分隔线样式", color = colors.secondaryText)

                    Row(
                        horizontalArrangement = Arrangement.spacedBy(5.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        DividerStyle.values().forEach { style ->
                            FilterChip(
                                selected = settings.dividerStyle == style,
                                onClick = {
                                    onChange(settings.copy(dividerStyle = style))
                                },
                                label = {
                                    Text(style.label, fontSize = 10.sp)
                                }
                            )
                        }
                    }

                    SettingSlider(
                        "分隔线粗细",
                        settings.dividerThickness,
                        0.5f,
                        4f,
                        "dp"
                    ) {
                        onChange(settings.copy(dividerThickness = it))
                    }

                    SettingSlider(
                        "分隔线透明度",
                        settings.dividerAlpha,
                        0f,
                        1f,
                        "%"
                    ) {
                        onChange(settings.copy(dividerAlpha = it))
                    }

                    Text("预览", color = colors.secondaryText, fontSize = 12.sp)
                    SongDivider(settings, colors)
                }
            }
        }

        Spacer(Modifier.height(16.dp))

        GlassPanel(colors) {
            Column(
                Modifier
                    .fillMaxWidth()
                    .padding(18.dp)
            ) {
                Text(
                    "整体颜色主题",
                    color = colors.text,
                    fontSize = 18.sp,
                    fontWeight = FontWeight.Bold
                )

                Spacer(Modifier.height(12.dp))

                ThemePreset.values().forEach { theme ->
                    Row(
                        Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(12.dp))
                            .clickable {
                                onChange(
                                    settings.copy(
                                        theme = theme,
                                        customAccent = ""
                                    )
                                )
                            }
                            .padding(10.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        val previewColor = when (theme) {
                            ThemePreset.OCEAN -> Color(0xFFAAC4FF)
                            ThemePreset.PURPLE -> Color(0xFFD0B3FF)
                            ThemePreset.BLACK -> Color(0xFFE0E0E0)
                            ThemePreset.GREEN -> Color(0xFF8BE0B0)
                        }

                        Box(
                            Modifier
                                .size(24.dp)
                                .clip(CircleShape)
                                .background(previewColor)
                        )

                        Spacer(Modifier.width(12.dp))

                        Text(
                            theme.label,
                            color = colors.text,
                            modifier = Modifier.weight(1f)
                        )

                        RadioButton(
                            selected = settings.theme == theme,
                            onClick = {
                                onChange(
                                    settings.copy(
                                        theme = theme,
                                        customAccent = ""
                                    )
                                )
                            }
                        )
                    }
                }

                Spacer(Modifier.height(12.dp))

                Text("自定义主强调色", color = colors.secondaryText)

                var hexInput by remember(settings.customAccent) {
                    mutableStateOf(settings.customAccent)
                }

                OutlinedTextField(
                    value = hexInput,
                    onValueChange = {
                        hexInput = it

                        if (it.matches(Regex("^#([0-9A-Fa-f]{6})$"))) {
                            onChange(settings.copy(customAccent = it))
                        }
                    },
                    modifier = Modifier.fillMaxWidth(),
                    singleLine = true,
                    label = {
                        Text("HEX，例如 #AAC4FF")
                    }
                )

                Text(
                    "输入完整的六位 HEX 颜色值即可应用。",
                    color = colors.secondaryText,
                    fontSize = 11.sp
                )
            }
        }

        Spacer(Modifier.height(16.dp))

        OutlinedButton(
            onClick = {
                onChange(ListSettings())
            },
            modifier = Modifier.fillMaxWidth()
        ) {
            Text("恢复全部默认设置")
        }

        Spacer(Modifier.height(24.dp))
    }
}

@Composable
fun SettingSlider(
    title: String,
    value: Float,
    min: Float,
    max: Float,
    unit: String,
    onChange: (Float) -> Unit
) {
    Column(Modifier.fillMaxWidth()) {
        Row(
            Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(title, fontSize = 13.sp)

            Text(
                if (unit == "%") {
                    "${(value * 100).toInt()}%"
                } else {
                    "${"%.1f".format(value)} $unit"
                },
                fontSize = 12.sp
            )
        }

        Slider(
            value = value.coerceIn(min, max),
            onValueChange = onChange,
            valueRange = min..max
        )
    }
}

@Composable
fun PlayerPage(
    song: AudioTrack?,
    isPlaying: Boolean,
    colors: AetherColors,
    animationMultiplier: Float = 1f,
    onToggle: () -> Unit,
    onNext: () -> Unit,
    onPrevious: () -> Unit,
    onClose: () -> Unit,
    onArtworkPosition: (Rect) -> Unit = {},
    artworkAlpha: Float = 1f
) {
    val context = LocalContext.current

    val albumArt by produceState<Bitmap?>(
        initialValue = null,
        key1 = song?.uri
    ) {
        value = null
        val uri = song?.uri ?: return@produceState

        value = withContext(Dispatchers.IO) {
            val retriever = MediaMetadataRetriever()

            try {
                retriever.setDataSource(context, uri)
                val picture = retriever.embeddedPicture

                if (picture != null) {
                    BitmapFactory.decodeByteArray(picture, 0, picture.size)
                } else {
                    null
                }
            } catch (_: Exception) {
                null
            } finally {
                try {
                    retriever.release()
                } catch (_: Exception) {
                }
            }
        }
    }

    val transition = rememberInfiniteTransition(label = "record")

    val rotation by transition.animateFloat(
        initialValue = 0f,
        targetValue = 360f,
        animationSpec = infiniteRepeatable(
            animation = tween(12000, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "recordRotation"
    )

    Column(
        Modifier
            .fillMaxWidth()
            .pointerInput(onClose) {
                var dragDistance = 0f

                detectVerticalDragGestures(
                    onVerticalDrag = { change, dragAmount ->
                        if (dragAmount > 0f) {
                            change.consume()
                            dragDistance += dragAmount
                        }
                    },
                    onDragEnd = {
                        if (dragDistance > 100.dp.toPx()) {
                            onClose()
                        }
                        dragDistance = 0f
                    },
                    onDragCancel = {
                        dragDistance = 0f
                    }
                )
            },
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Text(
            "正在播放",
            fontSize = 28.sp,
            color = colors.text,
            fontWeight = FontWeight.Bold
        )

        Spacer(Modifier.height(8.dp))

        Text(
            "NOW PLAYING",
            fontSize = 10.sp,
            letterSpacing = 3.sp,
            color = colors.accent
        )

        Spacer(Modifier.height(28.dp))

        GlassPanel(colors) {
            Column(
                Modifier
                    .fillMaxWidth()
                    .padding(22.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Crossfade(
                    targetState = albumArt,
                    modifier = Modifier
                        .fillMaxWidth()
                        .onGloballyPositioned { coordinates ->
                            onArtworkPosition(coordinates.boundsInRoot())
                        }
                        .graphicsLayer {
                            alpha = artworkAlpha
                        },
                    animationSpec = tween(
                        (650 / animationMultiplier).roundToInt()
                    ),
                    label = "albumArtTransition"
                ) { artwork ->
                    if (artwork != null) {
                        Image(
                            bitmap = artwork.asImageBitmap(),
                            contentDescription = "专辑封面",
                            modifier = Modifier
                                .fillMaxWidth()
                                .aspectRatio(1f)
                                .clip(RoundedCornerShape(24.dp)),
                            contentScale = ContentScale.Crop
                        )
                    } else {
                        Box(
                            Modifier
                                .fillMaxWidth()
                                .aspectRatio(1f)
                                .clip(RoundedCornerShape(24.dp))
                                .background(
                                    Brush.linearGradient(
                                        listOf(
                                            colors.accent,
                                            colors.secondary,
                                            colors.panel
                                        )
                                    )
                                ),
                            contentAlignment = Alignment.Center
                        ) {
                            Box(
                                Modifier
                                    .fillMaxWidth(0.72f)
                                    .aspectRatio(1f)
                                    .rotate(if (isPlaying) rotation else 0f)
                                    .clip(CircleShape)
                                    .background(
                                        Brush.radialGradient(
                                            listOf(
                                                Color(0xFF39445F),
                                                Color(0xFF111827),
                                                Color(0xFF05070D)
                                            )
                                        )
                                    )
                                    .border(
                                        1.dp,
                                        Color.White.copy(alpha = 0.18f),
                                        CircleShape
                                    ),
                                contentAlignment = Alignment.Center
                            ) {
                                Box(
                                    Modifier
                                        .size(58.dp)
                                        .clip(CircleShape)
                                        .background(colors.accent),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Box(
                                        Modifier
                                            .size(12.dp)
                                            .clip(CircleShape)
                                            .background(colors.background)
                                    )
                                }
                            }

                            Text(
                                "AETHER",
                                modifier = Modifier
                                    .align(Alignment.BottomCenter)
                                    .padding(bottom = 18.dp),
                                color = Color.White.copy(alpha = 0.75f),
                                letterSpacing = 4.sp,
                                fontSize = 10.sp
                            )
                        }
                    }
                }

                Spacer(Modifier.height(28.dp))

                Text(
                    song?.title ?: "尚未选择歌曲",
                    color = colors.text,
                    fontSize = 22.sp,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )

                Spacer(Modifier.height(8.dp))

                Text(
                    song?.artist ?: "选择一首本地音乐开始播放",
                    color = colors.secondaryText,
                    fontSize = 14.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )

                Spacer(Modifier.height(28.dp))

                Row(
                    Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceEvenly,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    TextButton(onClick = onPrevious) {
                        Text("上一首", color = colors.text)
                    }

                    Button(
                        onClick = onToggle,
                        modifier = Modifier
                            .height(58.dp)
                            .width(112.dp),
                        shape = RoundedCornerShape(22.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = colors.accent,
                            contentColor = colors.background
                        )
                    ) {
                        Text(
                            if (isPlaying) "暂停" else "播放",
                            fontSize = 16.sp,
                            fontWeight = FontWeight.Bold
                        )
                    }

                    TextButton(onClick = onNext) {
                        Text("下一首", color = colors.text)
                    }
                }

                Spacer(Modifier.height(12.dp))

                Text(
                    if (isPlaying) {
                        "正在播放 · AETHER AUDIO"
                    } else {
                        "已暂停"
                    },
                    color = colors.accent.copy(alpha = 0.8f),
                    fontSize = 11.sp,
                    letterSpacing = 1.sp
                )
            }
        }
    }
}

fun formatDuration(duration: Long): String {
    val totalSeconds = duration / 1000
    val minutes = totalSeconds / 60
    val seconds = totalSeconds % 60
    return "%d:%02d".format(minutes, seconds)
}

@Composable
fun GlassPanel(
    colors: AetherColors,
    content: @Composable () -> Unit
) {
    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .border(
                1.dp,
                Color.White.copy(alpha = 0.14f),
                RoundedCornerShape(26.dp)
            ),
        shape = RoundedCornerShape(26.dp),
        color = colors.panel.copy(alpha = 0.75f),
        shadowElevation = 8.dp
    ) {
        content()
    }
}
