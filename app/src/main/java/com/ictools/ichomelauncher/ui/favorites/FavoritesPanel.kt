package com.ictools.ichomelauncher.ui.favorites

import android.os.SystemClock
import androidx.compose.animation.core.animateIntOffsetAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.border
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.ui.graphics.graphicsLayer
import com.ictools.ichomelauncher.data.AppShortcut
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGesturesAfterLongPress
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.widthIn
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex
import com.ictools.ichomelauncher.data.AppEntry
import com.ictools.ichomelauncher.data.CategoryData
import com.ictools.ichomelauncher.ui.theme.IhlColors
import com.ictools.ichomelauncher.ui.theme.SmallCutShape
import kotlin.math.max
import kotlin.math.roundToInt

/** お気に入りパネルから呼ぶ、長押しメニュー・バッジ用の情報と操作（v0.12.0〜） */
class FavoriteActions(
    val badges: Map<String, Int>,                              // パッケージ名 → 今出ている通知の件数
    val loadShortcuts: suspend (AppEntry) -> List<AppShortcut>, // アプリのショートカット
    val openShortcut: (AppShortcut) -> Unit,
    val remove: (AppEntry) -> Unit,                            // お気に入りから外す
    val openAppInfo: (AppEntry) -> Unit,
    // お気に入り専用のグループ（v0.14.0〜）
    val groups: Map<String, String> = emptyMap(),              // AppEntry.key → グループ名
    val setGroup: (AppEntry, String?) -> Unit = { _, _ -> },   // null はグループなし
    val renameGroup: (String, String) -> Unit = { _, _ -> },
    // ページ専用のお気に入り（v0.25.0〜）。pageNumber が null なら（1 ページだけのとき）切り替えの行を出さない
    val pageNumber: Int? = null,                               // 今のページ（1 始まり）
    val pageScope: Boolean = false,                            // true なら「このページ」を表示中
    val setPageScope: (Boolean) -> Unit = {}
)

/** 「共通」「このページ」の切り替え（選んでいる方を強調色にする） */
@Composable
private fun ScopeTab(label: String, selected: Boolean, onClick: () -> Unit) {
    Text(
        label,
        color = if (selected) IhlColors.Accent else IhlColors.TextDim,
        fontSize = 11.sp,
        modifier = Modifier.clickable(onClick = onClick).padding(horizontal = 6.dp, vertical = 3.dp)
    )
}

/** グループに入れていないアプリのタブ名 */
private const val NO_GROUP = "その他"

private val GRID_CELL_MIN_WIDTH = 76.dp
private val GRID_CELL_HEIGHT = 86.dp
private val LIST_ROW_HEIGHT = 42.dp

/**
 * お気に入りパネル：グリッド／リスト表示。タップで起動、長押ししてドラッグで並び替え。
 *
 * 並び替えのドラッグは各セルではなく一覧全体（座標が並び替えで変わらない領域）で検出する。
 * セル単位で検出すると、入れ替えでセルが動いた分だけ指の座標がずれて「飛ぶ」「元に戻る」ため。
 */
