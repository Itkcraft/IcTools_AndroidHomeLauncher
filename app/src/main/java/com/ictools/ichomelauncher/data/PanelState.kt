package com.ictools.ichomelauncher.data

import kotlinx.serialization.Serializable

/**
 * パネルID。
 * 単一パネル（terminal など）は種別IDがそのままパネルID、
 * 複数開けるメモは "memo:<メモID>" の形にする。
 */
object PanelIds {
    const val TERMINAL = "terminal"
    const val DRAWER = "drawer"
    const val SETTINGS = "settings"
    const val MEDIA = "media"
    const val SCHEDULE = "schedule"
    const val HISTORY = "history"
    const val CLOCK = "clock"
    const val CALENDAR = "calendar"
    const val STATUS = "status"
    const val NETWORK = "network"
    const val FAVORITES = "favorites"
    const val PAD = "pad"
    const val SOUND = "sound"
    const val HELP = "help"
    const val PATTERN = "pattern"
    const val HTML = "html"         // v0.18.0〜 Web パネル（ID は配置を引き継ぐため HTML ビューアのまま）
    const val COMPASS = "compass"
    const val SPEED = "speed"
    const val HEADING = "heading"   // 帯状の方位計（FPS ゲーム風、v0.12.0〜）
    const val GAMES = "games"       // ゲームパネル（ゲームの一覧＋端末の状態、v0.13.0〜）
    const val WEATHER = "weather"   // 天気パネル（Open-Meteo、v0.14.0〜）
    const val TRACK = "track"       // 軌跡パネル（走った道を線で描く、v0.14.0〜）
    const val VIDEO = "video"       // 動画パネル（YouTube の埋め込みプレーヤー、v0.17.0〜）
    const val HIDDEN = "hidden"     // 隠したアプリのパネル（v0.18.0〜）
    const val DRIVES = "drives"     // ドライブ記録（v0.20.0〜）
    const val WIDGETS = "widgets"   // ウィジェットの追加・管理（v0.20.0〜）

    /** メモパネルのID接頭辞 */
    const val MEMO_PREFIX = "memo:"

    /** 1 つずつしか開かないパネル */
    val SINGLETONS = listOf(TERMINAL, DRAWER, SETTINGS, MEDIA, SCHEDULE, HISTORY, CLOCK, CALENDAR, STATUS, NETWORK, FAVORITES, PAD, SOUND, HELP, PATTERN, HTML, COMPASS, SPEED, HEADING, GAMES, WEATHER, TRACK, VIDEO, HIDDEN, DRIVES, WIDGETS)

    fun isMemo(id: String): Boolean = id.startsWith(MEMO_PREFIX)
    fun memoPanelId(memoId: String): String = MEMO_PREFIX + memoId
    fun memoIdOf(panelId: String): String = panelId.removePrefix(MEMO_PREFIX)

    // ウィジェットのパネル（1 個ずつ別のパネル、v0.20.0〜）
    const val WIDGET_PREFIX = "widget:"
    fun isWidget(id: String): Boolean = id.startsWith(WIDGET_PREFIX)
    fun widgetPanelId(appWidgetId: Int): String = WIDGET_PREFIX + appWidgetId
    fun widgetIdOf(panelId: String): Int? = panelId.removePrefix(WIDGET_PREFIX).toIntOrNull()

    /** タイトルバーに表示するパネル名（メモは呼び出し側で内容から付ける） */
    fun title(id: String): String = when (id) {
        TERMINAL -> "Terminal"
        DRAWER -> "Apps"
        SETTINGS -> "Settings"
        MEDIA -> "Media"
        SCHEDULE -> "Schedule"
        HISTORY -> "History"
        CLOCK -> "Clock"
        CALENDAR -> "Calendar"
        STATUS -> "Status"
        NETWORK -> "Network"
        FAVORITES -> "Favorites"
        PAD -> "Pad"
        SOUND -> "Sound"
        HELP -> "Help"
        PATTERN -> "Pattern"
        HTML -> "Web"
        COMPASS -> "Compass"
        SPEED -> "Speed"
        HEADING -> "Heading"
        GAMES -> "Games"
        WEATHER -> "Weather"
        TRACK -> "Track"
        VIDEO -> "Video"
        HIDDEN -> "Hidden"
        DRIVES -> "Drives"
        WIDGETS -> "Widgets"
        else -> when {
            isMemo(id) -> "Memo"
            isWidget(id) -> "Widget"
            else -> id
        }
    }
}

// パネル1枚分の保存データ
@Serializable
data class PanelState(
    val id: String,        // パネルID（terminal / drawer / settings / media / schedule / history / clock / calendar / status / network / favorites / pad / sound / help / pattern / html / compass / speed / heading / games / weather / memo:<ID>）
    val xDp: Float,        // 左上X座標（dp）
    val yDp: Float,        // 左上Y座標（dp）
    val widthDp: Float,    // 幅（dp）
    val heightDp: Float,   // 高さ（dp）
    val isOpen: Boolean,   // 開いているか
    val zOrder: Int,       // 重なり順（大きいほど前面）
    val positionLocked: Boolean = false, // 位置を固定（タイトルバーで移動できない）
    val sizeLocked: Boolean = false      // サイズを固定（リサイズハンドルを出さない）
)
