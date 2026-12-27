package com.galaxymode.basicwidget

import android.content.Context
import android.graphics.*
import android.media.ExifInterface
import android.media.Image
import android.media.MediaCodec
import android.media.MediaCodecInfo
import android.media.MediaExtractor
import android.media.MediaFormat
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.os.Build
import android.os.SystemClock
import java.io.ByteArrayOutputStream
import java.io.File
import java.util.Locale
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

data class MediaWidgetConfig(
    val mediaType: String = "none",     // "none", "photo", "video"
    val videoSpeed: Float = 1.0f,       // 0.25f .. 4.0f
    val cornerRadiusDp: Float = 26f,    // 0f .. 90f
    val isPlaying: Boolean = true,
    val cropMode: String = "fill",      // "fill" | "fit"
    val removePhotoBg: Boolean = false, // убрать фон с фото (оставить только объект)
    val frameCount: Int = 0,
    val videoDurationMs: Long = 0L,
    val mediaVersion: Long = 0L
)

data class MediaExtractionResult(
    val frameCount: Int,
    val durationMs: Long,
    val error: String? = null
)

object MediaWidgetRenderer {

    const val TARGET_FPS = 30
    const val MAX_DURATION_MS = 15_000L
    const val MAX_FRAMES = (MAX_DURATION_MS / 1000L * TARGET_FPS).toInt() // 450 кадров
    private const val PREFS_NAME = "basic_media_widget"
    private const val PHOTO_FILE_NAME = "media_widget_photo.jpg"
    private const val PHOTO_CUTOUT_FILE_NAME = "media_widget_photo_cutout.png"
    private const val FRAMES_DIR_NAME = "media_widget_frames"
    private const val FRAMES_TMP_DIR_NAME = "media_widget_frames_tmp"
    private const val FRAME_EXTRACT_MAX_SIDE = 540
    private const val PHOTO_MAX_SIDE = 1080
    private const val JPEG_QUALITY_FRAME = 84

