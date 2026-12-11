package com.ictools.ichomelauncher.data

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlin.math.max
import kotlin.math.sqrt

/**
 * 出力音声の解析（Visualizer）を 1 つだけ動かして、必要なところへ配る（v0.14.0〜）。
 * 使う側（メディアパネルの波形・「音楽に合わせて枠が光る」）が [acquire] している間で、
 * かつ「再生中」「IHL が前面」「マイク権限あり」のときだけ動かす（電池の節約）。
 */
class VisualizerHub {

    private val visualizer = AudioVisualizer()
    private val lock = Any()

    private var users = 0
    private var playing = false
    private var resumed = false
    private var permitted = false
    private var running = false

    private val _waveform = MutableStateFlow<FloatArray?>(null)
    private val _spectrum = MutableStateFlow<FloatArray?>(null)
    private val _level = MutableStateFlow(0f)
    private val _error = MutableStateFlow<String?>(null)

    /** 波形（0〜1、0.5 が無音）。止まっているときは null */
    val waveform: StateFlow<FloatArray?> = _waveform.asStateFlow()

    /** スペクトラム（低音→高音のバー、0〜1）。止まっているときは null */
    val spectrum: StateFlow<FloatArray?> = _spectrum.asStateFlow()

    /** 今の音の大きさ（0〜1）。上がるときはすぐ、下がるときはゆっくり（枠を光らせる用） */
    val level: StateFlow<Float> = _level.asStateFlow()

    /** 開始できなかったときの理由 */
    val error: StateFlow<String?> = _error.asStateFlow()

    fun acquire() = synchronized(lock) { users++; update() }

    fun release() = synchronized(lock) { users = max(0, users - 1); update() }

    fun setPlaying(value: Boolean) = synchronized(lock) { playing = value; update() }

    fun setResumed(value: Boolean) = synchronized(lock) { resumed = value; update() }

    fun setPermitted(value: Boolean) = synchronized(lock) { permitted = value; update() }

    fun close() = synchronized(lock) { users = 0; update() }

    /** 条件がそろったら動かし、そろわなくなったら止める（lock の中で呼ぶ） */
    private fun update() {
        val want = users > 0 && playing && resumed && permitted
        if (want == running) return
        running = want
        if (want) {
            _error.value = visualizer.start(onWave = ::onWave, onFft = { _spectrum.value = it })
        } else {
            visualizer.stop()
            _waveform.value = null
            _spectrum.value = null
            _level.value = 0f
        }
    }

    private fun onWave(values: FloatArray) {
        _waveform.value = values
        // 音の大きさ（RMS）。0.5 を中心にした振れ幅を 0〜1 に
        var sum = 0f
        for (v in values) {
            val d = (v - 0.5f) * 2f
            sum += d * d
        }
        val rms = if (values.isEmpty()) 0f else sqrt(sum / values.size)
        val target = (rms * 2.5f).coerceIn(0f, 1f)
        // 上がるときはすぐ、下がるときはゆっくり（ちらつきを抑える）
        val prev = _level.value
        _level.value = if (target > prev) target else prev * 0.7f + target * 0.3f
    }
}
