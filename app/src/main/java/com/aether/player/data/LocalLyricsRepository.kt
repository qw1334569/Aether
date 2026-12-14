
package com.aether.player.data

import android.content.ContentUris
import android.content.Context
import android.provider.MediaStore
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

class LocalLyricsRepository(
    private val context: Context
) {

    /**
     * 根据歌曲 URI 查找同目录、同文件名的 LRC 歌词。
     *
     * 例如：
     * Music/song.mp3
     * Music/song.lrc
     *
     * 找不到歌词或没有读取权限时返回 null。
     */
    suspend fun loadLyrics(track: AudioTrack): String? =
        withContext(Dispatchers.IO) {

            val resolver = context.contentResolver

            val songProjection = arrayOf(
                MediaStore.MediaColumns.DISPLAY_NAME,
                MediaStore.MediaColumns.RELATIVE_PATH
            )

            val songInfo = try {
                resolver.query(
                    track.uri,
                    songProjection,
                    null,
                    null,
                    null
                )?.use { cursor ->

                    if (!cursor.moveToFirst()) {
                        null
                    } else {
                        val nameIndex = cursor.getColumnIndex(
                            MediaStore.MediaColumns.DISPLAY_NAME
                        )

                        val pathIndex = cursor.getColumnIndex(
                            MediaStore.MediaColumns.RELATIVE_PATH
                        )

                        if (nameIndex < 0 || pathIndex < 0) {
                            null
                        } else {
                            val displayName =
                                cursor.getString(nameIndex)

                            val relativePath =
                                cursor.getString(pathIndex) ?: ""

                            if (displayName.isNullOrBlank()) {
                                null
                            } else {
                                Pair(displayName, relativePath)
                            }
                        }
                    }
                }
            } catch (_: Exception) {
                null
            } ?: return@withContext null

            val displayName = songInfo.first
            val relativePath = songInfo.second

            val baseName = displayName
                .substringBeforeLast('.', displayName)

            if (baseName.isBlank()) {
                return@withContext null
            }

            val lyricsCollection =
                MediaStore.Files.getContentUri("external")

            val projection = arrayOf(
                MediaStore.Files.FileColumns._ID
            )

            val candidateNames = listOf(
                "$baseName.lrc",
                "$baseName.LRC"
            )

            for (candidateName in candidateNames) {

                val selection =
                    "${MediaStore.MediaColumns.RELATIVE_PATH} = ? AND " +
                    "${MediaStore.MediaColumns.DISPLAY_NAME} = ?"

                val selectionArgs = arrayOf(
                    relativePath,
                    candidateName
                )

                val lyricUri = try {
                    resolver.query(
                        lyricsCollection,
                        projection,
                        selection,
                        selectionArgs,
                        null
                    )?.use { cursor ->

                        if (cursor.moveToFirst()) {
                            val id = cursor.getLong(0)

                            ContentUris.withAppendedId(
                                lyricsCollection,
                                id
                            )
                        } else {
                            null
                        }
                    }
                } catch (_: Exception) {
                    null
                }

                if (lyricUri != null) {
                    val content = try {
                        resolver.openInputStream(lyricUri)
                            ?.bufferedReader(Charsets.UTF_8)
                            ?.use { it.readText() }
                    } catch (_: Exception) {
                        null
                    }

                    if (!content.isNullOrBlank()) {
                        return@withContext content
                            .removePrefix("\uFEFF")
                            .trim()
                    }
                }
            }

            null
        }
}
