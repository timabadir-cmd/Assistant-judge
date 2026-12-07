package com.example.util

import android.content.Context
import android.media.MediaRecorder
import android.os.Build
import android.util.Log
import java.io.File

private const val TAG = "AudioCaptureHelper"

class AudioCaptureHelper {
    private var recorder: MediaRecorder? = null
    private var activeFile: File? = null

    fun startRecording(context: Context): Result<File> {
        stopRecordingInternal(discard = true)
        return try {
            val dir = File(context.cacheDir, "recordings").apply { mkdirs() }
            val outFile = File(dir, "court_audio_${System.currentTimeMillis()}.m4a")
            val mediaRecorder = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                MediaRecorder(context)
            } else {
                @Suppress("DEPRECATION")
                MediaRecorder()
            }
            mediaRecorder.apply {
                setAudioSource(MediaRecorder.AudioSource.MIC)
                setOutputFormat(MediaRecorder.OutputFormat.MPEG_4)
                setAudioEncoder(MediaRecorder.AudioEncoder.AAC)
                setAudioSamplingRate(16_000)
                setAudioEncodingBitRate(48_000)
                setOutputFile(outFile.absolutePath)
                prepare()
                start()
            }
            recorder = mediaRecorder
            activeFile = outFile
            Result.success(outFile)
        } catch (e: Exception) {
            Log.e(TAG, "Failed to start audio recording", e)
            stopRecordingInternal(discard = true)
            Result.failure(e)
        }
    }

    fun stopRecording(): File? = stopRecordingInternal(discard = false)

    fun cancelRecording() {
        stopRecordingInternal(discard = true)
    }

    private fun stopRecordingInternal(discard: Boolean): File? {
        val rec = recorder
        val file = activeFile
        recorder = null
        activeFile = null
        if (rec != null) {
            try {
                rec.stop()
            } catch (e: Exception) {
                Log.w(TAG, "MediaRecorder stop warning", e)
            } finally {
                runCatching { rec.reset() }
                runCatching { rec.release() }
            }
        }
        if (discard && file != null && file.exists()) {
            runCatching { file.delete() }
            return null
        }
        return file?.takeIf { it.exists() && it.length() > 0L }
    }
}
