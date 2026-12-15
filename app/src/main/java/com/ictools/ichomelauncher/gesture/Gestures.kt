package com.ictools.ichomelauncher.gesture

/**
 * 検出するジェスチャーの種類。
 * [onBackground]：背景（とピンチは画面全体）で使う／[onPad]：タッチパッドパネルで使う
 */
enum class GestureType(val id: String, val label: String, val onBackground: Boolean, val onPad: Boolean) {
    TAP("tap", "Tap", onBackground = false, onPad = true),
    SWIPE_UP("swipe_up", "Swipe up", onBackground = true, onPad = true),
    SWIPE_DOWN("swipe_down", "Swipe down", onBackground = true, onPad = true),
    SWIPE_LEFT("swipe_left", "Swipe left", onBackground = true, onPad = true),
    SWIPE_RIGHT("swipe_right", "Swipe right", onBackground = true, onPad = true),
    DOUBLE_TAP("double_tap", "Double tap", onBackground = true, onPad = true),
    LONG_PRESS("long_press", "Long press", onBackground = true, onPad = true),
    PINCH_IN("pinch_in", "Pinch in", onBackground = true, onPad = false),
    PINCH_OUT("pinch_out", "Pinch out", onBackground = true, onPad = false);

    companion object {
        fun fromId(id: String): GestureType? = entries.firstOrNull { it.id == id }

        /** 背景ジェスチャーのデフォルトの割り当て（明記したもの以外は none） */
        fun defaultMapping(): Map<GestureType, GestureAction> = entries.filter { it.onBackground }.associateWith {
            when (it) {
                SWIPE_UP -> GestureAction.OPEN_TERMINAL
                PINCH_OUT -> GestureAction.CLOSE_FOCUSED
                LONG_PRESS -> GestureAction.OPEN_SETTINGS
                // v0.25.0〜 空いた所の左右スワイプでページを切り替える（指を左へ＝次のページ）
                SWIPE_LEFT -> GestureAction.PAGE_NEXT
                SWIPE_RIGHT -> GestureAction.PAGE_PREV
                else -> GestureAction.NONE
            }
        }

        /** タッチパッドのデフォルトの割り当て */
        fun defaultPadMapping(): Map<GestureType, GestureAction> = entries.filter { it.onPad }.associateWith {
            when (it) {
                SWIPE_UP -> GestureAction.OPEN_DRAWER
                SWIPE_DOWN -> GestureAction.CLOSE_FOCUSED
                SWIPE_LEFT -> GestureAction.OPEN_FAVORITES
                SWIPE_RIGHT -> GestureAction.OPEN_MEDIA
                DOUBLE_TAP -> GestureAction.OPEN_TERMINAL
                else -> GestureAction.NONE
            }
        }
    }
}

/** ジェスチャーに割り当てられるアクション */
enum class GestureAction(val id: String, val label: String) {
    NONE("none", "none"),
    OPEN_TERMINAL("open_terminal", "open terminal"),
    OPEN_DRAWER("open_drawer", "open drawer"),
    OPEN_SETTINGS("open_settings", "open settings"),
    OPEN_MEDIA("open_media", "open media"),
    OPEN_SCHEDULE("open_schedule", "open schedule"),
    OPEN_HISTORY("open_history", "open history"),
    OPEN_CLOCK("open_clock", "open clock"),
    OPEN_CALENDAR("open_calendar", "open calendar"),
    OPEN_STATUS("open_status", "open status"),
    OPEN_NETWORK("open_network", "open network"),
    OPEN_FAVORITES("open_favorites", "open favorites"),
    OPEN_PAD("open_pad", "open pad"),
    OPEN_SOUND("open_sound", "open sound"),
    OPEN_HELP("open_help", "open help"),
    OPEN_PATTERN("open_pattern", "open pattern"),
    OPEN_HTML("open_html", "open web"),   // v0.18.0〜 Web パネル（保存済みの設定を引き継ぐためキーはそのまま）
    OPEN_COMPASS("open_compass", "open compass"),
    OPEN_SPEED("open_speed", "open speed"),
    OPEN_HEADING("open_heading", "open heading"),
    OPEN_GAMES("open_games", "open games"),
    OPEN_WEATHER("open_weather", "open weather"),
    OPEN_TRACK("open_track", "open track"),
    OPEN_VIDEO("open_video", "open video"),
    OPEN_HIDDEN("open_hidden", "open hidden apps"),
    OPEN_DRIVES("open_drives", "open drives"),
    OPEN_WIDGETS("open_widgets", "open widgets"),
    LAYOUT_DASH("layout_dash", "dashboard layout"),
    ROTATE_TOGGLE("rotate_toggle", "rotate: landscape/portrait"),   // v0.21.0〜 横に固定 ⇔ 縦に固定
    ROTATE_LANDSCAPE("rotate_landscape", "rotate: landscape"),
    ROTATE_PORTRAIT("rotate_portrait", "rotate: portrait"),
    ROTATE_AUTO("rotate_auto", "rotate: auto"),
    LAYOUT_NEXT_PRESET("layout_next_preset", "next preset"),
    PAGE_NEXT("page_next", "page: next"),   // v0.25.0〜 ページ
    PAGE_PREV("page_prev", "page: previous"),
    MEDIA_PLAY_PAUSE("media_play_pause", "media play/pause"),
    MEDIA_NEXT("media_next", "media next"),
    MEDIA_PREVIOUS("media_previous", "media previous"),
    LIGHT_TOGGLE("light_toggle", "light toggle"),
    ASSIST("assist", "assistant"),
    NEW_MEMO("new_memo", "new memo"),
    RUN_COMMAND("run_command", "run command"),   // v0.27.0〜 設定で決めたターミナルのコマンドを実行
    CLOSE_FOCUSED("close_focused", "close focused"),
    CLOSE_ALL("close_all", "close all");

    companion object {
        fun fromId(id: String): GestureAction? = entries.firstOrNull { it.id == id }
    }
}
