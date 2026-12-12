package com.ictools.ichomelauncher.ui.video

import android.annotation.SuppressLint
import android.content.ClipboardManager
import android.content.Context
import android.view.ViewGroup
import android.webkit.JavascriptInterface
import android.webkit.WebChromeClient
import android.webkit.WebResourceRequest
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import com.ictools.ichomelauncher.BuildConfig
import com.ictools.ichomelauncher.LauncherViewModel
import com.ictools.ichomelauncher.data.RecentVideo
import com.ictools.ichomelauncher.data.VideoRef
import com.ictools.ichomelauncher.gesture.PinchExclusion
import com.ictools.ichomelauncher.ui.common.rememberIsStarted
import com.ictools.ichomelauncher.ui.theme.IhlColors
import com.ictools.ichomelauncher.ui.theme.IhlTextStyle
import com.ictools.ichomelauncher.ui.theme.SmallCutShape
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/** 動画パネルから呼ぶ操作 */
class VideoActions(
    /** URL や共有の文字列を流す。読めなければ false */
    val play: (String) -> Boolean,
    val openExternally: (VideoRef) -> Unit,
    val clearRecent: () -> Unit,
    /** 依頼を流したら呼ぶ（パネルを開き直したときに勝手に流さない。v0.18.0〜） */
    val consumed: (Long) -> Unit = {}
)

/**
 * 動画パネル（v0.17.0〜）：YouTube 公式の埋め込みプレーヤー（IFrame Player API）を WebView で表示する。
 * YouTube の「Required Minimum Functionality」に合わせて次を守る：
 * - Referer にアプリ ID（https://com.ictools.ichomelauncher）を入れる（baseUrl で設定）
 * - プレーヤーの表示領域は 200×200 以上。足りないときはプレーヤーを出さず、広げるよう案内する
 * - プレーヤーの上に何も重ねない（入力欄などはプレーヤーの外の上側に置く）
 * - 自動で流すのは、パネルが見えていて、自分で URL を入れた／共有したときだけ。起動時は頭出しのみ
 * - IHL が裏に回ったら一時停止する（裏では流さない）。パネルを閉じると止まる
 */
@Composable
fun VideoPanel(
    request: LauncherViewModel.VideoRequest?,
    recent: List<RecentVideo>,
    actions: VideoActions
) {
    var input by rememberSaveable { mutableStateOf("") }
    var showRecent by rememberSaveable { mutableStateOf(false) }
    var message by remember { mutableStateOf<String?>(null) }
    val context = LocalContext.current

    fun submit(text: String) {
        if (text.isBlank()) return
        if (actions.play(text)) {
            input = ""
            showRecent = false
            message = null
        } else {
            message = "YouTube の動画の URL ではありません"
        }
    }

    Column(Modifier.fillMaxSize().padding(start = 6.dp, top = 4.dp, end = 6.dp, bottom = 6.dp)) {
        // ---- URL の入力と操作（プレーヤーの外に置く） ----
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Box(
                Modifier
                    .weight(1f)
                    .border(1.dp, IhlColors.Border, SmallCutShape)
                    .padding(horizontal = 6.dp, vertical = 4.dp)
            ) {
                if (input.isEmpty()) Text("YouTube の URL", color = IhlColors.TextDim, fontSize = 12.sp)
                BasicTextField(
                    value = input,
                    onValueChange = { input = it },
                    singleLine = true,
                    textStyle = IhlTextStyle,
                    cursorBrush = SolidColor(IhlColors.Accent),
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Go),
                    keyboardActions = KeyboardActions(onGo = { submit(input) }),
                    modifier = Modifier.fillMaxWidth()
                )
            }
            // 貼り付けてすぐ流す
            BarButton("paste") {
                val clip = (context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager)?.primaryClip
                val text = clip?.takeIf { it.itemCount > 0 }?.getItemAt(0)?.coerceToText(context)?.toString().orEmpty()
                if (text.isBlank()) message = "クリップボードが空です" else submit(text)
            }
            BarButton("▶") { submit(input) }
            BarButton(if (showRecent) "×" else "≡") { showRecent = !showRecent }
            request?.let { r -> BarButton("↗") { actions.openExternally(r.ref) } }
        }
        message?.let { Text(it, color = IhlColors.Accent, fontSize = 11.sp, modifier = Modifier.padding(top = 2.dp)) }
        Spacer(Modifier.height(4.dp))

        Box(Modifier.weight(1f).fillMaxWidth()) {
            when {
                showRecent -> RecentList(recent, onPick = { submit(it.ref.watchUrl) }, onClear = actions.clearRecent)
                request == null -> Text(
                    "YouTube アプリの「共有」→「IHL で開く」か、URL を入れて ▶。\nターミナルの video <URL> でも流せます",
                    color = IhlColors.TextDim, fontSize = 11.sp, lineHeight = 15.sp
                )
                else -> PlayerArea(request, onError = { message = it }, onConsumed = actions.consumed)
            }
        }
    }
}

