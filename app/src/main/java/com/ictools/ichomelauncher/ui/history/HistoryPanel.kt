package com.ictools.ichomelauncher.ui.history

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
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
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.ictools.ichomelauncher.data.AppEntry
import com.ictools.ichomelauncher.data.CommandRecord
import com.ictools.ichomelauncher.data.LaunchEvent
import com.ictools.ichomelauncher.data.LaunchRecord
import com.ictools.ichomelauncher.data.NotificationRecord
import com.ictools.ichomelauncher.ui.common.SlideTabContent
import com.ictools.ichomelauncher.ui.common.stepFrom
import com.ictools.ichomelauncher.ui.common.swipeToSwitch
import com.ictools.ichomelauncher.ui.media.NotificationAccessPrompt
import com.ictools.ichomelauncher.ui.theme.IhlColors
import com.ictools.ichomelauncher.ui.theme.SmallCutShape
import kotlinx.coroutines.delay
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

/** ヒストリーパネルのタブ */
private enum class HistoryTab(val label: String) { APPS("Apps"), COMMANDS("Cmds"), NOTIFICATIONS("Notif") }

/** ヒストリーパネルで表示するデータ */
class HistoryData(
    val launches: List<LaunchRecord>,
    val apps: List<AppEntry>,
    val commands: List<String>,
    val notifications: List<NotificationRecord>,
    val hasNotificationAccess: Boolean,
    /** アプリを起動した記録（1回ごと・新しい順。v0.16.0〜） */
    val launchLog: List<LaunchEvent> = emptyList(),
    /** 時刻つきのコマンド記録（新しい順。v0.16.0〜） */
    val commandLog: List<CommandRecord> = emptyList()
)

/** ヒストリーパネルから呼ぶ操作 */
class HistoryActions(
    val launchApp: (AppEntry) -> Unit,
    val loadIcon: suspend (AppEntry, Int) -> ImageBitmap?,
    val runCommand: (String) -> Unit,
    val openNotification: (NotificationRecord) -> Unit,
    val clearLaunches: () -> Unit,
    val clearCommands: () -> Unit,
    val clearNotifications: () -> Unit,
    val requestNotificationAccess: () -> Unit,
    val openAppInfo: () -> Unit
)

/** ヒストリーパネルの中身：アプリ起動／コマンド／通知の履歴をタブで切り替え */
@Composable
fun HistoryPanel(data: HistoryData, actions: HistoryActions) {
    var tab by rememberSaveable { mutableStateOf(HistoryTab.APPS) }

    Column(Modifier.fillMaxSize().padding(start = 8.dp, top = 4.dp, end = 8.dp)) {
        // ---- タブ行と消去ボタン ----
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            HistoryTab.entries.forEach { t ->
                val selected = t == tab
                Text(
                    if (selected) "[${t.label}]" else " ${t.label} ",
                    color = if (selected) IhlColors.Accent else IhlColors.TextDim,
                    modifier = Modifier.clickable { tab = t }.padding(horizontal = 2.dp, vertical = 4.dp)
                )
            }
            Spacer(Modifier.weight(1f))
            ClearButton {
                when (tab) {
                    HistoryTab.APPS -> actions.clearLaunches()
                    HistoryTab.COMMANDS -> actions.clearCommands()
                    HistoryTab.NOTIFICATIONS -> actions.clearNotifications()
                }
            }
        }
        Box(Modifier.fillMaxWidth().height(1.dp).background(IhlColors.Line))

        // 左右のスワイプでもタブを切り替える（v0.16.0〜）
        SlideTabContent(
            target = tab,
            order = HistoryTab.entries,
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .swipeToSwitch { step -> tab = HistoryTab.entries.stepFrom(tab, step) }
        ) { t ->
            Box(Modifier.fillMaxSize()) {
                when (t) {
                    HistoryTab.APPS -> AppsTab(data, actions)
                    HistoryTab.COMMANDS -> CommandsTab(data.commands, data.commandLog, actions.runCommand)
                    HistoryTab.NOTIFICATIONS ->
                        if (data.hasNotificationAccess) NotificationsTab(data.notifications, actions.openNotification)
                        else NotificationAccessPrompt(actions.requestNotificationAccess, actions.openAppInfo)
                }
            }
        }
    }
}

