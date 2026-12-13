
package com.aether.player.data

import android.content.ContentUris
import android.content.Context
import android.provider.MediaStore
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

data class AudioTrack(
    val id: Long,
    val title: String,
    val artist: String,
    val album: String,
    val duration: Long,
    val dateModified: Long,
    val dateAdded: Long,
    val size: Long,
    val uri: android.net.Uri,
    val mimeType: String
)

enum class AudioSort(
    val column: String
) {
    TITLE(MediaStore.Audio.Media.TITLE),
    ARTIST(MediaStore.Audio.Media.ARTIST),
    ALBUM(MediaStore.Audio.Media.ALBUM),
    DURATION(MediaStore.Audio.Media.DURATION),
    DATE_MODIFIED(MediaStore.Audio.Media.DATE_MODIFIED),
    DATE_ADDED(MediaStore.Audio.Media.DATE_ADDED)
}

class LocalAudioRepository(
    private val context: Context
) {

    suspend fun getSongs(
        sort: AudioSort = AudioSort.DATE_ADDED,
        ascending: Boolean = false
    ): List<AudioTrack> = withContext(Dispatchers.IO) {

        val songs = mutableListOf<AudioTrack>()

        val collection =
            MediaStore.Audio.Media.EXTERNAL_CONTENT_URI

        val projection = arrayOf(
            MediaStore.Audio.Media._ID,
            MediaStore.Audio.Media.TITLE,
            MediaStore.Audio.Media.ARTIST,
            MediaStore.Audio.Media.ALBUM,
            MediaStore.Audio.Media.DURATION,
            MediaStore.Audio.Media.DATE_MODIFIED,
            MediaStore.Audio.Media.DATE_ADDED,
            MediaStore.Audio.Media.SIZE,
            MediaStore.Audio.Media.MIME_TYPE
        )

        val sortOrder =
            "${sort.column} ${if (ascending) "ASC" else "DESC"}"

        context.contentResolver.query(
            collection,
            projection,
            "${MediaStore.Audio.Media.IS_MUSIC} != 0",
            null,
            sortOrder
        )?.use { cursor ->

            val idColumn =
                cursor.getColumnIndexOrThrow(MediaStore.Audio.Media._ID)

            val titleColumn =
                cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.TITLE)

            val artistColumn =
                cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.ARTIST)

            val albumColumn =
                cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.ALBUM)

            val durationColumn =
                cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.DURATION)

            val modifiedColumn =
                cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.DATE_MODIFIED)

            val addedColumn =
                cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.DATE_ADDED)

            val sizeColumn =
                cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.SIZE)

            val mimeColumn =
                cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.MIME_TYPE)

            while (cursor.moveToNext()) {

                val id = cursor.getLong(idColumn)

                val contentUri = ContentUris.withAppendedId(
                    collection,
                    id
                )

                songs.add(
                    AudioTrack(
                        id = id,
                        title = cursor.getString(titleColumn)
                            ?: "未知歌曲",
                        artist = cursor.getString(artistColumn)
                            ?: "未知艺术家",
                        album = cursor.getString(albumColumn)
                            ?: "未知专辑",
                        duration = cursor.getLong(durationColumn),
                        dateModified = cursor.getLong(modifiedColumn),
                        dateAdded = cursor.getLong(addedColumn),
                        size = cursor.getLong(sizeColumn),
                        uri = contentUri,
                        mimeType = cursor.getString(mimeColumn)
                            ?: "未知格式"
                    )
                )
            }
        }

        songs
    }
}
