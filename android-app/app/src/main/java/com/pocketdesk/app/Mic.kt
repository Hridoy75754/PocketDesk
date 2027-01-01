package com.pocketdesk.app

import android.annotation.SuppressLint
import android.media.AudioFormat
import android.media.AudioRecord
import android.media.MediaRecorder
import android.os.Process
import kotlin.concurrent.thread

private const val RATE = 48_000
private const val FRAME = 1920 // 20 ms of 16-bit mono

/** Captures the phone microphone. The caller must already hold RECORD_AUDIO. */
class Mic {
    // Each start gets a new number, so an older recording thread can never keep sending.
    @Volatile private var generation = 0

    @SuppressLint("MissingPermission")
    fun start(onFrame: (ByteArray) -> Unit): Boolean {
        stop()
        val minimum = AudioRecord.getMinBufferSize(RATE, AudioFormat.CHANNEL_IN_MONO, AudioFormat.ENCODING_PCM_16BIT)
        val record = runCatching {
            AudioRecord(
                // No echo, noise or gain effects are asked for: this source is the plain voice.
                MediaRecorder.AudioSource.VOICE_RECOGNITION,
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
        val mine = generation
        thread(name = "mic") {
            Process.setThreadPriority(Process.THREAD_PRIORITY_URGENT_AUDIO)
            val buffer = ByteArray(FRAME)
            while (mine == generation) {
                val read = record.read(buffer, 0, FRAME)
                if (read <= 0) break
                if (mine == generation) onFrame(buffer.copyOf(read))
            }
            record.stop()
            record.release()
        }
        return true
    }

    fun stop() {
        generation++
    }
}
