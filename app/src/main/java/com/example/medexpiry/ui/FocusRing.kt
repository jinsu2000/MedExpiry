package com.example.medexpiry.ui

import androidx.compose.foundation.border
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.unit.dp

/**
 * WCAG 2.4.7（Focus Visible，AA）：用键盘、遥控器或开关设备移动焦点时，
 * 必须在控件外面看得见地标出"现在选中的是哪一个"。
 *
 * 为什么不能只靠 Material 默认状态层：默认只是把背景叠一层很淡的色，
 * 深色主题 + 投影仪上几乎看不出来。这里改成 2dp 实线描边，颜色用主题主色
 * （浅色主题约 6.9:1、深色主题约 9:1，均高于 1.4.11 要求的 3:1）。
 */
fun Modifier.focusRing(shape: Shape = RoundedCornerShape(12.dp)): Modifier = composed {
    var focused by remember { mutableStateOf(false) }
    val color = MaterialTheme.colorScheme.primary
    this
        .onFocusChanged { focused = it.isFocused }
        .then(if (focused) Modifier.border(2.dp, color, shape) else Modifier)
}
