package com.ictools.ichomelauncher

import com.ictools.ichomelauncher.data.RefreshRateMode
import android.content.Intent
import android.widget.Toast
import android.content.pm.ActivityInfo
import com.ictools.ichomelauncher.data.ScreenOrientation
import android.graphics.Color
import android.hardware.display.DisplayManager
import android.hardware.input.InputManager
import android.view.InputDevice
import android.view.KeyEvent
import android.view.MotionEvent
import android.os.Bundle
import android.provider.Settings
import android.util.TypedValue
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.addCallback
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.compose.runtime.getValue
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import com.ictools.ichomelauncher.ui.LauncherScreen
import com.ictools.ichomelauncher.ui.theme.IhlTheme
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import java.util.function.Consumer
import kotlin.math.roundToInt

/** スティックを倒したとみなす量 */
private const val STICK_THRESHOLD = 0.5f

/** ホーム Activity。壁紙の表示（テーマで透過）とウィンドウ背後のぼかし制御を行う */
class MainActivity : ComponentActivity() {

    private val viewModel: LauncherViewModel by viewModels()

    // ぼかしの有効／無効（省電力モード等で変化する）を監視するリスナー
    private val blurListener = Consumer<Boolean> { enabled -> viewModel.setBlurAvailable(enabled) }

    // 高リフレッシュレートの設定（v0.13.0〜）。ディスプレイの状態が変わったときにも当て直す
    private var refreshMode = RefreshRateMode.SYSTEM

    // ディスプレイのモード（リフレッシュレート）が変わったら表示用の値を更新する
    private val displayListener = object : DisplayManager.DisplayListener {
        override fun onDisplayAdded(displayId: Int) = Unit
        override fun onDisplayRemoved(displayId: Int) = Unit
        override fun onDisplayChanged(displayId: Int) = reportDisplayRates()
    }

    // ゲームパッドの抜き差しを監視する（v0.13.0〜）
    private val inputListener = object : InputManager.InputDeviceListener {
        override fun onInputDeviceAdded(deviceId: Int) = updateControllerConnected()
        override fun onInputDeviceRemoved(deviceId: Int) = updateControllerConnected()
        override fun onInputDeviceChanged(deviceId: Int) = updateControllerConnected()
    }

    // 左スティック・ハットスイッチの今の向き（同じ向きに倒し続けても 1 回だけ動かす）
    private var stickDirection: PadButton? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        // ステータスバー・ナビゲーションバーの裏まで描画し、バーは透過にする
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(Color.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.dark(Color.TRANSPARENT)
        )
        super.onCreate(savedInstanceState)
        window.isNavigationBarContrastEnforced = false

        // ホームアプリなので「戻る」で終了しないようにする
        onBackPressedDispatcher.addCallback(this) { }

        viewModel.setBlurAvailable(windowManager.isCrossWindowBlurEnabled)
        // 共有から起動されたとき（作り直しのときは処理済みなので見ない）
        if (savedInstanceState == null) handleVideoIntent(intent)

        // 設定またはぼかし可否が変わったらウィンドウのぼかし半径を更新する
        lifecycleScope.launch {
            repeatOnLifecycle(Lifecycle.State.STARTED) {
                combine(viewModel.settings, viewModel.blurAvailable) { s, available ->
                    if (s.background.blurEnabled && available) s.background.blurRadiusDp else 0f
                }.collect { radiusDp -> applyBlur(radiusDp) }
            }
        }

        // 画面の向き（v0.21.0〜）：
        //  自動 → 端末の自動回転に従う（回転ロック中はその向き）
        //  横に固定 → 回転ロック中でも横。センサーで左右どちらの横にもなる（スタンドの向きに合わせられる）
        //  縦に固定 → 縦
        lifecycleScope.launch {
            repeatOnLifecycle(Lifecycle.State.STARTED) {
                viewModel.settings.map { it.orientation }.distinctUntilChanged().collect { mode ->
                    requestedOrientation = when (mode) {
                        ScreenOrientation.AUTO -> ActivityInfo.SCREEN_ORIENTATION_USER
                        ScreenOrientation.LANDSCAPE -> ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE
                        ScreenOrientation.PORTRAIT -> ActivityInfo.SCREEN_ORIENTATION_PORTRAIT
                    }
                }
            }
        }

        // リフレッシュレート：端末に任せる／60Hz／端末の最大（省電力モード中は 60Hz）
        lifecycleScope.launch {
            repeatOnLifecycle(Lifecycle.State.STARTED) {
                viewModel.settings.map { it.refreshRate }.distinctUntilChanged().collect { mode ->
                    refreshMode = mode
                    applyRefreshRate()
                }
            }
        }

