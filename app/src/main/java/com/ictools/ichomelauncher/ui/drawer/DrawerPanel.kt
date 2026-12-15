package com.ictools.ichomelauncher.ui.drawer

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Image
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.layout.widthIn
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items as gridItems
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.clickable
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.ictools.ichomelauncher.data.AppEntry
import com.ictools.ichomelauncher.data.AppShortcut
import com.ictools.ichomelauncher.data.PinnedShortcut
import androidx.compose.runtime.LaunchedEffect
import com.ictools.ichomelauncher.data.CategoryData
import com.ictools.ichomelauncher.ui.theme.IhlColors
import com.ictools.ichomelauncher.ui.theme.IhlTextStyle
import com.ictools.ichomelauncher.ui.theme.SmallCutShape

private val ICON_SIZE = 32.dp

/** ドロワーパネルから呼ぶ操作 */
class DrawerActions(
    val launch: (AppEntry) -> Unit,
    val setCategory: (AppEntry, String?) -> Unit,
    val toggleFavorite: (AppEntry) -> Unit,
    val uninstall: (AppEntry) -> Unit,
    val openAppInfo: (AppEntry) -> Unit,
    // v0.18.0〜 アプリを隠す（true）／戻す（false）
    val setHidden: (AppEntry, Boolean) -> Unit = { _, _ -> },
    // v0.25.0〜 お気に入りの追加先の名前（「このページ」など）。null なら付けない
    val favoriteTarget: String? = null,
    // v0.27.0〜 長押しメニューに出すアプリのショートカット（メニューを開いたときに読む）
    val loadShortcuts: suspend (AppEntry) -> List<AppShortcut> = { emptyList() },
    val openShortcut: (AppShortcut) -> Unit = {},
    // v0.27.0〜 「ホーム画面に追加」で置いたショートカット：開く・外す・アイコン
    val openPinned: (PinnedShortcut) -> Unit = {},
    val removePinned: (PinnedShortcut) -> Unit = {},
    val loadPinnedIcon: suspend (PinnedShortcut, Int) -> ImageBitmap? = { _, _ -> null }
)

/**
 * ドロワーパネルの中身：検索欄とアプリ一覧（タップで起動、長押しでメニュー）。
 * 検索していないときは、新しくインストールされたアプリを先頭の「NEW」欄に出す。
 * v0.14.1〜：検索はひらがな／カタカナ・全角／半角・大文字／小文字を区別しない。
 * キーボードの検索ボタンで先頭のアプリを起動。× で検索を消す。横に広いパネルでは複数列。
 */
