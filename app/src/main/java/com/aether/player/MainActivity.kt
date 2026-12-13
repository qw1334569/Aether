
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

class MainActivity : ComponentActivity() {

    private var hasAudioPermission by mutableStateOf(false)

    private val audioPermissionLauncher =
        registerForActivityResult(
            ActivityResultContracts.RequestPermission()
        ) {
            hasAudioPermission = it
        }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        checkAudioPermission()

        setContent {
            AetherApp(
                hasAudioPermission = hasAudioPermission,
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
}

private val Background = Color(0xFF090D18)
private val Glass = Color(0xFF1B263A)
private val Accent = Color(0xFF9BB8FF)

@Composable
fun AetherApp(
    hasAudioPermission: Boolean,
    onRequestPermission: () -> Unit
) {
    var page by remember { mutableStateOf("本地") }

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
                    hasAudioPermission,
                    onRequestPermission
                )

                "播放" -> SimplePage(
                    "正在播放",
                    "你的音乐，即将开始。"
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
    onRequestPermission: () -> Unit
) {
    Column {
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

        Spacer(Modifier.height(28.dp))

        GlassPanel {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(24.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Text(
                    text = "♫",
                    fontSize = 48.sp,
                    color = Accent
                )

                Spacer(Modifier.height(12.dp))

                Text(
                    text = if (hasAudioPermission)
                        "音乐权限已授权"
                    else
                        "需要访问本地音乐",
                    fontSize = 17.sp,
                    color = Color.White,
                    fontWeight = FontWeight.Medium
                )

                Spacer(Modifier.height(8.dp))

                Text(
                    text = if (hasAudioPermission)
                        "准备扫描你的本地音乐"
                    else
                        "授权后即可读取手机中的音乐",
                    fontSize = 12.sp,
                    color = Color.LightGray
                )

                if (!hasAudioPermission) {
                    Spacer(Modifier.height(20.dp))

                    Button(
                        onClick = onRequestPermission,
                        colors = ButtonDefaults.buttonColors(
                            containerColor = Accent,
                            contentColor = Background
                        )
                    ) {
                        Text("授权访问音乐")
                    }
                }
            }
        }
    }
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