        setContent {
            val settings by viewModel.settings.collectAsStateWithLifecycle()
            IhlTheme(settings.appearance) {
                LauncherScreen(viewModel, onOpenHomeSettings = ::openHomeSettings)
            }
        }
    }

    override fun onStart() {
        super.onStart()
        getSystemService(DisplayManager::class.java).registerDisplayListener(displayListener, null)
        getSystemService(InputManager::class.java).registerInputDeviceListener(inputListener, null)
        updateControllerConnected()
        reportDisplayRates()
        viewModel.startWidgets()
    }

    override fun onStop() {
        viewModel.stopWidgets()
        getSystemService(DisplayManager::class.java).unregisterDisplayListener(displayListener)
        getSystemService(InputManager::class.java).unregisterInputDeviceListener(inputListener)
        super.onStop()
    }

    override fun onResume() {
        super.onResume()
        // 設定画面で権限を変えて戻ってきた場合に反映する
        viewModel.refreshPermissions()
        // 前面にいる間だけ音の解析を動かす（v0.14.0〜）
        viewModel.setResumed(true)
    }

    override fun onPause() {
        viewModel.setResumed(false)
        super.onPause()
    }

    override fun onAttachedToWindow() {
        super.onAttachedToWindow()
        // 登録時に現在の状態も1回通知される
        windowManager.addCrossWindowBlurEnabledListener(mainExecutor, blurListener)
    }

    override fun onDetachedFromWindow() {
        windowManager.removeCrossWindowBlurEnabledListener(blurListener)
        super.onDetachedFromWindow()
    }

    override fun onNewIntent(intent: Intent) {
        // IHL を見ている最中にホームボタンが押されたか（Launcher3 と同じ見分け方：
        // 画面にフォーカスがあり、別のアプリから戻ってきた（BROUGHT_TO_FRONT）のではない）
        val alreadyOnHome = hasWindowFocus() &&
            intent.action == Intent.ACTION_MAIN &&
            intent.hasCategory(Intent.CATEGORY_HOME) &&
            (intent.flags and Intent.FLAG_ACTIVITY_BROUGHT_TO_FRONT) == 0
        super.onNewIntent(intent)
        // 共有から来たときは動画パネルで流す（v0.17.0〜）
        if (intent.hasExtra(EXTRA_VIDEO_TEXT)) {
            handleVideoIntent(intent)
        } else if (alreadyOnHome) {
            // 設定に合わせて 1 ページ目に戻る・パネルを閉じる（v0.27.0〜）
            viewModel.onHomePressed()
        }
    }

    /**
     * 共有（ShareToVideoActivity）から渡された文字列を開く。1 回使ったら消す。
     * YouTube の動画なら動画パネル、ほかの URL なら Web パネル（v0.18.0〜）
     */
    private fun handleVideoIntent(intent: Intent?) {
        val text = intent?.getStringExtra(EXTRA_VIDEO_TEXT) ?: return
        intent.removeExtra(EXTRA_VIDEO_TEXT)
        if (!viewModel.playVideo(text) && !viewModel.openWeb(text)) {
            Toast.makeText(this, "開ける URL がありませんでした", Toast.LENGTH_SHORT).show()
        }
    }

    companion object {
        /** 共有から動画パネルに渡す文字列 */
        const val EXTRA_VIDEO_TEXT = "com.ictools.ichomelauncher.extra.VIDEO_TEXT"
    }

    // ---- 高リフレッシュレート（v0.13.0〜） ----

    /**
     * 今の解像度で選べるモードから、設定に合うリフレッシュレートのものを、このウィンドウの希望として OS に伝える。
     * 「端末の最大」は一番高いもの、「60Hz」は 60Hz に一番近いもの（v0.14.1〜）。
     * 「端末に任せる」なら希望を取り消して OS 任せに戻す。実際に切り替わるかは OS・端末の設定しだい
     */
    private fun applyRefreshRate() {
        val d = runCatching { display }.getOrNull() ?: return
        val current = d.mode
        val sameSize = d.supportedModes
            .filter { it.physicalWidth == current.physicalWidth && it.physicalHeight == current.physicalHeight }
        val target = when (refreshMode) {
            RefreshRateMode.SYSTEM -> null
            RefreshRateMode.HZ60 -> sameSize.minByOrNull { kotlin.math.abs(it.refreshRate - 60f) }
            RefreshRateMode.MAX -> sameSize.maxByOrNull { it.refreshRate }
        }
        val lp = window.attributes
        val wanted = target?.modeId ?: 0
        if (lp.preferredDisplayModeId != wanted) {
            lp.preferredDisplayModeId = wanted
            window.attributes = lp
        }
        reportDisplayRates()
    }

    private fun reportDisplayRates() {
        val d = runCatching { display }.getOrNull() ?: return
        val current = d.mode
        val max = d.supportedModes
            .filter { it.physicalWidth == current.physicalWidth && it.physicalHeight == current.physicalHeight }
            .maxOfOrNull { it.refreshRate } ?: current.refreshRate
        viewModel.onDisplayRates(d.refreshRate, max)
    }

    // ---- ゲームパッド（v0.13.0〜） ----

    private fun isController(sources: Int): Boolean =
        (sources and InputDevice.SOURCE_GAMEPAD) == InputDevice.SOURCE_GAMEPAD ||
            (sources and InputDevice.SOURCE_JOYSTICK) == InputDevice.SOURCE_JOYSTICK

    private fun updateControllerConnected() {
        val connected = InputDevice.getDeviceIds().any { id ->
            val dev = InputDevice.getDevice(id) ?: return@any false
            !dev.isVirtual && isController(dev.sources)
        }
        viewModel.setControllerConnected(connected)
    }

    /** ゲームパッドのボタン・十字キーをランチャーの操作にする。キーボードのキーはそのまま通す */
    override fun dispatchKeyEvent(event: KeyEvent): Boolean {
        val fromPad = isController(event.source) || isController(event.device?.sources ?: 0)
        if (fromPad) {
            val button = when (event.keyCode) {
                KeyEvent.KEYCODE_DPAD_UP -> PadButton.UP
                KeyEvent.KEYCODE_DPAD_DOWN -> PadButton.DOWN
                KeyEvent.KEYCODE_DPAD_LEFT -> PadButton.LEFT
                KeyEvent.KEYCODE_DPAD_RIGHT -> PadButton.RIGHT
                KeyEvent.KEYCODE_BUTTON_A, KeyEvent.KEYCODE_DPAD_CENTER -> PadButton.A
                KeyEvent.KEYCODE_BUTTON_B -> PadButton.B
                KeyEvent.KEYCODE_BUTTON_X -> PadButton.X
                KeyEvent.KEYCODE_BUTTON_Y -> PadButton.Y
                KeyEvent.KEYCODE_BUTTON_L1 -> PadButton.L1
                KeyEvent.KEYCODE_BUTTON_R1 -> PadButton.R1
                KeyEvent.KEYCODE_BUTTON_START -> PadButton.START
                KeyEvent.KEYCODE_BUTTON_SELECT -> PadButton.SELECT
                else -> null
            }
            if (button != null) {
                val direction = button == PadButton.UP || button == PadButton.DOWN ||
                    button == PadButton.LEFT || button == PadButton.RIGHT
                // 押しっぱなしの繰り返しは十字キーだけ受け付ける
                if (event.action == KeyEvent.ACTION_DOWN && (event.repeatCount == 0 || direction)) {
                    viewModel.onController(button)
                }
                return true
            }
        }
        return super.dispatchKeyEvent(event)
    }

    /** 左スティック・ハットスイッチ（十字キーを軸として送るゲームパッド向け） */
    override fun dispatchGenericMotionEvent(event: MotionEvent): Boolean {
        if (isController(event.source) && event.action == MotionEvent.ACTION_MOVE) {
            val hatX = event.getAxisValue(MotionEvent.AXIS_HAT_X)
            val hatY = event.getAxisValue(MotionEvent.AXIS_HAT_Y)
            val x = if (hatX != 0f) hatX else event.getAxisValue(MotionEvent.AXIS_X)
            val y = if (hatY != 0f) hatY else event.getAxisValue(MotionEvent.AXIS_Y)
            val dir = when {
                x <= -STICK_THRESHOLD && kotlin.math.abs(x) >= kotlin.math.abs(y) -> PadButton.LEFT
                x >= STICK_THRESHOLD && kotlin.math.abs(x) >= kotlin.math.abs(y) -> PadButton.RIGHT
                y <= -STICK_THRESHOLD -> PadButton.UP
                y >= STICK_THRESHOLD -> PadButton.DOWN
                else -> null
            }
            if (dir != stickDirection) {
                stickDirection = dir
                if (dir != null) viewModel.onController(dir)
            }
            return true
        }
        return super.dispatchGenericMotionEvent(event)
    }

    /** ウィンドウ背後（＝壁紙）をぼかす。0 で無効 */
    private fun applyBlur(radiusDp: Float) {
        val px = TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, radiusDp, resources.displayMetrics)
        window.setBackgroundBlurRadius(px.roundToInt())
    }

    /** 「デフォルトのホームアプリ」設定画面を開く */
    private fun openHomeSettings() {
        runCatching { startActivity(Intent(Settings.ACTION_HOME_SETTINGS)) }
            .onFailure { runCatching { startActivity(Intent(Settings.ACTION_SETTINGS)) } }
    }
}
