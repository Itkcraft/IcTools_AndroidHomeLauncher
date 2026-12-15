package com.ictools.ichomelauncher.ui.web

import android.annotation.SuppressLint
import android.graphics.Bitmap
import android.net.Uri
import android.view.ViewGroup
import android.content.ActivityNotFoundException
import android.webkit.GeolocationPermissions
import android.webkit.ValueCallback
import android.webkit.WebChromeClient
import android.webkit.WebResourceError
import android.webkit.WebResourceRequest
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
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
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.ictools.ichomelauncher.LauncherViewModel
import com.ictools.ichomelauncher.data.WebBookmark
import com.ictools.ichomelauncher.data.WebLibrary
import com.ictools.ichomelauncher.gesture.PinchExclusion
import com.ictools.ichomelauncher.ui.common.WireButton
import com.ictools.ichomelauncher.ui.theme.IhlColors
import com.ictools.ichomelauncher.ui.theme.IhlTextStyle
import com.ictools.ichomelauncher.ui.theme.SmallCutShape
import kotlinx.coroutines.delay

/** Web パネルから呼ぶ操作 */
class WebActions(
    /** 文を URL にして開く。読めなければ false */
    val open: (String) -> Boolean,
    /** サイトを登録。失敗の理由を返す（成功は null） */
    val addBookmark: (name: String, url: String) -> String?,
    val removeBookmark: (String) -> Unit,
    val setLastUrl: (String) -> Unit,
    val allowLocation: (String) -> Unit,
    val clearLocation: () -> Unit,
    val openExternal: (Uri) -> Boolean,
    /** 依頼を開いたら呼ぶ（パネルを開き直したときに開き直さない） */
    val consumeRequest: (Long) -> Unit = {}
)

/**
 * Web パネル（v0.18.0〜。v0.17.0 までの HTML ビューアを作り変えた）：
 * 登録したサイトや入力した URL をパネルの中の WebView で開く。地図・交通情報・天気のサイトなどを置いておく用。
 * - 上の段：表示中のサイト名（▾ で登録したサイトに切り替え）・← 戻る・⟳ 再読み込み・≡ 一覧／登録・↗ ブラウザで開く
 * - http / https 以外のリンク（電話・メール・アプリの起動など）はほかのアプリで開く。ダウンロードもブラウザに任せる
 * - 位置情報はサイトごとに聞く（「許可」は覚える）。端末の位置情報の許可が無いときは渡せない
 * - IHL が裏に回ったら WebView を止める（動画・タイマーなど）。パネルを閉じると捨てる
 */
