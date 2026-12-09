package com.example.core.architecture

import android.content.Context
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.AutoStories
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.AutoStories
import androidx.compose.material.icons.outlined.FavoriteBorder
import com.example.core.brain.CompanionCore
import com.example.data.backup.BackupManager
import com.example.data.hub.CreativeHubRepository
import com.example.data.hub.HubAssetRecord
import com.example.data.local.AppDatabase
import com.example.data.local.Avatar3DRepository
import com.example.data.local.PreferencesRepository
import com.example.ui.components.ModelAssetOrigin
import com.example.ui.components.MoonlightHaloAvatarRenderer
import com.example.ui.components.StrawberryOrbAvatarRenderer
import com.example.ui.components.ThreeVrm3DAvatarRenderer
import com.example.ui.components.autoRegistered3DAvatars
import com.example.ui.components.autoRegisteredLive2DAvatars

/**
 * 「一核多肢」微内核宿主机（CompanionKernel · Hexagonal + Microkernel Root）：
 *
 * 设计哲学：
 * - 【唯一不可动摇的核心】：情景原话真相库 + 类脑神经元记忆引擎 + 双层人格锚点（CompanionCore）；
 * - 【可低成本生长的六大“手脚”插槽】：
 *   1. AvatarRegistry        —— 换拾月形象（3D VRM/GLB → 动态立绘 → 2D 精灵 → 视频化身）
 *   2. UiFeatureRegistry     —— 加新界面（主导航动态扩展 / 叠加通话舞台 / 扩展面板）
 *   3. RealtimeCallRegistry  —— 接实时音视频通话（WebRTC / LiveKit / Pipecat / Realtime API）
 *   4. SensoryBus            —— 接感官输入（打字 / 麦克风 / 手机相机 / 智能眼镜摄像头）
 *   5. EmbodimentRegistry    —— 接显现形态（全屏 App / 桌面小组件 / 悬浮桌宠 / 穿戴播报）
 *   6. ModelGateway & Plugin —— 换大模型路由（DeepSeek / 视觉 VLM / 语音模型）与生命周期插件
 *
 * 采用进程级单实例：未来桌面小组件、悬浮窗服务、前台视频通话服务均可直接挂载到同一个 Kernel，
 * 零重复初始化、共享同一段实时记忆。
 */
class CompanionKernel private constructor(appContext: Context) {

    // === 不可动摇的核心层（Core） ===
    val database: AppDatabase = AppDatabase.getInstance(appContext)
    val preferencesRepository: PreferencesRepository = PreferencesRepository(appContext)
    val avatar3DRepository: Avatar3DRepository = Avatar3DRepository(appContext)
    val creativeHubRepository: CreativeHubRepository = CreativeHubRepository(appContext)
    val backupManager: BackupManager = BackupManager(database, preferencesRepository)

    // === 六大可热插拔“手脚”注册中心（Limb Ports） ===
    val modelGateway: ModelGateway = OpenAiCompatibleModelGateway()
    val sensoryBus: SensoryBus = SensoryBus()
    val embodimentRegistry: EmbodimentRegistry = EmbodimentRegistry()
    val pluginRegistry: CompanionPluginRegistry = CompanionPluginRegistry()
    val avatarRegistry: AvatarRegistry = AvatarRegistry()
    val realtimeCallRegistry: RealtimeCallRegistry = RealtimeCallRegistry()
    val uiFeatureRegistry: UiFeatureRegistry = UiFeatureRegistry()

    val companionCore: CompanionCore = CompanionCore(
        database = database,
        preferencesRepository = preferencesRepository,
        modelGateway = modelGateway,
        sensoryBus = sensoryBus,
        embodimentRegistry = embodimentRegistry,
        pluginRegistry = pluginRegistry
    )

    init {
        registerDefaultLimbs()
    }

