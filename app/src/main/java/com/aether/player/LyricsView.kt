
package com.aether.player

import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.core.animateFloat
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.launch

data class LyricWord(
    val startMs: Long,
    val text: String
)

data class LyricLine(
    val timestampMs: Long,
    val text: String,
    val words: List<LyricWord> = emptyList()
)

object LrcParser {

    private val lineTimeRegex =
        Regex("""\[(\d{1,2}):(\d{2})(?:[.:](\d{1,3}))?]""")

    private val wordTimeRegex =
        Regex("""<(\d{1,2}):(\d{2})(?:[.:](\d{1,3}))?>""")

    fun parse(content: String): List<LyricLine> {
        val result = mutableListOf<LyricLine>()

        content.lineSequence().forEach { rawLine ->
            val line = rawLine.trim()
            if (line.isEmpty()) return@forEach

            val timestamps = lineTimeRegex.findAll(line).toList()
            if (timestamps.isEmpty()) return@forEach

            val firstTimestampEnd = timestamps.first().range.last + 1
            val lyricText = line.substring(firstTimestampEnd).trim()

            if (lyricText.isEmpty()) return@forEach

            val words = parseWords(lyricText)

            timestamps.forEach { match ->
                val timestamp = parseTimestamp(
                    match.groupValues[1],
                    match.groupValues[2],
                    match.groupValues[3]
                )

                result.add(
                    LyricLine(
                        timestampMs = timestamp,
                        text = words.joinToString("") { it.text }
                            .ifEmpty { lyricText },
                        words = words
                    )
                )
            }
        }

        return result.sortedBy { it.timestampMs }
    }

    private fun parseWords(text: String): List<LyricWord> {
        val matches = wordTimeRegex.findAll(text).toList()
        if (matches.isEmpty()) return emptyList()

        val result = mutableListOf<LyricWord>()

        matches.forEachIndexed { index, match ->
            val start = match.range.last + 1
            val end = if (index < matches.lastIndex) {
                matches[index + 1].range.first
            } else {
                text.length
            }

            val wordText = text.substring(start, end)

            result.add(
                LyricWord(
                    startMs = parseTimestamp(
                        match.groupValues[1],
                        match.groupValues[2],
                        match.groupValues[3]
                    ),
                    text = wordText
                )
            )
        }

        return result
    }

    private fun parseTimestamp(
        minutes: String,
        seconds: String,
        fraction: String
    ): Long {
        val minuteValue = minutes.toLongOrNull() ?: 0L
        val secondValue = seconds.toLongOrNull() ?: 0L

        val fractionMs = when (fraction.length) {
            1 -> (fraction.toLongOrNull() ?: 0L) * 100L
            2 -> (fraction.toLongOrNull() ?: 0L) * 10L
            3 -> fraction.toLongOrNull() ?: 0L
            else -> 0L
        }

        return minuteValue * 60_000L +
            secondValue * 1_000L +
            fractionMs
    }
}

