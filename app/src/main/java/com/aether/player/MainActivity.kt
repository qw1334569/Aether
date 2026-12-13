
package com.aether.player

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import com.aether.player.data.AudioSort
import com.aether.player.data.AudioTrack
import com.aether.player.data.LocalAudioRepository
import com.aether.player.playback.AudioPlayer
import kotlinx.coroutines.launch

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

private val Background = Color(0xFF090D18)
private val Glass = Color(0xFF1B263A)
private val Accent = Color(0xFF9BB8FF)

@Composable
fun AetherApp(
    hasAudioPermission: Boolean,
    audioPlayer: AudioPlayer,
    onRequestPermission: () -> Unit
) {
    var page by remember { mutableStateOf("本地") }
    var currentSong by remember { mutableStateOf<AudioTrack?>(null) }
    var isPlaying by remember { mutableStateOf(false) }

    MaterialTheme(
        colorScheme = darkColorScheme(
            background = Background,
            surface = Glass,
            primary = Accent
        )
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .background(
                    Brush.verticalGradient(
                        listOf(
                            Color(0xFF202D48),
                            Background,
                            Color(0xFF090D18)
                        )
                    )
                )
                .padding(20.dp)
        ) {
            Text(
                text = "AETHER",
                fontSize = 13.sp,
                letterSpacing = 5.sp,
                color = Accent,
                fontWeight = FontWeight.Bold
            )

            Spacer(Modifier.height(12.dp))

            when (page) {
                "本地" -> LocalPage(
                    hasAudioPermission = hasAudioPermission,
                    onRequestPermission = onRequestPermission,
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

                else -> SimplePage(
                    "设置",
                    "自定义你的 Aether。"
                )
            }

            Spacer(Modifier.weight(1f))

            GlassPanel {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceEvenly
                ) {
                    listOf("本地", "播放", "设置").forEach {
                        Column(
                            modifier = Modifier
                                .clickable { page = it }
                                .padding(12.dp),
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            Text(
                                text = it,
                                color = if (page == it)
                                    Accent else Color.LightGray,
                                fontSize = 14.sp,
                                fontWeight = if (page == it)
                                    FontWeight.Bold
                                else FontWeight.Normal
                            )
                        }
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
    onPlaySong: (List<AudioTrack>, Int) -> Unit
) {
    val context = androidx.compose.ui.platform.LocalContext.current

    var songs by remember { mutableStateOf<List<AudioTrack>>(emptyList()) }
    var isLoading by remember { mutableStateOf(false) }
    var errorMessage by remember { mutableStateOf<String?>(null) }

    var selectedSort by remember {
        mutableStateOf(AudioSort.DATE_MODIFIED)
    }

    var ascending by remember {
        mutableStateOf(false)
    }

    var sortMenuExpanded by remember {
        mutableStateOf(false)
    }

    val scope = rememberCoroutineScope()

    LaunchedEffect(hasAudioPermission, selectedSort, ascending) {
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
        modifier = Modifier.fillMaxWidth()
    ) {
        Text(
            text = "你的音乐",
            fontSize = 30.sp,
            fontWeight = FontWeight.Bold,
            color = Color.White
        )

        Spacer(Modifier.height(8.dp))

        Text(
            text = "LOCAL MUSIC LIBRARY",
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
                    Text("♫", fontSize = 48.sp, color = Accent)
                    Text("需要访问本地音乐", color = Color.White)

                    Spacer(Modifier.height(16.dp))

                    Button(onClick = onRequestPermission) {
                        Text("授权访问音乐")
                    }
                }
            }
        } else {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = "${songs.size} 首歌曲",
                    color = Color.LightGray,
                    fontSize = 13.sp
                )

                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box {
                        TextButton(
                            onClick = { sortMenuExpanded = true }
                        ) {
                            Text(
                                text = when (selectedSort) {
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
                        onClick = { ascending = !ascending }
                    ) {
                        Text(
                            text = if (ascending) "正序 ↑" else "倒序 ↓",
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
                            Text("♫", fontSize = 42.sp, color = Accent)
                            Text("暂未找到本地歌曲", color = Color.White)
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
                                            .padding(vertical = 12.dp),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Text(
                                            "♫",
                                            fontSize = 22.sp,
                                            color = Accent,
                                            modifier = Modifier.width(38.dp)
                                        )

                                        Column(
                                            modifier = Modifier.weight(1f)
                                        ) {
                                            Text(
                                                song.title,
                                                color = Color.White,
                                                fontSize = 14.sp,
                                                fontWeight = FontWeight.Medium,
                                                maxLines = 1
                                            )

                                            Text(
                                                "${song.artist} · ${song.album}",
                                                color = Color.LightGray,
                                                fontSize = 11.sp,
                                                maxLines = 1
                                            )
                                        }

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
                Text("重新扫描音乐", color = Accent)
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
    Column(
        modifier = Modifier.fillMaxWidth(),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Text(
            "正在播放",
            fontSize = 30.sp,
            color = Color.White,
            fontWeight = FontWeight.Bold
        )

        Spacer(Modifier.height(32.dp))

        GlassPanel {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(28.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Text(
                    "♫",
                    fontSize = 88.sp,
                    color = Accent
                )

                Spacer(Modifier.height(24.dp))

                Text(
                    song?.title ?: "尚未选择歌曲",
                    color = Color.White,
                    fontSize = 21.sp,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1
                )

                Spacer(Modifier.height(8.dp))

                Text(
                    song?.artist ?: "选择一首本地音乐开始播放",
                    color = Color.LightGray,
                    fontSize = 14.sp,
                    maxLines = 1
                )

                Spacer(Modifier.height(32.dp))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceEvenly,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    TextButton(onClick = onPrevious) {
                        Text("上一首", color = Accent)
                    }

                    Button(
                        onClick = onToggle,
                        colors = ButtonDefaults.buttonColors(
                            containerColor = Accent,
                            contentColor = Background
                        )
                    ) {
                        Text(
                            if (isPlaying) "暂停" else "播放"
                        )
                    }

                    TextButton(onClick = onNext) {
                        Text("下一首", color = Accent)
                    }
                }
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
fun SimplePage(title: String, subtitle: String) {
    Column {
        Text(
            text = title,
            fontSize = 30.sp,
            color = Color.White,
            fontWeight = FontWeight.Bold
        )

        Spacer(Modifier.height(12.dp))

        GlassPanel {
            Text(
                text = subtitle,
                modifier = Modifier.padding(24.dp),
                color = Color.LightGray
            )
        }
    }
}

@Composable
fun GlassPanel(content: @Composable () -> Unit) {
    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .border(
                1.dp,
                Color.White.copy(alpha = 0.12f),
                RoundedCornerShape(24.dp)
            ),
        shape = RoundedCornerShape(24.dp),
        color = Glass.copy(alpha = 0.65f)
    ) {
        content()
    }
}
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
                            text = if (ascending) "正序 ↑" else "倒序 ↓",
                            color = Accent
                        )
                    }
                }
            }

            Spacer(Modifier.height(8.dp))

            if (isLoading) {
                Text(
                    text = "正在扫描本地音乐…",
                    color = Color.LightGray
                )
            } else if (errorMessage != null) {
                Text(
                    text = "读取失败：$errorMessage",
                    color = Color(0xFFFF9999)
                )
            } else if (songs.isEmpty()) {
                GlassPanel {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(24.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Text(
                            text = "♫",
                            fontSize = 42.sp,
                            color = Accent
                        )

                        Text(
                            text = "暂未找到本地歌曲",
                            color = Color.White
                        )

                        Text(
                            text = "请检查手机中是否存有音乐文件",
                            color = Color.LightGray,
                            fontSize = 12.sp
                        )
                    }
                }
            } else {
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
                            Column {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clickable {
                                            selectedSong = song
                                        }
                                        .padding(vertical = 12.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        text = "♫",
                                        fontSize = 22.sp,
                                        color = Accent,
                                        modifier = Modifier.width(38.dp)
                                    )

                                    Column(
                                        modifier = Modifier.weight(1f)
                                    ) {
                                        Text(
                                            text = song.title,
                                            color = Color.White,
                                            fontSize = 14.sp,
                                            fontWeight = FontWeight.Medium,
                                            maxLines = 1
                                        )

                                        Text(
                                            text = "${song.artist} · ${song.album}",
                                            color = Color.LightGray,
                                            fontSize = 11.sp,
                                            maxLines = 1
                                        )
                                    }

                                    Text(
                                        text = formatDuration(song.duration),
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

            selectedSong?.let { song ->
                Spacer(Modifier.height(10.dp))

                Text(
                    text = "已选择：${song.title}（播放功能下一步接入）",
                    color = Accent,
                    fontSize = 12.sp,
                    maxLines = 1
                )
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
                Text("重新扫描音乐", color = Accent)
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
fun SimplePage(title: String, subtitle: String) {
    Column {
        Text(
            text = title,
            fontSize = 30.sp,
            color = Color.White,
            fontWeight = FontWeight.Bold
        )

        Spacer(Modifier.height(12.dp))

        GlassPanel {
            Text(
                text = subtitle,
                modifier = Modifier.padding(24.dp),
                color = Color.LightGray
            )
        }
    }
}

@Composable
fun GlassPanel(content: @Composable () -> Unit) {
    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .border(
                1.dp,
                Color.White.copy(alpha = 0.12f),
                RoundedCornerShape(24.dp)
            ),
        shape = RoundedCornerShape(24.dp),
        color = Glass.copy(alpha = 0.65f)
    ) {
        content()
    }
}
