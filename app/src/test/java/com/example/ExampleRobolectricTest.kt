package com.example

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.outlined.FavoriteBorder
import com.example.core.architecture.AvatarRegistry
import com.example.core.architecture.FeaturePlacement
import com.example.core.architecture.ModelChatMessage
import com.example.core.architecture.OpenAiCompatibleModelGateway
import com.example.core.architecture.RealtimeCallRegistry
import com.example.core.architecture.ReasoningEffort
import com.example.core.architecture.UiFeatureDescriptor
import com.example.core.architecture.UiFeatureRegistry
import com.example.core.brain.DateFormatters
import com.example.data.local.UserSettings
import com.example.ui.components.MoonlightHaloAvatarRenderer
import com.example.ui.components.StrawberryOrbAvatarRenderer
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ExampleRobolectricTest {

    @Test
    fun `date formatters format day and Chinese month cleanly`() {
        assertEquals("26", DateFormatters.formatDayNumber("2026-11-26"))
        assertEquals("2026 · 十一月", DateFormatters.formatYearMonthChinese("2026-11-26"))
        assertEquals("11月26日", DateFormatters.formatMonthDay("2026-11-26"))
    }

    @Test
    fun `normalizeMessagesForApi merges consecutive user spam and drops leading assistant`() {
        val raw = listOf(
            ModelChatMessage("system", "灵魂锚点"),
            ModelChatMessage("assistant", "孤立开场"),
            ModelChatMessage("user", "晚安"),
            ModelChatMessage("assistant", "晚安呀"),
            ModelChatMessage("user", "早上好"),
            ModelChatMessage("user", "早上好"),
            ModelChatMessage("user", "早上好"),
            ModelChatMessage("user", "睡醒啦")
        )
        val normalized = OpenAiCompatibleModelGateway.normalizeMessagesForApi(raw)
        assertEquals(4, normalized.size)
        assertEquals("system", normalized[0].role)
        assertEquals("user", normalized[1].role)
        assertEquals("晚安", normalized[1].content)
        assertEquals("assistant", normalized[2].role)
        assertEquals("user", normalized[3].role)
        assertEquals("早上好\n睡醒啦", normalized[3].content)
    }

    @Test
    fun `reasoning effort defaults to HIGH and scales token budgets properly`() {
        assertEquals(ReasoningEffort.HIGH, UserSettings().reasoningEffort)
        assertEquals(800, OpenAiCompatibleModelGateway.computeTokenBudget(800, ReasoningEffort.OFF, false))
        assertEquals(2048, OpenAiCompatibleModelGateway.computeTokenBudget(800, ReasoningEffort.LOW, false))
        assertEquals(4096, OpenAiCompatibleModelGateway.computeTokenBudget(800, ReasoningEffort.MEDIUM, false))
        assertEquals(8192, OpenAiCompatibleModelGateway.computeTokenBudget(800, ReasoningEffort.HIGH, false))
    }

    @Test
    fun `model gateway detects deepseek endpoints and reasoning models cleanly`() {
        assertTrue(OpenAiCompatibleModelGateway.isReasoningModel("deepseek-reasoner"))
        assertTrue(OpenAiCompatibleModelGateway.isReasoningModel("deepseek-r1"))
        assertFalse(OpenAiCompatibleModelGateway.isReasoningModel("deepseek-chat"))
        assertTrue(OpenAiCompatibleModelGateway.isDeepSeekEndpoint("https://api.deepseek.com", "deepseek-chat"))
        assertFalse(OpenAiCompatibleModelGateway.isDeepSeekEndpoint("https://api.openai.com/v1", "gpt-4o"))
    }

    @Test
    fun `avatar registry hot-swaps renderers and falls back cleanly`() {
        val registry = AvatarRegistry()
        registry.register(StrawberryOrbAvatarRenderer, isDefault = true)
        registry.register(MoonlightHaloAvatarRenderer)

        assertEquals(2, registry.allRenderers().size)
        assertEquals(AvatarRegistry.MOONLIGHT_HALO_ID, registry.resolve(AvatarRegistry.MOONLIGHT_HALO_ID).id)
        assertEquals(AvatarRegistry.DEFAULT_AVATAR_ID, registry.resolve("unknown_future_vrm").id)
        assertEquals(AvatarRegistry.DEFAULT_AVATAR_ID, UserSettings().avatarId)
    }

    @Test
    fun `ui feature registry filters dock items by placement and order`() {
        val registry = UiFeatureRegistry()
        registry.register(
            UiFeatureDescriptor(
                routeId = "call_stage",
                label = "视频通话",
                selectedIcon = Icons.Filled.Favorite,
                unselectedIcon = Icons.Outlined.FavoriteBorder,
                placement = FeaturePlacement.OVERLAY_STAGE,
                order = 0
            )
        )
        registry.register(
            UiFeatureDescriptor(
                routeId = UiFeatureRegistry.ROUTE_MEMORY,
                label = "记忆",
                selectedIcon = Icons.Filled.Favorite,
                unselectedIcon = Icons.Outlined.FavoriteBorder,
                placement = FeaturePlacement.PRIMARY_DOCK,
                order = 2
            )
        )
        registry.register(
            UiFeatureDescriptor(
                routeId = UiFeatureRegistry.ROUTE_NOW,
                label = "此刻",
                selectedIcon = Icons.Filled.Favorite,
                unselectedIcon = Icons.Outlined.FavoriteBorder,
                placement = FeaturePlacement.PRIMARY_DOCK,
                order = 0
            )
        )

        val dock = registry.dockFeatures()
        assertEquals(2, dock.size)
        assertEquals(UiFeatureRegistry.ROUTE_NOW, dock[0].routeId)
        assertEquals(UiFeatureRegistry.ROUTE_MEMORY, dock[1].routeId)
        assertFalse(RealtimeCallRegistry().hasVideoCallProvider())
    }

    @Test
    fun `polishRoboticFactText converts cold user-log wording into warm Shiyue perspective`() {
        assertEquals(
            "你今天又加班到很晚",
            com.example.core.brain.SynapticMemoryEngine.polishRoboticFactText("用户今天又加班到很晚")
        )
        assertEquals(
            "那天你感到非常疲惫",
            com.example.core.brain.SynapticMemoryEngine.polishRoboticFactText("用户于2026年11月27日感到非常疲惫")
        )
        assertEquals(
            "你自认不够优秀",
            com.example.core.brain.SynapticMemoryEngine.polishRoboticFactText("该用户自认不够优秀")
        )
        assertEquals(
            "我答应以后每次加班都陪你聊会儿天",
            com.example.core.brain.SynapticMemoryEngine.polishRoboticFactText("伴侣答应以后每次加班都陪用户聊会儿天")
        )
        assertEquals(
            "我们约好周末去吃热乎乎的火锅",
            com.example.core.brain.SynapticMemoryEngine.polishRoboticFactText("我们约好周末去吃热乎乎的火锅")
        )
    }
}
