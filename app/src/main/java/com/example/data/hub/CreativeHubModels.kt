package com.example.data.hub

import com.squareup.moshi.Json
import com.squareup.moshi.JsonClass

/**
 * 3D 配件挂载提示（来自 manifest.json 中 asset.render_hints）。
 */
data class HubRenderHints(
    val attachBone: String? = null,   // "head" | "chest" | "rightHand" | "leftHand"
    val scale: Float? = null,
    val offsetX: Float = 0f,
    val offsetY: Float = 0f,
    val offsetZ: Float = 0f,
    val rotX: Float = 0f,
    val rotY: Float = 0f,
    val rotZ: Float = 0f
)

/**
 * AI 创作中台 v2.0 资产清单与 /commit 返回的 final_asset 统一领域模型。
 */
data class HubAssetRecord(
    val id: String,
    val name: String,
    val format: String,               // "png" | "webp" | "jpg" | "vrm" | "glb" ...
    val assetType: String,            // "image" | "concept_image" | "avatar_vrm" | "accessory_glb" ...
    val url: String,                  // 完整 https://... URL 或相对路径
    val thumbnailUrl: String? = null, // 完整 https://... 缩略图地址（兼容 preview_url）
    val sha256: String? = null,
    val sizeBytes: Long = 0L,
    val localFileName: String = "",   // 缓存到 filesDir/hub_cache/models/ 的本地 3D 文件名
    val renderHints: HubRenderHints = HubRenderHints(),
    val updatedAt: String = ""
) {
    val isVrmCompanion: Boolean
        get() = format.equals("vrm", ignoreCase = true)

    val isAccessoryGlb: Boolean
        get() = format.equals("glb", ignoreCase = true) ||
            assetType.equals("accessory_glb", ignoreCase = true)

    val isImageAsset: Boolean
        get() = !isVrmCompanion && !isAccessoryGlb && (
            format.lowercase() in setOf("png", "jpg", "jpeg", "webp") ||
                assetType.contains("image", ignoreCase = true) ||
                url.lowercase().let {
                    it.endsWith(".png") || it.endsWith(".jpg") || it.endsWith(".jpeg") || it.endsWith(".webp")
                }
            )

    val displayPreviewUrl: String?
        get() = thumbnailUrl?.takeIf { it.isNotBlank() } ?: url.takeIf { isImageAsset && it.isNotBlank() }
}

data class HubTemplateInfo(
    val templateId: String,
    val ready: Boolean,
    val hasUvMask: Boolean
)

/**
 * v2.0 健康检查响应领域模型（GET /v1/system/health，免鉴权）。
 */
data class HubHealthInfo(
    val status: String,
    val comfyuiOnline: Boolean,
    val defaultCheckpoint: String,
    val gpuName: String,
    val vramUsedMb: Int,
    val vramFreeMb: Int,
    val vramTotalMb: Int,
    val inFlightJobs: Int
)

/**
 * v2.0 候选图条目（含 index, seed, width, height, preview_url, full_url）。
 */
data class HubJobCandidate(
    val index: Int,
    val previewUrl: String,
    val fullUrl: String? = null,
    val seed: Long? = null,
    val width: Int = 0,
    val height: Int = 0,
    val label: String = ""
)

/**
 * v2.0 异步任务状态（GET /v1/jobs/{job_id} 与 POST /v1/jobs/{job_id}/commit）。
 */
data class HubJobState(
    val jobId: String,
    val status: String,               // QUEUED | GENERATING_CANDIDATES | AWAITING_SELECTION | COMPLETED | FAILED | CANCELLED
    val progress: Float = 0f,
    val message: String = "",
    val error: String? = null,
    val candidates: List<HubJobCandidate> = emptyList(),
    val selectedIndex: Int? = null,
    val finalAsset: HubAssetRecord? = null,
    val publishedAssetId: String? = null
)

