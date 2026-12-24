package com.wzyplay.store.platform

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioTrack
import android.view.HapticFeedbackConstants
import android.view.View
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlin.math.PI
import kotlin.math.exp
import kotlin.math.sin

object WzySounds {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private const val SAMPLE_RATE = 22050
    private const val PREF_KEY = "ui_sounds_enabled"
    private const val VOL_KEY = "ui_sounds_volume"

    @Volatile
    private var enabled: Boolean = true

    @Volatile
    private var volume: Float = 0.7f

    fun init(context: Context) {
        val sp = context.getSharedPreferences("wzyplay_prefs", Context.MODE_PRIVATE)
        enabled = sp.getBoolean(PREF_KEY, true)
        volume = sp.getFloat(VOL_KEY, 0.7f).coerceIn(0f, 1f)
    }

    fun getVolume(context: Context): Float {
        init(context)
        return volume
    }

    fun setVolume(context: Context, v: Float) {
        volume = v.coerceIn(0f, 1f)
        context.getSharedPreferences("wzyplay_prefs", Context.MODE_PRIVATE)
            .edit().putFloat(VOL_KEY, volume).apply()
    }

    fun isEnabled(context: Context): Boolean {
        init(context)
        return enabled
    }

    fun setEnabled(context: Context, value: Boolean) {
        enabled = value
        context.getSharedPreferences("wzyplay_prefs", Context.MODE_PRIVATE)
            .edit().putBoolean(PREF_KEY, value).apply()
    }

    fun tap(view: View? = null) {
        view?.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
        if (!enabled) return
        playTone(freqHz = 740.0, durationMs = 26, gain = 0.14)
    }

    fun pop(view: View? = null) {
        view?.performHapticFeedback(HapticFeedbackConstants.CONTEXT_CLICK)
        if (!enabled) return
        playTone(freqHz = 980.0, durationMs = 42, gain = 0.18)
    }

    fun success(view: View? = null) {
        view?.performHapticFeedback(HapticFeedbackConstants.CONFIRM)
        if (!enabled) return
        playTwoTone(660.0, 990.0)
    }

    private fun playTone(freqHz: Double, durationMs: Int, gain: Double) {
        scope.launch {
            runCatching {
                val count = (SAMPLE_RATE * durationMs) / 1000
                val samples = ShortArray(count)
                for (i in 0 until count) {
                    val t = i.toDouble() / SAMPLE_RATE
                    val env = exp(-t * 55.0)
                    val s = sin(2.0 * PI * freqHz * t) * env * gain * volume
                    samples[i] = (s * Short.MAX_VALUE).toInt().coerceIn(Short.MIN_VALUE.toInt(), Short.MAX_VALUE.toInt()).toShort()
                }
                emitPcm(samples)
            }
        }
    }

    private fun playTwoTone(f1: Double, f2: Double) {
        scope.launch {
            runCatching {
                val half = (SAMPLE_RATE * 36) / 1000
                val samples = ShortArray(half * 2)
                for (i in 0 until half) {
                    val t = i.toDouble() / SAMPLE_RATE
                    val env = exp(-t * 42.0)
                    samples[i] = (sin(2.0 * PI * f1 * t) * env * 0.16 * Short.MAX_VALUE).toInt().toShort()
                }
                for (i in 0 until half) {
                    val t = i.toDouble() / SAMPLE_RATE
                    val env = exp(-t * 42.0)
                    samples[half + i] = (sin(2.0 * PI * f2 * t) * env * 0.18 * Short.MAX_VALUE).toInt().toShort()
                }
                emitPcm(samples)
            }
        }
    }

    private fun emitPcm(samples: ShortArray) {
        val byteCount = samples.size * 2
        val track = AudioTrack.Builder()
            .setAudioAttributes(
                AudioAttributes.Builder()
                    .setUsage(AudioAttributes.USAGE_ASSISTANCE_SONIFICATION)
                    .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                    .build(),
            )
            .setAudioFormat(
                AudioFormat.Builder()
                    .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                    .setSampleRate(SAMPLE_RATE)
                    .setChannelMask(AudioFormat.CHANNEL_OUT_MONO)
                    .build(),
            )
            .setBufferSizeInBytes(byteCount.coerceAtLeast(1024))
            .setTransferMode(AudioTrack.MODE_STATIC)
            .build()
        track.write(samples, 0, samples.size)
        track.play()
        Thread.sleep((samples.size * 1000L / SAMPLE_RATE) + 40L)
        track.release()
    }
}