@Composable
fun WebPanel(library: WebLibrary, request: LauncherViewModel.WebRequest?, actions: WebActions) {
    var showList by rememberSaveable { mutableStateOf(false) }
    var webView by remember { mutableStateOf<WebView?>(null) }
    var title by remember { mutableStateOf("") }
    var currentUrl by remember { mutableStateOf(library.lastUrl.orEmpty()) }
    var canGoBack by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    var loading by remember { mutableStateOf(false) }
    // 位置情報を聞いているサイト（null なら聞いていない）と、その答えを返す先
    var locationAsk by remember { mutableStateOf<Pair<String, GeolocationPermissions.Callback>?>(null) }
    val latestLibrary by rememberUpdatedState(library)

    // 依頼（ターミナル・共有・一覧から）が来たら開く
    LaunchedEffect(request?.seq, webView) {
        val view = webView ?: return@LaunchedEffect
        val r = request ?: return@LaunchedEffect
        showList = false
        view.loadUrl(r.url)
        actions.consumeRequest(r.seq)
    }
    // 最初に開いたとき：依頼が無ければ前に見ていたページか、登録の 1 件目を開く
    LaunchedEffect(webView) {
        val view = webView ?: return@LaunchedEffect
        if (request == null && view.url == null) {
            (library.lastUrl ?: library.bookmarks.firstOrNull()?.url)?.let { view.loadUrl(it) }
        }
    }
    // ページの中で戻れるときは、端末の「戻る」でページを戻す
    BackHandler(enabled = canGoBack && !showList) { webView?.goBack() }

    Column(Modifier.fillMaxSize()) {
        // ---- 上の段 ----
        Row(Modifier.fillMaxWidth().padding(start = 8.dp, end = 2.dp), verticalAlignment = Alignment.CenterVertically) {
            var menu by remember { mutableStateOf(false) }
            Box(Modifier.weight(1f)) {
                Text(
                    (title.ifBlank { Uri.parse(currentUrl).host ?: "no page" }) + if (library.bookmarks.isNotEmpty()) " ▾" else "",
                    color = if (currentUrl.isNotEmpty()) IhlColors.Accent else IhlColors.TextDim,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.clickable(enabled = library.bookmarks.isNotEmpty()) { menu = true }.padding(vertical = 6.dp)
                )
                DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
                    library.bookmarks.forEach { b ->
                        DropdownMenuItem(text = { Text(b.label) }, onClick = {
                            menu = false
                            actions.open(b.url)
                        })
                    }
                }
            }
            HeaderButton("←", enabled = canGoBack && !showList) { webView?.goBack() }
            HeaderButton(if (loading) "×" else "⟳", enabled = currentUrl.isNotEmpty() && !showList) {
                if (loading) webView?.stopLoading() else webView?.reload()
            }
            HeaderButton(if (showList) "×" else "≡") { showList = !showList }
            HeaderButton("↗", enabled = currentUrl.isNotEmpty()) { actions.openExternal(Uri.parse(currentUrl)) }
        }
        Box(Modifier.fillMaxWidth().height(1.dp).background(IhlColors.Line))

        // 位置情報を渡すか聞く（ページの上には重ねず、上の段の下に出す）
        locationAsk?.let { (origin, callback) ->
            Column(Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 4.dp)) {
                Text("${Uri.parse(origin).host ?: origin} が位置情報を使おうとしています", fontSize = 12.sp)
                Row {
                    Text("許可", color = IhlColors.Accent, modifier = Modifier.clickable {
                        callback.invoke(origin, true, false)
                        actions.allowLocation(origin)
                        locationAsk = null
                    }.padding(8.dp))
                    Text("今回だけ", color = IhlColors.Accent, modifier = Modifier.clickable {
                        callback.invoke(origin, true, false)
                        locationAsk = null
                    }.padding(8.dp))
                    Text("拒否", color = IhlColors.TextDim, modifier = Modifier.clickable {
                        callback.invoke(origin, false, false)
                        locationAsk = null
                    }.padding(8.dp))
                }
            }
        }
        error?.let {
            Text(
                "読み込めませんでした：$it",
                color = IhlColors.Accent, fontSize = 11.sp,
                modifier = Modifier.fillMaxWidth().clickable { error = null }.padding(horizontal = 8.dp, vertical = 4.dp)
            )
        }

        Box(Modifier.weight(1f).fillMaxWidth()) {
            // WebView は一覧を開いている間も残す（見ていたページを保つ）
            WebViewBox(
                onCreated = { webView = it },
                onDisposed = { webView = null },
                onPageStarted = { url ->
                    loading = true
                    error = null
                    currentUrl = url
                },
                onPageFinished = { view, url ->
                    loading = false
                    currentUrl = url
                    title = view.title.orEmpty().takeUnless { it == url }.orEmpty()
                    canGoBack = view.canGoBack()
                    if (url.startsWith("http")) actions.setLastUrl(url)
                },
                onError = { error = it; loading = false },
                onTitle = { title = it },
                onLocationAsk = { origin, callback ->
                    if (origin in latestLibrary.allowedLocation) callback.invoke(origin, true, false)
                    else locationAsk = origin to callback
                },
                openExternal = actions.openExternal
            )
            if (showList) {
                Box(Modifier.fillMaxSize().background(IhlColors.PanelBackground)) {
                    BookmarkList(library, currentUrl, title, actions, onPicked = { showList = false })
                }
            } else if (currentUrl.isEmpty() && library.bookmarks.isEmpty()) {
                Box(Modifier.fillMaxSize().background(IhlColors.PanelBackground)) {
                    EmptyState(onAdd = { showList = true })
                }
            }
        }
    }
}

@Composable
private fun HeaderButton(label: String, enabled: Boolean = true, onClick: () -> Unit) {
    Text(
        label,
        color = if (enabled) IhlColors.Accent else IhlColors.Line,
        modifier = Modifier.clickable(enabled = enabled, onClick = onClick).padding(horizontal = 8.dp, vertical = 6.dp)
    )
}

@Composable
private fun EmptyState(onAdd: () -> Unit) {
    Column(Modifier.fillMaxSize().padding(12.dp)) {
        Text("サイトがありません")
        Spacer(Modifier.height(8.dp))
        WireButton("+ サイトを登録", onClick = onAdd)
        Spacer(Modifier.height(8.dp))
        Text(
            "地図・交通情報・天気などのサイトをパネルに置けます。ターミナルの web <URL>、共有の「IHL で開く」でも開けます",
            color = IhlColors.TextDim, fontSize = 10.sp, lineHeight = 13.sp
        )
    }
}

