package com.ictools.ichomelauncher.ui.widgets

import android.app.Activity
import android.appwidget.AppWidgetManager
import android.content.Intent
import android.os.Bundle
import android.util.SizeF
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import com.ictools.ichomelauncher.LauncherViewModel
import com.ictools.ichomelauncher.data.PlacedWidget
import com.ictools.ichomelauncher.data.WidgetChoice
import com.ictools.ichomelauncher.ui.common.WireButton
import com.ictools.ichomelauncher.ui.theme.IhlColors
import com.ictools.ichomelauncher.ui.theme.IhlTextStyle
import com.ictools.ichomelauncher.ui.theme.SmallCutShape
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/** 設定画面を OS に開いてもらうときの番号（結果は使わない） */
private const val REQUEST_CONFIGURE = 0x1C8

/**
 * Widgets パネル（v0.20.0〜）：置いたウィジェットの一覧（開く・消す）と、追加できるウィジェットの一覧。
 * 追加の流れ：許可（必要なときだけ OS の確認画面）→ 設定（設定画面があるウィジェットだけ）→ パネルとして置く
 */
@Composable
fun WidgetsPanel(vm: LauncherViewModel, placed: List<PlacedWidget>) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var message by remember { mutableStateOf<String?>(null) }
    var filter by remember { mutableStateOf("") }
    var adding by remember { mutableStateOf(false) }
    var confirmDelete by remember { mutableStateOf<Int?>(null) }
    // 一覧は「追加」を開いたときに読む（アプリの入れ替えに追いつくように）
    var choices by remember { mutableStateOf<List<WidgetChoice>>(emptyList()) }

    // 設定画面（ウィジェットごとの設定）
    val configureLauncher = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) {
        vm.onWidgetConfigureResult(it.resultCode == Activity.RESULT_OK)
    }

    fun handle(step: LauncherViewModel.WidgetStep) {
        when (step) {
            LauncherViewModel.WidgetStep.Added -> { message = "追加しました"; adding = false }
            is LauncherViewModel.WidgetStep.Failed -> if (step.message.isNotEmpty()) message = step.message
            is LauncherViewModel.WidgetStep.NeedBind -> Unit   // 下の bindLauncher で処理する
            is LauncherViewModel.WidgetStep.NeedConfigure -> {
                val info = vm.widgetRepository.info(step.appWidgetId)
                val intent = Intent(AppWidgetManager.ACTION_APPWIDGET_CONFIGURE).apply {
                    component = info?.configure
                    putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, step.appWidgetId)
                }
                val launched = runCatching { configureLauncher.launch(intent) }.isSuccess
                if (launched) {
                    adding = false
                } else {
                    // 外から開けない設定画面は、OS に頼んで開く（結果は受け取れないので、そのまま置く）
                    val activity = context as? Activity
                    val ok = activity != null && runCatching {
                        vm.widgetRepository.host.startAppWidgetConfigureActivityForResult(activity, step.appWidgetId, 0, REQUEST_CONFIGURE, null)
                    }.isSuccess
                    vm.finishAddWidget()
                    adding = false
                    message = if (ok) "追加しました（設定画面を開きました）" else "設定画面を開けませんでした（ウィジェットは置きました）"
                }
            }
        }
    }

    // 許可の確認画面
    val bindLauncher = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) {
        handle(vm.onWidgetBindResult(it.resultCode == Activity.RESULT_OK))
    }

    fun add(choice: WidgetChoice) {
        when (val step = vm.beginAddWidget(choice)) {
            is LauncherViewModel.WidgetStep.NeedBind -> {
                if (runCatching { bindLauncher.launch(step.intent) }.isFailure) {
                    handle(vm.onWidgetBindResult(false))
                    message = "許可の画面を開けませんでした"
                }
            }
            else -> handle(step)
        }
    }

    // メッセージは少しで消す
    LaunchedEffect(message) {
        if (message != null) { delay(4000); message = null }
    }

    Column(Modifier.fillMaxSize().padding(start = 8.dp, top = 4.dp, end = 8.dp, bottom = 8.dp)) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Text("${placed.size} widgets", color = IhlColors.TextDim, fontSize = 11.sp, modifier = Modifier.weight(1f))
            WireButton(if (adding) "一覧に戻る" else "＋ 追加", onClick = {
                adding = !adding
                filter = ""
                if (adding) scope.launch { choices = vm.widgetChoices() }
            })
        }
        message?.let { Text(it, color = IhlColors.Accent, fontSize = 11.sp, modifier = Modifier.padding(top = 2.dp)) }
        Spacer(Modifier.height(4.dp))
        if (adding) {
            // ---- 追加できるウィジェット ----
            Box(Modifier.fillMaxWidth().border(1.dp, IhlColors.Border, SmallCutShape).padding(horizontal = 6.dp, vertical = 5.dp)) {
                if (filter.isEmpty()) Text("絞り込み（アプリ名・ウィジェット名）", color = IhlColors.TextDim, fontSize = 12.sp, maxLines = 1)
                BasicTextField(
                    value = filter,
                    onValueChange = { filter = it },
                    singleLine = true,
                    textStyle = IhlTextStyle,
                    cursorBrush = SolidColor(IhlColors.Accent),
                    modifier = Modifier.fillMaxWidth()
                )
            }
            Spacer(Modifier.height(4.dp))
            val shown = if (filter.isBlank()) choices else choices.filter { it.label.contains(filter.trim(), ignoreCase = true) }
            if (shown.isEmpty()) {
                Text(if (choices.isEmpty()) "読み込み中…（無ければ、ウィジェットを持つアプリが入っていません）" else "見つかりません", color = IhlColors.TextDim, fontSize = 11.sp)
            }
            LazyColumn(Modifier.fillMaxWidth().weight(1f)) {
                items(shown, key = { it.info.provider.flattenToString() + "/" + it.info.profile.hashCode() }) { c ->
                    val size = "${c.info.minWidth}×${c.info.minHeight}px"
                    Row(
                        Modifier.fillMaxWidth().clickable { add(c) }.padding(vertical = 5.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(c.label, maxLines = 1, overflow = TextOverflow.Ellipsis, fontSize = 13.sp, modifier = Modifier.weight(1f))
                        Text(size, color = IhlColors.TextDim, fontSize = 10.sp)
                    }
                }
            }
        } else {
            // ---- 置いたウィジェット ----
            if (placed.isEmpty()) {
                Text("「＋ 追加」から、ほかのアプリのウィジェット（時計・天気・カレンダーなど）をパネルとして置けます", color = IhlColors.TextDim, fontSize = 11.sp, lineHeight = 15.sp)
            }
            LazyColumn(Modifier.fillMaxWidth().weight(1f)) {
                items(placed, key = { it.appWidgetId }) { w ->
                    Row(Modifier.fillMaxWidth().padding(vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            w.label, maxLines = 1, overflow = TextOverflow.Ellipsis, fontSize = 13.sp,
                            modifier = Modifier.weight(1f).clickable { vm.openWidget(w.appWidgetId) }
                        )
                        val confirming = confirmDelete == w.appWidgetId
                        Text(
                            if (confirming) "もう一度で削除" else "del",
                            color = if (confirming) IhlColors.Accent else IhlColors.TextDim, fontSize = 11.sp,
                            modifier = Modifier.clickable {
                                if (confirming) {
                                    vm.deleteWidget(w.appWidgetId)
                                    confirmDelete = null
                                } else {
                                    confirmDelete = w.appWidgetId
                                }
                            }.padding(horizontal = 6.dp, vertical = 2.dp)
                        )
                    }
                }
            }
            Text("名前をタップでパネルを開く。パネルの × は閉じるだけ（消すには del を 2 回）", color = IhlColors.TextDim, fontSize = 10.sp)
        }
    }
}

