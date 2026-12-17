package cn.qinzhikeji.fireflyfrp.ui

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.Settings
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.BlurredEdgeTreatment
import androidx.compose.ui.draw.blur
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import cn.qinzhikeji.fireflyfrp.ui.theme.LocalExtraColors

const val LOCAL_NETWORK_PERMISSION = "android.permission.ACCESS_LOCAL_NETWORK"

/** 打开系统的电池优化列表；厂商未提供时退回应用详情页。 */
fun openBatteryOptimizationSettings(context: Context) {
    val intents = listOf(
        Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS),
        Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:${context.packageName}")),
    )
    for (intent in intents) {
        try {
            context.startActivity(intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
            return
        } catch (_: Exception) {
        }
    }
}

/** 当前主题是否为深色（以主题实际背景亮度判断，兼容手动切换主题）。 */
@Composable
fun isDarkTheme(): Boolean = MaterialTheme.colorScheme.background.luminance() < 0.5f

@Composable
fun AppCard(
    modifier: Modifier = Modifier,
    padding: Dp = 16.dp,
    content: @Composable ColumnScope.() -> Unit,
) {
    val shape = RoundedCornerShape(16.dp)
    val dark = isDarkTheme()
    // 阴影取背景色同色相降明度，不使用纯黑；直往下投、模糊大于偏移、不向外扩散。
    val shadowColor = if (dark) Color(0xFF040506) else Color(0xFF3A3F47)
    val nearAlpha = if (dark) 0.18f else 0.12f
    val farAlpha = if (dark) 0.10f else 0.07f
    Box(modifier = modifier) {
        // 远层：柔和
        Box(
            Modifier
                .matchParentSize()
                .offset(y = 5.dp)
                .blur(14.dp, BlurredEdgeTreatment.Unbounded)
                .background(shadowColor.copy(alpha = farAlpha), shape)
        )
        // 近层：清晰
        Box(
            Modifier
                .matchParentSize()
                .offset(y = 2.dp)
                .blur(5.dp, BlurredEdgeTreatment.Unbounded)
                .background(shadowColor.copy(alpha = nearAlpha), shape)
        )
        Surface(
            modifier = Modifier.fillMaxWidth(),
            shape = shape,
            color = MaterialTheme.colorScheme.surface,
            border = BorderStroke(0.5.dp, LocalExtraColors.current.border),
        ) {
            Column(modifier = Modifier.padding(padding), content = content)
        }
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