@Composable
fun FavoritesPanel(
    favorites: List<AppEntry>,
    grid: Boolean,
    onToggleGrid: () -> Unit,
    showCategoryTabs: Boolean,
    categories: CategoryData,
    loadIcon: suspend (AppEntry, Int) -> ImageBitmap?,
    onLaunch: (AppEntry) -> Unit,
    onReorder: (List<String>) -> Unit,
    actions: FavoriteActions
) {
    // ---- タブ（設定で非表示にできる） ----
    // お気に入り専用のグループが 1 つでもあればグループで、無ければアプリの種類で分ける（v0.14.0〜）
    var selectedTab by rememberSaveable { mutableStateOf<String?>(null) }  // null は「すべて」
    val groups = actions.groups
    val useGroups = remember(favorites, groups) { favorites.any { it.key in groups } }
    val tabOf: (AppEntry) -> String = remember(useGroups, groups, categories) {
        if (useGroups) { app -> groups[app.key] ?: NO_GROUP } else { app -> categories.of(app) }
    }
    val present = remember(favorites, categories, groups, useGroups) {
        if (useGroups) {
            // グループはお気に入りの並び順で最初に出てきた順。グループなしのアプリは最後に「その他」
            val named = favorites.mapNotNull { groups[it.key] }.distinct()
            if (favorites.any { it.key !in groups }) named + NO_GROUP else named
        } else {
            val inUse = favorites.map { categories.of(it) }.toSet()
            categories.all.filter { it in inUse } + inUse.filterNot { it in categories.all }
        }
    }
    val tabsEnabled = showCategoryTabs && present.size > 1
    // 切り替えの順番：すべて → 各種類（端まで行ったら反対側に戻る）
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

    val shown = remember(favorites, categories, groups, tab) {
        if (tab == null) favorites else favorites.filter { tabOf(it) == tab }
    }

    Column(Modifier.fillMaxSize().padding(start = 6.dp, top = 2.dp, end = 6.dp)) {
        // ---- 共通／このページ（v0.25.0〜。2 ページ以上のときだけ） ----
        actions.pageNumber?.let { page ->
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                ScopeTab("共通", selected = !actions.pageScope) { actions.setPageScope(false) }
                Text("|", color = IhlColors.TextDim, fontSize = 11.sp)
                ScopeTab("このページ（P$page）", selected = actions.pageScope) { actions.setPageScope(true) }
            }
        }
        // ---- ヘッダー：件数　< 種類 >　表示切り替え ----
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Text("${shown.size} apps", color = IhlColors.TextDim, fontSize = 11.sp, modifier = Modifier.weight(1f))
            if (tabsEnabled) {
                Text("<", color = IhlColors.Accent, modifier = Modifier.clickable { move(-1) }.padding(horizontal = 8.dp, vertical = 4.dp))
                Text(
                    tab ?: "すべて",
                    color = IhlColors.Accent,
                    fontSize = 12.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.widthIn(min = 56.dp, max = 140.dp)
                )
                Text(">", color = IhlColors.Accent, modifier = Modifier.clickable { move(1) }.padding(horizontal = 8.dp, vertical = 4.dp))
            }
            Box(Modifier.weight(1f), contentAlignment = Alignment.CenterEnd) {
                Text(
                    if (grid) "grid" else "list",
                    color = IhlColors.TextDim,
                    fontSize = 11.sp,
                    modifier = Modifier.clickable(onClick = onToggleGrid).padding(4.dp)
                )
            }
        }
        if (favorites.isEmpty()) {
            Text("no favorites", color = IhlColors.TextDim)
            Text(
                if (actions.pageScope) {
                    "このページ専用のお気に入りはまだありません。この表示のまま Apps パネルでアプリを長押し →「お気に入りに追加」、またはターミナルで fav add <アプリ名> で、このページに入ります"
                } else {
                    "Apps パネルでアプリを長押し、またはターミナルで fav add <アプリ名> で追加できます"
                },
                color = IhlColors.TextDim, fontSize = 11.sp, lineHeight = 15.sp
            )
            return@Column
        }
        val swipeThreshold = with(LocalDensity.current) { SWIPE_THRESHOLD.toPx() }
        BoxWithConstraints(
            Modifier
                .weight(1f)
                .fillMaxWidth()
                // 左右のスワイプで種類を切り替える（タップ・縦スクロール・長押しの並び替えとは別に検出）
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
            val columns = if (grid) max(1, (maxWidth / GRID_CELL_MIN_WIDTH).toInt()) else 1
            val cellW = maxWidth / columns
            val cellH = if (grid) GRID_CELL_HEIGHT else LIST_ROW_HEIGHT
            // 種類を切り替えたら横にスライドして入れ替える（並び替えの状態も作り直す）
            AnimatedContent(
                targetState = tab,
                transitionSpec = {
                    val d = direction
                    (slideInHorizontally(tween(220)) { w -> w * d } + fadeIn(tween(220))) togetherWith
                        (slideOutHorizontally(tween(220)) { w -> -w * d } + fadeOut(tween(220)))
                },
                label = "favorites-tab"
            ) { t ->
                val list = if (t == tab) shown else if (t == null) favorites else favorites.filter { tabOf(it) == t }
                ReorderableGrid(list, columns, cellW, cellH, grid, loadIcon, onLaunch, onReorder, actions)
            }
        }
    }
}