enum class HubGachaMode(val label: String, val hint: String) {
    IMAGE_DRAW("三选一生图", "基于 Illustrious-XL 底模一次生成 3 张候选图，点选拍板即刻入库并刷新资产库"),
    VRM_RESKIN("VRM 换装", "基于母版素体三选一重绘服装与发色，完成后自动热切换"),
    GLB_ACCESSORY("3D 配件", "生成可挂载到头部/胸口/手部骨骼的 3D 挂件")
}

data class HubGachaUiState(
    val isOpen: Boolean = false,
    val mode: HubGachaMode = HubGachaMode.IMAGE_DRAW,
    val templates: List<HubTemplateInfo> = emptyList(),
    val selectedTemplateId: String = DEFAULT_VRM_TEMPLATE_ID,
    val reskinMode: String = "uv_fast",  // "uv_fast" | "multiview_pro"
    val attachBone: String = "head",     // "head" | "chest" | "rightHand" | "leftHand"
    val aspectRatio: String = "9:16",
    val prompt: String = "",
    val negativePrompt: String = DEFAULT_NEGATIVE_PROMPT,
    val assetName: String = "",
    val isSubmitting: Boolean = false,
    val isCommitting: Boolean = false,
    val activeJob: HubJobState? = null,
    val selectedCandidateIndex: Int? = null,
    val lastCommittedAsset: HubAssetRecord? = null,
    val errorMessage: String? = null
) {
    companion object {
        const val DEFAULT_VRM_TEMPLATE_ID = "vrm10_girl_longhair_base"
        const val DEFAULT_NEGATIVE_PROMPT = "lowres, bad anatomy, bad hands, text, error, blurry, watermark"
    }
}

// -----------------------------------------------------------------------------
// v2.0 严格 snake_case JSON DTO（Moshi 默认忽略所有未知字段，等效 ignoreUnknownKeys = true）
// -----------------------------------------------------------------------------

@JsonClass(generateAdapter = true)
data class HubGpuDto(
    @Json(name = "name") val name: String? = null,
    @Json(name = "gpu_name") val legacyGpuName: String? = null,
    @Json(name = "used_mb") val usedMb: Int? = null,
    @Json(name = "vram_used_mb") val legacyUsedMb: Int? = null,
    @Json(name = "free_mb") val freeMb: Int? = null,
    @Json(name = "vram_free_mb") val legacyFreeMb: Int? = null,
    @Json(name = "total_mb") val totalMb: Int? = null,
    @Json(name = "vram_total_mb") val legacyTotalMb: Int? = null
)

@JsonClass(generateAdapter = true)
data class HubHealthResponseDto(
    @Json(name = "status") val status: String? = null,
    @Json(name = "comfyui_online") val comfyuiOnline: Boolean? = null,
    @Json(name = "default_checkpoint") val defaultCheckpoint: String? = null,
    @Json(name = "gpu") val gpu: HubGpuDto? = null,
    @Json(name = "in_flight_jobs") val inFlightJobs: Int? = null
)

@JsonClass(generateAdapter = true)
data class HubImageGenerateRequestDto(
    @Json(name = "prompt") val prompt: String,
    @Json(name = "negative_prompt") val negativePrompt: String,
    @Json(name = "preset") val preset: String = "illustrious_anime",
    @Json(name = "aspect_ratio") val aspectRatio: String = "9:16",
    @Json(name = "num_candidates") val numCandidates: Int = 3,
    @Json(name = "steps") val steps: Int = 26,
    @Json(name = "cfg") val cfg: Double = 6.0
)

@JsonClass(generateAdapter = true)
data class HubVrmReskinRequestDto(
    @Json(name = "template_id") val templateId: String,
    @Json(name = "mode") val mode: String = "uv_fast",
    @Json(name = "prompt") val prompt: String,
    @Json(name = "num_candidates") val numCandidates: Int = 3
)

@JsonClass(generateAdapter = true)
data class HubGlbGenerateRequestDto(
    @Json(name = "prompt") val prompt: String,
    @Json(name = "gacha_stage") val gachaStage: String = "funnel_2d",
    @Json(name = "num_candidates") val numCandidates: Int = 3,
    @Json(name = "attach_bone") val attachBone: String? = null
)

