package cn.qinzhikeji.fireflyfrp.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import cn.qinzhikeji.fireflyfrp.ui.theme.LocalExtraColors

const val LOCAL_NETWORK_PERMISSION = "android.permission.ACCESS_LOCAL_NETWORK"

@Composable
fun AppCard(
    modifier: Modifier = Modifier,
    padding: Dp = 16.dp,
    content: @Composable ColumnScope.() -> Unit,
) {
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(0.5.dp, LocalExtraColors.current.border),
    ) {
        Column(modifier = Modifier.padding(padding), content = content)
    }
}

@Composable
fun statusColor(kind: String): Color {
    val extra = LocalExtraColors.current
    return when (kind) {
        "online" -> extra.success
        "starting", "stopping" -> MaterialTheme.colorScheme.primary
        "error", "exhausted" -> extra.danger
        "other" -> extra.otherStatus
        else -> extra.secondaryText
    }
}

@Composable
fun StatusText(kind: String, label: String, modifier: Modifier = Modifier) {
    Text(
        text = label,
        modifier = modifier,
        color = statusColor(kind),
        style = MaterialTheme.typography.bodySmall,
        fontWeight = if (kind == "online") FontWeight.Medium else FontWeight.Normal,
    )
}

@Composable
fun FieldLabel(text: String, modifier: Modifier = Modifier) {
    Text(
        text = text,
        modifier = modifier.padding(top = 4.dp),
        style = MaterialTheme.typography.bodySmall,
        color = LocalExtraColors.current.secondaryText,
    )
}

@Composable
fun SectionLabel(text: String, modifier: Modifier = Modifier) {
    Text(
        text = text,
        modifier = modifier.padding(bottom = 4.dp),
        style = MaterialTheme.typography.bodySmall,
        color = LocalExtraColors.current.secondaryText,
    )
}

/** 等宽数字，避免实时数值变化时横向抖动。 */
fun TextStyle.tabular(): TextStyle = merge(TextStyle(fontFeatureSettings = "tnum"))

@Composable
fun ErrorText(message: String, modifier: Modifier = Modifier) {
    Text(
        text = message,
        modifier = modifier.fillMaxWidth(),
        color = LocalExtraColors.current.danger,
        style = MaterialTheme.typography.bodySmall,
    )
}