/** 種類を切り替えるスワイプの距離 */
private val SWIPE_THRESHOLD = 56.dp

@Composable
private fun ReorderableGrid(
    favorites: List<AppEntry>,
    columns: Int,
    cellW: Dp,
    cellH: Dp,
    grid: Boolean,
    loadIcon: suspend (AppEntry, Int) -> ImageBitmap?,
    onLaunch: (AppEntry) -> Unit,
    onReorder: (List<String>) -> Unit,
    actions: FavoriteActions
) {
    val density = LocalDensity.current
    val cellWpx = with(density) { cellW.toPx() }
    val cellHpx = with(density) { cellH.toPx() }

    // 表示中の並び（ドラッグ中はここだけを動かし、指を離したら保存する）
    var order by remember { mutableStateOf(favorites) }
    var dragKey by remember { mutableStateOf<String?>(null) }
    var dragPos by remember { mutableStateOf(Offset.Zero) }   // 指の位置（一覧全体の座標）
    var grabOffset by remember { mutableStateOf(Offset.Zero) } // 指とセル左上のずれ
    // 長押ししたまま動かさずに離したら、並び替えではなくメニューを出す（v0.12.0〜）
    var dragDistance by remember { mutableStateOf(0f) }
    var menuKey by remember { mutableStateOf<String?>(null) }
    // 押している間のセル（押したセルを少し縮めて、押したことが分かるように）
    var pressedKey by remember { mutableStateOf<String?>(null) }
    val moveSlop = with(density) { 10.dp.toPx() }

    // 保存された並びが変わったら反映（ドラッグ中は上書きしない）
    LaunchedEffect(favorites) { if (dragKey == null) order = favorites }

    fun cellTopLeft(index: Int) = Offset((index % columns) * cellWpx, (index / columns) * cellHpx)

    /** 座標にあるセルの番号（範囲外は端に寄せる） */
    fun indexAt(pos: Offset, clamp: Boolean): Int? {
        val col = (pos.x / cellWpx).toInt().coerceIn(0, columns - 1)
        val row = (pos.y / cellHpx).toInt()
        val i = row * columns + col
        return when {
            clamp -> i.coerceIn(0, order.lastIndex)
            pos.y < 0 || i !in order.indices -> null
            else -> i
        }
    }

    fun finishDrag() {
        val key = dragKey
        if (key != null) {
            if (dragDistance < moveSlop) {
                // ほとんど動かしていない：メニューを開く（並びは変わっていないので保存しない）
                menuKey = key
            } else {
                onReorder(order.map { it.key })
            }
        }
        dragKey = null
        pressedKey = null
    }

    val rows = (order.size + columns - 1) / columns
    Box(Modifier.fillMaxSize().verticalScroll(rememberScrollState())) {
        Box(
            Modifier
                .fillMaxWidth()
                .height(cellH * rows + 24.dp)
                // タップで起動
                .pointerInput(columns, cellWpx, cellHpx) {
                    // 押し始めた時刻（長押し→離した時は、メニューか並び替えなので起動しない）
                    var pressStart = 0L
                    detectTapGestures(
                        onPress = { pos ->
                            pressStart = SystemClock.uptimeMillis()
                            pressedKey = indexAt(pos, clamp = false)?.let { order[it].key }
                            tryAwaitRelease()
                            if (dragKey == null) pressedKey = null
                        },
                        onTap = { pos ->
                            if (SystemClock.uptimeMillis() - pressStart < viewConfiguration.longPressTimeoutMillis) {
                                indexAt(pos, clamp = false)?.let { onLaunch(order[it]) }
                            }
                        }
                    )
                }
                // 長押し → ドラッグで並び替え
                .pointerInput(columns, cellWpx, cellHpx) {
                    detectDragGesturesAfterLongPress(
                        onDragStart = { pos ->
                            val i = indexAt(pos, clamp = false) ?: return@detectDragGesturesAfterLongPress
                            dragKey = order[i].key
                            dragDistance = 0f
                            dragPos = pos
                            grabOffset = pos - cellTopLeft(i)
                        },
                        onDragEnd = { finishDrag() },
                        onDragCancel = { finishDrag() }
                    ) { change, amount ->
                        val key = dragKey ?: return@detectDragGesturesAfterLongPress
                        change.consume()
                        dragPos += amount
                        dragDistance += amount.getDistance()
                        // 少し動かすまでは並べ替えない（メニューを出したいときに位置がずれないように）
                        if (dragDistance < moveSlop) return@detectDragGesturesAfterLongPress
                        // 指の下のセルへ移動（指の位置は一覧全体の座標なので並び替えでずれない）
                        val from = order.indexOfFirst { it.key == key }
                        val to = indexAt(dragPos, clamp = true) ?: return@detectDragGesturesAfterLongPress
                        if (from >= 0 && to != from) {
                            order = order.toMutableList().apply { add(to, removeAt(from)) }
                        }
                    }
                }
        ) {
            order.forEachIndexed { index, app ->
                key(app.key) {
                    val dragging = app.key == dragKey
                    val target = cellTopLeft(index)
                    // 他のセルは新しい位置へなめらかに移動、ドラッグ中のセルは指に追従
                    val animated by animateIntOffsetAsState(
                        IntOffset(target.x.roundToInt(), target.y.roundToInt()),
                        label = "favorite-cell"
                    )
                    // 押している間・つかんでいる間は少し縮める／つかんだら少し大きく
                    val scale by animateFloatAsState(
                        when {
                            dragging && dragDistance >= moveSlop -> 1.08f
                            app.key == pressedKey -> 0.9f
                            else -> 1f
                        },
                        animationSpec = tween(110),
                        label = "favorite-press"
                    )
                    val offset = if (dragging) {
                        val p = dragPos - grabOffset
                        IntOffset(p.x.roundToInt(), p.y.roundToInt())
                    } else {
                        animated
                    }
                    Box(
                        Modifier
                            .offset { offset }
                            .size(cellW, cellH)
                            .zIndex(if (dragging) 1f else 0f)
                            .graphicsLayer { scaleX = scale; scaleY = scale }
                            .padding(2.dp)
                            .background(if (dragging) IhlColors.Line else Color.Transparent, SmallCutShape)
                    ) {
                        val badge = actions.badges[app.component.packageName] ?: 0
                        if (grid) GridCell(app, cellW, badge, loadIcon) else ListCell(app, badge, loadIcon)
                        // 長押しメニュー（ショートカット・お気に入りから外す・アプリ情報）
                        FavoriteMenu(app, expanded = menuKey == app.key, onDismiss = { menuKey = null }, actions = actions)
                    }
                }
            }
            Text(
                "長押しでメニュー・そのままドラッグで並び替え",
                color = IhlColors.TextDim,
                fontSize = 10.sp,
                modifier = Modifier.offset { IntOffset(0, (rows * cellHpx).roundToInt() + 4) }
            )
        }
    }
}

