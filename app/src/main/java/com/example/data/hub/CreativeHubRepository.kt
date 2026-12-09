package com.example.data.hub

import android.content.Context
import android.graphics.BitmapFactory
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import com.squareup.moshi.Moshi
import com.squareup.moshi.Types
import com.squareup.moshi.kotlin.reflect.KotlinJsonAdapterFactory
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.io.FileOutputStream
import java.util.Locale
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.TimeUnit

data class HubSyncSummary(
    val assets: List<HubAssetRecord>,
    val downloadedCount: Int,
    val manifestEmpty: Boolean
)

/**
 * 「拾月」AI 创作中台 v2.0 通信与离线资产缓存仓库：
 * - 免鉴权接口：GET /v1/system/health、GET /v1/catalog/manifest.json；
 * - 受保护接口（Authorization: Bearer {API_KEY}）：
 *   POST /v1/image/generate (202)、GET /v1/jobs/{job_id}、POST /v1/jobs/{job_id}/commit、DELETE /v1/jobs/{job_id}；
 * - 所有 JSON 反序列化基于 Moshi（默认 ignoreUnknownKeys = true，严格 snake_case 映射）；
 * - 所有 URL 均自动识别 http:// / https:// 前缀，已是完整公网地址时不重复拼接 BASE_URL；
 * - VRM / GLB 3D 资产缓存到私有目录 filesDir/hub_cache/models/，图片资产元数据随清单缓存用于即时展示。
 */
class CreativeHubRepository(private val context: Context) {

    private val client: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(25, TimeUnit.SECONDS)
        .readTimeout(120, TimeUnit.SECONDS)
        .writeTimeout(60, TimeUnit.SECONDS)
        .build()

    // Moshi 默认忽略未知字段（不调用 failOnUnknown），等效 ignoreUnknownKeys = true
    private val moshi: Moshi = Moshi.Builder()
        .addLast(KotlinJsonAdapterFactory())
        .build()

    private val healthAdapter = moshi.adapter(HubHealthResponseDto::class.java)
    private val templatesAdapter = moshi.adapter(HubTemplatesResponseDto::class.java)
    private val manifestAdapter = moshi.adapter(HubManifestResponseDto::class.java)
    private val assetListAdapter = moshi.adapter<List<HubAssetDto>>(
        Types.newParameterizedType(List::class.java, HubAssetDto::class.java)
    )
    private val jobAdapter = moshi.adapter(HubJobResponseDto::class.java)
    private val imageGenReqAdapter = moshi.adapter(HubImageGenerateRequestDto::class.java)
    private val vrmReskinReqAdapter = moshi.adapter(HubVrmReskinRequestDto::class.java)
    private val glbGenReqAdapter = moshi.adapter(HubGlbGenerateRequestDto::class.java)
    private val commitReqAdapter = moshi.adapter(HubCommitRequestDto::class.java)

    private val previewCache = ConcurrentHashMap<String, ImageBitmap>()

    private val hubRootDir: File
        get() = File(context.filesDir, ROOT_DIR_NAME).apply { mkdirs() }

    val modelsDir: File
        get() = File(hubRootDir, MODELS_DIR_NAME).apply { mkdirs() }

    private val manifestCacheFile: File
        get() = File(hubRootDir, MANIFEST_CACHE_FILE)

    fun normalizeBaseUrl(raw: String): String =
        raw.trim().trimEnd('/')

    /**
     * URL 兼容解析：如果字符串已以 http:// 或 https:// 开头则直接使用，不再重复拼接 BASE_URL。
     */
    fun resolveFullUrl(baseUrl: String, pathOrUrl: String): String {
        val trimmed = pathOrUrl.trim()
        if (trimmed.startsWith("http://", ignoreCase = true) ||
            trimmed.startsWith("https://", ignoreCase = true)
        ) {
            return trimmed
        }
        val base = normalizeBaseUrl(baseUrl)
        require(base.isNotEmpty()) { "Creative Hub BASE_URL is not configured" }
        val suffix = if (trimmed.startsWith("/")) trimmed else "/$trimmed"
        return "$base$suffix"
    }

