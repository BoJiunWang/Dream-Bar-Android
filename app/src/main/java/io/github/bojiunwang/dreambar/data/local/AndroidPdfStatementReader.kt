package io.github.bojiunwang.dreambar.data.local

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.pdf.LoadParams
import android.graphics.pdf.PdfRenderer
import android.net.Uri
import android.os.ParcelFileDescriptor
import android.provider.OpenableColumns
import android.util.Log
import io.github.bojiunwang.dreambar.domain.engine.StatementReconciliationEngine
import io.github.bojiunwang.dreambar.domain.model.PdfOpenResult
import io.github.bojiunwang.dreambar.domain.model.RenderedStatementPage
import io.github.bojiunwang.dreambar.domain.model.StatementImportErrorReason
import io.github.bojiunwang.dreambar.domain.model.StatementImportException
import io.github.bojiunwang.dreambar.domain.model.StatementPdfPagePreview
import io.github.bojiunwang.dreambar.domain.model.StatementPdfReader
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import java.util.UUID
import kotlin.math.roundToInt

/**
 * 檔案層級：Data / Android 15+ 原生 PDF 解鎖、縮圖算繪與文字提取轉接層
 * 套用模式：Adapter Pattern + Resource-Safe Session Management
 * 原生 API：`android.graphics.pdf.PdfRenderer`、`LoadParams.Builder().setPassword(...)`、`PdfRenderer.Page.textContents`
 *
 * 為什麼這樣設計（Why）：
 * 1. 本專案 `minSdk = 35`（Android 15），系統原生 `PdfRenderer` 已內建密碼加密 PDF 解鎖與頁面文字提取，
 *    無須引入肥大的第三方 PDF 套件（可省下超過 10MB APK 體積），效能與相容性亦由系統層保證。
 * 2. 外部 Email／雲端硬碟 App 傳來的 `content://` URI 有時不支援隨機存取或短暫授權失效，因此先安全複製到
 *    App 私有暫存目錄 `cacheDir/statement_import/`，於對話框關閉或解鎖重選時徹底清除暫存檔與密碼記憶體，
 *    堅守財務隱私最高原則。
 */