/** 消去ボタン（2回押しで確定） */
@Composable
private fun ClearButton(onClear: () -> Unit) {
    var confirm by remember { mutableStateOf(false) }
    androidx.compose.runtime.LaunchedEffect(confirm) {
        if (confirm) {
            delay(3000)
            confirm = false
        }
    }
    Text(
        if (confirm) "clear?" else "clear",
        color = if (confirm) IhlColors.Accent else IhlColors.TextDim,
        modifier = Modifier
            .clickable {
                if (confirm) {
                    onClear()
                    confirm = false
                } else {
                    confirm = true
                }
            }
            .padding(horizontal = 4.dp, vertical = 4.dp)
    )
}

@Composable
private fun EmptyText(text: String) {
    Text(text, color = IhlColors.TextDim, modifier = Modifier.padding(top = 8.dp))
}

// ---- 日付の区切り（v0.16.0〜） ----

/** 日を表すキー（年×1000＋年内の日）。大きいほど新しい */
private fun dayKey(time: Long): Int {
    val c = Calendar.getInstance().apply { timeInMillis = time }
    return c.get(Calendar.YEAR) * 1000 + c.get(Calendar.DAY_OF_YEAR)
}

/** 日付の見出し：今日／昨日／12/9 (水)（年が違えば 2025/12/9 (火)） */
private fun dayLabel(time: Long, now: Long): String {
    val key = dayKey(time)
    if (key == dayKey(now)) return "今日"
    val yesterday = Calendar.getInstance().apply { timeInMillis = now; add(Calendar.DAY_OF_YEAR, -1) }
    if (key == dayKey(yesterday.timeInMillis)) return "昨日"
    val sameYear = key / 1000 == dayKey(now) / 1000
    val pattern = if (sameYear) "M/d (E)" else "yyyy/M/d (E)"
    return SimpleDateFormat(pattern, Locale.getDefault()).format(Date(time))
}

/** 時刻だけ（HH:mm） */
private fun clockTime(time: Long): String = SimpleDateFormat("HH:mm", Locale.getDefault()).format(Date(time))

/** 1日分のまとまり */
private class DaySection<T>(val key: Int, val label: String, val items: List<T>)