/** 一覧：URL を開く・今のページを登録・登録したサイトの切り替えと削除 */
@Composable
private fun BookmarkList(library: WebLibrary, currentUrl: String, currentTitle: String, actions: WebActions, onPicked: () -> Unit) {
    var url by rememberSaveable { mutableStateOf("") }
    var name by rememberSaveable { mutableStateOf("") }
    var message by remember { mutableStateOf<String?>(null) }
    LazyColumn(Modifier.fillMaxSize().padding(horizontal = 8.dp)) {
        item {
            Spacer(Modifier.height(6.dp))
            Field(url, "URL（例 maps.google.com）", KeyboardType.Uri, onChange = { url = it }, onDone = {
                if (actions.open(url)) { url = ""; onPicked() } else message = "URL を読めませんでした"
            })
            Spacer(Modifier.height(4.dp))
            Field(name, "名前（登録するとき。空ならサイト名）", KeyboardType.Text, onChange = { name = it }, onDone = {})
            Spacer(Modifier.height(4.dp))
            Row {
                WireButton("開く", onClick = {
                    if (actions.open(url)) { url = ""; onPicked() } else message = "URL を読めませんでした"
                })
                Spacer(Modifier.padding(3.dp))
                WireButton("登録", onClick = {
                    message = actions.addBookmark(name, url) ?: "登録しました"
                    if (message == "登録しました") { url = ""; name = "" }
                })
            }
            if (currentUrl.startsWith("http")) {
                Spacer(Modifier.height(4.dp))
                WireButton("今のページを登録", onClick = {
                    message = actions.addBookmark(name.ifBlank { currentTitle }, currentUrl) ?: "登録しました"
                    name = ""
                })
            }
            message?.let { Text(it, color = IhlColors.Accent, fontSize = 11.sp, modifier = Modifier.padding(top = 4.dp)) }
            Spacer(Modifier.height(8.dp))
            Text("登録したサイト", color = IhlColors.TextDim, fontSize = 11.sp)
        }
        items(library.bookmarks, key = { it.id }) { b -> BookmarkRow(b, actions, onPicked) }
        if (library.allowedLocation.isNotEmpty()) {
            item {
                Spacer(Modifier.height(8.dp))
                Text(
                    "位置情報を許可したサイト：" + library.allowedLocation.joinToString { Uri.parse(it).host ?: it },
                    color = IhlColors.TextDim, fontSize = 10.sp, lineHeight = 13.sp
                )
                Spacer(Modifier.height(4.dp))
                WireButton("位置情報の許可を取り消す", onClick = actions.clearLocation)
            }
        }
        item { Spacer(Modifier.height(20.dp)) }
    }
}

