package com.ictools.ichomelauncher.ui.favorites

import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.ictools.ichomelauncher.data.AppEntry
import com.ictools.ichomelauncher.ui.common.WireButton
import com.ictools.ichomelauncher.ui.theme.IhlColors
import com.ictools.ichomelauncher.ui.theme.IhlTextStyle
import com.ictools.ichomelauncher.ui.theme.SmallCutShape

/**
 * お気に入り専用のグループを選ぶダイアログ（v0.14.0〜）。
 * グループなし／今あるグループ／新しいグループを作る。今のグループの名前も変えられる。
 * グループはアプリが 1 つも入っていなければ自然に消える。
 */
@Composable
fun FavoriteGroupDialog(
    app: AppEntry,
    current: String?,
    groups: List<String>,
    onSelect: (String?) -> Unit,          // null はグループなし
    onRename: (String, String) -> Unit,   // 今のグループの名前を変える（同じグループの全アプリ）
    onDismiss: () -> Unit
) {
    var newName by remember { mutableStateOf("") }
    var rename by remember { mutableStateOf(current.orEmpty()) }
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = IhlColors.PanelBackground.copy(alpha = 0.95f),
        title = { Text("グループ：${app.label}", color = IhlColors.Accent, fontSize = 14.sp) },
        text = {
            Column(Modifier.heightIn(max = 420.dp).verticalScroll(rememberScrollState())) {
                Option("グループなし", selected = current == null, onClick = { onSelect(null) })
                groups.forEach { g -> Option(g, selected = g == current, onClick = { onSelect(g) }) }
                // 新しいグループ
                NameField(
                    value = newName,
                    hint = "新しいグループ",
                    onChange = { newName = it },
                    button = "追加",
                    onSubmit = { if (newName.isNotBlank()) onSelect(newName.trim()) }
                )
                // 今のグループの名前を変える
                if (current != null) {
                    Text("「$current」の名前を変える", color = IhlColors.TextDim, fontSize = 11.sp, modifier = Modifier.padding(top = 12.dp))
                    NameField(
                        value = rename,
                        hint = current,
                        onChange = { rename = it },
                        button = "変更",
                        onSubmit = { if (rename.isNotBlank()) onRename(current, rename.trim()) }
                    )
                }
                Text(
                    "グループがあるときは、お気に入りのタブがアプリの種類ではなくグループになります",
                    color = IhlColors.TextDim, fontSize = 10.sp, lineHeight = 13.sp, modifier = Modifier.padding(top = 10.dp)
                )
            }
        },
        confirmButton = {
            Text("閉じる", color = IhlColors.TextDim, modifier = Modifier.clickable(onClick = onDismiss).padding(8.dp))
        }
    )
}

@Composable
private fun NameField(value: String, hint: String, onChange: (String) -> Unit, button: String, onSubmit: () -> Unit) {
    Row(Modifier.fillMaxWidth().padding(top = 6.dp), verticalAlignment = Alignment.CenterVertically) {
        Box(
            Modifier
                .weight(1f)
                .border(1.dp, IhlColors.Border, SmallCutShape)
                .padding(horizontal = 8.dp, vertical = 6.dp)
        ) {
            if (value.isEmpty()) Text(hint, color = IhlColors.TextDim)
            BasicTextField(
                value = value,
                onValueChange = { onChange(it.take(20)) },
                singleLine = true,
                textStyle = IhlTextStyle,
                cursorBrush = SolidColor(IhlColors.Accent),
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                keyboardActions = KeyboardActions(onDone = { onSubmit() }),
                modifier = Modifier.fillMaxWidth()
            )
        }
        Spacer(Modifier.width(6.dp))
        WireButton(button, enabled = value.isNotBlank(), onClick = onSubmit)
    }
}

@Composable
private fun Option(label: String, selected: Boolean, onClick: () -> Unit) {
    Text(
        (if (selected) "(●) " else "( ) ") + label,
        color = if (selected) IhlColors.Accent else IhlColors.Text,
        modifier = Modifier.fillMaxWidth().clickable(onClick = onClick).padding(vertical = 7.dp)
    )
}