@Composable
private fun GridCell(app: AppEntry, cellW: Dp, badge: Int, loadIcon: suspend (AppEntry, Int) -> ImageBitmap?) {
    // セルが広いときはアイコンも大きく（42〜56dp）
    val iconSize = (cellW * 0.55f).coerceIn(42.dp, 56.dp)
    Column(
        Modifier.fillMaxSize().padding(top = 6.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Top
    ) {
        BadgedIcon(app, iconSize, badge, loadIcon)
        Spacer(Modifier.height(4.dp))
        Text(
            app.label,
            fontSize = 10.sp,
            lineHeight = 12.sp,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
            textAlign = TextAlign.Center
        )
    }
}

@Composable
private fun ListCell(app: AppEntry, badge: Int, loadIcon: suspend (AppEntry, Int) -> ImageBitmap?) {
    Row(Modifier.fillMaxSize().padding(horizontal = 4.dp), verticalAlignment = Alignment.CenterVertically) {
        BadgedIcon(app, 30.dp, badge, loadIcon)
        Spacer(Modifier.width(10.dp))
        Text(app.label, Modifier.weight(1f), maxLines = 1, overflow = TextOverflow.Ellipsis)
        // リスト表示では件数を文字でも出す
        if (badge > 0) Text("$badge ", color = IhlColors.Accent, fontSize = 11.sp)
        Text("≡", color = IhlColors.TextDim)
    }
}

/** アイコンの右上に、今出ている通知の件数のバッジを付ける（0 件なら付けない） */
@Composable
private fun BadgedIcon(app: AppEntry, size: Dp, badge: Int, loadIcon: suspend (AppEntry, Int) -> ImageBitmap?) {
    Box(Modifier.size(size)) {
        AppIcon(app, size, loadIcon)
        if (badge > 0) {
            val wire = IhlColors.BorderFocused
            Box(
                Modifier
                    .align(Alignment.TopEnd)
                    .offset(x = 5.dp, y = (-4).dp)
                    .widthIn(min = 16.dp)
                    .height(16.dp)
                    .background(Color(0xFF101010), SmallCutShape)
                    .border(1.dp, wire, SmallCutShape)
                    .padding(horizontal = 3.dp),
                contentAlignment = Alignment.Center
            ) {
                Text(if (badge > 99) "99+" else badge.toString(), color = IhlColors.Accent, fontSize = 9.sp, lineHeight = 10.sp)
            }
        }
    }
}

/** 長押しメニュー：アプリのショートカット（あれば）・お気に入りから外す・アプリ情報 */
@Composable
private fun FavoriteMenu(app: AppEntry, expanded: Boolean, onDismiss: () -> Unit, actions: FavoriteActions) {
    // メニューを開いたときだけショートカットを読む
    val shortcuts by produceState<List<AppShortcut>?>(null, expanded, app.key) {
        value = if (expanded) actions.loadShortcuts(app) else null
    }
    // グループを選ぶダイアログ（v0.14.0〜）
    var showGroupDialog by remember { mutableStateOf(false) }
    if (showGroupDialog) {
        FavoriteGroupDialog(
            app = app,
            current = actions.groups[app.key],
            groups = actions.groups.values.distinct(),
            onSelect = { actions.setGroup(app, it); showGroupDialog = false },
            onRename = { old, new -> actions.renameGroup(old, new); showGroupDialog = false },
            onDismiss = { showGroupDialog = false }
        )
    }
    DropdownMenu(expanded = expanded, onDismissRequest = onDismiss) {
        Text(app.label, color = IhlColors.TextDim, fontSize = 11.sp, modifier = Modifier.padding(horizontal = 12.dp, vertical = 4.dp))
        shortcuts.orEmpty().forEach { sc ->
            DropdownMenuItem(
                text = { Text(sc.label, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                onClick = {
                    onDismiss()
                    actions.openShortcut(sc)
                }
            )
        }
        if (!shortcuts.isNullOrEmpty()) HorizontalDivider(color = IhlColors.Line)
        DropdownMenuItem(
            text = { Text(actions.groups[app.key]?.let { "グループ：$it" } ?: "グループに入れる…") },
            onClick = {
                onDismiss()
                showGroupDialog = true
            }
        )
        DropdownMenuItem(
            text = { Text("お気に入りから外す") },
            onClick = {
                onDismiss()
                actions.remove(app)
            }
        )
        DropdownMenuItem(
            text = { Text("アプリ情報") },
            onClick = {
                onDismiss()
                actions.openAppInfo(app)
            }
        )
    }
}

@Composable
private fun AppIcon(app: AppEntry, size: Dp, loadIcon: suspend (AppEntry, Int) -> ImageBitmap?) {
    val sizePx = with(LocalDensity.current) { size.roundToPx() }
    val icon by produceState<ImageBitmap?>(null, app.key, sizePx) { value = loadIcon(app, sizePx) }
    Box(Modifier.size(size)) {
        val bitmap = icon
        if (bitmap != null) Image(bitmap, contentDescription = null, modifier = Modifier.fillMaxSize())
        else Box(Modifier.fillMaxSize().background(IhlColors.Line, SmallCutShape))
    }
}
