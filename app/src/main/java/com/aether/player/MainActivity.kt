
package com.aether.player

import android.Manifest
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
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import com.aether.player.data.AudioSort
import com.aether.player.data.AudioTrack
import com.aether.player.data.LocalAudioRepository
import com.aether.player.playback.AudioPlayer
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private val Background = Color(0xFF080B15)
private val Glass = Color(0xFF202C43)
private val Accent = Color(0xFFAAC4FF)
private val SecondaryAccent = Color(0xFFBBA8FF)

enum class SongDensity(
    val label: String,
    val artworkSize: Int,
    val verticalPadding: Int
) {
    COMPACT("紧凑", 42, 8),
    STANDARD("标准", 54, 12),
    RELAXED("宽松", 66, 16)
}

class MainActivity : ComponentActivity() {

    private lateinit var audioPlayer: AudioPlayer

    private var hasAudioPermission by mutableStateOf(false)

    private val audioPermissionLauncher =
        registerForActivityResult(
            ActivityResultContracts.RequestPermission()
        ) {
            hasAudioPermission = it
        }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        audioPlayer = AudioPlayer(this)
        checkAudioPermission()

        setContent {
            AetherApp(
                hasAudioPermission = hasAudioPermission,
                audioPlayer = audioPlayer,
                onRequestPermission = {
                    requestAudioPermission()
                }
            )
        }
    }

    private fun checkAudioPermission() {
        val permission = getAudioPermission()

        hasAudioPermission =
            ContextCompat.checkSelfPermission(
                this,
                permission
            ) == PackageManager.PERMISSION_GRANTED
    }

    private fun requestAudioPermission() {
        audioPermissionLauncher.launch(getAudioPermission())
    }

    private fun getAudioPermission(): String {
        return if (Build.VERSION.SDK_INT >= 33) {
            Manifest.permission.READ_MEDIA_AUDIO
        } else {
            Manifest.permission.READ_EXTERNAL_STORAGE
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

    val preferences = remember {
        context.getSharedPreferences(
            "aether_settings",
            android.content.Context.MODE_PRIVATE
        )
    }

    var page by remember { mutableStateOf("本地") }
    var currentSong by remember { mutableStateOf<AudioTrack?>(null) }
    var isPlaying by remember { mutableStateOf(false) }

    var songDensity by remember {
        mutableStateOf(
            runCatching {
                SongDensity.valueOf(
                    preferences.getString(
                        "song_density",
                        "STANDARD"
                    ) ?: "STANDARD"
                )
            }.getOrDefault(SongDensity.STANDARD)
        )
    }

    BackHandler(enabled = page != "本地") {
        page = "本地"
    }

    MaterialTheme(
        colorScheme = darkColorScheme(
            background = Background,
            surface = Glass,
            primary = Accent
        )
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(
                    Brush.verticalGradient(
                        colors = listOf(
                            Color(0xFF27375C),
                            Color(0xFF111A30),
                            Background
                        )
                    )
                )
        ) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(
                        horizontal = 20.dp,
                        vertical = 14.dp
                    )
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    if (page == "本地") {
                        Text(
                            "AETHER",
                            fontSize = 15.sp,
                            letterSpacing = 5.sp,
                            color = Accent,
                            fontWeight = FontWeight.Bold
                        )

                        TextButton(
                            onClick = {
                                page = "设置"
                            }
                        ) {
                            Text(
                                "⚙ 设置",
                                color = Accent,
                                fontSize = 14.sp
                            )
                        }
                    } else {
                        TextButton(
                            onClick = {
                                page = "本地"
                            }
                        ) {
                            Text(
                                "‹ 返回",
                                color = Accent
                            )
                        }

                        Text(
                            when (page) {
                                "播放" -> "正在播放"
                                else -> "设置"
                            },
                            color = Color.White,
                            fontWeight = FontWeight.Bold
                        )

                        Spacer(Modifier.width(56.dp))
                    }
                }

                Spacer(Modifier.height(12.dp))

                Box(
                    modifier = Modifier.weight(1f)
                ) {
                    when (page) {
                        "本地" -> LocalPage(
                            hasAudioPermission = hasAudioPermission,
                            onRequestPermission = onRequestPermission,
                            density = songDensity,
                            onPlaySong = { songs, index ->
                                audioPlayer.playPlaylist(
                                    uris = songs.map { it.uri },
                                    startIndex = index
                                )

                                currentSong = songs[index]
                                isPlaying = true
                                page = "播放"
                            }
                        )

                        "播放" -> PlayerPage(
                            song = currentSong,
                            isPlaying = isPlaying,
                            onToggle = {
                                audioPlayer.togglePlayPause()
                                isPlaying = audioPlayer.isPlaying()
                            },
                            onNext = {
                                audioPlayer.next()
                                isPlaying = audioPlayer.isPlaying()
                            },
                            onPrevious = {
                                audioPlayer.previous()
                                isPlaying = audioPlayer.isPlaying()
                            }
                        )

                        "设置" -> SettingsPage(
                            density = songDensity,
                            onDensityChange = { newDensity ->
                                songDensity = newDensity
                                preferences.edit()
                                    .putString(
                                        "song_density",
                                        newDensity.name
                                    )
                                    .apply()
                            }
                        )
                    }
                }
            }
        }
    }
}