    private fun buildRequest(
        url: String,
        apiKey: String?,
        requireAuth: Boolean
    ): Request.Builder {
        val builder = Request.Builder()
            .url(url)
            .header("Accept", "application/json")
            .header("User-Agent", "AiqingShiji-HubClient/2.0")
        if (requireAuth) {
            val token = apiKey?.trim().orEmpty()
            if (token.isNotEmpty()) {
                builder.header("Authorization", "Bearer $token")
            }
        }
        return builder
    }

    /**
     * 健康检查：GET {BASE_URL}/v1/system/health（免鉴权）。
     */
    suspend fun checkHealth(baseUrl: String): Result<HubHealthInfo> =
        withContext(Dispatchers.IO) {
            runCatching {
                val url = resolveFullUrl(baseUrl, "/v1/system/health")
                val req = buildRequest(url, apiKey = null, requireAuth = false).get().build()
                client.newCall(req).execute().use { resp ->
                    val body = resp.body?.string().orEmpty()
                    if (!resp.isSuccessful) {
                        error("中台返回 HTTP ${resp.code}: ${extractErrorDetail(body)}")
                    }
                    val dto = healthAdapter.fromJson(body) ?: error("健康检查返回为空")
                    val gpu = dto.gpu
                    val usedMb = gpu?.usedMb ?: gpu?.legacyUsedMb ?: 0
                    val totalMb = gpu?.totalMb ?: gpu?.legacyTotalMb ?: 0
                    val freeMb = gpu?.freeMb ?: gpu?.legacyFreeMb ?: (totalMb - usedMb).coerceAtLeast(0)
                    HubHealthInfo(
                        status = dto.status?.ifBlank { "ok" } ?: "ok",
                        comfyuiOnline = dto.comfyuiOnline ?: true,
                        defaultCheckpoint = dto.defaultCheckpoint.orEmpty(),
                        gpuName = gpu?.name?.ifBlank { null }
                            ?: gpu?.legacyGpuName?.ifBlank { null }
                            ?: "未知 GPU",
                        vramUsedMb = usedMb,
                        vramFreeMb = freeMb,
                        vramTotalMb = totalMb,
                        inFlightJobs = dto.inFlightJobs ?: 0
                    )
                }
            }
        }

    suspend fun fetchTemplates(baseUrl: String, apiKey: String): Result<List<HubTemplateInfo>> =
        withContext(Dispatchers.IO) {
            runCatching {
                val url = resolveFullUrl(baseUrl, "/v1/avatar/templates")
                val req = buildRequest(url, apiKey = apiKey, requireAuth = true).get().build()
                client.newCall(req).execute().use { resp ->
                    val body = resp.body?.string().orEmpty()
                    if (!resp.isSuccessful) {
                        error("获取模板失败 HTTP ${resp.code}: ${extractErrorDetail(body)}")
                    }
                    val dto = templatesAdapter.fromJson(body)
                    dto?.templates.orEmpty().mapNotNull { item ->
                        val tid = item.templateId?.trim().orEmpty()
                        if (tid.isEmpty()) return@mapNotNull null
                        HubTemplateInfo(
                            templateId = tid,
                            ready = item.ready ?: true,
                            hasUvMask = item.hasUvMask ?: false
                        )
                    }
                }
            }
        }

    /**
     * 读取本地离线缓存的资产清单（3D 资产校验本地模型文件存在，图片资产直接保留元数据）。
     */
    fun loadCachedAssets(): List<HubAssetRecord> {
        val file = manifestCacheFile
        if (!file.exists()) return emptyList()
        return runCatching {
            val raw = file.readText(Charsets.UTF_8)
            parseCachedAssetsJson(JSONArray(raw)).filter { record ->
                if (record.isVrmCompanion || record.isAccessoryGlb) {
                    record.localFileName.isNotBlank() && File(modelsDir, record.localFileName).isFile
                } else {
                    record.url.isNotBlank()
                }
            }
        }.getOrDefault(emptyList())
    }