/** 日付の見出し */
@Composable
private fun DayHeader(label: String) {
    Row(Modifier.fillMaxWidth().padding(top = 8.dp, bottom = 2.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(label, color = IhlColors.Accent, fontSize = 12.sp)
        Spacer(Modifier.width(6.dp))
        Box(Modifier.weight(1f).height(1.dp).background(IhlColors.Line))
    }
}

/** 回数（2回以上のときだけ） */
@Composable
private fun CountText(count: Int, unit: String) {
    if (count > 1) {
        Text("$count$unit", color = IhlColors.Accent, fontSize = 11.sp, modifier = Modifier.padding(end = 6.dp))
    }
}

// ---- Apps ----

/** その日にそのアプリを起動した回数と最後の時刻 */
private class AppDayEntry(val appKey: String, val label: String, val lastTime: Long, val count: Int)

/** 起動の記録を日ごと・アプリごとにまとめる（記録が無い古い起動は最新の1件だけを1回として出す） */
private fun groupLaunches(
    launches: List<LaunchRecord>,
    log: List<LaunchEvent>,
    labelOf: (String) -> String?,
    now: Long
): List<DaySection<AppDayEntry>> {
    // (日, アプリ) → (回数, 最後の時刻)
    val counts = LinkedHashMap<Pair<Int, String>, Pair<Int, Long>>()
    log.forEach { e ->
        val k = dayKey(e.time) to e.appKey
        val prev = counts[k]
        counts[k] = if (prev == null) 1 to e.time else (prev.first + 1) to maxOf(prev.second, e.time)
    }
    // v0.15.0 までの起動（回数の記録が無い）
    launches.forEach { r ->
        val k = dayKey(r.time) to r.appKey
        if (k !in counts) counts[k] = 1 to r.time
    }
    val fallbackLabels = launches.associate { it.appKey to it.label }
    return counts.entries
        .map { (k, v) -> AppDayEntry(k.second, labelOf(k.second) ?: fallbackLabels[k.second] ?: k.second, v.second, v.first) }
        .groupBy { dayKey(it.lastTime) }
        .toSortedMap(Comparator.reverseOrder())
        .map { (key, items) ->
            val sorted = items.sortedByDescending { it.lastTime }
            DaySection(key, dayLabel(sorted.first().lastTime, now), sorted)
        }
}

@Composable
private fun AppsTab(data: HistoryData, actions: HistoryActions) {
    if (data.launches.isEmpty() && data.launchLog.isEmpty()) {
        EmptyText("no launches yet")
        return
    }
    val byKey = remember(data.apps) { data.apps.associateBy { it.key } }
    val sections = remember(data.launches, data.launchLog, byKey) {
        groupLaunches(data.launches, data.launchLog, { byKey[it]?.label }, System.currentTimeMillis())
    }
    LazyColumn(Modifier.fillMaxSize()) {
        sections.forEach { section ->
            item(key = "h-${section.key}") { DayHeader(section.label) }
            items(section.items, key = { "a-${section.key}-${it.appKey}" }) { entry ->
                val app = byKey[entry.appKey]
                Row(
                    Modifier
                        .fillMaxWidth()
                        .clickable(enabled = app != null) { app?.let(actions.launchApp) }
                        .padding(vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    AppIcon(app, actions.loadIcon)
                    Spacer(Modifier.width(8.dp))
                    Text(
                        entry.label,
                        color = if (app != null) IhlColors.Text else IhlColors.TextDim,
                        modifier = Modifier.weight(1f),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    CountText(entry.count, "回")
                    Text(clockTime(entry.lastTime), color = IhlColors.TextDim, fontSize = 11.sp)
                }
            }
        }
        item { Spacer(Modifier.height(20.dp)) }
    }
}

@Composable
private fun AppIcon(app: AppEntry?, loadIcon: suspend (AppEntry, Int) -> ImageBitmap?) {
    val sizePx = with(LocalDensity.current) { 24.dp.roundToPx() }
    val icon by produceState<ImageBitmap?>(null, app?.key) { value = app?.let { loadIcon(it, sizePx) } }
    Box(Modifier.size(24.dp)) {
        val bitmap = icon
        if (bitmap != null) Image(bitmap, contentDescription = null, modifier = Modifier.fillMaxSize())
        else Box(Modifier.fillMaxSize().background(IhlColors.Line, SmallCutShape))
    }
}

// ---- Cmds ----

/** その日にそのコマンドを実行した回数と最後の時刻 */
private class CommandDayEntry(val text: String, val lastTime: Long, val count: Int)

@Composable
private fun CommandsTab(commands: List<String>, log: List<CommandRecord>, onRun: (String) -> Unit) {
    if (commands.isEmpty() && log.isEmpty()) {
        EmptyText("no commands yet")
        return
    }
    val sections = remember(log) {
        val now = System.currentTimeMillis()
        log.groupBy { dayKey(it.time) }
            .toSortedMap(Comparator.reverseOrder())
            .map { (key, records) ->
                // 同じコマンドは1行にまとめて回数を出す（新しい順）
                val entries = records.groupBy { it.text }
                    .map { (text, rs) -> CommandDayEntry(text, rs.maxOf { it.time }, rs.size) }
                    .sortedByDescending { it.lastTime }
                DaySection(key, dayLabel(entries.first().lastTime, now), entries)
            }
    }
    // 時刻の記録が無い v0.15.0 までのコマンド（時刻つきの記録に無いものだけ）
    val older = remember(commands, log) {
        val logged = log.map { it.text }.toSet()
        commands.asReversed().distinct().filterNot { it in logged }
    }
    LazyColumn(Modifier.fillMaxSize()) {
        sections.forEach { section ->
            item(key = "h-${section.key}") { DayHeader(section.label) }
            items(section.items, key = { "c-${section.key}-${it.text}" }) { entry ->
                CommandRow(entry.text, entry.count, clockTime(entry.lastTime), onRun)
            }
        }
        if (older.isNotEmpty()) {
            item(key = "h-older") { DayHeader("以前") }
            items(older, key = { "o-$it" }) { text -> CommandRow(text, 1, null, onRun) }
        }
        item { Spacer(Modifier.height(20.dp)) }
    }
}

/** コマンド1行（タップで再実行） */
@Composable
private fun CommandRow(text: String, count: Int, time: String?, onRun: (String) -> Unit) {
    Row(
        Modifier.fillMaxWidth().clickable { onRun(text) }.padding(vertical = 5.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            "ihl: $text",
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f)
        )
        CountText(count, "回")
        if (time != null) Text(time, color = IhlColors.TextDim, fontSize = 11.sp)
    }
}

// ---- Notif ----

/** その日の、1つのアプリの通知のまとまり（新しい順） */
private class NotificationGroup(val id: String, val appLabel: String, val records: List<NotificationRecord>)

@Composable
private fun NotificationsTab(records: List<NotificationRecord>, onOpen: (NotificationRecord) -> Unit) {
    if (records.isEmpty()) {
        EmptyText("no notifications yet")
        return
    }
    val sections = remember(records) {
        val now = System.currentTimeMillis()
        records.groupBy { dayKey(it.time) }
            .toSortedMap(Comparator.reverseOrder())
            .map { (key, rs) ->
                // アプリごとに1行へまとめる（最新の通知が新しい順）
                val groups = rs.groupBy { it.packageName }
                    .map { (pkg, list) ->
                        val sorted = list.sortedByDescending { it.time }
                        NotificationGroup("$key-$pkg", sorted.first().appLabel, sorted)
                    }
                    .sortedByDescending { it.records.first().time }
                DaySection(key, dayLabel(groups.first().records.first().time, now), groups)
            }
    }
    // 開いている（中身を広げた）まとまり
    var expanded by rememberSaveable { mutableStateOf(listOf<String>()) }
    LazyColumn(Modifier.fillMaxSize()) {
        sections.forEach { section ->
            item(key = "h-${section.key}") { DayHeader(section.label) }
            section.items.forEach { group ->
                val open = group.id in expanded
                val latest = group.records.first()
                item(key = "g-${group.id}") {
                    // 1件だけならタップで開く。2件以上ならタップで広げる／たたむ
                    Column(
                        Modifier
                            .fillMaxWidth()
                            .clickable {
                                if (group.records.size == 1) onOpen(latest)
                                else expanded = if (open) expanded - group.id else expanded + group.id
                            }
                            .padding(vertical = 5.dp)
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            val mark = if (group.records.size > 1) (if (open) "▾ " else "▸ ") else ""
                            Text(
                                mark + group.appLabel,
                                color = IhlColors.TextDim,
                                fontSize = 11.sp,
                                modifier = Modifier.weight(1f),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            CountText(group.records.size, "件")
                            Text(clockTime(latest.time), color = IhlColors.TextDim, fontSize = 11.sp)
                        }
                        // たたんでいる間は最新の1件だけ見せる
                        if (!open) NotificationText(latest)
                    }
                }
                if (open) {
                    items(group.records, key = { "n-${it.id}" }) { r ->
                        Column(
                            Modifier
                                .fillMaxWidth()
                                .clickable { onOpen(r) }
                                .padding(start = 12.dp, top = 3.dp, bottom = 3.dp)
                        ) {
                            Text(clockTime(r.time), color = IhlColors.TextDim, fontSize = 10.sp)
                            NotificationText(r)
                        }
                    }
                }
            }
        }
        item { Spacer(Modifier.height(20.dp)) }
    }
}

/** 通知のタイトルと本文 */
@Composable
private fun NotificationText(r: NotificationRecord) {
    if (r.title.isNotEmpty()) Text(r.title, color = IhlColors.Accent, maxLines = 1, overflow = TextOverflow.Ellipsis)
    if (r.text.isNotEmpty()) Text(r.text, maxLines = 2, overflow = TextOverflow.Ellipsis)
}