@Composable
fun LocalPage(
    hasAudioPermission: Boolean,
    onRequestPermission: () -> Unit,
    density: SongDensity,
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

    var sortMenuExpanded by remember {
        mutableStateOf(false)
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
                    sort = selectedSort,
                    ascending = ascending
                )
            } catch (e: Exception) {
                errorMessage = e.message ?: "读取音乐失败"
            }

            isLoading = false
        } else {
            songs = emptyList()
        }
    }

    Column(
        modifier = Modifier.fillMaxSize()
    ) {
        Text(
            "你的音乐",
            fontSize = 30.sp,
            fontWeight = FontWeight.Bold,
            color = Color.White
        )

        Spacer(Modifier.height(6.dp))

        Text(
            "LOCAL MUSIC LIBRARY",
            fontSize = 10.sp,
            letterSpacing = 2.sp,
            color = Color.LightGray
        )

        Spacer(Modifier.height(18.dp))

        if (!hasAudioPermission) {
            GlassPanel {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(24.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Text(
                        "♫",
                        fontSize = 48.sp,
                        color = Accent
                    )

                    Text(
                        "需要访问本地音乐",
                        color = Color.White
                    )

                    Spacer(Modifier.height(16.dp))

                    Button(onClick = onRequestPermission) {
                        Text("授权访问音乐")
                    }
                }
            }
        } else {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    "${songs.size} 首歌曲",
                    color = Color.LightGray,
                    fontSize = 13.sp
                )

                Row(
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Box {
                        TextButton(
                            onClick = {
                                sortMenuExpanded = true
                            }
                        ) {
                            Text(
                                when (selectedSort) {
                                    AudioSort.DATE_MODIFIED -> "修改时间"
                                    AudioSort.DATE_ADDED -> "添加时间"
                                    AudioSort.TITLE -> "歌曲名称"
                                    AudioSort.ARTIST -> "艺术家"
                                    AudioSort.ALBUM -> "专辑"
                                    AudioSort.DURATION -> "时长"
                                },
                                color = Accent
                            )
                        }

                        DropdownMenu(
                            expanded = sortMenuExpanded,
                            onDismissRequest = {
                                sortMenuExpanded = false
                            }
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
                                        sortMenuExpanded = false
                                    }
                                )
                            }
                        }
                    }

                    TextButton(
                        onClick = {
                            ascending = !ascending
                        }
                    ) {
                        Text(
                            if (ascending) "正序 ↑" else "倒序 ↓",
                            color = Accent
                        )
                    }
                }
            }

            Spacer(Modifier.height(8.dp))

            when {
                isLoading -> {
                    Text(
                        "正在扫描本地音乐…",
                        color = Color.LightGray
                    )
                }

                errorMessage != null -> {
                    Text(
                        "读取失败：$errorMessage",
                        color = Color(0xFFFF9999)
                    )
                }

                songs.isEmpty() -> {
                    GlassPanel {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(24.dp),
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            Text(
                                "♫",
                                fontSize = 42.sp,
                                color = Accent
                            )

                            Text(
                                "暂未找到本地歌曲",
                                color = Color.White
                            )

                            Text(
                                "请检查手机中是否存有音乐文件",
                                color = Color.LightGray,
                                fontSize = 12.sp
                            )
                        }
                    }
                }

                else -> {
                    GlassPanel {
                        LazyColumn(
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(max = 520.dp)
                                .padding(horizontal = 12.dp),
                            contentPadding = PaddingValues(vertical = 8.dp)
                        ) {
                            items(
                                items = songs,
                                key = { it.id }
                            ) { song ->
                                val index = songs.indexOf(song)

                                Column {
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .clickable {
                                                onPlaySong(songs, index)
                                            }
                                            .padding(
                                                vertical = density.verticalPadding.dp
                                            ),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        SongArtwork(
                                            song = song,
                                            size = density.artworkSize.dp
                                        )

                                        Spacer(Modifier.width(12.dp))

                                        Column(
                                            modifier = Modifier.weight(1f)
                                        ) {
                                            Text(
                                                song.title,
                                                color = Color.White,
                                                fontSize = 14.sp,
                                                fontWeight = FontWeight.Medium,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )

                                            Spacer(Modifier.height(4.dp))

                                            Text(
                                                "${song.artist} · ${song.album}",
                                                color = Color.LightGray,
                                                fontSize = 11.sp,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                        }

                                        Spacer(Modifier.width(8.dp))

                                        Text(
                                            formatDuration(song.duration),
                                            color = Color.LightGray,
                                            fontSize = 11.sp
                                        )
                                    }

                                    HorizontalDivider(
                                        color = Color.White.copy(alpha = 0.08f)
                                    )
                                }
                            }
                        }
                    }
                }
            }

            Spacer(Modifier.height(8.dp))

            TextButton(
                onClick = {
                    scope.launch {
                        isLoading = true

                        try {
                            songs = LocalAudioRepository(context).getSongs(
                                sort = selectedSort,
                                ascending = ascending
                            )
                            errorMessage = null
                        } catch (e: Exception) {
                            errorMessage = e.message ?: "扫描失败"
                        }

                        isLoading = false
                    }
                }
            ) {
                Text(
                    "重新扫描音乐",
                    color = Accent
                )
            }
        }
    }
}