    /**
     * 资产清单同步：GET {BASE_URL}/v1/catalog/manifest.json（免鉴权）。
     * - 3D 资产（vrm / glb）：自动下载缓存到私有目录用于离线加载；
     * - 图片等其它已发布资产：保留完整 url / thumbnail_url / sha256 / size_bytes 供资产库直接展示。
     */
    suspend fun syncManifestAndCache(baseUrl: String, apiKey: String): Result<HubSyncSummary> =
        withContext(Dispatchers.IO) {
            runCatching {
                val manifestUrl = resolveFullUrl(baseUrl, "/v1/catalog/manifest.json")
                val req = buildRequest(manifestUrl, apiKey = null, requireAuth = false).get().build()

                val parsedAssets: List<HubAssetRecord> = client.newCall(req).execute().use { resp ->
                    val body = resp.body?.string().orEmpty()
                    if (resp.code == 404) {
                        return@runCatching HubSyncSummary(
                            assets = loadCachedAssets(),
                            downloadedCount = 0,
                            manifestEmpty = true
                        )
                    }
                    if (!resp.isSuccessful) {
                        error("拉取 manifest.json 失败 (HTTP ${resp.code}): ${extractErrorDetail(body)}")
                    }
                    parseManifestResponse(body)
                }

                val previousById = loadCachedAssets().associateBy { it.id }
                var downloaded = 0
                val syncedList = mutableListOf<HubAssetRecord>()

                for (asset in parsedAssets) {
                    if (asset.isVrmCompanion || asset.isAccessoryGlb) {
                        val safeExt = if (asset.isVrmCompanion) "vrm" else "glb"
                        val safeSlug = asset.id.replace(Regex("[^a-zA-Z0-9_\\-]"), "_")
                            .take(48)
                            .ifBlank { "asset_${asset.url.hashCode().toUInt()}" }
                        val localName = "hub_${safeSlug}.$safeExt"
                        val localFile = File(modelsDir, localName)
                        val prev = previousById[asset.id]

                        val needsDownload = !localFile.isFile ||
                            localFile.length() < 512L ||
                            (!asset.sha256.isNullOrBlank() && prev?.sha256 != asset.sha256) ||
                            (asset.updatedAt.isNotBlank() && prev?.updatedAt != asset.updatedAt) ||
                            (prev?.url != asset.url)

                        val downloadOk = if (needsDownload) {
                            downloadAssetBinary(
                                fullUrl = resolveFullUrl(baseUrl, asset.url),
                                apiKey = apiKey,
                                targetFile = localFile
                            ).also { ok -> if (ok) downloaded++ }
                        } else {
                            true
                        }

                        if (downloadOk && localFile.isFile && localFile.length() >= 512L) {
                            syncedList.add(asset.copy(localFileName = localName))
                        }
                    } else {
                        syncedList.add(asset)
                    }
                }

                saveCachedAssets(syncedList)
                HubSyncSummary(
                    assets = syncedList,
                    downloadedCount = downloaded,
                    manifestEmpty = parsedAssets.isEmpty()
                )
            }
        }

    private fun downloadAssetBinary(fullUrl: String, apiKey: String, targetFile: File): Boolean {
        val tempFile = File(targetFile.parentFile, "${targetFile.name}.part")
        return runCatching {
            val okPublic = attemptDownloadBinary(fullUrl, apiKey = null, requireAuth = false, tempFile = tempFile)
            val ok = if (okPublic) {
                true
            } else {
                attemptDownloadBinary(fullUrl, apiKey = apiKey, requireAuth = true, tempFile = tempFile)
            }
            if (!ok) {
                tempFile.delete()
                return false
            }
            if (targetFile.exists()) targetFile.delete()
            tempFile.renameTo(targetFile)
        }.getOrElse {
            tempFile.delete()
            false
        }
    }

