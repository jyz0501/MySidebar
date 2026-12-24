package com.qianxian.MySidebar.util

import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioTrack
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlin.math.PI
import kotlin.math.exp
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.sin
import kotlin.random.Random

/**
 * 侧边栏滑出时的极短「卡通冒出」音效：约 130ms 的上滑 + 快速衰减电子音，
 * 程序合成、无音频资源文件、无需任何权限。播放在 IO 协程中完成。
 */
object SidebarSound {
    private val scope = CoroutineScope(Dispatchers.IO)
    private var lastPlayMs = 0L
    private var lastDrawerPlayMs = 0L

    fun play() {
        val now = System.currentTimeMillis()
        if (now - lastPlayMs < 80) return // 防抖，避免连续展开时叠加
        lastPlayMs = now
        scope.launch { playInternal() }
    }

    /** 添加应用抽屉滑出时的「咻~叮」音效，与侧边栏音效独立。 */
    fun playDrawer() {
        val now = System.currentTimeMillis()
        if (now - lastDrawerPlayMs < 360) return
        lastDrawerPlayMs = now
        scope.launch { playDrawerInternal() }
    }

    private fun playInternal() {
        val sampleRate = 44100
        val durationSec = 0.13f
        val n = (sampleRate * durationSec).toInt()
        val buffer = ShortArray(n)
        for (i in 0 until n) {
            val t = i.toFloat() / sampleRate
            val env = (1f - i.toFloat() / n)
            val attack = min(1f, t / 0.008f) // 8ms 起音包络
            val freq = 520f + 360f * (t / durationSec) // 520Hz -> 880Hz 上滑
            val sample = sin(2f * PI.toFloat() * freq * t) * env * env * attack * 0.35f
            buffer[i] = (sample * Short.MAX_VALUE).toInt().toShort()
        }
        val track = AudioTrack.Builder()
            .setAudioAttributes(
                AudioAttributes.Builder()
                    .setUsage(AudioAttributes.USAGE_ASSISTANCE_SONIFICATION)
                    .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                    .build()
            )
            .setAudioFormat(
                AudioFormat.Builder()
                    .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                    .setSampleRate(sampleRate)
                    .setChannelMask(AudioFormat.CHANNEL_OUT_MONO)
                    .build()
            )
            .setBufferSizeInBytes(buffer.size * 2)
            .setTransferMode(AudioTrack.MODE_STATIC)
            .build()
        try {
            track.write(buffer, 0, buffer.size)
            track.play()
            Thread.sleep((durationSec * 1000 + 60).toLong())
        } finally {
            track.release()
        }
    }

    private fun playDrawerInternal() {
        val sampleRate = 44100
        val durationSec = 0.34f
        val n = (sampleRate * durationSec).toInt()
        val samples = FloatArray(n)
        val twoPi = 2f * PI.toFloat()

        // 0~0.34s：低通截止频率上滑的气流「咻」，钟形包络。
        var lowPass = 0f
        for (i in 0 until n) {
            val p = i.toFloat() / n
            val cutoff = 500f + 4200f * p.pow(1.4f)
            val alpha = min(0.9f, twoPi * cutoff / sampleRate)
            lowPass += alpha * (Random.nextDouble(-1.0, 1.0).toFloat() - lowPass)
            val env = sin(PI.toFloat() * min(1f, p / 0.75f)).let { it * it }
            samples[i] = lowPass * env * 0.42f
        }

        // 0.16s 起：880Hz + 1320Hz 轻铃收尾「叮」。
        val chimeStart = (0.16f * sampleRate).toInt()
        for (i in chimeStart until n) {
            val t = (i - chimeStart).toFloat() / sampleRate
            val env = min(1f, t / 0.004f) * exp(-14f * t)
            val chime = (sin(twoPi * 880f * t) + 0.45f * sin(twoPi * 1320f * t)) * env * 0.42f
            samples[i] += chime
        }

        val peak = samples.maxOfOrNull { kotlin.math.abs(it) } ?: 1f
        val scale = if (peak > 0.82f) 0.82f / peak else 1f
        val buffer = ShortArray(n) { i -> (samples[i] * scale * Short.MAX_VALUE).toInt().toShort() }
        val track = AudioTrack.Builder()
            .setAudioAttributes(
                AudioAttributes.Builder()
                    .setUsage(AudioAttributes.USAGE_ASSISTANCE_SONIFICATION)
                    .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                    .build()
            )
            .setAudioFormat(
                AudioFormat.Builder()
                    .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                    .setSampleRate(sampleRate)
                    .setChannelMask(AudioFormat.CHANNEL_OUT_MONO)
                    .build()
            )
            .setBufferSizeInBytes(buffer.size * 2)
            .setTransferMode(AudioTrack.MODE_STATIC)
            .build()
        try {
            track.write(buffer, 0, buffer.size)
            track.play()
            Thread.sleep((durationSec * 1000 + 60).toLong())
        } finally {
            track.release()
        }
    }
}