/** 入力欄の横の小さいボタン */
@Composable
private fun BarButton(text: String, onClick: () -> Unit) {
    Text(
        text,
        color = IhlColors.Accent,
        modifier = Modifier.clickable(onClick = onClick).padding(horizontal = 6.dp, vertical = 4.dp)
    )
}

/** 最近の動画（タップで流す） */
@Composable
private fun RecentList(recent: List<RecentVideo>, onPick: (RecentVideo) -> Unit, onClear: () -> Unit) {
    if (recent.isEmpty()) {
        Text("まだありません", color = IhlColors.TextDim, fontSize = 11.sp)
        return
    }
    Column(Modifier.fillMaxSize()) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("最近の動画", color = IhlColors.TextDim, fontSize = 11.sp, modifier = Modifier.weight(1f))
            Text("clear", color = IhlColors.TextDim, modifier = Modifier.clickable(onClick = onClear).padding(4.dp))
        }
        LazyColumn(Modifier.fillMaxSize()) {
            items(recent, key = { it.ref.id }) { v ->
                Row(
                    Modifier.fillMaxWidth().clickable { onPick(v) }.padding(vertical = 5.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        v.title.ifEmpty { v.ref.id },
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f)
                    )
                    Spacer(Modifier.width(6.dp))
                    Text(
                        SimpleDateFormat("M/d HH:mm", Locale.getDefault()).format(Date(v.time)),
                        color = IhlColors.TextDim, fontSize = 11.sp
                    )
                }
            }
        }
    }
}

/** プレーヤーの領域。200×200 に満たないときはプレーヤーを出さない */
@Composable
private fun PlayerArea(request: LauncherViewModel.VideoRequest, onError: (String) -> Unit, onConsumed: (Long) -> Unit) {
    BoxWithConstraints(Modifier.fillMaxSize()) {
        val boxW = maxWidth
        val boxH = maxHeight
        if (boxW < MIN_PLAYER || boxH < MIN_PLAYER) {
            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                Text(
                    "プレーヤーは 200×200 以上で表示します。\nパネルを広げてください",
                    color = IhlColors.TextDim, fontSize = 11.sp, lineHeight = 15.sp, textAlign = TextAlign.Center
                )
            }
        } else {
            YouTubePlayer(request, onError, onConsumed)
        }
    }
}

/** JavaScript から呼ばれる窓口（エラーの番号だけ受け取る） */
private class PlayerBridge(private val onError: (Int) -> Unit) {
    @JavascriptInterface
    fun error(code: Int) = onError(code)
}