    private fun attemptDownloadBinary(
        fullUrl: String,
        apiKey: String?,
        requireAuth: Boolean,
        tempFile: File
    ): Boolean {
        val req = buildRequest(fullUrl, apiKey = apiKey, requireAuth = requireAuth)
            .header("Accept", "*/*")
            .get()
            .build()
        client.newCall(req).execute().use { resp ->
            if (!resp.isSuccessful) return false
            val body = resp.body ?: return false
            var total = 0L
            val header = ByteArray(4)
            var headerRead = 0
            body.byteStream().use { input ->
                FileOutputStream(tempFile).use { out ->
                    val buf = ByteArray(16 * 1024)
                    while (true) {
                        val n = input.read(buf)
                        if (n <= 0) break
                        if (headerRead < 4) {
                            val take = minOf(4 - headerRead, n)
                            System.arraycopy(buf, 0, header, headerRead, take)
                            headerRead += take
                        }
                        total += n
                        if (total > MAX_ASSET_BYTES) {
                            error("资产超过 120MB 限制")
                        }
                        out.write(buf, 0, n)
                    }
                }
            }
            val validGlbMagic = headerRead == 4 &&
                header[0] == 'g'.code.toByte() &&
                header[1] == 'l'.code.toByte() &&
                header[2] == 'T'.code.toByte() &&
                header[3] == 'F'.code.toByte()
            return validGlbMagic && total >= 512L
        }
    }

    /**
     * 发起三选一生图：POST {BASE_URL}/v1/image/generate（需 Bearer，返回 202）。
     */
    suspend fun startImageGenerate(
        baseUrl: String,
        apiKey: String,
        prompt: String,
        negativePrompt: String = HubGachaUiState.DEFAULT_NEGATIVE_PROMPT,
        aspectRatio: String = "9:16",
        numCandidates: Int = 3,
        steps: Int = 26,
        cfg: Double = 6.0
    ): Result<HubJobState> = withContext(Dispatchers.IO) {
        runCatching {
            val url = resolveFullUrl(baseUrl, "/v1/image/generate")
            val bodyJson = imageGenReqAdapter.toJson(
                HubImageGenerateRequestDto(
                    prompt = prompt.trim(),
                    negativePrompt = negativePrompt.trim(),
                    preset = "illustrious_anime",
                    aspectRatio = aspectRatio.ifBlank { "9:16" },
                    numCandidates = numCandidates.coerceIn(1, 3),
                    steps = steps,
                    cfg = cfg
                )
            )
            postJobJson(url, apiKey, bodyJson)
        }
    }

    suspend fun startVrmReskin(
        baseUrl: String,
        apiKey: String,
        templateId: String,
        prompt: String,
        mode: String = "uv_fast",
        numCandidates: Int = 3
    ): Result<HubJobState> = withContext(Dispatchers.IO) {
        runCatching {
            val url = resolveFullUrl(baseUrl, "/v1/avatar/vrm/reskin")
            val bodyJson = vrmReskinReqAdapter.toJson(
                HubVrmReskinRequestDto(
                    templateId = templateId.ifBlank { HubGachaUiState.DEFAULT_VRM_TEMPLATE_ID },
                    mode = mode,
                    prompt = prompt.trim(),
                    numCandidates = numCandidates.coerceIn(1, 3)
                )
            )
            postJobJson(url, apiKey, bodyJson)
        }
    }

