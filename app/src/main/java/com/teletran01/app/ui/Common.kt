package com.teletran01.app.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.DeviceFontFamilyName
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

val Line = Color(0xFF8C8C8C)
val LabelColor = Color(0xFF9A9A9A)
val ValueColor = Color(0xFFEDEDED)
val Selected = Color(0xFF262626)
val Accent = Color(0xFFFF3B30)

private val Light = FontFamily(Font(DeviceFontFamilyName("sans-serif-light"), FontWeight.Normal))
val TitleStyle = TextStyle(fontFamily = Light, fontSize = 24.sp, color = LabelColor)
val HeadingStyle = TextStyle(fontFamily = Light, fontSize = 19.sp, color = LabelColor)
val BodyStyle = TextStyle(fontFamily = Light, fontSize = 16.sp, color = LabelColor)

/** A bordered box like those in the mockup. */
@Composable
fun Panel(modifier: Modifier = Modifier, content: @Composable ColumnScope.() -> Unit) {
    Column(
        modifier.fillMaxWidth().border(2.dp, Line).padding(horizontal = 10.dp, vertical = 8.dp),
        content = content,
    )
}

/** "Label: value", with the value brighter. */
@Composable
fun Field(label: String, value: String, style: TextStyle, modifier: Modifier = Modifier) {
    Text(
        buildAnnotatedString {
            append("$label: ")
            withStyle(SpanStyle(color = ValueColor)) { append(value) }
        },
        modifier, style = style, maxLines = 1, overflow = TextOverflow.Ellipsis,
    )
}

@Composable
fun BoxButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    color: Color = ValueColor,
) {
    val tint = if (enabled) color else Color(0xFF555555)
    Box(
        modifier
            .heightIn(min = 48.dp)
            .background(if (enabled) Selected else Color.Black)
            .border(2.dp, if (enabled) Line else tint)
            .clickable(enabled = enabled, role = Role.Button, onClick = onClick)
            .padding(horizontal = 12.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(text, style = HeadingStyle.copy(color = tint), maxLines = 1)
    }
}

fun formatDuration(ms: Long): String {
    val s = ms / 1000
    return "%d:%02d:%02d".format(s / 3600, s / 60 % 60, s % 60)
}
