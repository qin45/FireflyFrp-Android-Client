package cn.qinzhikeji.fireflyfrp.ui

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.List
import androidx.compose.material.icons.filled.Person
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.BlurredEdgeTreatment
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import cn.qinzhikeji.fireflyfrp.ui.theme.LocalExtraColors

data class GlassTabItem(val label: String, val icon: ImageVector)

val AppTabs = listOf(
    GlassTabItem("隧道", Icons.Filled.List),
    GlassTabItem("我的", Icons.Filled.Person),
)

/**
 * 悬浮液态玻璃底部标签栏：
 * 玻璃层只承载导航控件（不铺到内容卡片上），半透明渐变 + 细描边高光 + 向下柔影，
 * 选中胶囊随标签切换以弹簧动画滑动，图标与文字颜色/缩放同步过渡。
 */
@Composable
fun FloatingGlassTabBar(
    selectedIndex: Int,
    onSelect: (Int) -> Unit,
    modifier: Modifier = Modifier,
) {
    val dark = isDarkTheme()
    val extra = LocalExtraColors.current
    val barShape = RoundedCornerShape(34.dp)
    val itemShape = RoundedCornerShape(29.dp)
    // 与卡片一致的背景色调深阴影：单光源向下、模糊大于偏移、不透明度 <= 20%
    val shadowColor = if (dark) Color(0xFF040506) else Color(0xFF3A3F47)

    Box(modifier = modifier) {
        // 远层：更柔和
        Box(
            Modifier
                .matchParentSize()
                .offset(y = 8.dp)
                .blur(20.dp, BlurredEdgeTreatment.Unbounded)
                .background(shadowColor.copy(alpha = if (dark) 0.14f else 0.09f), barShape)
        )
        // 近层：更清晰
        Box(
            Modifier
                .matchParentSize()
                .offset(y = 2.dp)
                .blur(8.dp, BlurredEdgeTreatment.Unbounded)
                .background(shadowColor.copy(alpha = if (dark) 0.20f else 0.13f), barShape)
        )
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(68.dp)
                .clip(barShape)
                .background(
                    brush = Brush.verticalGradient(
                        colors = if (dark) {
                            listOf(Color(0xEB27292E), Color(0xD91C1E22))
                        } else {
                            listOf(Color(0xE8FFFFFF), Color(0xCCFFFFFF))
                        }
                    ),
                    shape = barShape,
                )
                .border(
                    width = 0.5.dp,
                    brush = Brush.verticalGradient(
                        colors = if (dark) {
                            listOf(Color.White.copy(alpha = 0.22f), Color.White.copy(alpha = 0.05f))
                        } else {
                            listOf(Color.White.copy(alpha = 0.95f), Color.White.copy(alpha = 0.35f))
                        }
                    ),
                    shape = barShape,
                ),
        ) {
            // 顶部玻璃折射高光（不拦截触摸）
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .fillMaxHeight(0.55f)
                    .align(Alignment.TopCenter)
                    .background(
                        Brush.verticalGradient(
                            colors = listOf(
                                Color.White.copy(alpha = if (dark) 0.08f else 0.38f),
                                Color.Transparent,
                            )
                        )
                    )
            )
            BoxWithConstraints(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(5.dp)
            ) {
                val itemWidth = maxWidth / AppTabs.size
                val indicatorOffset by animateDpAsState(
                    targetValue = itemWidth * selectedIndex,
                    animationSpec = spring(dampingRatio = 0.74f, stiffness = 420f),
                    label = "tabIndicatorOffset",
                )
                // 选中胶囊：内嵌同心圆角（34 - 5 = 29dp）
                Box(
                    modifier = Modifier
                        .offset(x = indicatorOffset)
                        .width(itemWidth)
                        .fillMaxHeight()
                        .clip(itemShape)
                        .background(
                            brush = Brush.verticalGradient(
                                colors = if (dark) {
                                    listOf(Color.White.copy(alpha = 0.15f), Color.White.copy(alpha = 0.06f))
                                } else {
                                    listOf(Color(0xF5FFFFFF), Color(0xE0EEF0F4))
                                }
                            ),
                            shape = itemShape,
                        )
                        .border(
                            width = 0.5.dp,
                            color = if (dark) Color.White.copy(alpha = 0.16f) else Color.White.copy(alpha = 0.9f),
                            shape = itemShape,
                        )
                )
                Row(modifier = Modifier.fillMaxSize()) {
                    AppTabs.forEachIndexed { index, item ->
                        val selected = index == selectedIndex
                        val interactionSource = remember { MutableInteractionSource() }
                        val pressed by interactionSource.collectIsPressedAsState()
                        val contentColor by animateColorAsState(
                            targetValue = if (selected) MaterialTheme.colorScheme.primary else extra.secondaryText,
                            animationSpec = tween(durationMillis = 220),
                            label = "tabColor$index",
                        )
                        val iconScale by animateFloatAsState(
                            targetValue = when {
                                pressed -> 0.88f
                                selected -> 1f
                                else -> 0.92f
                            },
                            animationSpec = spring(dampingRatio = 0.62f, stiffness = 460f),
                            label = "tabScale$index",
                        )
                        Column(
                            modifier = Modifier
                                .weight(1f)
                                .fillMaxHeight()
                                .clip(itemShape)
                                .selectable(
                                    selected = selected,
                                    interactionSource = interactionSource,
                                    indication = null,
                                    role = Role.Tab,
                                    onClick = { onSelect(index) },
                                ),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.Center,
                        ) {
                            Icon(
                                imageVector = item.icon,
                                contentDescription = null,
                                tint = contentColor,
                                modifier = Modifier
                                    .size(22.dp)
                                    .graphicsLayer {
                                        scaleX = iconScale
                                        scaleY = iconScale
                                    },
                            )
                            Spacer(Modifier.height(3.dp))
                            Text(
                                text = item.label,
                                style = MaterialTheme.typography.bodySmall,
                                color = contentColor,
                                fontWeight = if (selected) FontWeight.Medium else FontWeight.Normal,
                            )
                        }
                    }
                }
            }
        }
    }
}
