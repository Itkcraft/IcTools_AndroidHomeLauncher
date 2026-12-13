package com.ictools.ichomelauncher.data

import android.content.Context
import android.media.AudioAttributes
import android.media.SoundPool
import android.net.Uri
import android.provider.OpenableColumns
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.launch
import java.io.File
import java.io.FileOutputStream
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.PI
import kotlin.math.exp
import kotlin.math.sin

/** 操作音を鳴らす場面 */
enum class UiSoundEvent(val id: String, val label: String) {
    OPEN("open", "パネルを開く"),
    CLOSE("close", "パネルを閉じる"),
    LAUNCH("launch", "アプリを起動"),
    SELECT("select", "コントローラーで選ぶ"),
    TYPE("type", "起動アニメーションの文字");   // v0.24.0〜

    companion object {
        fun fromId(id: String): UiSoundEvent? = entries.firstOrNull { it.id == id }
    }
}

/**
 * 操作音（v0.13.0〜）。
 * 内蔵の音はコードで作った短い電子音（WAV をキャッシュに書き出して読み込む）。
 * 場面ごとに自分で選んだ音のファイル（content:// の URI）に差し替えられる。
 * 鳴らすのは SoundPool（短い音向け。長いファイルは途中で切れることがある）。
 */
class UiSounds(context: Context, private val scope: CoroutineScope) {

    private val appContext = context.applicationContext

    // 読み込みは 1 本ずつ順番に行う（設定が続けて変わっても入れ替えが混ざらないように）
    @OptIn(ExperimentalCoroutinesApi::class)
    private val loader = Dispatchers.IO.limitedParallelism(1)

    // 鳴らす音量の種類ごとに SoundPool を作り直す（AudioAttributes は作るときにしか決められないため）
    private var pool: SoundPool = createPool(UiSoundStream.MEDIA)
    private var poolStream = UiSoundStream.MEDIA

    // 場面 → 読み込んだ音の ID
    private val loaded = mutableMapOf<UiSoundEvent, Int>()
    // 場面 → 今読み込んでいる音の出どころ（"builtin" か URI）。同じなら読み直さない
    private val sources = mutableMapOf<UiSoundEvent, String>()

    @Volatile private var settings = UiSoundSettings()

    /** 設定が変わったら呼ぶ。音量の種類が変わったら全部、そうでなければ差し替えた音だけ読み直す */
    fun apply(newSettings: UiSoundSettings) {
        settings = newSettings
        scope.launch(loader) {
            if (newSettings.stream != poolStream) {
                // 音量の種類が変わった：SoundPool を作り直して全部読み直す
                val fresh = createPool(newSettings.stream)
                val old = synchronized(loaded) {
                    val o = pool
                    pool = fresh
                    poolStream = newSettings.stream
                    loaded.clear()
                    sources.clear()
                    o
                }
                old.release()
            }
            for (event in UiSoundEvent.entries) {
                val custom = newSettings.custom[event.id]
                val source = custom?.uri ?: BUILTIN
                if (sources[event] == source) continue
                val id = (if (custom != null) loadUri(custom.uri) else null) ?: loadBuiltin(event)
                synchronized(loaded) {
                    loaded.remove(event)?.let { pool.unload(it) }
                    if (id != null) loaded[event] = id
                    sources[event] = if (id != null && custom != null) custom.uri else BUILTIN
                }
            }
        }
    }

    /** 場面の音を鳴らす（OFF のときは鳴らさない） */
    fun play(event: UiSoundEvent) {
        if (!settings.enabled) return
        playNow(event)
    }

    /** 設定画面の試し聞き（OFF でも鳴らす） */
    fun preview(event: UiSoundEvent) = playNow(event)

    private fun playNow(event: UiSoundEvent) {
        val v = settings.volume.coerceIn(0f, 1f)
        synchronized(loaded) {
            val id = loaded[event] ?: return
            pool.play(id, v, v, 1, 0, 1f)
        }
    }

    fun release() = synchronized(loaded) { pool.release() }

    /**
     * SoundPool を作る。
     * MEDIA：USAGE_GAME（メディア音量に従う。マナーモードでも鳴る）
     * SYSTEM：USAGE_ASSISTANCE_SONIFICATION（システム音。マナーモードでは消える）
     */
    private fun createPool(stream: UiSoundStream): SoundPool {
        val usage = when (stream) {
            UiSoundStream.MEDIA -> AudioAttributes.USAGE_GAME
            UiSoundStream.SYSTEM -> AudioAttributes.USAGE_ASSISTANCE_SONIFICATION
        }
        return SoundPool.Builder()
            .setMaxStreams(4)
            .setAudioAttributes(
                AudioAttributes.Builder()
                    .setUsage(usage)
                    .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                    .build()
            )
            .build()
    }