    fun saveConfig(context: Context, cfg: MediaWidgetConfig) {
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE).edit()
            .putString("mediaType", cfg.mediaType)
            .putFloat("videoSpeed", cfg.videoSpeed)
            .putFloat("cornerRadiusDp", cfg.cornerRadiusDp)
            .putBoolean("isPlaying", cfg.isPlaying)
            .putString("cropMode", cfg.cropMode)
            .putBoolean("removePhotoBg", cfg.removePhotoBg)
            .putInt("frameCount", cfg.frameCount)
            .putLong("videoDurationMs", cfg.videoDurationMs)
            .putLong("mediaVersion", cfg.mediaVersion)
            .apply()
    }

    fun loadConfig(context: Context): MediaWidgetConfig {
        val p = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        return MediaWidgetConfig(
            mediaType = p.getString("mediaType", "none") ?: "none",
            videoSpeed = p.getFloat("videoSpeed", 1.0f).coerceIn(0.25f, 4.0f),
            cornerRadiusDp = p.getFloat("cornerRadiusDp", 26f).coerceIn(0f, 90f),
            isPlaying = p.getBoolean("isPlaying", true),
            cropMode = p.getString("cropMode", "fill") ?: "fill",
            removePhotoBg = p.getBoolean("removePhotoBg", false),
            frameCount = p.getInt("frameCount", 0),
            videoDurationMs = p.getLong("videoDurationMs", 0L),
            mediaVersion = p.getLong("mediaVersion", 0L)
        )
    }

    fun getPhotoFile(context: Context): File = File(context.filesDir, PHOTO_FILE_NAME)

    fun getPhotoCutoutFile(context: Context): File = File(context.filesDir, PHOTO_CUTOUT_FILE_NAME)

    fun getFramesDir(context: Context): File = File(context.filesDir, FRAMES_DIR_NAME)

    fun getFrameFile(context: Context, index: Int): File {
        val name = String.format(Locale.US, "frame_%04d.jpg", index)
        return File(getFramesDir(context), name)
    }

    fun hasPhotoCutout(context: Context): Boolean = getPhotoCutoutFile(context).exists()

    fun hasFrames(context: Context, expectedCount: Int): Boolean {
        if (expectedCount <= 0) return false
        return getFrameFile(context, 0).exists()
    }

    fun clearAllMedia(context: Context) {
        getPhotoFile(context).delete()
        getPhotoCutoutFile(context).delete()
        getFramesDir(context).deleteRecursively()
        File(context.filesDir, FRAMES_TMP_DIR_NAME).deleteRecursively()
    }

    fun loadPhotoBitmap(context: Context): Bitmap? {
        val file = getPhotoFile(context)
        return if (file.exists()) BitmapFactory.decodeFile(file.absolutePath) else null
    }

    fun loadPhotoCutoutBitmap(context: Context): Bitmap? {
        val file = getPhotoCutoutFile(context)
        return if (file.exists()) BitmapFactory.decodeFile(file.absolutePath) else null
    }

    fun savePhotoCutout(context: Context, bitmap: Bitmap): Boolean {
        val dest = getPhotoCutoutFile(context)
        return try {
            dest.outputStream().use { out ->
                bitmap.compress(Bitmap.CompressFormat.PNG, 100, out)
            }
            dest.exists() && dest.length() > 0L
        } catch (_: Exception) {
            false
        }
    }

    fun trimTransparentBounds(source: Bitmap): Bitmap? {
        val w = source.width
        val h = source.height
        if (w <= 0 || h <= 0) return null

        val pixels = IntArray(w * h)
        source.getPixels(pixels, 0, w, 0, 0, w, h)

        var minX = w
        var minY = h
        var maxX = -1
        var maxY = -1

        for (y in 0 until h) {
            val rowOffset = y * w
            for (x in 0 until w) {
                if ((pixels[rowOffset + x] ushr 24) > 20) {
                    if (x < minX) minX = x
                    if (x > maxX) maxX = x
                    if (y < minY) minY = y
                    if (y > maxY) maxY = y
                }
            }
        }

        if (maxX < minX || maxY < minY) return null

        val cw = maxX - minX + 1
        val ch = maxY - minY + 1
        val pad = (max(cw, ch) * 0.02f).roundToInt()
        val x0 = (minX - pad).coerceAtLeast(0)
        val y0 = (minY - pad).coerceAtLeast(0)
        val x1 = (maxX + pad + 1).coerceAtMost(w)
        val y1 = (maxY + pad + 1).coerceAtMost(h)

        return Bitmap.createBitmap(
            source,
            x0,
            y0,
            (x1 - x0).coerceAtLeast(1),
            (y1 - y0).coerceAtLeast(1)
        )
    }

    fun loadFrameBitmap(context: Context, index: Int): Bitmap? {
        val file = getFrameFile(context, index)
        return if (file.exists()) BitmapFactory.decodeFile(file.absolutePath) else null
    }

    fun savePhotoFromUri(context: Context, uri: Uri): Boolean {
        val tempFile = File(context.cacheDir, "media_photo_tmp.img")
        return try {
            val copied = context.contentResolver.openInputStream(uri)?.use { input ->
                tempFile.outputStream().use { output ->
                    input.copyTo(output)
                }
                true
            } ?: false
            if (!copied || !tempFile.exists() || tempFile.length() == 0L) return false

            val rotation = try {
                val exif = ExifInterface(tempFile.absolutePath)
                when (exif.getAttributeInt(ExifInterface.TAG_ORIENTATION, ExifInterface.ORIENTATION_NORMAL)) {
                    ExifInterface.ORIENTATION_ROTATE_90 -> 90f
                    ExifInterface.ORIENTATION_ROTATE_180 -> 180f
                    ExifInterface.ORIENTATION_ROTATE_270 -> 270f
                    else -> 0f
                }
            } catch (_: Exception) {
                0f
            }

            val boundsOpts = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            BitmapFactory.decodeFile(tempFile.absolutePath, boundsOpts)
            if (boundsOpts.outWidth <= 0 || boundsOpts.outHeight <= 0) return false

            val sampleSize = computeInSampleSize(boundsOpts.outWidth, boundsOpts.outHeight, PHOTO_MAX_SIDE)
            val decodeOpts = BitmapFactory.Options().apply {
                inSampleSize = sampleSize
                inPreferredConfig = Bitmap.Config.ARGB_8888
            }
            val decoded = BitmapFactory.decodeFile(tempFile.absolutePath, decodeOpts) ?: return false

            val processed = transformAndScale(decoded, PHOTO_MAX_SIDE, rotation)
            if (processed !== decoded) decoded.recycle()

            val dest = getPhotoFile(context)
            dest.outputStream().use { out ->
                processed.compress(Bitmap.CompressFormat.JPEG, 92, out)
            }
            processed.recycle()
            getPhotoCutoutFile(context).delete()
            getFramesDir(context).deleteRecursively()
            dest.exists() && dest.length() > 0L
        } catch (_: Exception) {
            false
        } finally {
            tempFile.delete()
        }
    }

    private fun copyUriToTempFile(context: Context, uri: Uri, dest: File): Boolean {
        return try {
            context.contentResolver.openInputStream(uri)?.use { input ->
                dest.outputStream().use { output ->
                    input.copyTo(output)
                }
                dest.exists() && dest.length() > 0L
            } ?: false
        } catch (_: Exception) {
            false
        }
    }

    fun extractVideoFrames(
        context: Context,
        uri: Uri,
        isCancelled: () -> Boolean = { false },
        onProgress: (progress: Float, saved: Int, total: Int) -> Unit = { _, _, _ -> }
    ): MediaExtractionResult {
        val tempVideo = File(context.cacheDir, "media_video_tmp.mp4")
        val tmpDir = File(context.filesDir, FRAMES_TMP_DIR_NAME)

        try {
            tmpDir.deleteRecursively()
            tmpDir.mkdirs()

            var localPath: String? = null
            var meta = readVideoMetadata(context, uri, null)
            if (meta == null) {
                if (!copyUriToTempFile(context, uri, tempVideo)) {
                    return MediaExtractionResult(0, 0L, "Не удалось открыть файл видео")
                }
                localPath = tempVideo.absolutePath
                meta = readVideoMetadata(context, null, localPath)
            }

            if (meta == null) {
                return MediaExtractionResult(0, 0L, "Неподдерживаемый формат видео")
            }

            val rawDurationMs = meta.first
            val rotation = meta.second
            val hasKnownDuration = rawDurationMs > 0L
            val cappedDurationMs = if (hasKnownDuration) {
                rawDurationMs.coerceIn(100L, MAX_DURATION_MS)
            } else {
                MAX_DURATION_MS
            }
            val expectedFrames = ((cappedDurationMs / 1000.0) * TARGET_FPS).roundToInt()
                .coerceIn(1, MAX_FRAMES)

            // 1. Быстрый декодер MediaCodec (сетка ровно 30 FPS)
            var savedCount = try {
                extractWithMediaCodec(
                    context = context,
                    uri = if (localPath == null) uri else null,
                    localPath = localPath,
                    outDir = tmpDir,
                    fallbackRotation = rotation,
                    maxDurationUs = cappedDurationMs * 1000L,
                    expectedFrames = expectedFrames,
                    isCancelled = isCancelled,
                    onProgress = onProgress
                )
            } catch (_: Exception) {
                0
            }

            // 2. Если MediaCodec не смог прочитать content:// напрямую — копируем в кэш и повторяем
            if (savedCount == 0 && localPath == null && !isCancelled()) {
                tmpDir.listFiles()?.forEach { it.delete() }
                if (copyUriToTempFile(context, uri, tempVideo)) {
                    localPath = tempVideo.absolutePath
                    savedCount = try {
                        extractWithMediaCodec(
                            context = context,
                            uri = null,
                            localPath = localPath,
                            outDir = tmpDir,
                            fallbackRotation = rotation,
                            maxDurationUs = cappedDurationMs * 1000L,
                            expectedFrames = expectedFrames,
                            isCancelled = isCancelled,
                            onProgress = onProgress
                        )
                    } catch (_: Exception) {
                        0
                    }
                }
            }

            // 3. Резервный путь через MediaMetadataRetriever (10-bit HDR / редкие кодеки)
            if (savedCount == 0 && !isCancelled()) {
                tmpDir.listFiles()?.forEach { it.delete() }
                val safeDuration = if (hasKnownDuration) cappedDurationMs else 5_000L
                val safeExpected = ((safeDuration / 1000.0) * TARGET_FPS).roundToInt().coerceIn(1, MAX_FRAMES)
                savedCount = extractWithRetriever(
                    context = context,
                    uri = if (localPath == null) uri else null,
                    localPath = localPath,
                    outDir = tmpDir,
                    cappedDurationMs = safeDuration,
                    expectedFrames = safeExpected,
                    isCancelled = isCancelled,
                    onProgress = onProgress
                )
            }

            if (isCancelled() || savedCount <= 0) {
                tmpDir.deleteRecursively()
                return MediaExtractionResult(
                    0,
                    0L,
                    if (isCancelled()) "Отменено" else "Не удалось декодировать видео"
                )
            }

            val finalDir = getFramesDir(context)
            finalDir.deleteRecursively()
            if (!tmpDir.renameTo(finalDir)) {
                finalDir.mkdirs()
                tmpDir.listFiles()?.forEach { f ->
                    f.copyTo(File(finalDir, f.name), overwrite = true)
                }
                tmpDir.deleteRecursively()
            }
            getPhotoFile(context).delete()
            getPhotoCutoutFile(context).delete()

            val effectiveDurationMs = ((savedCount * 1000L) / TARGET_FPS).coerceAtLeast(33L)
            return MediaExtractionResult(savedCount, effectiveDurationMs)
        } catch (_: Exception) {
            tmpDir.deleteRecursively()
            return MediaExtractionResult(0, 0L, "Ошибка обработки видео")
        } finally {
            tempVideo.delete()
        }
    }

    private fun readVideoMetadata(context: Context, uri: Uri?, localPath: String?): Pair<Long, Float>? {
        val retriever = MediaMetadataRetriever()
        return try {
            if (localPath != null) {
                retriever.setDataSource(localPath)
            } else if (uri != null) {
                val pfd = context.contentResolver.openFileDescriptor(uri, "r")
                if (pfd != null) {
                    pfd.use { retriever.setDataSource(it.fileDescriptor) }
                } else {
                    retriever.setDataSource(context, uri)
                }
            } else {
                return null
            }
            val durationMs = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)
                ?.toLongOrNull() ?: 0L
            val rotation = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_ROTATION)
                ?.toFloatOrNull() ?: 0f
            val hasVideo = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_HAS_VIDEO)
            if (hasVideo == "no") null else (durationMs to rotation)
        } catch (_: Exception) {
            null
        } finally {
            try { retriever.release() } catch (_: Exception) {}
        }
    }

    private fun extractWithMediaCodec(
        context: Context,
        uri: Uri?,
        localPath: String?,
        outDir: File,
        fallbackRotation: Float,
        maxDurationUs: Long,
        expectedFrames: Int,
        isCancelled: () -> Boolean,
        onProgress: (Float, Int, Int) -> Unit
    ): Int {
        val extractor = MediaExtractor()
        val pfd = if (localPath == null && uri != null) {
            try { context.contentResolver.openFileDescriptor(uri, "r") } catch (_: Exception) { null }
        } else null
        var codec: MediaCodec? = null
        try {
            when {
                localPath != null -> extractor.setDataSource(localPath)
                pfd != null -> extractor.setDataSource(pfd.fileDescriptor)
                uri != null -> extractor.setDataSource(context, uri, null)
                else -> return 0
            }

            var trackIndex = -1
            var trackFormat: MediaFormat? = null
            for (i in 0 until extractor.trackCount) {
                val format = extractor.getTrackFormat(i)
                val mime = format.getString(MediaFormat.KEY_MIME) ?: continue
                if (mime.startsWith("video/")) {
                    trackIndex = i
                    trackFormat = format
                    break
                }
            }
            if (trackIndex < 0 || trackFormat == null) return 0

            val mime = trackFormat.getString(MediaFormat.KEY_MIME) ?: return 0
            val rotation = if (trackFormat.containsKey(MediaFormat.KEY_ROTATION)) {
                trackFormat.getInteger(MediaFormat.KEY_ROTATION).toFloat()
            } else {
                fallbackRotation
            }

            extractor.selectTrack(trackIndex)
            codec = MediaCodec.createDecoderByType(mime)
            try {
                trackFormat.setInteger(
                    MediaFormat.KEY_COLOR_FORMAT,
                    MediaCodecInfo.CodecCapabilities.COLOR_FormatYUV420Flexible
                )
                codec.configure(trackFormat, null, null, 0)
            } catch (_: Exception) {
                codec.release()
                codec = MediaCodec.createDecoderByType(mime)
                val cleanFormat = extractor.getTrackFormat(trackIndex)
                codec.configure(cleanFormat, null, null, 0)
            }
            codec.start()

            var inputDone = false
            var outputDone = false
            val info = MediaCodec.BufferInfo()
            var firstPtsUs: Long? = null
            var nextTargetTimeUs = 0L
            var savedCount = 0
            var stallCount = 0
            var totalLoops = 0
            val startWallMs = SystemClock.elapsedRealtime()

            while (!outputDone &&
                savedCount < MAX_FRAMES &&
                !isCancelled() &&
                totalLoops < 30_000 &&
                SystemClock.elapsedRealtime() - startWallMs < 45_000L
            ) {
                totalLoops++
                if (!inputDone) {
                    val inIndex = codec.dequeueInputBuffer(10_000L)
                    if (inIndex >= 0) {
                        val inBuffer = codec.getInputBuffer(inIndex)
                        if (inBuffer != null) {
                            val sampleSize = extractor.readSampleData(inBuffer, 0)
                            if (sampleSize < 0) {
                                codec.queueInputBuffer(
                                    inIndex, 0, 0, 0L,
                                    MediaCodec.BUFFER_FLAG_END_OF_STREAM
                                )
                                inputDone = true
                            } else {
                                val sampleTime = extractor.sampleTime.coerceAtLeast(0L)
                                codec.queueInputBuffer(inIndex, 0, sampleSize, sampleTime, 0)
                                extractor.advance()
                            }
                        }
                    }
                }

                val outIndex = codec.dequeueOutputBuffer(info, 10_000L)
                when {
                    outIndex >= 0 -> {
                        stallCount = 0
                        val isEos = (info.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM) != 0
                        var released = false
                        if (info.size > 0) {
                            if (firstPtsUs == null) firstPtsUs = info.presentationTimeUs
                            val relPtsUs = (info.presentationTimeUs - (firstPtsUs ?: 0L)).coerceAtLeast(0L)
                            if (relPtsUs >= maxDurationUs) {
                                outputDone = true
                            } else if (relPtsUs >= nextTargetTimeUs) {
                                val image = codec.getOutputImage(outIndex)
                                if (image == null) {
                                    codec.releaseOutputBuffer(outIndex, false)
                                    released = true
                                    if (savedCount == 0) return 0
                                    outputDone = true
                                } else {
                                    val bitmap = try {
                                        imageToScaledBitmap(image, FRAME_EXTRACT_MAX_SIDE, rotation)
                                    } finally {
                                        image.close()
                                    }
                                    if (bitmap == null) {
                                        codec.releaseOutputBuffer(outIndex, false)
                                        released = true
                                        if (savedCount == 0) return 0
                                    } else {
                                        try {
                                            while (relPtsUs >= nextTargetTimeUs && savedCount < MAX_FRAMES) {
                                                saveFrameJpeg(outDir, savedCount, bitmap)
                                                savedCount++
                                                nextTargetTimeUs = (savedCount * 1_000_000L) / TARGET_FPS
                                                onProgress(
                                                    (savedCount.toFloat() / expectedFrames.toFloat()).coerceIn(0f, 1f),
                                                    savedCount,
                                                    expectedFrames
                                                )
                                            }
                                        } finally {
                                            bitmap.recycle()
                                        }
                                    }
                                }
                            }
                        }
                        if (!released) {
                            codec.releaseOutputBuffer(outIndex, false)
                        }
                        if (isEos) outputDone = true
                    }
                    outIndex == MediaCodec.INFO_TRY_AGAIN_LATER -> {
                        stallCount++
                        if (inputDone && stallCount > 120) {
                            outputDone = true
                        }
                    }
                    else -> Unit
                }
            }
            return savedCount
        } finally {
            try { codec?.stop() } catch (_: Exception) {}
            try { codec?.release() } catch (_: Exception) {}
            try { extractor.release() } catch (_: Exception) {}
            try { pfd?.close() } catch (_: Exception) {}
        }
    }

    private fun extractWithRetriever(
        context: Context,
        uri: Uri?,
        localPath: String?,
        outDir: File,
        cappedDurationMs: Long,
        expectedFrames: Int,
        isCancelled: () -> Boolean,
        onProgress: (Float, Int, Int) -> Unit
    ): Int {
        val retriever = MediaMetadataRetriever()
        val pfd = if (localPath == null && uri != null) {
            try { context.contentResolver.openFileDescriptor(uri, "r") } catch (_: Exception) { null }
        } else null
        var savedCount = 0
        try {
            when {
                localPath != null -> retriever.setDataSource(localPath)
                pfd != null -> retriever.setDataSource(pfd.fileDescriptor)
                uri != null -> retriever.setDataSource(context, uri)
                else -> return 0
            }

            val maxTimeUs = ((cappedDurationMs - 25L).coerceAtLeast(0L)) * 1000L
            for (i in 0 until expectedFrames) {
                if (isCancelled()) break
                val timeUs = ((i * 1_000_000L) / TARGET_FPS).coerceAtMost(maxTimeUs)

                val frame = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O_MR1) {
                    retriever.getScaledFrameAtTime(
                        timeUs,
                        MediaMetadataRetriever.OPTION_CLOSEST,
                        FRAME_EXTRACT_MAX_SIDE,
                        FRAME_EXTRACT_MAX_SIDE
                    ) ?: retriever.getScaledFrameAtTime(
                        timeUs,
                        MediaMetadataRetriever.OPTION_CLOSEST_SYNC,
                        FRAME_EXTRACT_MAX_SIDE,
                        FRAME_EXTRACT_MAX_SIDE
                    )
                } else {
                    (retriever.getFrameAtTime(timeUs, MediaMetadataRetriever.OPTION_CLOSEST)
                        ?: retriever.getFrameAtTime(timeUs, MediaMetadataRetriever.OPTION_CLOSEST_SYNC))
                        ?.let { raw ->
                            val scaled = transformAndScale(raw, FRAME_EXTRACT_MAX_SIDE, 0f)
                            if (scaled !== raw) raw.recycle()
                            scaled
                        }
                } ?: continue

                try {
                    saveFrameJpeg(outDir, savedCount, frame)
                    savedCount++
                    onProgress(
                        (savedCount.toFloat() / expectedFrames.toFloat()).coerceIn(0f, 1f),
                        savedCount,
                        expectedFrames
                    )
                } finally {
                    frame.recycle()
                }
            }
        } catch (_: Exception) {
            // Возвращаем уже сохранённые кадры
        } finally {
            try { retriever.release() } catch (_: Exception) {}
            try { pfd?.close() } catch (_: Exception) {}
        }
        return savedCount
    }

    private fun imageToScaledBitmap(image: Image, maxSide: Int, rotation: Float): Bitmap? {
        if (image.format != ImageFormat.YUV_420_888 || image.planes.size < 3) return null
        if (image.width < 4 || image.height < 4) return null
        if (image.planes[0].pixelStride != 1) return null

        val crop = image.cropRect
        val nv21 = yuv420ToNv21(image) ?: return null
        val yuvImage = YuvImage(nv21, ImageFormat.NV21, image.width, image.height, null)
        val outStream = ByteArrayOutputStream()

        val left = (crop.left.coerceIn(0, image.width - 2)) and 1.inv()
        val top = (crop.top.coerceIn(0, image.height - 2)) and 1.inv()
        val right = ((crop.right.coerceIn(left + 2, image.width)) and 1.inv()).coerceAtLeast(left + 2)
        val bottom = ((crop.bottom.coerceIn(top + 2, image.height)) and 1.inv()).coerceAtLeast(top + 2)
        val safeCrop = Rect(left, top, right, bottom)
        if (!yuvImage.compressToJpeg(safeCrop, 88, outStream)) return null

        val jpegBytes = outStream.toByteArray()
        val opts = BitmapFactory.Options().apply {
            inSampleSize = computeInSampleSize(safeCrop.width(), safeCrop.height(), maxSide)
            inPreferredConfig = Bitmap.Config.ARGB_8888
        }
        val raw = BitmapFactory.decodeByteArray(jpegBytes, 0, jpegBytes.size, opts) ?: return null
        val scaled = transformAndScale(raw, maxSide, rotation)
        if (scaled !== raw) raw.recycle()
        return scaled
    }

    private fun yuv420ToNv21(image: Image): ByteArray? {
        val width = image.width
        val height = image.height
        if (width <= 1 || height <= 1) return null

        val ySize = width * height
        val chromaWidth = width / 2
        val chromaHeight = height / 2
        val nv21 = ByteArray(ySize + chromaWidth * chromaHeight * 2)

        val yPlane = image.planes[0]
        val yBuffer = yPlane.buffer.duplicate()
        val yRowStride = yPlane.rowStride
        var pos = 0

        if (yRowStride == width) {
            yBuffer.position(0)
            yBuffer.get(nv21, 0, minOf(ySize, yBuffer.remaining()))
            pos = ySize
        } else {
            val yRow = ByteArray(yRowStride)
            for (row in 0 until height) {
                val rowStart = row * yRowStride
                val read = if (rowStart < yBuffer.limit()) {
                    yBuffer.position(rowStart)
                    minOf(yRowStride, yBuffer.remaining()).also { yBuffer.get(yRow, 0, it) }
                } else 0
                val copyLen = minOf(width, read, ySize - pos)
                if (copyLen > 0) {
                    System.arraycopy(yRow, 0, nv21, pos, copyLen)
                }
                pos += width
            }
        }

        val uPlane = image.planes[1]
        val vPlane = image.planes[2]
        val uBuffer = uPlane.buffer.duplicate()
        val vBuffer = vPlane.buffer.duplicate()
        val uRowStride = uPlane.rowStride
        val vRowStride = vPlane.rowStride
        val uPixelStride = uPlane.pixelStride
        val vPixelStride = vPlane.pixelStride
        val uRow = ByteArray(uRowStride)
        val vRow = ByteArray(vRowStride)

        for (row in 0 until chromaHeight) {
            val uStart = row * uRowStride
            val vStart = row * vRowStride
            val uRead = if (uStart < uBuffer.limit()) {
                uBuffer.position(uStart)
                minOf(uRowStride, uBuffer.remaining()).also { uBuffer.get(uRow, 0, it) }
            } else 0
            val vRead = if (vStart < vBuffer.limit()) {
                vBuffer.position(vStart)
                minOf(vRowStride, vBuffer.remaining()).also { vBuffer.get(vRow, 0, it) }
            } else 0

            for (col in 0 until chromaWidth) {
                val vIdx = col * vPixelStride
                val uIdx = col * uPixelStride
                if (pos + 1 < nv21.size) {
                    nv21[pos++] = if (vIdx < vRead) vRow[vIdx] else 128.toByte()
                    nv21[pos++] = if (uIdx < uRead) uRow[uIdx] else 128.toByte()
                }
            }
        }
        return nv21
    }

    private fun saveFrameJpeg(dir: File, index: Int, bitmap: Bitmap) {
        val name = String.format(Locale.US, "frame_%04d.jpg", index)
        val file = File(dir, name)
        file.outputStream().use { out ->
            bitmap.compress(Bitmap.CompressFormat.JPEG, JPEG_QUALITY_FRAME, out)
        }
    }

    private fun computeInSampleSize(srcW: Int, srcH: Int, maxSide: Int): Int {
        var sample = 1
        val longest = max(srcW, srcH)
        while (longest / (sample * 2) >= maxSide) {
            sample *= 2
        }
        return sample
    }

    private fun transformAndScale(source: Bitmap, maxSide: Int, rotation: Float): Bitmap {
        val rotatedW = if (rotation == 90f || rotation == 270f) source.height else source.width
        val rotatedH = if (rotation == 90f || rotation == 270f) source.width else source.height
        val longest = max(rotatedW, rotatedH).coerceAtLeast(1)
        val scale = if (longest > maxSide) maxSide.toFloat() / longest.toFloat() else 1f
        if (rotation == 0f && scale == 1f) return source

        val matrix = Matrix().apply {
            if (rotation != 0f) postRotate(rotation)
            if (scale != 1f) postScale(scale, scale)
        }
        return Bitmap.createBitmap(source, 0, 0, source.width, source.height, matrix, true)
    }

    fun renderMediaFrame(
        source: Bitmap,
        targetW: Int,
        targetH: Int,
        cornerRadiusPx: Float,
        cropMode: String,
        reusableTarget: Bitmap? = null
    ): Bitmap {
        val w = targetW.coerceAtLeast(64)
        val h = targetH.coerceAtLeast(64)
        val out = if (reusableTarget != null &&
            !reusableTarget.isRecycled &&
            reusableTarget.width == w &&
            reusableTarget.height == h &&
            reusableTarget.isMutable
        ) {
            reusableTarget.eraseColor(Color.TRANSPARENT)
            reusableTarget
        } else {
            Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        }

        val canvas = Canvas(out)
        val clampedRadius = cornerRadiusPx.coerceIn(0f, min(w, h) / 2f)

        val srcW = source.width.toFloat().coerceAtLeast(1f)
        val srcH = source.height.toFloat().coerceAtLeast(1f)
        val dstRect = if (cropMode == "fit") {
            val scale = min(w / srcW, h / srcH)
            val dw = srcW * scale
            val dh = srcH * scale
            val left = (w - dw) / 2f
            val top = (h - dh) / 2f
            RectF(left, top, left + dw, top + dh)
        } else {
            val scale = max(w / srcW, h / srcH)
            val dw = srcW * scale
            val dh = srcH * scale
            val left = (w - dw) / 2f
            val top = (h - dh) / 2f
            RectF(left, top, left + dw, top + dh)
        }

        val drawPaint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)

        if (clampedRadius > 0.5f) {
            val layer = canvas.saveLayer(0f, 0f, w.toFloat(), h.toFloat(), null)
            val maskPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                style = Paint.Style.FILL
                color = Color.WHITE
            }
            val bounds = if (cropMode == "fit") dstRect else RectF(0f, 0f, w.toFloat(), h.toFloat())
            canvas.drawRoundRect(bounds, clampedRadius, clampedRadius, maskPaint)
            drawPaint.xfermode = PorterDuffXfermode(PorterDuff.Mode.SRC_IN)
            canvas.drawBitmap(source, null, dstRect, drawPaint)
            canvas.restoreToCount(layer)
        } else {
            canvas.drawBitmap(source, null, dstRect, drawPaint)
        }

        return out
    }

    fun renderPlaceholder(targetW: Int, targetH: Int, cornerRadiusPx: Float): Bitmap {
        val w = targetW.coerceAtLeast(160)
        val h = targetH.coerceAtLeast(120)
        val out = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(out)
        val radius = cornerRadiusPx.coerceIn(0f, min(w, h) / 2f)
        val rect = RectF(1f, 1f, w - 1f, h - 1f)

        val bgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#111116")
            style = Paint.Style.FILL
        }
        canvas.drawRoundRect(rect, radius, radius, bgPaint)

        val borderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.argb(36, 255, 255, 255)
            style = Paint.Style.STROKE
            strokeWidth = 2f
        }
        canvas.drawRoundRect(rect, radius, radius, borderPaint)

        val titlePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#E5E7EB")
            textSize = (min(w, h) * 0.11f).coerceIn(14f, 32f)
            textAlign = Paint.Align.CENTER
            typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
        }
        val subPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#8A8F9E")
            textSize = (min(w, h) * 0.068f).coerceIn(11f, 20f)
            textAlign = Paint.Align.CENTER
        }
        canvas.drawText("Фото / Видео", w / 2f, h / 2f - titlePaint.textSize * 0.1f, titlePaint)
        canvas.drawText("Нажмите, чтобы выбрать", w / 2f, h / 2f + subPaint.textSize * 1.45f, subPaint)

        return out
    }
}
