package com.memodeck.flashcards.util

import android.media.MediaPlayer
import java.io.File

class AudioPlayerController {
    private var player: MediaPlayer? = null

    fun play(file: File) {
        release()
        if (!file.exists()) return
        try {
            val mp = MediaPlayer()
            player = mp
            mp.setDataSource(file.path)
            mp.setOnPreparedListener { it.start() }
            mp.setOnCompletionListener {
                it.release()
                if (player === it) player = null
            }
            mp.setOnErrorListener { m, _, _ ->
                m.release()
                if (player === m) player = null
                true
            }
            mp.prepareAsync()
        } catch (e: Exception) {
            release()
        }
    }

    fun release() {
        try {
            player?.release()
        } catch (_: Exception) {
        }
        player = null
    }
}
