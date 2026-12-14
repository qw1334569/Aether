
package com.aether.player

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.media.MediaMetadataRetriever
import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.IconButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.aether.player.data.AudioTrack
import com.aether.player.playback.AudioPlayer
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext

@Composable
fun PlaybackCapsule(
    song: AudioTrack?,
    isPlaying: Boolean,
    audioPlayer: AudioPlayer,
    onOpenPlayer: () -> Unit,
    onDragProgress: (Float) -> Unit,
    onDragEnd: (Boolean) -> Unit,
    onArtworkReady: (Bitmap?) -> Unit = {},
    onArtworkPosition: (Rect) -> Unit = {},
    artworkAlpha: Float = 1f
) {
    val context = LocalContext.current

    var position by remember { mutableLongStateOf(0L) }
    var duration by remember { mutableLongStateOf(0L) }
    var dragOffset by remember { mutableFloatStateOf(0f) }
    var isDragging by remember { mutableStateOf(false) }

    val animatedDragOffset by animateFloatAsState(
        targetValue = dragOffset,
        animationSpec = spring(
            dampingRatio = 0.72f,
            stiffness = 380f
        ),
        label = "capsuleDrag"
    )

    val displayOffset = if (isDragging) dragOffset else animatedDragOffset
    val liftProgress = (-displayOffset / 150f).coerceIn(0f, 1f)

    LaunchedEffect(song?.uri, isPlaying) {
        while (true) {
            position = runCatching {
                audioPlayer.getCurrentPosition().coerceAtLeast(0L)
            }.getOrDefault(0L)

            duration = runCatching {
                audioPlayer.getDuration().coerceAtLeast(0L)
            }.getOrDefault(0L)

            delay(350)
        }
    }

    val progress = if (duration > 0L) {
        (position.toFloat() / duration.toFloat()).coerceIn(0f, 1f)
    } else {
        0f
    }

    val animatedProgress by animateFloatAsState(
        targetValue = progress,
        label = "capsuleProgress"
    )

    val artwork by produceState<Bitmap?>(
        initialValue = null,
        key1 = song?.uri
    ) {
        value = null
        val uri = song?.uri ?: return@produceState

        value = withContext(Dispatchers.IO) {
            val retriever = MediaMetadataRetriever()
            try {
                retriever.setDataSource(context, uri)
                val bytes = retriever.embeddedPicture
                if (bytes != null) {
                    BitmapFactory.decodeByteArray(bytes, 0, bytes.size)
                } else {
                    null
                }
            } catch (_: Exception) {
                null
            } finally {
                runCatching { retriever.release() }
            }
        }
    }

    LaunchedEffect(artwork) {
        onArtworkReady(artwork)
    }

    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .graphicsLayer {
                translationY = displayOffset
                val scale = 1f + liftProgress * 0.055f
                scaleX = scale
                scaleY = scale
            }
            .border(
                width = 1.dp,
                brush = Brush.linearGradient(
                    listOf(
                        Color.White.copy(alpha = 0.38f),
                        Color.White.copy(alpha = 0.07f),
                        Color.White.copy(alpha = 0.24f)
                    )
                ),
                shape = RoundedCornerShape(27.dp)
            )
            .clickable {
                if (!isDragging && dragOffset == 0f) {
                    onOpenPlayer()
                }
            }
            .pointerInput(Unit) {
                detectVerticalDragGestures(
                    onDragStart = {
                        isDragging = true
                    },
                    onVerticalDrag = { change, dragAmount ->
                        change.consume()

                        dragOffset = (dragOffset + dragAmount)
                            .coerceIn(-150f, 0f)

                        val progress = (-dragOffset / 150f)
                            .coerceIn(0f, 1f)

                        onDragProgress(progress)
                    },
                    onDragEnd = {
                        val shouldExpand = dragOffset < -65f

                        isDragging = false
                        dragOffset = 0f

                        onDragEnd(shouldExpand)
                    },
                    onDragCancel = {
                        isDragging = false
                        dragOffset = 0f
                        onDragEnd(false)
                    }
                )
            },
        shape = RoundedCornerShape(27.dp),
        color = Color(0xCC202C43),
        shadowElevation = 16.dp
    ) {
        Column(
            modifier = Modifier.padding(
                horizontal = 13.dp,
                vertical = 11.dp
            )
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Crossfade(
                    targetState = artwork,
                    modifier = Modifier
                        .onGloballyPositioned { coordinates ->
                            onArtworkPosition(coordinates.boundsInRoot())
                        }
                        .graphicsLayer {
                            alpha = artworkAlpha.coerceIn(0f, 1f)
                        },
                    label = "capsuleArtwork"
                ) { image ->
                    if (image != null) {
                        Image(
                            bitmap = image.asImageBitmap(),
                            contentDescription = "专辑封面",
                            modifier = Modifier
                                .size(48.dp)
                                .clip(RoundedCornerShape(13.dp)),
                            contentScale = ContentScale.Crop
                        )
                    } else {
                        Box(
                            modifier = Modifier
                                .size(48.dp)
                                .clip(RoundedCornerShape(13.dp))
                                .background(
                                    Brush.linearGradient(
                                        listOf(
                                            Color(0xFF819BCB),
                                            Color(0xFF6E5C9C),
                                            Color(0xFF293957)
                                        )
                                    )
                                ),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                "♫",
                                color = Color.White,
                                fontSize = 25.sp
                            )
                        }
                    }
                }

                Spacer(Modifier.width(12.dp))

                Column(
                    modifier = Modifier.weight(1f)
                ) {
                    Text(
                        text = song?.title ?: "尚未播放",
                        color = Color.White,
                        fontSize = 14.sp,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )

                    Spacer(Modifier.height(4.dp))

                    Text(
                        text = song?.artist ?: "选择一首音乐开始播放",
                        color = Color.White.copy(alpha = 0.62f),
                        fontSize = 11.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                IconButton(onClick = { audioPlayer.previous() }) {
                    Text(
                        "◀|",
                        color = Color.White,
                        fontSize = 17.sp,
                        fontWeight = FontWeight.Bold
                    )
                }

                IconButton(onClick = { audioPlayer.togglePlayPause() }) {
                    Text(
                        if (isPlaying) "Ⅱ" else "▶",
                        color = Color(0xFFDCE7FF),
                        fontSize = 20.sp,
                        fontWeight = FontWeight.Bold
                    )
                }

                IconButton(onClick = { audioPlayer.next() }) {
                    Text(
                        "|▶",
                        color = Color.White,
                        fontSize = 17.sp,
                        fontWeight = FontWeight.Bold
                    )
                }
            }

            Spacer(Modifier.height(9.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    formatDuration(position),
                    color = Color.White.copy(alpha = 0.58f),
                    fontSize = 9.sp
                )

                Spacer(Modifier.width(8.dp))

                Box(
                    modifier = Modifier
                        .weight(1f)
                        .height(3.dp)
                        .clip(CircleShape)
                        .background(Color.White.copy(alpha = 0.16f))
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth(animatedProgress)
                            .fillMaxHeight()
                            .clip(CircleShape)
                            .background(
                                Brush.horizontalGradient(
                                    listOf(
                                        Color(0xFF9DBDFF),
                                        Color(0xFFD4C5FF)
                                    )
                                )
                            )
                    )
                }

                Spacer(Modifier.width(8.dp))

                Text(
                    formatDuration(duration),
                    color = Color.White.copy(alpha = 0.58f),
                    fontSize = 9.sp
                )
            }
        }
    }
}
