package com.ictools.ichomelauncher.ui.page

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.ictools.ichomelauncher.ui.theme.IhlColors

/**
 * ページの点（v0.25.0〜）。画面の下の真ん中に、ページの数だけ点を並べ、今のページを強調色で塗る。
 * 点をタップするとそのページへ切り替える（点 1 つあたり 24dp 四方を押せる）
 */
@Composable
fun PageIndicator(current: Int, count: Int, onSelect: (Int) -> Unit, modifier: Modifier = Modifier) {
    Row(
        modifier
            .background(IhlColors.panelBase.copy(alpha = 0.55f), RoundedCornerShape(12.dp))
            .padding(horizontal = 4.dp),
        horizontalArrangement = Arrangement.Center,
        verticalAlignment = Alignment.CenterVertically
    ) {
        for (i in 0 until count) {
            val selected = i == current
            Box(
                Modifier
                    .size(24.dp)
                    .semantics { contentDescription = "ページ ${i + 1}" }
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null
                    ) { onSelect(i) },
                contentAlignment = Alignment.Center
            ) {
                Box(
                    Modifier
                        .size(if (selected) 9.dp else 7.dp)
                        .then(
                            if (selected) Modifier.background(IhlColors.Accent, CircleShape)
                            else Modifier.border(1.dp, IhlColors.TextDim, CircleShape)
                        )
                )
            }
        }
    }
}