class AndroidPdfStatementReader(
    private val context: Context
) : StatementPdfReader {

    private val mutex = Mutex()
    private var cachedPdfFile: File? = null
    private var currentFileName: String = DEFAULT_PDF_NAME
    private var activePassword: String? = null

    override suspend fun loadDocumentFromUri(uri: Uri): PdfOpenResult = withContext(Dispatchers.IO) {
        mutex.withLock {
            cleanupLocked()
            val displayName = resolveDisplayName(uri)
            val tempFile = try {
                copyUriToPrivateCache(uri)
            } catch (e: StatementImportException) {
                return@withContext PdfOpenResult.Failed(reason = e.reason, detail = e.cause?.localizedMessage)
            } ?: return@withContext PdfOpenResult.Failed(StatementImportErrorReason.CANNOT_READ_FILE)

            cachedPdfFile = tempFile
            currentFileName = displayName
            activePassword = null

            openCachedFileLocked(password = null, isRetryAttempt = false)
        }
    }

    override suspend fun unlockWithPassword(password: String): PdfOpenResult = withContext(Dispatchers.IO) {
        mutex.withLock {
            if (cachedPdfFile?.exists() != true) {
                return@withContext PdfOpenResult.Failed(StatementImportErrorReason.CACHE_EXPIRED)
            }
            openCachedFileLocked(password = password, isRetryAttempt = true)
        }
    }

    override suspend fun renderPagesForAi(pageIndices: List<Int>): List<RenderedStatementPage> =
        withContext(Dispatchers.IO) {
            mutex.withLock {
                val file = cachedPdfFile?.takeIf { it.exists() }
                    ?: throw IllegalStateException("PDF file is no longer cached.")
                val uniqueSorted = pageIndices
                    .distinct()
                    .sorted()
                    .take(StatementReconciliationEngine.MAX_SELECTABLE_PAGES)
                if (uniqueSorted.isEmpty()) return@withContext emptyList()

                val pfd = ParcelFileDescriptor.open(file, ParcelFileDescriptor.MODE_READ_ONLY)
                pfd.use { descriptor ->
                    val renderer = createRenderer(descriptor, activePassword)
                    renderer.use { pdf ->
                        uniqueSorted.mapNotNull { index ->
                            if (index !in 0 until pdf.pageCount) return@mapNotNull null
                            pdf.openPage(index).use { page ->
                                val bitmap = renderPageBitmap(page, targetWidthPx = AI_RENDER_WIDTH_PX)
                                val extractedText = extractPageTextSafely(page)
                                RenderedStatementPage(
                                    pageIndex = index,
                                    bitmap = bitmap,
                                    extractedTextHint = extractedText
                                )
                            }
                        }
                    }
                }
            }
        }

    override fun clearSession() {
        val toDelete = cachedPdfFile
        cachedPdfFile = null
        activePassword = null
        currentFileName = DEFAULT_PDF_NAME
        deleteQuietly(toDelete)
    }

    private fun cleanupLocked() {
        val toDelete = cachedPdfFile
        cachedPdfFile = null
        activePassword = null
        currentFileName = DEFAULT_PDF_NAME
        deleteQuietly(toDelete)
    }

    private fun deleteQuietly(file: File?) {
        if (file == null) return
        try {
            file.delete()
        } catch (_: Exception) {
            // 暫存清理失敗不中斷主流程，系統會在快取空間吃緊時自動回收
        }
    }

    private fun openCachedFileLocked(password: String?, isRetryAttempt: Boolean): PdfOpenResult {
        val file = cachedPdfFile ?: return PdfOpenResult.Failed(StatementImportErrorReason.CACHE_EXPIRED)
        return try {
            val pfd = ParcelFileDescriptor.open(file, ParcelFileDescriptor.MODE_READ_ONLY)
            pfd.use { descriptor ->
                val renderer = createRenderer(descriptor, password)
                renderer.use { pdf ->
                    val count = pdf.pageCount
                    if (count <= 0) {
                        return PdfOpenResult.Failed(StatementImportErrorReason.EMPTY_PDF)
                    }
                    // 解鎖成功後僅暫存於記憶體，供後續選頁算繪高解析度影像使用，關閉即清除
                    activePassword = password
                    val thumbnails = (0 until count).map { idx ->
                        pdf.openPage(idx).use { page ->
                            val thumb = runCatching {
                                renderPageBitmap(page, targetWidthPx = THUMBNAIL_WIDTH_PX)
                            }.getOrNull()
                            StatementPdfPagePreview(
                                pageIndex = idx,
                                widthPx = page.width,
                                heightPx = page.height,
                                thumbnail = thumb
                            )
                        }
                    }
                    PdfOpenResult.Opened(
                        fileName = currentFileName,
                        pageCount = count,
                        thumbnails = thumbnails
                    )
                }
            }
        } catch (_: SecurityException) {
            // Android 15+ PdfRenderer 遇到加密 PDF 且未提供密碼或密碼不符時固定拋出 SecurityException
            PdfOpenResult.PasswordRequired(
                fileName = currentFileName,
                wrongPasswordAttempt = isRetryAttempt
            )
        } catch (e: Exception) {
            Log.e(TAG, "Failed to open PDF statement", e)
            PdfOpenResult.Failed(StatementImportErrorReason.CORRUPTED_PDF, detail = e.localizedMessage)
        }
    }

    /**
     * 使用 Android 15+（API 35）原生 `LoadParams` 建立支援密碼解鎖的 `PdfRenderer`。
     */
    private fun createRenderer(
        descriptor: ParcelFileDescriptor,
        password: String?
    ): PdfRenderer {
        val params = LoadParams.Builder()
            .setPassword(password)
            .build()
        return PdfRenderer(descriptor, params)
    }

    /**
     * 將單頁 PDF 算繪至純白底色的 Bitmap（避免透明底在深色模式下導致文字反白不可見）。
     */
    private fun renderPageBitmap(
        page: PdfRenderer.Page,
        targetWidthPx: Int
    ): Bitmap {
        val safePageW = page.width.coerceAtLeast(1)
        val safePageH = page.height.coerceAtLeast(1)
        val scale = targetWidthPx.toFloat() / safePageW.toFloat()
        val width = targetWidthPx.coerceIn(120, MAX_RENDER_DIMENSION_PX)
        val height = (safePageH * scale).roundToInt().coerceIn(120, MAX_RENDER_DIMENSION_PX)

        val bitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
        Canvas(bitmap).drawColor(Color.WHITE)
        page.render(bitmap, null, null, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY)
        return bitmap
    }

    /**
     * 利用 Android 15+ 原生 `page.textContents` 擷取頁面內嵌文字作為 Gemini 雙重對照提示，
     * 並將長度收斂至安全上限以節省輸入 Token。
     */
    private fun extractPageTextSafely(page: PdfRenderer.Page): String = runCatching {
        page.textContents
            .joinToString(separator = "\n") { it.text.trim() }
            .trim()
            .take(MAX_TEXT_HINT_CHARS_PER_PAGE)
    }.getOrDefault("")

    private fun resolveDisplayName(uri: Uri): String {
        val queriedName = runCatching {
            context.contentResolver.query(
                uri,
                arrayOf(OpenableColumns.DISPLAY_NAME),
                null,
                null,
                null
            )?.use { cursor ->
                if (cursor.moveToFirst()) {
                    val idx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                    if (idx >= 0) cursor.getString(idx)?.trim() else null
                } else null
            }
        }.getOrNull()
        if (!queriedName.isNullOrEmpty()) return queriedName
        return uri.lastPathSegment?.substringAfterLast('/')?.takeIf { it.isNotBlank() }
            ?: DEFAULT_PDF_NAME
    }

    private fun copyUriToPrivateCache(uri: Uri): File? {
        if (!uri.scheme.equals("content", ignoreCase = true)) {
            Log.w(TAG, "Rejected non-content PDF URI scheme: ${uri.scheme}")
            return null
        }
        return try {
            val dir = File(context.cacheDir, CACHE_DIR_NAME).apply { mkdirs() }
            // 清理可能殘留的舊暫存檔，避免佔用使用者空間或殘留敏感帳單
            dir.listFiles()?.forEach { old -> deleteQuietly(old) }

            val target = File(dir, "stmt_${UUID.randomUUID()}.pdf")
            context.contentResolver.openInputStream(uri)?.use { input ->
                FileOutputStream(target).use { output ->
                    val buffer = ByteArray(16 * 1024)
                    var totalBytes = 0L
                    while (true) {
                        val read = input.read(buffer)
                        if (read <= 0) break
                        totalBytes += read
                        if (totalBytes > MAX_PDF_FILE_BYTES) {
                            deleteQuietly(target)
                            throw StatementImportException(StatementImportErrorReason.FILE_TOO_LARGE)
                        }
                        output.write(buffer, 0, read)
                    }
                }
            } ?: return null
            if (target.length() <= 0L) {
                deleteQuietly(target)
                return null
            }
            target
        } catch (e: StatementImportException) {
            throw e
        } catch (e: Exception) {
            Log.e(TAG, "Failed to copy PDF URI into private cache", e)
            null
        }
    }

    companion object {
        private const val TAG = "AndroidPdfStatement"
        private const val CACHE_DIR_NAME = "statement_import"
        private const val DEFAULT_PDF_NAME = "statement.pdf"
        private const val THUMBNAIL_WIDTH_PX = 280
        private const val AI_RENDER_WIDTH_PX = 1280
        private const val MAX_RENDER_DIMENSION_PX = 2200
        private const val MAX_TEXT_HINT_CHARS_PER_PAGE = 4_500
        private const val MAX_PDF_FILE_BYTES = 40L * 1024L * 1024L
    }
}