@Composable
fun DrawerPanel(
    apps: List<AppEntry>,
    newApps: List<AppEntry>,
    favoriteKeys: Set<String>,
    categories: CategoryData,
    loadIcon: suspend (AppEntry, Int) -> ImageBitmap?,
    actions: DrawerActions,
    // true なら Hidden パネル（隠したアプリの一覧。v0.18.0〜）として使う：NEW 欄なし、長押しで「隠すのをやめる」
    hiddenMode: Boolean = false,
    // 種類（ジャンル）のタブを出すか（v0.19.0〜。設定で切り替え）
    showCategoryTabs: Boolean = false,
    // 「ホーム画面に追加」で置いたショートカット（v0.27.0〜。「すべて」の先頭に出す）
    pinned: List<PinnedShortcut> = emptyList()
) {
    var query by rememberSaveable { mutableStateOf("") }
    val searching = query.isNotBlank()

    // ---- 種類のタブ（v0.19.0〜）：すべて → 使われている種類（種類の一覧の順） ----
    var selectedTab by rememberSaveable { mutableStateOf<String?>(null) }  // null は「すべて」
    val present = remember(apps, categories) {
        val inUse = apps.map { categories.of(it) }.toSet()
        categories.all.filter { it in inUse } + inUse.filterNot { it in categories.all }
    }
    // 検索中はタブを使わず、全部のアプリから探す
    val tabsEnabled = showCategoryTabs && !hiddenMode && !searching && present.size > 1
    val tabs: List<String?> = remember(present) { listOf<String?>(null) + present }
    val tab = selectedTab?.takeIf { tabsEnabled && it in present }
    // 直前の切り替えの向き（アニメーションの向き用。+1 は次へ、-1 は前へ）
    var direction by remember { mutableIntStateOf(1) }

    fun move(step: Int) {
        if (!tabsEnabled) return
        // スワイプの検出は長く動き続けるため、その時点の選択を状態から読み直す
        val current = selectedTab?.takeIf { it in present }
        val i = tabs.indexOf(current).coerceAtLeast(0)
        direction = step
        selectedTab = tabs[(i + step + tabs.size) % tabs.size]
    }

    val filtered = remember(apps, query, tab, categories) {
        val q = normalizeForSearch(query.trim())
        when {
            q.isNotEmpty() -> apps.filter { normalizeForSearch(it.label).contains(q) }
            tab != null -> apps.filter { categories.of(it) == tab }
            else -> apps
        }
    }

    Column(Modifier.fillMaxSize().padding(8.dp)) {
        // ---- 検索欄 ----
        Box(
            Modifier
                .fillMaxWidth()
                .border(1.dp, IhlColors.Border, SmallCutShape)
                .padding(horizontal = 8.dp, vertical = 6.dp)
        ) {
            if (query.isEmpty()) Text("search...", color = IhlColors.TextDim)
            Row(verticalAlignment = Alignment.CenterVertically) {
                BasicTextField(
                    value = query,
                    onValueChange = { query = it },
                    singleLine = true,
                    textStyle = IhlTextStyle,
                    cursorBrush = SolidColor(IhlColors.Accent),
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                    // 検索ボタンで、絞り込んだ先頭のアプリを起動する
                    keyboardActions = KeyboardActions(onSearch = {
                        if (query.isNotBlank()) filtered.firstOrNull()?.let(actions.launch)
                    }),
                    modifier = Modifier.weight(1f)
                )
                // 検索を消すボタン
                if (query.isNotEmpty()) {
                    Text(
                        "×",
                        color = IhlColors.TextDim,
                        modifier = Modifier.clickable { query = "" }.padding(start = 8.dp)
                    )
                }
            }
        }
        Spacer(Modifier.height(6.dp))
        // ---- 件数　< 種類 > ----
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Text(
                if (hiddenMode) "${filtered.size} hidden apps（長押しで戻す）" else "${filtered.size} apps",
                color = IhlColors.TextDim,
                modifier = Modifier.weight(1f)
            )
            if (tabsEnabled) {
                Text("<", color = IhlColors.Accent, modifier = Modifier.clickable { move(-1) }.padding(horizontal = 8.dp, vertical = 2.dp))
                Text(
                    tab ?: "すべて",
                    color = IhlColors.Accent,
                    fontSize = 12.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.widthIn(min = 56.dp, max = 140.dp)
                )
                Text(">", color = IhlColors.Accent, modifier = Modifier.clickable { move(1) }.padding(horizontal = 8.dp, vertical = 2.dp))
            }
        }
        Spacer(Modifier.height(4.dp))

        // ---- アプリ一覧 ----
        val newKeys = remember(newApps) { newApps.map { it.key }.toSet() }
        val swipeThreshold = with(LocalDensity.current) { SWIPE_THRESHOLD.toPx() }
        BoxWithConstraints(
            Modifier
                .weight(1f)
                .fillMaxWidth()
                // 左右のスワイプで種類を切り替える（タップ・縦スクロール・長押しとは別に検出）
                .pointerInput(tabsEnabled, tabs) {
                    if (!tabsEnabled) return@pointerInput
                    var total = 0f
                    detectHorizontalDragGestures(
                        onDragStart = { total = 0f },
                        onDragEnd = {
                            when {
                                total <= -swipeThreshold -> move(1)
                                total >= swipeThreshold -> move(-1)
                            }
                        }
                    ) { change, amount ->
                        change.consume()
                        total += amount
                    }
                }
        ) {
          // 1 列あたり 200dp 以上とれるなら列を増やす（最大 4 列）
          val columns = (maxWidth / 200.dp).toInt().coerceIn(1, 4)
          // 種類を切り替えたら横にスライドして入れ替える
          AnimatedContent(
            targetState = tab,
            transitionSpec = {
                val d = direction
                (slideInHorizontally(tween(220)) { w -> w * d } + fadeIn(tween(220))) togetherWith
                    (slideOutHorizontally(tween(220)) { w -> -w * d } + fadeOut(tween(220)))
            },
            label = "drawer-tab"
          ) { t ->
            // 抜けていく側の一覧は、その種類で絞り直す
            val list = if (t == tab) filtered else if (t == null) apps else apps.filter { categories.of(it) == t }
            // 新しいアプリは「すべて」のときだけ（検索中・Hidden パネルでは出さない）
            val showNew = !hiddenMode && !searching && t == null && newApps.isNotEmpty()
            // 置いたショートカットも「すべて」のときだけ（v0.27.0〜）
            val showPinned = !hiddenMode && !searching && t == null && pinned.isNotEmpty()
            if (columns == 1) {
                LazyColumn(Modifier.fillMaxSize()) {
                    if (showPinned) {
                        item(key = "header-pinned") { SectionLabel("SHORTCUTS (${pinned.size})　長押しで外す") }
                        items(pinned, key = { "pin-${it.ref.pkg}/${it.ref.id}#${it.ref.user}" }) { PinnedRow(it, actions) }
                    }
                    // 新しいアプリ（検索中は出さない）
                    if (showNew) {
                        item(key = "header-new") { SectionLabel("NEW (${newApps.size})") }
                        items(newApps, key = { "new-" + it.key }) { app ->
                            AppRow(app, loadIcon, isFavorite = app.key in favoriteKeys, isNew = true, categories = categories, actions = actions)
                        }
                    }
                    if (showNew || showPinned) item(key = "header-all") { SectionLabel("ALL") }
                    items(list, key = { it.key }) { app ->
                        AppRow(app, loadIcon, isFavorite = app.key in favoriteKeys, isNew = app.key in newKeys, categories = categories, actions = actions, isHidden = hiddenMode)
                    }
                }
            } else {
                LazyVerticalGrid(GridCells.Fixed(columns), Modifier.fillMaxSize()) {
                    if (showPinned) {
                        item(key = "header-pinned", span = { GridItemSpan(maxLineSpan) }) { SectionLabel("SHORTCUTS (${pinned.size})　長押しで外す") }
                        gridItems(pinned, key = { "pin-${it.ref.pkg}/${it.ref.id}#${it.ref.user}" }) { PinnedRow(it, actions) }
                    }
                    if (showNew) {
                        item(key = "header-new", span = { GridItemSpan(maxLineSpan) }) { SectionLabel("NEW (${newApps.size})") }
                        gridItems(newApps, key = { "new-" + it.key }) { app ->
                            AppRow(app, loadIcon, isFavorite = app.key in favoriteKeys, isNew = true, categories = categories, actions = actions)
                        }
                    }
                    if (showNew || showPinned) item(key = "header-all", span = { GridItemSpan(maxLineSpan) }) { SectionLabel("ALL") }
                    gridItems(list, key = { it.key }) { app ->
                        AppRow(app, loadIcon, isFavorite = app.key in favoriteKeys, isNew = app.key in newKeys, categories = categories, actions = actions, isHidden = hiddenMode)
                    }
                }
            }
          }
        }
    }
}