@Composable
private fun BookmarkRow(b: WebBookmark, actions: WebActions, onPicked: () -> Unit) {
    var confirm by remember { mutableStateOf(false) }
    LaunchedEffect(confirm) { if (confirm) { delay(3000); confirm = false } }
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f).clickable { actions.open(b.url); onPicked() }.padding(vertical = 6.dp)) {
            Text(b.label, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(b.url, color = IhlColors.TextDim, fontSize = 10.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        Text(
            if (confirm) "del?" else "del",
            color = if (confirm) IhlColors.Accent else IhlColors.TextDim,
            modifier = Modifier.clickable { if (confirm) actions.removeBookmark(b.id) else confirm = true }.padding(8.dp)
        )
    }
}

@Composable
private fun Field(value: String, hint: String, type: KeyboardType, onChange: (String) -> Unit, onDone: () -> Unit) {
    Box(Modifier.fillMaxWidth().border(1.dp, IhlColors.Border, SmallCutShape).padding(horizontal = 6.dp, vertical = 5.dp)) {
        if (value.isEmpty()) Text(hint, color = IhlColors.TextDim, fontSize = 12.sp, maxLines = 1)
        BasicTextField(
            value = value,
            onValueChange = onChange,
            singleLine = true,
            textStyle = IhlTextStyle,
            cursorBrush = SolidColor(IhlColors.Accent),
            keyboardOptions = KeyboardOptions(keyboardType = type, imeAction = ImeAction.Go),
            keyboardActions = KeyboardActions(onGo = { onDone() }),
            modifier = Modifier.fillMaxWidth()
        )
    }
}

/** WebView 本体。画面全体のピンチはこの範囲では無効にして、ページの拡大縮小を優先する */
@SuppressLint("SetJavaScriptEnabled")
@Composable
private fun WebViewBox(
    onCreated: (WebView) -> Unit,
    onDisposed: () -> Unit,
    onPageStarted: (String) -> Unit,
    onPageFinished: (WebView, String) -> Unit,
    onError: (String) -> Unit,
    onTitle: (String) -> Unit,
    onLocationAsk: (String, GeolocationPermissions.Callback) -> Unit,
    openExternal: (Uri) -> Boolean
) {
    var view by remember { mutableStateOf<WebView?>(null) }
    val started by rememberUpdatedState(onPageStarted)
    val finished by rememberUpdatedState(onPageFinished)
    val failed by rememberUpdatedState(onError)
    val titled by rememberUpdatedState(onTitle)
    val askLocation by rememberUpdatedState(onLocationAsk)
    val external by rememberUpdatedState(openExternal)

    // ページの「ファイルを選ぶ」（v0.27.0〜）：選んだファイルをページに渡すまでの受け取り口
    var pendingFiles by remember { mutableStateOf<ValueCallback<Array<Uri>>?>(null) }
    val fileLauncher = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
        // 選ばずに戻ったときは null が入り、ページ側は「選ばなかった」として扱う
        pendingFiles?.onReceiveValue(WebChromeClient.FileChooserParams.parseResult(result.resultCode, result.data))
        pendingFiles = null
    }
    val chooseFiles by rememberUpdatedState { callback: ValueCallback<Array<Uri>>, params: WebChromeClient.FileChooserParams ->
        // 前の選択が残っていたら取り消してから開く（受け取り口は 1 つだけ）
        pendingFiles?.onReceiveValue(null)
        pendingFiles = callback
        try {
            fileLauncher.launch(params.createIntent())
            true
        } catch (_: ActivityNotFoundException) {
            // ファイルを選べるアプリが無い
            pendingFiles = null
            false
        }
    }

    // アプリが裏に回ったら WebView も止める
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    DisposableEffect(lifecycle) {
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_RESUME -> view?.onResume()
                Lifecycle.Event.ON_PAUSE -> view?.onPause()
                else -> Unit
            }
        }
        lifecycle.addObserver(observer)
        onDispose {
            lifecycle.removeObserver(observer)
            PinchExclusion.remove(PINCH_KEY)
            // 選択中に閉じたら、ページ側の待ちを終わらせる
            pendingFiles?.onReceiveValue(null)
            pendingFiles = null
            view?.destroy()
            view = null
            onDisposed()
        }
    }

    Box(Modifier.fillMaxSize().onGloballyPositioned { PinchExclusion.set(PINCH_KEY, it.boundsInRoot()) }) {
        AndroidView(
            modifier = Modifier.fillMaxSize(),
            factory = { ctx ->
                WebView(ctx).apply {
                    layoutParams = ViewGroup.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT)
                    settings.javaScriptEnabled = true
                    settings.domStorageEnabled = true
                    // 端末のファイルは読ませない
                    settings.allowFileAccess = false
                    settings.allowContentAccess = false
                    settings.setGeolocationEnabled(true)
                    settings.setSupportZoom(true)
                    settings.builtInZoomControls = true
                    settings.displayZoomControls = false
                    settings.useWideViewPort = true
                    settings.loadWithOverviewMode = true
                    // ダウンロードはブラウザに任せる
                    setDownloadListener { url, _, _, _, _ -> external(Uri.parse(url)) }
                    webChromeClient = object : WebChromeClient() {
                        override fun onReceivedTitle(view: WebView, title: String?) {
                            titled(title.orEmpty())
                        }

                        override fun onGeolocationPermissionsShowPrompt(origin: String, callback: GeolocationPermissions.Callback) {
                            askLocation(origin, callback)
                        }

                        // ページの <input type="file">：端末のファイル選択画面を開く（v0.27.0〜）
                        override fun onShowFileChooser(
                            webView: WebView,
                            filePathCallback: ValueCallback<Array<Uri>>,
                            fileChooserParams: FileChooserParams
                        ): Boolean = chooseFiles(filePathCallback, fileChooserParams)
                    }
                    webViewClient = object : WebViewClient() {
                        override fun shouldOverrideUrlLoading(view: WebView, request: WebResourceRequest): Boolean {
                            val scheme = request.url.scheme?.lowercase()
                            if (scheme == "http" || scheme == "https") return false
                            // intent: ／ tel: ／ mailto: ／ アプリのリンクはほかのアプリで開く（ページの中では開かない）
                            if (request.isForMainFrame) external(request.url)
                            return true
                        }

                        override fun onPageStarted(view: WebView, url: String, favicon: Bitmap?) {
                            started(url)
                        }

                        override fun onPageFinished(view: WebView, url: String) {
                            finished(view, url)
                        }

                        override fun onReceivedError(view: WebView, request: WebResourceRequest, err: WebResourceError) {
                            if (request.isForMainFrame) failed(err.description?.toString() ?: "error ${err.errorCode}")
                        }
                    }
                    view = this
                    onCreated(this)
                }
            }
        )
    }
}

private const val PINCH_KEY = "web"