@SuppressLint("SetJavaScriptEnabled")
@Composable
private fun YouTubePlayer(request: LauncherViewModel.VideoRequest, onError: (String) -> Unit, onConsumed: (Long) -> Unit) {
    var webView by remember { mutableStateOf<WebView?>(null) }
    val started = rememberIsStarted()
    val errorCallback by rememberUpdatedState(onError)

    // パネルを閉じたら WebView ごと止めて捨てる
    DisposableEffect(Unit) {
        onDispose {
            PinchExclusion.remove(PINCH_KEY)
            webView?.destroy()
            webView = null
        }
    }
    // 新しい依頼が来たら流す（play=false は頭出しだけ）
    LaunchedEffect(request.seq, webView) {
        val view = webView ?: return@LaunchedEffect
        val r = request.ref
        view.evaluateJavascript("ihlLoad('${r.id}', ${r.startSec}, ${request.play});", null)
        onConsumed(request.seq)
    }
    // IHL が裏に回ったら一時停止（戻っても勝手には再開しない）
    LaunchedEffect(started, webView) {
        val view = webView ?: return@LaunchedEffect
        if (!started) view.evaluateJavascript("ihlPause();", null)
    }

    Box(Modifier.fillMaxSize().onGloballyPositioned { PinchExclusion.set(PINCH_KEY, it.boundsInRoot()) }) {
        AndroidView(
            modifier = Modifier.fillMaxSize(),
            factory = { ctx ->
                WebView(ctx).apply {
                    layoutParams = ViewGroup.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT)
                    settings.javaScriptEnabled = true
                    settings.domStorageEnabled = true
                    settings.allowFileAccess = false
                    settings.allowContentAccess = false
                    // 自分で URL を入れたときにすぐ流せるように（勝手に流すのは上の条件のときだけ）
                    settings.mediaPlaybackRequiresUserGesture = false
                    setBackgroundColor(android.graphics.Color.BLACK)
                    addJavascriptInterface(PlayerBridge { code ->
                        post { errorCallback(errorText(code)) }
                    }, BRIDGE_NAME)
                    webChromeClient = WebChromeClient()
                    webViewClient = object : WebViewClient() {
                        override fun shouldOverrideUrlLoading(view: WebView, request: WebResourceRequest): Boolean {
                            // プレーヤーの中の YouTube ロゴなどで画面ごと移動しようとしたら、外のアプリで開く
                            if (!request.isForMainFrame) return false
                            if (request.url.host == APP_HOST) return false
                            runCatching {
                                view.context.startActivity(
                                    android.content.Intent(android.content.Intent.ACTION_VIEW, request.url)
                                        .addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK)
                                )
                            }
                            return true
                        }
                    }
                    // baseUrl にアプリ ID を入れると、YouTube に送る Referer がアプリ ID になる（YouTube の決まり）
                    loadDataWithBaseURL("https://$APP_HOST/", PLAYER_HTML, "text/html", "UTF-8", null)
                    webView = this
                }
            }
        )
    }
}

/** YouTube のエラー番号を説明にする */
private fun errorText(code: Int): String = when (code) {
    2 -> "動画の URL が正しくないようです"
    5 -> "この動画はプレーヤーで流せません"
    100 -> "動画が見つかりません（削除・非公開）"
    101, 150 -> "この動画は埋め込みが許可されていません。↗ で YouTube で開けます"
    153 -> "プレーヤーの設定エラー（153）"
    else -> "再生できませんでした（$code）"
}

/** プレーヤーの最小サイズ（YouTube の決まり：200×200 以上） */
private val MIN_PLAYER = 200.dp

/** Referer に使うアプリ ID */
private val APP_HOST = BuildConfig.APPLICATION_ID

private const val BRIDGE_NAME = "IhlPlayer"
private const val PINCH_KEY = "video"

/**
 * プレーヤーのページ。YouTube の IFrame Player API の公開されている関数だけを使う
 * （loadVideoById・cueVideoById・pauseVideo）
 */
private val PLAYER_HTML = """
<!DOCTYPE html>
<html><head>
<meta name="viewport" content="width=device-width,initial-scale=1">
<style>html,body{margin:0;height:100%;background:#000;overflow:hidden}#p{width:100%;height:100%}</style>
</head><body>
<div id="p"></div>
<script>
var player = null, ready = false, pending = null;
function onYouTubeIframeAPIReady() {
  player = new YT.Player('p', {
    width: '100%', height: '100%',
    playerVars: { playsinline: 1, rel: 0 },
    events: {
      onReady: function () { ready = true; if (pending) { run(pending); pending = null; } },
      onError: function (e) { if (window.$BRIDGE_NAME) $BRIDGE_NAME.error(e.data); }
    }
  });
}
function run(c) {
  if (c.play) player.loadVideoById({ videoId: c.id, startSeconds: c.start });
  else player.cueVideoById({ videoId: c.id, startSeconds: c.start });
}
function ihlLoad(id, start, play) {
  var c = { id: id, start: start, play: play };
  if (ready) run(c); else pending = c;
}
function ihlPause() { if (ready && player.pauseVideo) player.pauseVideo(); }
</script>
<script src="https://www.youtube.com/iframe_api"></script>
</body></html>
""".trimIndent()