    private fun registerDefaultLimbs() {
        // 1. 默认注册呼吸光球形象（默认首选），并继续热插拔挂载月光灵、内置/导入/云端 3D VRM/GLB 及 2D 立绘形象
        avatarRegistry.register(StrawberryOrbAvatarRenderer, isDefault = true)
        avatarRegistry.register(MoonlightHaloAvatarRenderer)
        autoRegistered3DAvatars.forEach { renderer ->
            avatarRegistry.register(renderer, isDefault = false)
        }
        avatar3DRepository.loadImportedModels().forEach { rec ->
            avatarRegistry.register(
                ThreeVrm3DAvatarRenderer(
                    id = rec.id,
                    displayName = rec.displayName,
                    tagline = rec.tagline,
                    modelFileName = rec.fileName,
                    isUserImported = true,
                    assetOrigin = ModelAssetOrigin.USER_IMPORTED
                )
            )
        }
        syncHubVrmsToRegistry(creativeHubRepository.loadCachedAssets())
        autoRegisteredLive2DAvatars.forEach { renderer ->
            avatarRegistry.register(renderer)
        }

        // 2. 注册内置主界面功能模块（底部胶囊栏自动按 order 渲染，未来加页只需追加 1 行）
        uiFeatureRegistry.register(
            UiFeatureDescriptor(
                routeId = UiFeatureRegistry.ROUTE_NOW,
                label = "此刻",
                selectedIcon = Icons.Filled.Favorite,
                unselectedIcon = Icons.Outlined.FavoriteBorder,
                placement = FeaturePlacement.PRIMARY_DOCK,
                order = 0,
                testTag = "tab_now"
            )
        )
        uiFeatureRegistry.register(
            UiFeatureDescriptor(
                routeId = UiFeatureRegistry.ROUTE_RIVER,
                label = "长河",
                selectedIcon = Icons.Filled.AutoStories,
                unselectedIcon = Icons.Outlined.AutoStories,
                placement = FeaturePlacement.PRIMARY_DOCK,
                order = 1,
                testTag = "tab_river"
            )
        )
        uiFeatureRegistry.register(
            UiFeatureDescriptor(
                routeId = UiFeatureRegistry.ROUTE_MEMORY,
                label = "记忆",
                selectedIcon = Icons.Filled.AutoAwesome,
                unselectedIcon = Icons.Outlined.AutoAwesome,
                placement = FeaturePlacement.PRIMARY_DOCK,
                order = 2,
                testTag = "tab_memory"
            )
        )
    }

    /**
     * 将 AI 创作中台已离线缓存的 VRM 伴侣素体动态注册进 AvatarRegistry，支持零重启热切换。
     */
    fun syncHubVrmsToRegistry(assets: List<HubAssetRecord>): List<String> {
        val vrmAssets = assets.filter { it.isVrmCompanion && it.localFileName.isNotBlank() }
        val newIds = vrmAssets.map { "${AvatarRegistry.HUB_VRM_PREFIX}${it.id}" }.toSet()

        avatarRegistry.allRenderers()
            .filter { it.id.startsWith(AvatarRegistry.HUB_VRM_PREFIX) && it.id !in newIds }
            .forEach { stale -> avatarRegistry.unregister(stale.id) }

        val registeredIds = mutableListOf<String>()
        vrmAssets.forEach { asset ->
            val rendererId = "${AvatarRegistry.HUB_VRM_PREFIX}${asset.id}"
            avatarRegistry.register(
                ThreeVrm3DAvatarRenderer(
                    id = rendererId,
                    displayName = asset.name.ifBlank { asset.id },
                    tagline = "AI 创作中台云端同步 · 离线本地缓存",
                    modelFileName = asset.localFileName,
                    isUserImported = false,
                    assetOrigin = ModelAssetOrigin.HUB_CACHE
                )
            )
            registeredIds.add(rendererId)
        }
        return registeredIds
    }

    fun inspectArchitectureSlots(hasVisionModel: Boolean): List<ExtensionSlotInfo> {
        val builtIn = pluginRegistry.getBuiltInExtensionSlots(hasVisionModel)
        val count3D = avatarRegistry.allRenderers().count { it.kind == AvatarKind.VRM_3D }
        val avatarSlot = ExtensionSlotInfo(
            id = "avatar_port",
            title = "拾月 3D 实时渲染引擎（VRM / GLB 热插拔）",
            busName = "AvatarPort · Three.js + @pixiv/three-vrm",
            statusLabel = "已挂载 $count3D 套 3D 模型 / 共 ${avatarRegistry.allRenderers().size} 套形象",
            description = "100% 离线 WebGL2 实时渲染 VRM 骨骼、SpringBone 发丝物理与情绪 BlendShape，支持设置页一键导入外部 .vrm/.glb 模型。",
            isActive = true
        )
        val callSlot = ExtensionSlotInfo(
            id = "realtime_call_port",
            title = "实时语音 / 视频通话总线",
            busName = "RealtimeCallPort · WebRTC / LiveKit",
            statusLabel = if (realtimeCallRegistry.hasVideoCallProvider()) "通话适配器在线" else "流式协议与记忆回写已就绪",
            description = "已预留低延迟音频流、视频帧、口型驱动信号与通话实录自动写回日记接口，未来接入视频通话不改核心。",
            isActive = realtimeCallRegistry.hasVideoCallProvider()
        )
        val uiModuleSlot = ExtensionSlotInfo(
            id = "ui_feature_port",
            title = "可插拔 UI 模块注册中心",
            busName = "UiFeatureRegistry · Dynamic Dock",
            statusLabel = "已挂载 ${uiFeatureRegistry.dockFeatures().size} 个主界面",
            description = "导航栏与路由动态读取注册表，未来新增视频通话页、相册墙或小工具页像插积木一样零侵入接入。",
            isActive = true
        )
        return listOf(avatarSlot, callSlot, uiModuleSlot) + builtIn
    }

    companion object {
        @Volatile
        private var INSTANCE: CompanionKernel? = null

        fun getInstance(context: Context): CompanionKernel {
            return INSTANCE ?: synchronized(this) {
                INSTANCE ?: CompanionKernel(context.applicationContext).also { INSTANCE = it }
            }
        }
    }
}