@Composable
fun LyricsView(
    lyrics: List<LyricLine>,
    currentPositionMs: Long,
    modifier: Modifier = Modifier,
    accentColor: Color = Color(0xFFB9A5FF),
    textColor: Color = Color.White,
    backgroundColor: Color = Color(0xFF101018),
    animationMultiplier: Float = 1f,
    onSeek: ((Long) -> Unit)? = null
) {
    val safeMultiplier = animationMultiplier.coerceIn(0.1f, 2f)

    val activeIndex = remember(lyrics, currentPositionMs) {
        lyrics.indexOfLast {
            it.timestampMs <= currentPositionMs
        }
    }

    val listState = rememberLazyListState()

    val infiniteTransition = rememberInfiniteTransition(
        label = "lyrics_background"
    )

    val backgroundMotion by infiniteTransition.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(
                durationMillis = (9000L / safeMultiplier).toInt()
                    .coerceAtLeast(1000),
                easing = FastOutSlowInEasing
            )
        ),
        label = "background_motion"
    )

    val backgroundBrush = remember(
        backgroundColor,
        accentColor,
        backgroundMotion
    ) {
        Brush.linearGradient(
            colors = listOf(
                backgroundColor,
                Color(
                    red = (
                        backgroundColor.red * 0.75f +
                            accentColor.red * 0.25f
                        ).coerceIn(0f, 1f),
                    green = (
                        backgroundColor.green * 0.75f +
                            accentColor.green * 0.25f
                        ).coerceIn(0f, 1f),
                    blue = (
                        backgroundColor.blue * 0.75f +
                            accentColor.blue * 0.25f
                        ).coerceIn(0f, 1f)
                ),
                backgroundColor
            ),
            start = androidx.compose.ui.geometry.Offset(
                x = backgroundMotion * 700f,
                y = 0f
            ),
            end = androidx.compose.ui.geometry.Offset(
                x = 700f - backgroundMotion * 500f,
                y = 1200f
            )
        )
    }

    LaunchedEffect(activeIndex) {
        if (activeIndex >= 0 && lyrics.isNotEmpty()) {
            listState.animateScrollToItem(activeIndex)
        }
    }

    BoxWithConstraints(
        modifier = modifier
            .fillMaxSize()
            .background(backgroundBrush)
    ) {
        if (lyrics.isEmpty()) {
            Box(
                modifier = Modifier.fillMaxSize(),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = "暂无本地歌词",
                    color = textColor.copy(alpha = 0.55f),
                    fontSize = 16.sp
                )
            }
        } else {
            LazyColumn(
                state = listState,
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(
                    vertical = maxHeight / 2
                ),
                verticalArrangement = Arrangement.spacedBy(28.dp)
            ) {
                itemsIndexed(
                    items = lyrics,
                    key = { index, line ->
                        "${line.timestampMs}_$index"
                    }
                ) { index, line ->

                    val isActive = index == activeIndex

                    val targetAlpha = when {
                        isActive -> 1f
                        activeIndex < 0 -> 0.45f
                        else -> 0.38f
                    }

                    val animatedAlpha by animateFloatAsState(
                        targetValue = targetAlpha,
                        animationSpec = tween(
                            durationMillis = (
                                500L / safeMultiplier
                                ).toInt().coerceAtLeast(100)
                        ),
                        label = "lyric_alpha"
                    )

                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 28.dp)
                            .alpha(animatedAlpha)
                    ) {
                        Text(
                            text = buildAnnotatedString {
                                if (
                                    isActive &&
                                    line.words.isNotEmpty()
                                ) {
                                    line.words.forEachIndexed {
                                            wordIndex, word ->

                                        val nextWordStart =
                                            line.words
                                                .getOrNull(wordIndex + 1)
                                                ?.startMs

                                        val wordFinished =
                                            currentPositionMs >= (
                                                nextWordStart
                                                    ?: Long.MAX_VALUE
                                                )

                                        val wordStarted =
                                            currentPositionMs >=
                                                word.startMs

                                        val color = when {
                                            wordFinished -> accentColor
                                            wordStarted -> accentColor
                                            else -> textColor.copy(
                                                alpha = 0.55f
                                            )
                                        }

                                        withStyle(
                                            SpanStyle(
                                                color = color,
                                                fontWeight =
                                                    FontWeight.Bold
                                            )
                                        ) {
                                            append(word.text)
                                        }
                                    }
                                } else {
                                    withStyle(
                                        SpanStyle(
                                            color = if (isActive) {
                                                accentColor
                                            } else {
                                                textColor
                                            },
                                            fontWeight = if (isActive) {
                                                FontWeight.Bold
                                            } else {
                                                FontWeight.Medium
                                            }
                                        )
                                    ) {
                                        append(line.text)
                                    }
                                }
                            },
                            fontSize = if (isActive) 25.sp else 19.sp,
                            lineHeight = if (isActive) 36.sp else 28.sp,
                            fontWeight = if (isActive) {
                                FontWeight.Bold
                            } else {
                                FontWeight.Medium
                            },
                            modifier = Modifier
                                .fillMaxWidth()
                                .then(
                                    if (onSeek != null) {
                                        Modifier
                                    } else {
                                        Modifier
                                    }
                                )
                        )
                    }
                }
            }
        }
    }
}
