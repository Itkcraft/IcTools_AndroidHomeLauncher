package com.ictools.ichomelauncher.ui.settings

import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.ictools.ichomelauncher.data.LayoutPreset
import com.ictools.ichomelauncher.data.CarMode
import android.Manifest
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import com.ictools.ichomelauncher.data.PresetRepository
import com.ictools.ichomelauncher.ui.common.WireButton
import com.ictools.ichomelauncher.ui.theme.IhlColors
import com.ictools.ichomelauncher.ui.theme.IhlTextStyle
import com.ictools.ichomelauncher.ui.theme.SmallCutShape
import kotlinx.coroutines.delay

/** 画面プリセットの操作（v0.18.0〜）。戻り値は表示するメッセージ */
class PresetActions(
    val save: (String) -> String = { "" },
    val apply: (String) -> String = { "" },
    val delete: (String) -> String = { "" },
    val rename: (String, String) -> String = { _, _ -> "" },
    // 車で自動プリセット（v0.20.0〜）
    val setCarMode: (CarMode) -> Unit = {},
    val pairedDevices: () -> List<Pair<String, String>>? = { null }   // 権限が無いときは null
)

/**
 * 設定 → パネル の「画面プリセット」：今の配置に名前を付けて保存し、一覧から呼び出す。
 * 各行：名前（タップで呼び出し）・縦／横・開いているパネルの数・上書き（2 回押し）・名前変更・削除（2 回押し）
 */
@Composable
fun PresetSection(presets: List<LayoutPreset>, actions: PresetActions) {
    var name by rememberSaveable { mutableStateOf("") }
    var message by remember { mutableStateOf<String?>(null) }
    // 名前を変えている行（null なら無し）と、入力中の新しい名前
    var renaming by remember { mutableStateOf<String?>(null) }
    var newName by remember { mutableStateOf("") }

    fun save() {
        val text = name.ifBlank { "preset ${presets.size + 1}" }
        message = actions.save(text)
        name = ""
    }

    Text("[ 画面プリセット ]", color = IhlColors.Accent)
    Spacer(Modifier.height(4.dp))
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        NameField(name, hint = "名前（空なら preset ${presets.size + 1}）", modifier = Modifier.weight(1f), onChange = { name = it }, onDone = { save() })
        Spacer(Modifier.width(6.dp))
        WireButton("今の配置を保存", onClick = { save() })
    }
    Text(
        "パネルの位置・大きさ・開閉・固定を保存します（同じ名前は上書き、${PresetRepository.MAX_PRESETS} 個まで）。名前をタップで呼び出し。保存したときと画面の大きさが違うときは比率で合わせます。ターミナルの preset、ジェスチャーの next preset でも呼び出せます",
        color = IhlColors.TextDim, fontSize = 10.sp, lineHeight = 13.sp
    )
    message?.let { Text(it, color = IhlColors.Accent, fontSize = 11.sp, modifier = Modifier.padding(top = 2.dp)) }
    Spacer(Modifier.height(4.dp))

    if (presets.isEmpty()) {
        Text("まだありません", color = IhlColors.TextDim, fontSize = 11.sp)
        return
    }
    Column(Modifier.fillMaxWidth()) {
        presets.forEach { p ->
            key(p.name) {
                if (renaming == p.name) {
                    Row(Modifier.fillMaxWidth().padding(vertical = 2.dp), verticalAlignment = Alignment.CenterVertically) {
                        NameField(newName, hint = p.name, modifier = Modifier.weight(1f), onChange = { newName = it }, onDone = {
                            message = actions.rename(p.name, newName)
                            renaming = null
                        })
                        SmallButton("ok") {
                            message = actions.rename(p.name, newName)
                            renaming = null
                        }
                        SmallButton("×") { renaming = null }
                    }
                } else {
                    PresetRow(
                        preset = p,
                        onApply = { message = actions.apply(p.name) },
                        onOverwrite = { message = actions.save(p.name) },
                        onRename = { renaming = p.name; newName = p.name },
                        onDelete = { message = actions.delete(p.name) }
                    )
                }
            }
        }
    }
}

@Composable
private fun PresetRow(
    preset: LayoutPreset,
    onApply: () -> Unit,
    onOverwrite: () -> Unit,
    onRename: () -> Unit,
    onDelete: () -> Unit
) {
    // 上書き・削除はうっかり押しを防ぐため 2 回押し（3 秒で戻る）
    var confirmOverwrite by remember { mutableStateOf(false) }
    var confirmDelete by remember { mutableStateOf(false) }
    LaunchedEffect(confirmOverwrite) { if (confirmOverwrite) { delay(3000); confirmOverwrite = false } }
    LaunchedEffect(confirmDelete) { if (confirmDelete) { delay(3000); confirmDelete = false } }
    val openCount = preset.panels.count { it.isOpen }
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f).clickable(onClick = onApply).padding(vertical = 6.dp)) {
            Text("▶ " + preset.name, maxLines = 1, overflow = TextOverflow.Ellipsis, color = IhlColors.Text)
            Text(
                (if (preset.landscape) "横" else "縦") +
                    (if (preset.pages.size > 1) "・${preset.pages.size} ページ" else "") +
                    "・パネル $openCount 枚",
                color = IhlColors.TextDim, fontSize = 10.sp
            )
        }
        SmallButton(if (confirmOverwrite) "上書き?" else "上書き", highlight = confirmOverwrite) {
            if (confirmOverwrite) { onOverwrite(); confirmOverwrite = false } else confirmOverwrite = true
        }
        SmallButton("名前", onClick = onRename)
        SmallButton(if (confirmDelete) "del?" else "del", highlight = confirmDelete) {
            if (confirmDelete) onDelete() else confirmDelete = true
        }
    }
}

