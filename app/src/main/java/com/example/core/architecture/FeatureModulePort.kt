package com.example.core.architecture

import androidx.compose.ui.graphics.vector.ImageVector

/**
 * 界面模块挂载位置：
 * - [PRIMARY_DOCK]：底部悬浮胶囊主导航栏；
 * - [OVERLAY_STAGE]：全屏沉浸叠加层（如未来视频通话舞台、睡前冥想陪伴页）；
 * - [UTILITY_SHEET]：侧栏或工具页（如设置页、回忆相册）。
 */
enum class FeaturePlacement {
    PRIMARY_DOCK,
    OVERLAY_STAGE,
    UTILITY_SHEET
}

/**
 * 可插拔 UI 功能模块描述（Pluggable UI Feature Descriptor）：
 * 未来新增任何页面（如视频通话、纪念日卡片墙、桌面伴侣配置）只需注册一个模块，
 * 导航栏与主框架自动识别渲染，避免到处修改硬编码枚举与 switch 分支。
 */
data class UiFeatureDescriptor(
    val routeId: String,
    val label: String,
    val selectedIcon: ImageVector,
    val unselectedIcon: ImageVector,
    val placement: FeaturePlacement = FeaturePlacement.PRIMARY_DOCK,
    val order: Int = 0,
    val testTag: String = "tab_$routeId"
)

class UiFeatureRegistry {
    private val features = LinkedHashMap<String, UiFeatureDescriptor>()

    fun register(feature: UiFeatureDescriptor) {
        features[feature.routeId] = feature
    }

    fun dockFeatures(): List<UiFeatureDescriptor> =
        features.values
            .filter { it.placement == FeaturePlacement.PRIMARY_DOCK }
            .sortedBy { it.order }

    fun allFeatures(): List<UiFeatureDescriptor> =
        features.values.sortedBy { it.order }

    companion object {
        const val ROUTE_NOW = "now"
        const val ROUTE_RIVER = "river"
        const val ROUTE_MEMORY = "memory"
    }
}
