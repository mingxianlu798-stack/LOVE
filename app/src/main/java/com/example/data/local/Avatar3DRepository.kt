package com.example.data.local

import android.content.Context
import android.net.Uri
import android.provider.OpenableColumns
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.io.FileOutputStream
import java.util.Locale

data class Imported3DModelRecord(
    val id: String,
    val displayName: String,
    val tagline: String,
    val fileName: String,
    val format: String, // "VRM" or "GLB"
    val importedAt: Long
)

/**
 * 外部导入 3D 模型持久化仓库（应用私有 filesDir/avatars_3d/，覆盖升级不丢失）：
 * - 零广域存储权限：全程通过 Android SAF ContentResolver 流式读取；
 * - 严格魔数校验：仅接受标准二进制 glTF/VRM 文件（前 4 字节为 "glTF"），限制单文件 <= 80MB。
 */
class Avatar3DRepository(private val context: Context) {

    private val storageDir: File
        get() = File(context.filesDir, DIR_NAME).apply { mkdirs() }

    private val catalogFile: File
        get() = File(storageDir, CATALOG_FILE_NAME)

    fun loadImportedModels(): List<Imported3DModelRecord> {
        val file = catalogFile
        if (!file.exists()) return emptyList()
        return runCatching {
            val raw = file.readText(Charsets.UTF_8)
            val arr = JSONArray(raw)
            buildList {
                for (i in 0 until arr.length()) {
                    val obj = arr.optJSONObject(i) ?: continue
                    val id = obj.optString("id").trim()
                    val fileName = obj.optString("fileName").trim()
                    if (id.isEmpty() || fileName.isEmpty()) continue
                    val target = File(storageDir, fileName)
                    if (!target.exists()) continue
                    add(
                        Imported3DModelRecord(
                            id = id,
                            displayName = obj.optString("displayName").ifBlank { id },
                            tagline = obj.optString("tagline").ifBlank { "外部导入的 3D 模型" },
                            fileName = fileName,
                            format = obj.optString("format").ifBlank { "VRM" },
                            importedAt = obj.optLong("importedAt", 0L)
                        )
                    )
                }
            }
        }.getOrDefault(emptyList())
    }

    suspend fun importModelFromUri(uri: Uri): Result<Imported3DModelRecord> = withContext(Dispatchers.IO) {
        runCatching {
            val originalName = queryDisplayName(uri) ?: "custom_avatar.vrm"
            val lower = originalName.lowercase(Locale.ROOT)
            val ext = when {
                lower.endsWith(".vrm") -> "vrm"
                lower.endsWith(".glb") -> "glb"
                else -> "vrm"
            }
            val baseTitle = originalName
                .substringBeforeLast('.', originalName)
                .replace(Regex("[\\r\\n\\t]+"), " ")
                .trim()
                .take(18)
                .ifBlank { "自定义 3D 拾月" }

            val id = "user_3d_${System.currentTimeMillis()}"
            val targetFileName = "$id.$ext"
            val targetFile = File(storageDir, targetFileName)

            val inputStream = context.contentResolver.openInputStream(uri)
                ?: throw IllegalStateException("无法读取所选文件，请重新选择 .vrm 或 .glb 文件")

            var totalBytes = 0L
            val header = ByteArray(4)
            var headerRead = 0

            inputStream.use { input ->
                FileOutputStream(targetFile).use { output ->
                    val buffer = ByteArray(16 * 1024)
                    while (true) {
                        val read = input.read(buffer)
                        if (read <= 0) break
                        if (headerRead < 4) {
                            val need = minOf(4 - headerRead, read)
                            System.arraycopy(buffer, 0, header, headerRead, need)
                            headerRead += need
                        }
                        totalBytes += read
                        if (totalBytes > MAX_MODEL_BYTES) {
                            targetFile.delete()
                            throw IllegalArgumentException("模型文件超过 80MB 上限，建议压缩贴图后再导入")
                        }
                        output.write(buffer, 0, read)
                    }
                }
            }

            val isValidMagic = headerRead == 4 &&
                header[0] == 'g'.code.toByte() &&
                header[1] == 'l'.code.toByte() &&
                header[2] == 'T'.code.toByte() &&
                header[3] == 'F'.code.toByte()

            if (!isValidMagic || totalBytes < 512L) {
                targetFile.delete()
                throw IllegalArgumentException("文件格式校验未通过：请选择标准的二进制 .vrm 或 .glb 3D 模型文件")
            }

            val format = ext.uppercase(Locale.ROOT)
            val record = Imported3DModelRecord(
                id = id,
                displayName = baseTitle,
                tagline = if (format == "VRM") "已导入 3D VRM 骨骼模型（眨眼/物理/表情）" else "已导入 3D GLB 模型（半身实时渲染）",
                fileName = targetFileName,
                format = format,
                importedAt = System.currentTimeMillis()
            )

            val updated = loadImportedModels().filterNot { it.id == record.id } + record
            saveCatalog(updated)
            record
        }
    }

    suspend fun deleteImportedModel(id: String): Boolean = withContext(Dispatchers.IO) {
        val existing = loadImportedModels()
        val target = existing.find { it.id == id } ?: return@withContext false
        runCatching { File(storageDir, target.fileName).delete() }
        saveCatalog(existing.filterNot { it.id == id })
        true
    }

    private fun saveCatalog(records: List<Imported3DModelRecord>) {
        val arr = JSONArray()
        records.forEach { rec ->
            arr.put(
                JSONObject().apply {
                    put("id", rec.id)
                    put("displayName", rec.displayName)
                    put("tagline", rec.tagline)
                    put("fileName", rec.fileName)
                    put("format", rec.format)
                    put("importedAt", rec.importedAt)
                }
            )
        }
        catalogFile.writeText(arr.toString(2), Charsets.UTF_8)
    }

    private fun queryDisplayName(uri: Uri): String? {
        return runCatching {
            context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)
                ?.use { cursor ->
                    val idx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                    if (idx >= 0 && cursor.moveToFirst()) cursor.getString(idx) else null
                }
        }.getOrNull()
    }

    companion object {
        const val DIR_NAME = "avatars_3d"
        private const val CATALOG_FILE_NAME = "imported_3d_catalog.json"
        private const val MAX_MODEL_BYTES = 80L * 1024L * 1024L
    }
}