/** 種類を切り替えるスワイプの距離 */
private val SWIPE_THRESHOLD = 56.dp

@Composable
private fun SectionLabel(text: String) {
    Text(text, color = IhlColors.Accent, fontSize = 11.sp, modifier = Modifier.padding(top = 6.dp, bottom = 2.dp))
}

/** 置いたショートカット 1 行分（v0.27.0〜）：タップで開く、長押しで外すか聞く */
@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun PinnedRow(shortcut: PinnedShortcut, actions: DrawerActions) {
    val sizePx = with(LocalDensity.current) { ICON_SIZE.roundToPx() }
    val icon by produceState<ImageBitmap?>(null, shortcut.ref, shortcut.info) { value = actions.loadPinnedIcon(shortcut, sizePx) }
    var menu by remember { mutableStateOf(false) }
    // アプリが消された・無効にされたものは薄く出す
    val usable = shortcut.info?.isEnabled == true
    Row(
        Modifier
            .fillMaxWidth()
            .combinedClickable(onClick = { actions.openPinned(shortcut) }, onLongClick = { menu = true })
            .padding(vertical = 5.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(Modifier.size(ICON_SIZE)) {
            val bitmap = icon
            if (bitmap != null) {
                Image(bitmap, contentDescription = null, modifier = Modifier.fillMaxSize())
            } else {
                Box(Modifier.fillMaxSize().background(IhlColors.Line, SmallCutShape))
            }
        }
        Spacer(Modifier.width(10.dp))
        Text(
            shortcut.label,
            Modifier.weight(1f),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            color = if (usable) IhlColors.Text else IhlColors.TextDim
        )
        Text("↗", color = IhlColors.TextDim, fontSize = 11.sp)
        Box {
            DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
                DropdownMenuItem(
                    text = { Text("ホームから外す") },
                    onClick = {
                        menu = false
                        actions.removePinned(shortcut)
                    }
                )
            }
        }
    }
}

