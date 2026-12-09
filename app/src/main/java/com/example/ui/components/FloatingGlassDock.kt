package com.example.ui.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.core.architecture.UiFeatureDescriptor
import com.example.core.architecture.UiFeatureRegistry
import com.example.ui.i18n.tr
import com.example.ui.theme.LocalStationeryColors

/**
 * 底部单手悬浮樱花奶霜玻璃胶囊导航栏（动态插槽驱动）：
 * 直接从 UiFeatureRegistry 读取已注册的主界面模块，未来新增页面零侵入自动挂载。
 */
@Composable
fun FloatingGlassDock(
    features: List<UiFeatureDescriptor>,
    selectedRouteId: String,
    onSelectRoute: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = LocalStationeryColors.current
    val haptic = LocalHapticFeedback.current

    Box(
        modifier = modifier
            .navigationBarsPadding()
            .padding(bottom = 12.dp),
        contentAlignment = Alignment.Center
    ) {
        Surface(
            shape = RoundedCornerShape(32.dp),
            color = colors.glassSurface,
            border = BorderStroke(1.dp, if (colors.isDark) colors.glassBorder else colors.hairline),
            modifier = Modifier
                .shadow(
                    elevation = if (colors.isDark) 18.dp else 14.dp,
                    shape = RoundedCornerShape(32.dp),
                    ambientColor = colors.accent.copy(alpha = 0.24f),
                    spotColor = colors.accent.copy(alpha = if (colors.isDark) 0.35f else 0.16f)
                )
        ) {
            Row(
                modifier = Modifier.padding(horizontal = 8.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                features.forEach { feature ->
                    val localizedLabel = when (feature.routeId) {
                        UiFeatureRegistry.ROUTE_NOW -> tr("此刻", "Now")
                        UiFeatureRegistry.ROUTE_RIVER -> tr("长河", "River")
                        UiFeatureRegistry.ROUTE_MEMORY -> tr("记忆", "Memory")
                        else -> feature.label
                    }
                    DockTabItem(
                        label = localizedLabel,
                        selectedIcon = feature.selectedIcon,
                        unselectedIcon = feature.unselectedIcon,
                        selected = selectedRouteId == feature.routeId,
                        testTag = feature.testTag,
                        onClick = {
                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            onSelectRoute(feature.routeId)
                        }
                    )
                }
            }
        }
    }
}

@Composable
private fun DockTabItem(
    label: String,
    selectedIcon: ImageVector,
    unselectedIcon: ImageVector,
    selected: Boolean,
    testTag: String,
    onClick: () -> Unit
) {
    val colors = LocalStationeryColors.current
    val pillBg by animateColorAsState(
        targetValue = if (selected) colors.accentSoft else Color.Transparent,
        label = "dock_pill_bg"
    )
    val contentTint by animateColorAsState(
        targetValue = if (selected) colors.accent else colors.inkSecondary,
        label = "dock_content_tint"
    )
    val horizontalPad by animateDpAsState(
        targetValue = if (selected) 18.dp else 14.dp,
        animationSpec = spring(stiffness = Spring.StiffnessMediumLow),
        label = "dock_pad"
    )

    Row(
        modifier = Modifier
            .height(44.dp)
            .clip(RoundedCornerShape(24.dp))
            .background(pillBg)
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                role = Role.Tab,
                onClick = onClick
            )
            .padding(horizontal = horizontalPad)
            .testTag(testTag),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.Center
    ) {
        Icon(
            imageVector = if (selected) selectedIcon else unselectedIcon,
            contentDescription = label,
            tint = contentTint,
            modifier = Modifier.size(19.dp)
        )
        Spacer(modifier = Modifier.width(6.dp))
        Text(
            text = label,
            style = MaterialTheme.typography.labelMedium.copy(
                fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium
            ),
            color = contentTint
        )
    }
}