    private fun loadUri(uri: String): Int? = runCatching {
        appContext.contentResolver.openAssetFileDescriptor(Uri.parse(uri), "r")?.use { afd ->
            pool.load(afd, 1)
        }
    }.getOrNull()

    private fun loadBuiltin(event: UiSoundEvent): Int? = runCatching {
        val file = File(appContext.cacheDir, "ui_sound_v1_${event.id}.wav")
        if (!file.exists()) FileOutputStream(file).use { it.write(wav(synth(event))) }
        pool.load(file.path, 1)
    }.getOrNull()

    companion object {
        private const val BUILTIN = "builtin"
        private const val RATE = 44_100

        /** 選んだファイルの表示名（取れなければ URI の最後） */
        fun displayName(context: Context, uri: Uri): String = runCatching {
            context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { c ->
                if (c.moveToFirst()) c.getString(0) else null
            }
        }.getOrNull() ?: uri.lastPathSegment ?: "sound"

        /**
         * 内蔵の電子音を作る（-1〜1 の波形）。
         * 基本の正弦波に 3 倍音を少し混ぜて電子音らしくし、指数で減衰させる。
         */
        private fun synth(event: UiSoundEvent): FloatArray = when (event) {
            // 上がっていく短い音
            UiSoundEvent.OPEN -> tone(0.075f, 660f, 990f, 0.18f)
            // 下がっていく短い音
            UiSoundEvent.CLOSE -> tone(0.065f, 880f, 520f, 0.16f)
            // 2 つの音を続けて鳴らす
            UiSoundEvent.LAUNCH -> tone(0.05f, 784f, 784f, 0.16f) + tone(0.08f, 1175f, 1175f, 0.16f)
            // ごく短いクリック
            UiSoundEvent.SELECT -> tone(0.025f, 1400f, 1400f, 0.12f)
            // キーを打つような乾いた短い音（雑音＋高い音）
            UiSoundEvent.TYPE -> keyClick(0.03f)
        }

        /** タイプ音：決まった並びの雑音に高い音を混ぜ、すぐ減衰させる（毎回同じ音になるよう乱数の種を固定） */
        private fun keyClick(seconds: Float): FloatArray {
            val n = (RATE * seconds).toInt()
            val out = FloatArray(n)
            val rnd = java.util.Random(7L)
            for (i in 0 until n) {
                val sec = i.toDouble() / RATE
                val env = exp(-140.0 * sec).toFloat()
                val noise = rnd.nextFloat() * 2f - 1f
                val ping = sin(2.0 * PI * 2300.0 * sec).toFloat()
                out[i] = (noise * 0.45f + ping * 0.35f) * env
            }
            return out
        }

        /** 周波数を from → to に動かしながら seconds 秒鳴らす */
        private fun tone(seconds: Float, from: Float, to: Float, harmonic: Float): FloatArray {
            val n = (RATE * seconds).toInt()
            val out = FloatArray(n)
            var phase = 0.0
            for (i in 0 until n) {
                val t = i.toFloat() / n
                val freq = from + (to - from) * t
                phase += 2.0 * PI * freq / RATE
                val attack = (i / (RATE * 0.003f)).coerceAtMost(1f)   // 立ち上がりのプチ音を防ぐ
                val env = attack * exp(-4.0 * t).toFloat()
                out[i] = ((sin(phase) + harmonic * sin(phase * 3)) * env * 0.7).toFloat()
            }
            return out
        }

        /** 16bit モノラルの WAV に変換する */
        private fun wav(samples: FloatArray): ByteArray {
            val dataSize = samples.size * 2
            val buf = ByteBuffer.allocate(44 + dataSize).order(ByteOrder.LITTLE_ENDIAN)
            buf.put("RIFF".toByteArray()); buf.putInt(36 + dataSize); buf.put("WAVE".toByteArray())
            buf.put("fmt ".toByteArray()); buf.putInt(16); buf.putShort(1); buf.putShort(1)
            buf.putInt(RATE); buf.putInt(RATE * 2); buf.putShort(2); buf.putShort(16)
            buf.put("data".toByteArray()); buf.putInt(dataSize)
            for (s in samples) buf.putShort((s.coerceIn(-1f, 1f) * Short.MAX_VALUE).toInt().toShort())
            return buf.array()
        }
    }
}