    suspend fun startGlbGenerate(
        baseUrl: String,
        apiKey: String,
        prompt: String,
        attachBone: String?,
        numCandidates: Int = 3
    ): Result<HubJobState> = withContext(Dispatchers.IO) {
        runCatching {
            val url = resolveFullUrl(baseUrl, "/v1/avatar/glb/generate")
            val bodyJson = glbGenReqAdapter.toJson(
                HubGlbGenerateRequestDto(
                    prompt = prompt.trim(),
                    gachaStage = "funnel_2d",
                    numCandidates = numCandidates.coerceIn(1, 3),
                    attachBone = attachBone?.takeIf { it.isNotBlank() }
                )
            )
            postJobJson(url, apiKey, bodyJson)
        }
    }

    private fun postJobJson(url: String, apiKey: String, bodyJson: String): HubJobState {
        val req = buildRequest(url, apiKey = apiKey, requireAuth = true)
            .post(bodyJson.toRequestBody(JSON_MEDIA_TYPE))
            .build()
        client.newCall(req).execute().use { resp ->
            val body = resp.body?.string().orEmpty()
            if (!resp.isSuccessful) {
                error("提交任务失败 (HTTP ${resp.code}): ${extractErrorDetail(body)}")
            }
            val dto = jobAdapter.fromJson(body) ?: error("任务提交返回解析失败")
            return dto.toDomain()
        }
    }

    /**
     * 轮询任务进度：GET {BASE_URL}/v1/jobs/{job_id}（需 Bearer）。
     */
    suspend fun getJobStatus(baseUrl: String, apiKey: String, jobId: String): Result<HubJobState> =
        withContext(Dispatchers.IO) {
            runCatching {
                val url = resolveFullUrl(baseUrl, "/v1/jobs/$jobId")
                val req = buildRequest(url, apiKey = apiKey, requireAuth = true).get().build()
                client.newCall(req).execute().use { resp ->
                    val body = resp.body?.string().orEmpty()
                    if (!resp.isSuccessful) {
                        error("查询任务进度失败 (HTTP ${resp.code}): ${extractErrorDetail(body)}")
                    }
                    val dto = jobAdapter.fromJson(body) ?: error("任务状态解析失败")
                    dto.toDomain(fallbackJobId = jobId)
                }
            }
        }

    /**
     * 拍板入库：POST {BASE_URL}/v1/jobs/{job_id}/commit（需 Bearer）。
     */
    suspend fun commitJobSelection(
        baseUrl: String,
        apiKey: String,
        jobId: String,
        selectedIndex: Int,
        assetName: String?,
        publishToApp: Boolean = true
    ): Result<HubJobState> = withContext(Dispatchers.IO) {
        runCatching {
            val url = resolveFullUrl(baseUrl, "/v1/jobs/$jobId/commit")
            val bodyJson = commitReqAdapter.toJson(
                HubCommitRequestDto(
                    selectedIndex = selectedIndex,
                    assetName = assetName?.trim()?.ifBlank { null },
                    publishToApp = publishToApp
                )
            )
            val req = buildRequest(url, apiKey = apiKey, requireAuth = true)
                .post(bodyJson.toRequestBody(JSON_MEDIA_TYPE))
                .build()
            client.newCall(req).execute().use { resp ->
                val body = resp.body?.string().orEmpty()
                if (!resp.isSuccessful) {
                    error("拍板入库失败 (HTTP ${resp.code}): ${extractErrorDetail(body)}")
                }
                val dto = jobAdapter.fromJson(body) ?: error("入库返回解析失败")
                val domain = dto.toDomain(fallbackJobId = jobId)
                // 如果响应已直接附带 final_asset 但未携带 status 字段，视为已完成
                if (domain.finalAsset != null && dto.status.isNullOrBlank()) {
                    domain.copy(status = "COMPLETED", progress = 1f)
                } else {
                    domain
                }
            }
        }
    }

    /**
     * 取消废稿：DELETE {BASE_URL}/v1/jobs/{job_id}（需 Bearer）。
     */
    suspend fun cancelJob(baseUrl: String, apiKey: String, jobId: String) =
        withContext(Dispatchers.IO) {
            runCatching {
                val url = resolveFullUrl(baseUrl, "/v1/jobs/$jobId")
                val req = buildRequest(url, apiKey = apiKey, requireAuth = true).delete().build()
                client.newCall(req).execute().close()
            }
        }