@Composable
private fun SmallButton(label: String, highlight: Boolean = false, onClick: () -> Unit) {
    Text(
        label,
        color = if (highlight) IhlColors.Accent else IhlColors.TextDim,
        fontSize = 12.sp,
        modifier = Modifier.clickable(onClick = onClick).padding(horizontal = 6.dp, vertical = 6.dp)
    )
}

/** 1 行の名前入力欄 */
@Composable
private fun NameField(value: String, hint: String, modifier: Modifier, onChange: (String) -> Unit, onDone: () -> Unit) {
    Box(modifier.border(1.dp, IhlColors.Border, SmallCutShape).padding(horizontal = 6.dp, vertical = 5.dp)) {
        if (value.isEmpty()) Text(hint, color = IhlColors.TextDim, fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
        BasicTextField(
            value = value,
            onValueChange = { onChange(it.take(PresetRepository.MAX_NAME)) },
            singleLine = true,
            textStyle = IhlTextStyle,
            cursorBrush = SolidColor(IhlColors.Accent),
            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
            keyboardActions = KeyboardActions(onDone = { onDone() }),
            modifier = Modifier.fillMaxWidth()
        )
    }
}

/**
 * 設定 → パネル の「車で自動プリセット」（v0.20.0〜）：
 * 選んだ Bluetooth 機器（車）につながったらプリセットを呼び出し、切れたら元の配置に戻す。
 */
@Composable
fun CarModeSection(mode: CarMode, presets: List<LayoutPreset>, actions: PresetActions) {
    // ペアリング済み機器（null = 権限が無い）。許可したあとに読み直す
    var devices by remember { mutableStateOf(actions.pairedDevices()) }
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) {
        devices = actions.pairedDevices()
    }

    Text("[ 車で自動プリセット ]", color = IhlColors.Accent)
    Spacer(Modifier.height(4.dp))
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Text("使う", Modifier.weight(1f))
        ToggleButton(mode.enabled) { actions.setCarMode(mode.copy(enabled = it)) }
    }
    Spacer(Modifier.height(4.dp))
    // ---- 車（Bluetooth 機器） ----
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Text("車の Bluetooth", Modifier.weight(1f))
        val list = devices
        if (list == null) {
            WireButton("Bluetoothの許可", onClick = { launcher.launch(Manifest.permission.BLUETOOTH_CONNECT) })
        } else {
            val current = if (mode.deviceAddress.isEmpty()) "未選択" else mode.deviceName.ifEmpty { mode.deviceAddress }
            OptionDropdown(current, list.map { it.first to it }, dim = mode.deviceAddress.isEmpty()) { (name, address) ->
                actions.setCarMode(mode.copy(deviceName = name, deviceAddress = address))
            }
        }
    }
    if (devices?.isEmpty() == true) {
        Text("ペアリング済みの機器がありません（先に端末の設定で車とペアリングしてください）", color = IhlColors.TextDim, fontSize = 10.sp)
    }
    Spacer(Modifier.height(4.dp))
    // ---- 呼び出すプリセット ----
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Text("呼び出すプリセット", Modifier.weight(1f))
        if (presets.isEmpty()) {
            Text("プリセットがありません", color = IhlColors.TextDim, fontSize = 11.sp)
        } else {
            OptionDropdown(mode.preset.ifEmpty { "未選択" }, presets.map { it.name to it.name }, dim = mode.preset.isEmpty()) {
                actions.setCarMode(mode.copy(preset = it))
            }
        }
    }
    Spacer(Modifier.height(4.dp))
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Text("切れたら元の配置に戻す", Modifier.weight(1f))
        ToggleButton(mode.restore) { actions.setCarMode(mode.copy(restore = it)) }
    }
    Spacer(Modifier.height(4.dp))
    // v0.27.0〜：横に固定し、切れたら元の向きに戻す（プリセットは横画面の配置に入る）
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Text("つながったら横に固定（切れたら元の向きに戻す）", Modifier.weight(1f))
        ToggleButton(mode.rotateLandscape) { actions.setCarMode(mode.copy(rotateLandscape = it)) }
    }
    Text(
        "車とつながった瞬間にプリセットを呼び出します。IcHomeLauncher が動く前からつながっていた場合は反応しません（一度切ってつなぎ直すと動きます）",
        color = IhlColors.TextDim, fontSize = 10.sp, lineHeight = 13.sp
    )
}