@Composable
fun SongArtwork(
    song: AudioTrack,
    size: androidx.compose.ui.unit.Dp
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
                    BitmapFactory.decodeByteArray(
                        picture,
                        0,
                        picture.size
                    )
                } else {
                    null
                }
            } catch (e: Exception) {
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
                                Accent.copy(alpha = 0.35f),
                                SecondaryAccent.copy(alpha = 0.25f)
                            )
                        )
                    ),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    "♫",
                    color = Accent,
                    fontSize = 22.sp
                )
            }
        }
    }
}

@Composable
fun SettingsPage(
    density: SongDensity,
    onDensityChange: (SongDensity) -> Unit
) {
    Column(
        modifier = Modifier.fillMaxWidth()
    ) {
        Text(
            "个性化设置",
            fontSize = 28.sp,
            fontWeight = FontWeight.Bold,
            color = Color.White
        )

        Spacer(Modifier.height(8.dp))

        Text(
            "根据你的喜好调整 Aether",
            color = Color.LightGray,
            fontSize = 13.sp
        )

        Spacer(Modifier.height(24.dp))

        GlassPanel {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(20.dp)
            ) {
                Text(
                    "歌曲列表",
                    color = Color.White,
                    fontSize = 18.sp,
                    fontWeight = FontWeight.Bold
                )

                Spacer(Modifier.height(8.dp))

                Text(
                    "调整歌曲封面大小和列表间距",
                    color = Color.LightGray,
                    fontSize = 12.sp
                )

                Spacer(Modifier.height(18.dp))

                SongDensity.values().forEach { option ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(14.dp))
                            .clickable {
                                onDensityChange(option)
                            }
                            .padding(
                                horizontal = 12.dp,
                                vertical = 14.dp
                            ),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(
                            modifier = Modifier.weight(1f)
                        ) {
                            Text(
                                option.label,
                                color = Color.White,
                                fontSize = 15.sp,
                                fontWeight = FontWeight.Medium
                            )

                            Text(
                                when (option) {
                                    SongDensity.COMPACT -> "更紧凑，显示更多歌曲"
                                    SongDensity.STANDARD -> "平衡封面与显示空间"
                                    SongDensity.RELAXED -> "更大的封面和行间距"
                                },
                                color = Color.LightGray,
                                fontSize = 11.sp
                            )
                        }

                        RadioButton(
                            selected = density == option,
                            onClick = {
                                onDensityChange(option)
                            },
                            colors = RadioButtonDefaults.colors(
                                selectedColor = Accent,
                                unselectedColor = Color.LightGray
                            )
                        )
                    }
                }
            }
        }

        Spacer(Modifier.height(16.dp))

        GlassPanel {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(20.dp)
            ) {
                Text(
                    "关于 Aether",
                    color = Color.White,
                    fontSize = 17.sp,
                    fontWeight = FontWeight.Bold
                )

                Spacer(Modifier.height(8.dp))

                Text(
                    "本地音乐播放器",
                    color = Color.LightGray,
                    fontSize = 13.sp
                )

                Text(
                    "Version 1.0.0",
                    color = Color.LightGray,
                    fontSize = 12.sp
                )
            }
        }
    }
}