    /**
     * 加载候选预览图 / 资产库缩略图并解码为 ImageBitmap（带内存缓存）。
     * URL 若已是完整的 http:// 或 https:// 地址直接使用；优先无鉴权直拉，遇到 401/403 自动带 Bearer 重试。
     */
    suspend fun fetchPreviewBitmap(
        baseUrl: String,
        apiKey: String,
        previewPathOrUrl: String
    ): ImageBitmap? = withContext(Dispatchers.IO) {
        val fullUrl = resolveFullUrl(baseUrl, previewPathOrUrl)
        previewCache[fullUrl]?.let { return@withContext it }
        runCatching {
            val publicBitmap = fetchBitmapOnce(fullUrl, apiKey = null, requireAuth = false)
            val img = publicBitmap ?: fetchBitmapOnce(fullUrl, apiKey = apiKey, requireAuth = true)
            if (img != null) {
                previewCache[fullUrl] = img
            }
            img
        }.getOrNull()
    }

    private fun fetchBitmapOnce(
        fullUrl: String,
        apiKey: String?,
        requireAuth: Boolean
    ): ImageBitmap? {
        val req = buildRequest(fullUrl, apiKey = apiKey, requireAuth = requireAuth)
            .header("Accept", "image/*")
            .get()
            .build()
        client.newCall(req).execute().use { resp ->
            if (!resp.isSuccessful) return null
            val bytes = resp.body?.bytes() ?: return null
            val bmp = BitmapFactory.decodeByteArray(bytes, 0, bytes.size) ?: return null
            return bmp.asImageBitmap()
        }
    }

    private fun parseManifestResponse(rawBody: String): List<HubAssetRecord> {
        val trimmed = rawBody.trim()
        val dtos: List<HubAssetDto> = if (trimmed.startsWith("[")) {
            assetListAdapter.fromJson(trimmed).orEmpty()
        } else {
            val manifest = manifestAdapter.fromJson(trimmed)
            manifest?.assets ?: manifest?.items ?: emptyList()
        }
        return dtos.mapNotNull { it.toDomain() }
    }

    private fun HubAssetDto.toDomain(): HubAssetRecord? {
        val resolvedUrl = url?.trim()?.ifBlank { null }
            ?: downloadUrl?.trim()?.ifBlank { null }
            ?: fileUrl?.trim()?.ifBlank { null }
            ?: return null

        val lowerUrl = resolvedUrl.lowercase(Locale.ROOT)
        val resolvedFormat = format?.trim()?.lowercase(Locale.ROOT)?.ifBlank { null } ?: when {
            lowerUrl.endsWith(".vrm") -> "vrm"
            lowerUrl.endsWith(".glb") -> "glb"
            lowerUrl.endsWith(".png") -> "png"
            lowerUrl.endsWith(".webp") -> "webp"
            lowerUrl.endsWith(".jpg") || lowerUrl.endsWith(".jpeg") -> "jpg"
            else -> ""
        }

        val resolvedId = id?.trim()?.ifBlank { null }
            ?: legacyAssetId?.trim()?.ifBlank { null }
            ?: resolvedUrl.substringAfterLast('/').substringBeforeLast('.')

        val resolvedName = name?.trim()?.ifBlank { null }
            ?: legacyAssetName?.trim()?.ifBlank { null }
            ?: title?.trim()?.ifBlank { null }
            ?: resolvedId

        val resolvedType = assetType?.trim()?.ifBlank { null }
            ?: legacyType?.trim()?.ifBlank { null }
            ?: kind?.trim()?.ifBlank { null }
            ?: when (resolvedFormat) {
                "vrm" -> "avatar_vrm"
                "glb" -> "accessory_glb"
                else -> "image"
            }

        val resolvedThumb = thumbnailUrl?.trim()?.ifBlank { null }
            ?: previewUrl?.trim()?.ifBlank { null }

        val offsetList = renderHints?.offset ?: renderHints?.position
        val rotList = renderHints?.rotation
        val hints = HubRenderHints(
            attachBone = renderHints?.attachBone?.trim()?.ifBlank { null }
                ?: attachBone?.trim()?.ifBlank { null },
            scale = renderHints?.scale,
            offsetX = offsetList?.getOrNull(0) ?: 0f,
            offsetY = offsetList?.getOrNull(1) ?: 0f,
            offsetZ = offsetList?.getOrNull(2) ?: 0f,
            rotX = rotList?.getOrNull(0) ?: 0f,
            rotY = rotList?.getOrNull(1) ?: 0f,
            rotZ = rotList?.getOrNull(2) ?: 0f
        )

        return HubAssetRecord(
            id = resolvedId,
            name = resolvedName,
            format = resolvedFormat,
            assetType = resolvedType,
            url = resolvedUrl,
            thumbnailUrl = resolvedThumb,
            sha256 = sha256?.trim()?.ifBlank { null },
            sizeBytes = sizeBytes ?: 0L,
            renderHints = hints,
            updatedAt = updatedAt?.trim()?.ifBlank { null } ?: createdAt?.trim().orEmpty()
        )
    }