/**
 * ウィジェット 1 個のパネル（v0.20.0〜）：OS のウィジェット表示をそのまま埋め込む。
 * パネルの大きさが変わったら、ウィジェットにも大きさを伝える（中身の並べ方はウィジェット側が決める）。
 */
@Composable
fun WidgetPanel(vm: LauncherViewModel, appWidgetId: Int, onDelete: () -> Unit) {
    val info = remember(appWidgetId) { vm.widgetRepository.info(appWidgetId) }
    if (info == null) {
        // 提供元のアプリが消された等
        Column(Modifier.fillMaxSize().padding(8.dp), verticalArrangement = androidx.compose.foundation.layout.Arrangement.spacedBy(6.dp)) {
            Text("このウィジェットは使えなくなりました（アプリが消された可能性があります）", color = IhlColors.TextDim, fontSize = 11.sp)
            WireButton("削除", onClick = onDelete)
        }
        return
    }
    BoxWithConstraints(Modifier.fillMaxSize().padding(4.dp)) {
        val w = maxWidth.value
        val h = maxHeight.value
        key(appWidgetId) {
            AndroidView(
                factory = { ctx ->
                    vm.widgetRepository.host.createView(ctx, appWidgetId, info).apply {
                        setPadding(0, 0, 0, 0)
                    }
                },
                update = { view ->
                    runCatching { view.updateAppWidgetSize(Bundle(), listOf(SizeF(w, h))) }
                },
                modifier = Modifier.fillMaxSize()
            )
        }
    }
}