@Composable
fun PlayerPage(
    song: AudioTrack?,
    isPlaying: Boolean,
    onToggle: () -> Unit,
    onNext: () -> Unit,
    onPrevious: () -> Unit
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
                    BitmapFactory.decodeByteArray(
                        picture,
                        0,
                        picture.size
                    )
                } else {
                    null
                }
            } catch (e: Exception) {
                null
            } finally {
                try {
                    retriever.release()
                } catch (_: Exception) {
                }
            }
        }
    }

    val infiniteTransition =
        rememberInfiniteTransition(label = "record")

    val rotation by infiniteTransition.animateFloat(
        initialValue = 0f,
        targetValue = 360f,
        animationSpec = infiniteRepeatable(
            animation = tween(
                durationMillis = 12000,
                easing = LinearEasing
            ),
            repeatMode = RepeatMode.Restart
        ),
        label = "recordRotation"
    )

    Column(
        modifier = Modifier.fillMaxWidth(),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Text(
            "正在播放",
            fontSize = 28.sp,
            color = Color.White,
            fontWeight = FontWeight.Bold
        )

        Spacer(Modifier.height(8.dp))

        Text(
            "NOW PLAYING",
            fontSize = 10.sp,
            letterSpacing = 3.sp,
            color = Accent
        )

        Spacer(Modifier.height(28.dp))

        GlassPanel {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(22.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Crossfade(
                    targetState = albumArt,
                    animationSpec = tween(650),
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
                            modifier = Modifier
                                .fillMaxWidth()
                                .aspectRatio(1f)
                                .clip(RoundedCornerShape(24.dp))
                                .background(
                                    Brush.linearGradient(
                                        listOf(
                                            Color(0xFF506A9D),
                                            Color(0xFF242E50),
                                            Color(0xFF8068A8)
                                        )
                                    )
                                ),
                            contentAlignment = Alignment.Center
                        ) {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth(0.72f)
                                    .aspectRatio(1f)
                                    .rotate(
                                        if (isPlaying) rotation else 0f
                                    )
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
                                Column(
                                    modifier = Modifier.fillMaxSize(),
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                    verticalArrangement = Arrangement.Center
                                ) {
                                    repeat(5) {
                                        Box(
                                            modifier = Modifier
                                                .fillMaxWidth(0.75f)
                                                .height(1.dp)
                                                .background(
                                                    Color.White.copy(alpha = 0.12f)
                                                )
                                        )

                                        Spacer(Modifier.height(14.dp))
                                    }
                                }

                                Box(
                                    modifier = Modifier
                                        .size(58.dp)
                                        .clip(CircleShape)
                                        .background(
                                            Brush.linearGradient(
                                                listOf(
                                                    Accent,
                                                    SecondaryAccent
                                                )
                                            )
                                        ),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .size(12.dp)
                                            .clip(CircleShape)
                                            .background(
                                                Color(0xFF19243A)
                                            )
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
                    color = Color.White,
                    fontSize = 22.sp,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )

                Spacer(Modifier.height(8.dp))

                Text(
                    song?.artist ?: "选择一首本地音乐开始播放",
                    color = Color.LightGray,
                    fontSize = 14.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )

                Spacer(Modifier.height(28.dp))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceEvenly,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    TextButton(onClick = onPrevious) {
                        Text(
                            "上一首",
                            color = Color.White,
                            fontSize = 13.sp
                        )
                    }

                    Button(
                        onClick = onToggle,
                        modifier = Modifier
                            .height(58.dp)
                            .width(112.dp),
                        shape = RoundedCornerShape(22.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = Accent,
                            contentColor = Background
                        )
                    ) {
                        Text(
                            if (isPlaying) "暂停" else "播放",
                            fontSize = 16.sp,
                            fontWeight = FontWeight.Bold
                        )
                    }

                    TextButton(onClick = onNext) {
                        Text(
                            "下一首",
                            color = Color.White,
                            fontSize = 13.sp
                        )
                    }
                }

                Spacer(Modifier.height(12.dp))

                Text(
                    if (isPlaying) {
                        "正在播放 · AETHER AUDIO"
                    } else {
                        "已暂停"
                    },
                    color = Accent.copy(alpha = 0.8f),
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
        color = Glass.copy(alpha = 0.65f),
        shadowElevation = 8.dp
    ) {
        content()
    }
}