    private fun HubJobResponseDto.toDomain(fallbackJobId: String = ""): HubJobState {
        val resolvedJobId = jobId?.trim()?.ifBlank { null }
            ?: legacyId?.trim()?.ifBlank { null }
            ?: fallbackJobId
        val resolvedStatus = (status ?: "QUEUED").trim().uppercase(Locale.ROOT)
        val rawProgress = (progress ?: 0.0).toFloat()
        val normalizedProgress = if (rawProgress > 1f) {
            (rawProgress / 100f).coerceIn(0f, 1f)
        } else {
            rawProgress.coerceIn(0f, 1f)
        }
        val resolvedMessage = message?.trim()?.ifBlank { null }
            ?: stage?.trim()?.ifBlank { null }
            ?: detail?.trim().orEmpty()

        val resolvedFinalAsset = finalAsset?.toDomain()
        val resolvedPublishedId = resolvedFinalAsset?.id
            ?: legacyAssetId?.trim()?.ifBlank { null }

        val mappedCandidates = candidates.orEmpty().mapIndexedNotNull { pos, c ->
            val preview = c.previewUrl?.trim()?.ifBlank { null }
                ?: c.fullUrl?.trim()?.ifBlank { null }
                ?: c.legacyUrl?.trim()?.ifBlank { null }
                ?: c.legacyImageUrl?.trim()?.ifBlank { null }
                ?: return@mapIndexedNotNull null
            val idx = c.index ?: pos
            HubJobCandidate(
                index = idx,
                previewUrl = preview,
                fullUrl = c.fullUrl?.trim()?.ifBlank { null },
                seed = c.seed,
                width = c.width ?: 0,
                height = c.height ?: 0,
                label = c.label?.trim()?.ifBlank { null } ?: "方案 ${idx + 1}"
            )
        }

        return HubJobState(
            jobId = resolvedJobId,
            status = resolvedStatus,
            progress = normalizedProgress,
            message = resolvedMessage,
            error = error?.trim()?.ifBlank { null },
            candidates = mappedCandidates,
            selectedIndex = selectedIndex,
            finalAsset = resolvedFinalAsset,
            publishedAssetId = resolvedPublishedId
        )
    }

