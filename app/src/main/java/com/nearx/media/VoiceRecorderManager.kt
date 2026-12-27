package com.nearx.media

import android.content.Context
import android.media.MediaPlayer
import android.media.MediaRecorder
import android.os.Build
import dagger.hilt.android.qualifiers.ApplicationContext
import java.io.File
import javax.inject.Inject
import javax.inject.Singleton

data class RecordedVoiceClip(
    val file: File,
    val durationMs: Long
)

@Singleton
class VoiceRecorderManager @Inject constructor(
    @ApplicationContext private val context: Context
) {
    private var recorder: MediaRecorder? = null
    private var player: MediaPlayer? = null
    private var activeFile: File? = null
    private var startedAtMs: Long = 0L

    private val voiceDir by lazy {
        File(context.filesDir, "voice").apply { mkdirs() }
    }

    fun startRecording(): Result<File> = runCatching {
        stopRecordingInternal()
        val output = File(voiceDir, "voice_${System.currentTimeMillis()}.m4a")
        val mr = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            MediaRecorder(context)
        } else {
            @Suppress("DEPRECATION")
            MediaRecorder()
        }
        mr.setAudioSource(MediaRecorder.AudioSource.MIC)
        mr.setOutputFormat(MediaRecorder.OutputFormat.MPEG_4)
        mr.setAudioEncoder(MediaRecorder.AudioEncoder.AAC)
        mr.setAudioSamplingRate(24_000)
        mr.setAudioEncodingBitRate(32_000)
        mr.setOutputFile(output.absolutePath)
        mr.prepare()
        mr.start()
        recorder = mr
        activeFile = output
        startedAtMs = System.currentTimeMillis()
        output
    }

    fun stopRecording(): RecordedVoiceClip? {
        val file = activeFile ?: return null
        val duration = (System.currentTimeMillis() - startedAtMs).coerceAtLeast(300L)
        stopRecordingInternal()
        return if (file.exists() && file.length() > 0L) RecordedVoiceClip(file, duration) else null
    }

    fun cancelRecording() {
        val file = activeFile
        stopRecordingInternal()
        file?.delete()
    }

    fun currentAmplitude(): Int = runCatching { recorder?.maxAmplitude ?: 0 }.getOrDefault(0)

    fun playFile(path: String, onComplete: () -> Unit) {
        stopPlayback()
        runCatching {
            player = MediaPlayer().apply {
                setDataSource(path)
                prepare()
                setOnCompletionListener { onComplete() }
                start()
            }
        }
    }

    fun stopPlayback() {
        runCatching {
            player?.stop()
            player?.release()
        }
        player = null
    }

    private fun stopRecordingInternal() {
        runCatching {
            recorder?.stop()
            recorder?.release()
        }
        recorder = null
        activeFile = null
    }
}
