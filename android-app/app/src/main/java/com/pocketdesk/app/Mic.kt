package com.pocketdesk.app

import android.annotation.SuppressLint
import android.media.AudioFormat
import android.media.AudioRecord
import android.media.MediaRecorder
import kotlin.concurrent.thread

private const val RATE = 48_000
private const val FRAME = 1920 // 20 ms of 16-bit mono

/** Captures the phone microphone. The caller must already hold RECORD_AUDIO. */
class Mic {
    @Volatile private var running = false

    @SuppressLint("MissingPermission")
    fun start(onFrame: (ByteArray) -> Unit): Boolean {
        stop()
        val minimum = AudioRecord.getMinBufferSize(RATE, AudioFormat.CHANNEL_IN_MONO, AudioFormat.ENCODING_PCM_16BIT)
        val record = runCatching {
            AudioRecord(
                MediaRecorder.AudioSource.VOICE_COMMUNICATION,
                RATE,
                AudioFormat.CHANNEL_IN_MONO,
                AudioFormat.ENCODING_PCM_16BIT,
                maxOf(minimum, FRAME * 4),
            )
        }.getOrNull() ?: return false
        if (record.state != AudioRecord.STATE_INITIALIZED || runCatching { record.startRecording() }.isFailure) {
            record.release()
            return false
        }
        running = true
        thread(name = "mic") {
            val buffer = ByteArray(FRAME)
            while (running) {
                val read = record.read(buffer, 0, FRAME)
                if (read <= 0) break
                if (running) onFrame(buffer.copyOf(read))
            }
            record.stop()
            record.release()
        }
        return true
    }

    fun stop() {
        running = false
    }
}