    private fun saveCachedAssets(records: List<HubAssetRecord>) {
        val arr = JSONArray()
        records.forEach { rec ->
            arr.put(
                JSONObject().apply {
                    put("id", rec.id)
                    put("name", rec.name)
                    put("format", rec.format)
                    put("assetType", rec.assetType)
                    put("url", rec.url)
                    put("thumbnailUrl", rec.thumbnailUrl ?: JSONObject.NULL)
                    put("sha256", rec.sha256 ?: JSONObject.NULL)
                    put("sizeBytes", rec.sizeBytes)
                    put("localFileName", rec.localFileName)
                    put("updatedAt", rec.updatedAt)
                    put(
                        "renderHints",
                        JSONObject().apply {
                            put("attachBone", rec.renderHints.attachBone ?: JSONObject.NULL)
                            if (rec.renderHints.scale != null) put("scale", rec.renderHints.scale.toDouble())
                            put("offsetX", rec.renderHints.offsetX.toDouble())
                            put("offsetY", rec.renderHints.offsetY.toDouble())
                            put("offsetZ", rec.renderHints.offsetZ.toDouble())
                            put("rotX", rec.renderHints.rotX.toDouble())
                            put("rotY", rec.renderHints.rotY.toDouble())
                            put("rotZ", rec.renderHints.rotZ.toDouble())
                        }
                    )
                }
            )
        }
        manifestCacheFile.writeText(arr.toString(2), Charsets.UTF_8)
    }

    private fun parseCachedAssetsJson(arr: JSONArray): List<HubAssetRecord> = buildList {
        for (i in 0 until arr.length()) {
            val obj = arr.optJSONObject(i) ?: continue
            val h = obj.optJSONObject("renderHints")
            val hints = HubRenderHints(
                attachBone = h?.optString("attachBone")?.takeIf { it.isNotBlank() && it != "null" },
                scale = if (h != null && h.has("scale") && !h.isNull("scale")) h.optDouble("scale").toFloat() else null,
                offsetX = h?.optDouble("offsetX", 0.0)?.toFloat() ?: 0f,
                offsetY = h?.optDouble("offsetY", 0.0)?.toFloat() ?: 0f,
                offsetZ = h?.optDouble("offsetZ", 0.0)?.toFloat() ?: 0f,
                rotX = h?.optDouble("rotX", 0.0)?.toFloat() ?: 0f,
                rotY = h?.optDouble("rotY", 0.0)?.toFloat() ?: 0f,
                rotZ = h?.optDouble("rotZ", 0.0)?.toFloat() ?: 0f
            )
            val thumb = obj.optString("thumbnailUrl").takeIf { it.isNotBlank() && it != "null" }
                ?: obj.optString("previewUrl").takeIf { it.isNotBlank() && it != "null" }
            add(
                HubAssetRecord(
                    id = obj.optString("id"),
                    name = obj.optString("name"),
                    format = obj.optString("format"),
                    assetType = obj.optString("assetType"),
                    url = obj.optString("url"),
                    thumbnailUrl = thumb,
                    sha256 = obj.optString("sha256").takeIf { it.isNotBlank() && it != "null" },
                    sizeBytes = obj.optLong("sizeBytes", 0L),
                    localFileName = obj.optString("localFileName"),
                    renderHints = hints,
                    updatedAt = obj.optString("updatedAt")
                )
            )
        }
    }

    private fun extractErrorDetail(body: String): String {
        return runCatching {
            val obj = JSONObject(body)
            obj.optString("detail").ifBlank { obj.optString("message").ifBlank { body.take(180) } }
        }.getOrDefault(body.take(180))
    }

    companion object {
        const val DEFAULT_HUB_BASE_URL = ""
        const val DEFAULT_HUB_API_KEY = ""
        const val ROOT_DIR_NAME = "hub_cache"
        const val MODELS_DIR_NAME = "models"
        private const val MANIFEST_CACHE_FILE = "manifest_cache.json"
        private const val MAX_ASSET_BYTES = 120L * 1024L * 1024L
        private val JSON_MEDIA_TYPE = "application/json; charset=utf-8".toMediaType()
    }
}