@JsonClass(generateAdapter = true)
data class HubCommitRequestDto(
    @Json(name = "selected_index") val selectedIndex: Int,
    @Json(name = "asset_name") val assetName: String? = null,
    @Json(name = "publish_to_app") val publishToApp: Boolean = true
)

@JsonClass(generateAdapter = true)
data class HubRenderHintsDto(
    @Json(name = "attach_bone") val attachBone: String? = null,
    @Json(name = "scale") val scale: Float? = null,
    @Json(name = "offset") val offset: List<Float>? = null,
    @Json(name = "position") val position: List<Float>? = null,
    @Json(name = "rotation") val rotation: List<Float>? = null
)

@JsonClass(generateAdapter = true)
data class HubAssetDto(
    @Json(name = "id") val id: String? = null,
    @Json(name = "asset_id") val legacyAssetId: String? = null,
    @Json(name = "name") val name: String? = null,
    @Json(name = "asset_name") val legacyAssetName: String? = null,
    @Json(name = "title") val title: String? = null,
    @Json(name = "asset_type") val assetType: String? = null,
    @Json(name = "type") val legacyType: String? = null,
    @Json(name = "kind") val kind: String? = null,
    @Json(name = "format") val format: String? = null,
    @Json(name = "url") val url: String? = null,
    @Json(name = "download_url") val downloadUrl: String? = null,
    @Json(name = "file_url") val fileUrl: String? = null,
    @Json(name = "thumbnail_url") val thumbnailUrl: String? = null,
    @Json(name = "preview_url") val previewUrl: String? = null,
    @Json(name = "sha256") val sha256: String? = null,
    @Json(name = "size_bytes") val sizeBytes: Long? = null,
    @Json(name = "attach_bone") val attachBone: String? = null,
    @Json(name = "render_hints") val renderHints: HubRenderHintsDto? = null,
    @Json(name = "updated_at") val updatedAt: String? = null,
    @Json(name = "created_at") val createdAt: String? = null
)

@JsonClass(generateAdapter = true)
data class HubManifestResponseDto(
    @Json(name = "assets") val assets: List<HubAssetDto>? = null,
    @Json(name = "items") val items: List<HubAssetDto>? = null
)

@JsonClass(generateAdapter = true)
data class HubCandidateDto(
    @Json(name = "index") val index: Int? = null,
    @Json(name = "seed") val seed: Long? = null,
    @Json(name = "width") val width: Int? = null,
    @Json(name = "height") val height: Int? = null,
    @Json(name = "preview_url") val previewUrl: String? = null,
    @Json(name = "full_url") val fullUrl: String? = null,
    @Json(name = "url") val legacyUrl: String? = null,
    @Json(name = "image_url") val legacyImageUrl: String? = null,
    @Json(name = "label") val label: String? = null
)

@JsonClass(generateAdapter = true)
data class HubJobResponseDto(
    @Json(name = "job_id") val jobId: String? = null,
    @Json(name = "id") val legacyId: String? = null,
    @Json(name = "status") val status: String? = null,
    @Json(name = "progress") val progress: Double? = null,
    @Json(name = "message") val message: String? = null,
    @Json(name = "stage") val stage: String? = null,
    @Json(name = "detail") val detail: String? = null,
    @Json(name = "error") val error: String? = null,
    @Json(name = "candidates") val candidates: List<HubCandidateDto>? = null,
    @Json(name = "selected_index") val selectedIndex: Int? = null,
    @Json(name = "final_asset") val finalAsset: HubAssetDto? = null,
    @Json(name = "asset_id") val legacyAssetId: String? = null
)

@JsonClass(generateAdapter = true)
data class HubTemplateDto(
    @Json(name = "template_id") val templateId: String? = null,
    @Json(name = "ready") val ready: Boolean? = null,
    @Json(name = "has_uv_mask") val hasUvMask: Boolean? = null
)

@JsonClass(generateAdapter = true)
data class HubTemplatesResponseDto(
    @Json(name = "templates") val templates: List<HubTemplateDto>? = null
)
