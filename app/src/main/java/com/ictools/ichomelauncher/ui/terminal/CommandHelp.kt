package com.ictools.ichomelauncher.ui.terminal

/**
 * コマンド1件分の説明。
 * [names] は help <コマンド名> で引く名前、[insert] はヘルプパネルでタップしたときにターミナルへ入れる文字列。
 */
data class HelpEntry(
    val usage: String,
    val description: String,
    val names: List<String>,
    val insert: String,
    val example: String? = null
)

/** ヘルプの1ページ（カテゴリ） */
data class HelpSection(val title: String, val entries: List<HelpEntry>)

/** ターミナルの help（ページ表示）とヘルプパネルで共通に使うコマンド一覧 */
object CommandHelp {

    private fun e(usage: String, description: String, vararg names: String, insert: String = names.first(), example: String? = null) =
        HelpEntry(usage, description, names.toList(), insert, example)

    val SECTIONS = listOf(
        HelpSection(
            "apps",
            listOf(
                e("<app>", "アプリを起動（名前の一部でも可）", "app", insert = "", example = "chrome"),
                e("open -a <app>", "アプリとして起動", "open", insert = "open -a "),
                e("new", "新しくインストールされたアプリ", "new"),
                e("fav", "お気に入りの一覧（Favorites パネルで選んでいる方：共通／このページ）", "fav"),
                e("fav add <app>", "お気に入りに追加（今選んでいる方に）", "fav", insert = "fav add "),
                e("fav rm <app>", "お気に入りから外す", "fav", insert = "fav rm "),
                e("uninstall <app>", "アンインストール（OS の確認あり）", "uninstall", insert = "uninstall "),
                e("info <app>", "アプリ情報を開く", "info", insert = "info "),
                e("alias", "短縮コマンドの一覧", "alias"),
                e("alias <name>=<text>", "短縮コマンドを登録（1語目を置き換え。名前・中身とも日本語可）", "alias", insert = "alias ", example = "alias dc=Discord / alias 地図=マップ"),
                e("unalias <name>", "短縮コマンドを削除", "unalias", insert = "unalias ")
            )
        ),
        HelpSection(
            "panels",
            listOf(
                e("apps | drawer", "アプリ一覧", "apps", "drawer"),
                e("favs | favorites", "お気に入り", "favs", "favorites"),
                e("media", "メディア", "media"),
                e("sound", "音量・明るさ", "sound"),
                e("schedule | cal", "予定", "schedule", "cal"),
                e("calendar", "カレンダー（月表示）", "calendar"),
                e("clock", "時計", "clock"),
                e("status", "稼働状況", "status"),
                e("net | network", "通信", "net", "network"),
                e("history", "履歴", "history"),
                e("pad", "タッチパッド", "pad"),
                e("pattern", "パターン（点をなぞって遊ぶ）", "pattern"),
                e("web | html [URL]", "Web パネル。URL を付けるとパネルで開く（html は前の名前）", "web", "html", insert = "web "),
                e("compass", "コンパス（磁気センサー＋GPS の進行方向）", "compass"),
                e("speed | spd", "速度メーター（GPS）", "speed", "spd"),
                e("heading | hdg", "帯状の方位計（FPS ゲーム風）", "heading", "hdg"),
                e("games | game", "ゲームパネル（ゲームの一覧と温度・RAM・バッテリー）", "games", "game"),
                e("weather | wx", "天気パネル（今の天気・今日と明日・12 時間先）", "weather", "wx"),
                e("track", "軌跡パネル（走った道を線で描く。地図なし・北が上）", "track"),
                e("video | yt [URL]", "動画パネル。YouTube の URL を付けるとパネルで流す", "video", "yt", insert = "video "),
                e("trip reset", "速度メーターの最高速度・距離・時間と軌跡を 0 に", "trip", insert = "trip reset"),
                e("page [番号|next|prev|add|del 番号]", "ページ。引数なしで今のページ。番号・next・prev で切り替え、add で足す、del で消す（番号なしは今のページ）。空いた所の左右スワイプでも切り替え", "page", insert = "page "),
                e("rotate [auto|land|port|toggle]", "画面の向き。引数なしで今の状態。land＝横に固定（回転ロック中でも）、port＝縦に固定、auto＝自動回転に従う、toggle＝横と縦を切り替え（rot でも可）", "rotate", insert = "rotate "),
                e("eco [on|off|auto on|auto off]", "省電力モード。引数なしで今の状態。auto はバッテリーセーバーと連動", "eco", insert = "eco "),
                e("dash", "ダッシュボード配置（ターミナル・速度・コンパス・時計を並べる）", "dash"),
                e("hidden", "Hidden パネル（隠したアプリ。長押しで「隠すのをやめる」）", "hidden"),
                e("widgets", "Widgets パネル（ほかのアプリのウィジェットを追加・管理）", "widgets"),
                e("drives", "Drives パネル（ドライブ記録。GPS パネルを出している間に走り出すと記録し、設定が ON なら裏でも続ける）", "drives"),
                e("preset [名前]", "画面プリセット。名前で呼び出し、引数なしで一覧", "preset", insert = "preset "),
                e("preset save <名前>", "今の向きのパネル配置を、全ページまとめてプリセットとして保存（同じ名前は上書き）", "preset", insert = "preset save "),
                e("preset rm <名前>", "プリセットを消す", "preset", insert = "preset rm "),
                e("?", "ヘルプパネル", "?"),
                e("settings", "設定", "settings")
            )
        ),
        HelpSection(
            "tools",
            listOf(
                e("calc <expr>", "電卓（+ - * / % ^ () sqrt sin cos tan log ln pi）", "calc", insert = "calc ", example = "calc 12*8"),
                e("g [words]", "Google で検索（ブラウザ）。語が無ければ Google を開く", "g", insert = "g "),
                e("br [url|words]", "Brave で開く／検索。無ければ Brave を起動", "br", insert = "br "),
                e("timer <time>", "タイマー（時計アプリ）", "timer", insert = "timer ", example = "timer 3m / timer 1h30m / timer 90s"),
                e("alarm <HH:MM> [label]", "アラーム（時計アプリ）", "alarm", insert = "alarm ", example = "alarm 7:00 起床"),
                e("vol", "音量の一覧", "vol"),
                e("vol <0-100|up|down|mute>", "メディアの音量", "vol", insert = "vol "),
                e("vol <ring|notif|alarm> <0-100>", "着信・通知・アラームの音量", "vol", insert = "vol ring "),
                e("bright [0-100|auto]", "画面の明るさ", "bright", insert = "bright "),
                e("light [on|off]", "ライト", "light"),
                e("camera", "カメラ", "camera"),
                e("assist", "アシスタント（Gemini）を起動", "assist"),
                e("assist list", "起動方法の一覧（* が現在の設定）", "assist", insert = "assist list"),
                e("assist <method>", "その方法で試す（auto voice voiceassist assist app）", "assist", insert = "assist ", example = "assist voice"),
                e("assist set <method>", "起動方法を保存", "assist", insert = "assist set ")
            )
        ),
        HelpSection(
            "files",
            listOf(
                e("pwd", "現在のディレクトリ", "pwd"),
                e("ls [-a] [path]", "ファイル一覧", "ls"),
                e("cd [path]", "移動（~ は内部ストレージ直下）", "cd", insert = "cd "),
                e("find <name>", "名前でファイルを探す（現在のディレクトリ以下）", "find", insert = "find "),
                e("open <file>", "ファイルを開く", "open", insert = "open "),
                e("mkdir <path>", "ディレクトリ作成", "mkdir", insert = "mkdir "),
                e("cp <src> <dst>", "コピー", "cp", insert = "cp "),
                e("mv <src> <dst>", "移動・名前変更", "mv", insert = "mv "),
                e("rm <path>", "削除（y/N の確認あり）", "rm", insert = "rm ")
            )
        ),
        HelpSection(
            "memo",
            listOf(
                e("memo [text]", "新しいメモ", "memo", insert = "memo "),
                e("memos", "メモの一覧", "memos"),
                e("memos <n>", "n 番のメモを開く", "memos", insert = "memos "),
                e("memos rm <n>", "n 番のメモを削除", "memos", insert = "memos rm ")
            )
        ),
        HelpSection(
            "controller",
            listOf(
                e("L1 / R1", "開いているパネルを順に前面へ（ゲームパッド）", "controller", insert = ""),
                e("十字キー / 左スティック", "ゲームパネルではゲームを選ぶ、ほかのパネルは位置を動かす", "controller", insert = ""),
                e("A", "ゲームパネルで選んだゲームを起動", "controller", insert = ""),
                e("B", "前面のパネルを閉じる", "controller", insert = ""),
                e("X / Y", "Apps ／ Games を開く", "controller", insert = ""),
                e("START / SELECT", "Terminal ／ Settings を開く", "controller", insert = "")
            )
        ),
        HelpSection(
            "terminal",
            listOf(
                e("help [page|command]", "ヘルプ（ページ番号かコマンド名）", "help", insert = "help "),
                e("clear", "ログを消去", "clear"),
                e("close | exit", "ターミナルを閉じる", "close", "exit"),
                e("version", "バージョン", "version"),
                e("→ / Tab", "グレーの補完候補を確定", "tab", insert = "")
            )
        )
    )

    /** コマンド名で説明を探す */
    fun find(name: String): List<HelpEntry> {
        val n = name.lowercase()
        return SECTIONS.flatMap { it.entries }.filter { n in it.names }
    }
}