/** アプリ1行分：アイコン＋アプリ名。長押しでメニュー（お気に入り・アプリ情報・アンインストール） */
@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun AppRow(
    app: AppEntry,
    loadIcon: suspend (AppEntry, Int) -> ImageBitmap?,
    isFavorite: Boolean,
    isNew: Boolean,
    categories: CategoryData,
    actions: DrawerActions,
    isHidden: Boolean = false
) {
    val sizePx = with(LocalDensity.current) { ICON_SIZE.roundToPx() }
    val icon by produceState<ImageBitmap?>(null, app.key) { value = loadIcon(app, sizePx) }
    var menu by remember { mutableStateOf(false) }
    var categoryDialog by remember { mutableStateOf(false) }
    // アプリのショートカット（メニューを開いたときに 1 回だけ読む。v0.27.0〜）
    var shortcuts by remember(app.key) { mutableStateOf<List<AppShortcut>?>(null) }
    LaunchedEffect(menu) {
        if (menu && shortcuts == null && !isHidden) shortcuts = actions.loadShortcuts(app)
    }
    if (categoryDialog) {
        CategoryDialog(
            app = app,
            current = categories.of(app),
            isOverridden = app.key in categories.overrides,
            categories = categories.all,
            onSelect = { c ->
                actions.setCategory(app, c)
                categoryDialog = false
            },
            onDismiss = { categoryDialog = false }
        )
    }

    Row(
        Modifier
            .fillMaxWidth()
            .combinedClickable(onClick = { actions.launch(app) }, onLongClick = { menu = true })
            .padding(vertical = 5.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(Modifier.size(ICON_SIZE)) {
            val bitmap = icon
            if (bitmap != null) {
                Image(bitmap, contentDescription = null, modifier = Modifier.fillMaxSize())
            } else {
                Box(Modifier.fillMaxSize().background(IhlColors.Line, SmallCutShape))
            }
        }
        Spacer(Modifier.width(10.dp))
        Text(app.label, Modifier.weight(1f), maxLines = 1, overflow = TextOverflow.Ellipsis, color = IhlColors.Text)
        if (isNew) Text("NEW ", color = IhlColors.Accent, fontSize = 10.sp)
        if (isFavorite) Text("★", color = IhlColors.TextDim)
        Box {
            DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
                // アプリのショートカット（「新しいメッセージ」など。v0.27.0〜）
                shortcuts.orEmpty().forEach { sc ->
                    DropdownMenuItem(
                        text = { Text("↗ ${sc.label}", color = IhlColors.Accent) },
                        onClick = {
                            menu = false
                            actions.openShortcut(sc)
                        }
                    )
                }
                // 隠す／戻す（v0.18.0〜）。隠したアプリは Apps・お気に入り・ターミナル・ヒストリーに出なくなる
                DropdownMenuItem(
                    text = { Text(if (isHidden) "隠すのをやめる" else "隠す") },
                    onClick = {
                        menu = false
                        actions.setHidden(app, !isHidden)
                    }
                )
                if (!isHidden) DropdownMenuItem(
                    text = {
                        val base = if (isFavorite) "お気に入りから外す" else "お気に入りに追加"
                        Text(actions.favoriteTarget?.let { "$base（$it）" } ?: base)
                    },
                    onClick = {
                        menu = false
                        actions.toggleFavorite(app)
                    }
                )
                DropdownMenuItem(
                    text = { Text("種類を変更（${categories.of(app)}）") },
                    onClick = {
                        menu = false
                        categoryDialog = true
                    }
                )
                DropdownMenuItem(
                    text = { Text("アプリ情報") },
                    onClick = {
                        menu = false
                        actions.openAppInfo(app)
                    }
                )
                // システムアプリはアンインストールできない（アプリ情報から無効化する）
                if (!app.isSystem) {
                    DropdownMenuItem(
                        text = { Text("アンインストール") },
                        onClick = {
                            menu = false
                            actions.uninstall(app)
                        }
                    )
                }
            }
        }
    }
}

/**
 * 検索用に文字をそろえる（v0.14.1〜）：全角／半角（NFKC）・大文字／小文字・カタカナ→ひらがな。
 * 例：「ｸﾛｰﾑ」「クローム」「くろーむ」が同じになる
 */
internal fun normalizeForSearch(text: String): String {
    val n = java.text.Normalizer.normalize(text, java.text.Normalizer.Form.NFKC).lowercase()
    val sb = StringBuilder(n.length)
    for (c in n) {
        // カタカナ（ァ〜ヶ）はひらがなに
        sb.append(if (c in '\u30A1'..'\u30F6') (c - 0x60) else c)
    }
    return sb.toString()
}
