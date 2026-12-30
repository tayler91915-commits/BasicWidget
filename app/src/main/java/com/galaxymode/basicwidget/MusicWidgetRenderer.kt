package com.galaxymode.basicwidget

import android.content.Context
import android.graphics.*
import android.text.TextPaint
import android.text.TextUtils
import kotlin.math.min

data class MusicWidgetConfig(
    val adaptiveColor: Boolean = true,
    val rectColor: Int = Color.WHITE,
    val glassAlpha: Float = 0.24f,
    val cornerRadiusDp: Float = 22f,
    val coverRadiusDp: Float = 14f,
    val textColor: Int = Color.WHITE,
    val subColor: Int = Color.parseColor("#CBD5E1"),
    val buttonColor: Int = Color.WHITE,
    val fontId: String = "inter",
    val fontWeight: String = "regular", // "thin", "regular", "bold"
    val fontItalic: Boolean = false,
    val showCover: Boolean = true
)

object MusicWidgetRenderer {

    const val OUTER_PADDING_DP = 4f
    private const val PREFS_NAME = "basic_music_widget"

    private fun Int.withAlpha(alphaFraction: Float): Int {
        val a = (alphaFraction.coerceIn(0f, 1f) * 255).toInt()
        return (this and 0x00FFFFFF) or (a shl 24)
    }

    private fun luminance(color: Int): Float {
        return (0.299f * Color.red(color) + 0.587f * Color.green(color) + 0.114f * Color.blue(color)) / 255f
    }

    private fun blendColor(base: Int, target: Int, ratio: Float): Int {
        val t = ratio.coerceIn(0f, 1f)
        val r = (Color.red(base) * (1f - t) + Color.red(target) * t).toInt().coerceIn(0, 255)
        val g = (Color.green(base) * (1f - t) + Color.green(target) * t).toInt().coerceIn(0, 255)
        val b = (Color.blue(base) * (1f - t) + Color.blue(target) * t).toInt().coerceIn(0, 255)
        return Color.rgb(r, g, b)
    }

    fun saveConfig(context: Context, cfg: MusicWidgetConfig) {
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE).edit()
            .putBoolean("adaptiveColor", cfg.adaptiveColor)
            .putInt("rectColor", cfg.rectColor)
            .putFloat("glassAlpha", cfg.glassAlpha.coerceIn(0.06f, 0.80f))
            .putFloat("cornerRadiusDp", cfg.cornerRadiusDp.coerceIn(4f, 36f))
            .putFloat("coverRadiusDp", cfg.coverRadiusDp.coerceIn(4f, 32f))
            .putInt("textColor", cfg.textColor)
            .putInt("subColor", cfg.subColor)
            .putInt("buttonColor", cfg.buttonColor)
            .putString("fontId", cfg.fontId)
            .putString("fontWeight", cfg.fontWeight)
            .putBoolean("fontItalic", cfg.fontItalic)
            .putBoolean("showCover", cfg.showCover)
            .apply()
    }

    fun loadConfig(context: Context): MusicWidgetConfig {
        val p = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        return MusicWidgetConfig(
            adaptiveColor = p.getBoolean("adaptiveColor", true),
            rectColor = p.getInt("rectColor", Color.WHITE),
            glassAlpha = p.getFloat("glassAlpha", 0.24f).coerceIn(0.06f, 0.80f),
            cornerRadiusDp = p.getFloat("cornerRadiusDp", 22f).coerceIn(4f, 36f),
            coverRadiusDp = p.getFloat("coverRadiusDp", 14f).coerceIn(4f, 32f),
            textColor = p.getInt("textColor", Color.WHITE),
            subColor = p.getInt("subColor", Color.parseColor("#CBD5E1")),
            buttonColor = p.getInt("buttonColor", Color.WHITE),
            fontId = p.getString("fontId", "inter") ?: "inter",
            fontWeight = p.getString("fontWeight", "regular") ?: "regular",
            fontItalic = p.getBoolean("fontItalic", false),
            showCover = p.getBoolean("showCover", true)
        )
    }

    private fun buildTextPaint(
        context: Context,
        fontId: String,
        weight: String,
        italic: Boolean,
        color: Int,
        sizePx: Float,
        align: Paint.Align
    ): TextPaint {
        val resolved = ScheduleWidgetRenderer.resolveFont(context, fontId, weight)
        val isLightColor = luminance(color) > 0.45f
        return TextPaint(Paint.ANTI_ALIAS_FLAG or Paint.SUBPIXEL_TEXT_FLAG).apply {
            typeface = resolved.typeface
            isFakeBoldText = resolved.needsFakeBold
            textSkewX = if (italic) -0.20f else 0f
            this.color = color
            textSize = sizePx
            textAlign = align
            if (isLightColor) {
                setShadowLayer(
                    (sizePx * 0.08f).coerceIn(1.0f, 2.8f),
                    0f,
                    (sizePx * 0.04f).coerceIn(0.6f, 1.8f),
                    Color.argb(110, 0, 0, 0)
                )
            }
        }
    }

    private fun drawCenterCropBitmap(canvas: Canvas, bmp: Bitmap, dst: RectF, radius: Float) {
        val path = Path().apply { addRoundRect(dst, radius, radius, Path.Direction.CW) }
        canvas.save()
        canvas.clipPath(path)

        val srcW = bmp.width.toFloat().coerceAtLeast(1f)
        val srcH = bmp.height.toFloat().coerceAtLeast(1f)
        val dstAspect = dst.width() / dst.height().coerceAtLeast(1f)
        val srcAspect = srcW / srcH

        val srcRect = if (srcAspect > dstAspect) {
            val cropW = srcH * dstAspect
            val left = ((srcW - cropW) / 2f).toInt()
            Rect(left, 0, (left + cropW).toInt(), bmp.height)
        } else {
            val cropH = srcW / dstAspect
            val top = ((srcH - cropH) / 2f).toInt()
            Rect(0, top, bmp.width, (top + cropH).toInt())
        }

        val imgPaint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
        canvas.drawBitmap(bmp, srcRect, dst, imgPaint)
        canvas.restore()
    }

    private fun drawMusicNotePlaceholder(
        canvas: Canvas,
        rect: RectF,
        radius: Float,
        tintColor: Int,
        iconColor: Int
    ) {
        val bgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.FILL
            shader = LinearGradient(
                rect.left, rect.top, rect.right, rect.bottom,
                tintColor.withAlpha(0.32f),
                Color.argb(70, 12, 14, 22),
                Shader.TileMode.CLAMP
            )
        }
        canvas.drawRoundRect(rect, radius, radius, bgPaint)

        // Векторная двойная нота по центру
        val size = min(rect.width(), rect.height()) * 0.42f
        val cx = rect.centerX()
        val cy = rect.centerY()
        val strokeW = (size * 0.11f).coerceIn(1.8f, 4.2f)

        val strokePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeWidth = strokeW
            strokeCap = Paint.Cap.ROUND
            strokeJoin = Paint.Join.ROUND
            color = iconColor.withAlpha(0.82f)
        }
        val fillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.FILL
            color = iconColor.withAlpha(0.82f)
        }

        val stemLeftX = cx - size * 0.22f
        val stemRightX = cx + size * 0.30f
        val topY = cy - size * 0.40f
        val botLeftY = cy + size * 0.28f
        val botRightY = cy + size * 0.18f

        val beamPath = Path().apply {
            moveTo(stemLeftX, botLeftY)
            lineTo(stemLeftX, topY + size * 0.10f)
            lineTo(stemRightX, topY)
            lineTo(stemRightX, botRightY)
        }
        canvas.drawPath(beamPath, strokePaint)

        val headRx = size * 0.17f
        val headRy = size * 0.125f
        canvas.drawOval(
            RectF(stemLeftX - headRx * 1.65f, botLeftY - headRy, stemLeftX + headRx * 0.25f, botLeftY + headRy),
            fillPaint
        )
        canvas.drawOval(
            RectF(stemRightX - headRx * 1.65f, botRightY - headRy, stemRightX + headRx * 0.25f, botRightY + headRy),
            fillPaint
        )
    }

    private fun drawPrevIcon(canvas: Canvas, cx: Float, cy: Float, size: Float, color: Int) {
        val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.FILL
            this.color = color
        }
        val barW = size * 0.15f
        val barH = size * 0.72f
        val leftX = cx - size * 0.36f
        canvas.drawRoundRect(
            RectF(leftX, cy - barH / 2f, leftX + barW, cy + barH / 2f),
            barW * 0.45f,
            barW * 0.45f,
            paint
        )
        val triPath = Path().apply {
            moveTo(leftX + barW + size * 0.05f, cy)
            lineTo(cx + size * 0.38f, cy - size * 0.36f)
            lineTo(cx + size * 0.38f, cy + size * 0.36f)
            close()
        }
        canvas.drawPath(triPath, paint)
    }

    private fun drawNextIcon(canvas: Canvas, cx: Float, cy: Float, size: Float, color: Int) {
        val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.FILL
            this.color = color
        }
        val barW = size * 0.15f
        val barH = size * 0.72f
        val rightX = cx + size * 0.36f
        canvas.drawRoundRect(
            RectF(rightX - barW, cy - barH / 2f, rightX, cy + barH / 2f),
            barW * 0.45f,
            barW * 0.45f,
            paint
        )
        val triPath = Path().apply {
            moveTo(rightX - barW - size * 0.05f, cy)
            lineTo(cx - size * 0.38f, cy - size * 0.36f)
            lineTo(cx - size * 0.38f, cy + size * 0.36f)
            close()
        }
        canvas.drawPath(triPath, paint)
    }

    private fun drawPlayPauseButton(
        canvas: Canvas,
        cx: Float,
        cy: Float,
        radius: Float,
        isPlaying: Boolean,
        buttonColor: Int
    ) {
        val circlePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.FILL
            color = buttonColor.withAlpha(0.95f)
        }
        canvas.drawCircle(cx, cy, radius, circlePaint)

        val glyphColor = if (luminance(buttonColor) > 0.55f) Color.parseColor("#0A0C12") else Color.WHITE
        val glyphPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.FILL
            color = glyphColor
        }

        if (isPlaying) {
            val barW = radius * 0.24f
            val barH = radius * 0.78f
            val gap = radius * 0.18f
            val r = barW * 0.45f
            canvas.drawRoundRect(
                RectF(cx - gap / 2f - barW, cy - barH / 2f, cx - gap / 2f, cy + barH / 2f),
                r, r, glyphPaint
            )
            canvas.drawRoundRect(
                RectF(cx + gap / 2f, cy - barH / 2f, cx + gap / 2f + barW, cy + barH / 2f),
                r, r, glyphPaint
            )
        } else {
            val triH = radius * 0.80f
            val triW = radius * 0.72f
            val shiftX = radius * 0.08f
            val path = Path().apply {
                moveTo(cx - triW * 0.44f + shiftX, cy - triH / 2f)
                lineTo(cx + triW * 0.56f + shiftX, cy)
                lineTo(cx - triW * 0.44f + shiftX, cy + triH / 2f)
                close()
            }
            canvas.drawPath(path, glyphPaint)
        }
    }

    fun render(
        context: Context,
        width: Int,
        height: Int,
        cfg: MusicWidgetConfig,
        radiusScale: Float = 1f,
        stateOverride: MusicTrackState? = null,
        coverOverride: Bitmap? = null,
        isPreviewMode: Boolean = false
    ): Bitmap {
        val w = width.coerceAtLeast(220)
        val h = height.coerceAtLeast(100)
        val output = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(output)

        val rawState = stateOverride ?: MusicNotificationListener.loadState(context)
        val hasTrack = rawState.title.isNotBlank()
        val displayTitle = when {
            hasTrack -> rawState.title
            isPreviewMode -> "Galaxy Mode"
            else -> "Нет активной музыки"
        }
        val displayArtist = when {
            hasTrack -> rawState.artist.ifBlank { "Сейчас играет" }
            isPreviewMode -> "Мини-плеер · Basic Widget"
            else -> "Включите трек в любом плеере"
        }
        val coverBmp = coverOverride ?: if (hasTrack) MusicNotificationListener.loadCoverBitmap(context) else null

        val density = context.resources.displayMetrics.density
        val inset = (OUTER_PADDING_DP * density * radiusScale).coerceIn(4f, 12f)
        val cardRect = RectF(inset, inset, w - inset, h - inset)
        val maxRadius = (min(cardRect.width(), cardRect.height()) * 0.44f).coerceAtLeast(6f)
        val radius = (cfg.cornerRadiusDp * density * radiusScale).coerceIn(4f, maxRadius)
        val cardPath = Path().apply {
            addRoundRect(cardRect, radius, radius, Path.Direction.CW)
        }

        // Адаптивный цвет стекла под обложку
        val activeGlassColor = if (cfg.adaptiveColor && (hasTrack || isPreviewMode)) {
            blendColor(rawState.dominantColor, Color.parseColor("#111622"), 0.22f)
        } else {
            cfg.rectColor
        }

        // 1. Мягкая парящая тень (без saveLayer — стабильно на One UI)
        val shadowPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }
        for (step in 3 downTo 1) {
            val spread = step * (inset * 0.28f)
            shadowPaint.color = Color.argb(14 * (4 - step), 0, 0, 0)
            val sRect = RectF(
                cardRect.left - spread * 0.4f,
                cardRect.top + spread * 0.35f,
                cardRect.right + spread * 0.4f,
                cardRect.bottom + spread
            )
            canvas.drawRoundRect(sRect, radius + spread * 0.25f, radius + spread * 0.25f, shadowPaint)
        }

        // 2. Полупрозрачное тело плавающего стекла
        val topAlpha = (cfg.glassAlpha * 1.18f).coerceIn(0.08f, 0.88f)
        val bottomAlpha = (cfg.glassAlpha * 0.72f).coerceIn(0.05f, 0.75f)
        val glassBodyPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.FILL
            shader = LinearGradient(
                cardRect.left, cardRect.top, cardRect.right, cardRect.bottom,
                activeGlassColor.withAlpha(topAlpha),
                activeGlassColor.withAlpha(bottomAlpha),
                Shader.TileMode.CLAMP
            )
        }
        canvas.drawPath(cardPath, glassBodyPaint)

        // 3. Верхний стеклянный блик
        canvas.save()
        canvas.clipPath(cardPath)
        val sheenRect = RectF(
            cardRect.left,
            cardRect.top,
            cardRect.right,
            cardRect.top + cardRect.height() * 0.48f
        )
        val sheenPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.FILL
            shader = LinearGradient(
                sheenRect.left, sheenRect.top, sheenRect.left, sheenRect.bottom,
                Color.argb(44, 255, 255, 255),
                Color.argb(0, 255, 255, 255),
                Shader.TileMode.CLAMP
            )
        }
        canvas.drawRect(sheenRect, sheenPaint)

        // 4. Компоновка, совпадающая с весами 0.36 / 0.64 в music_widget_layout.xml
        val pad = (min(cardRect.width(), cardRect.height()) * 0.10f).coerceIn(10f, 24f)
        val rightZoneLeft: Float
        val rightZoneRight = cardRect.right - pad

        if (cfg.showCover) {
            val leftZoneW = cardRect.width() * 0.36f
            val availW = (leftZoneW - pad * 1.35f).coerceAtLeast(36f)
            val availH = (cardRect.height() - pad * 2f).coerceAtLeast(36f)
            val coverSide = min(availW, availH)
            val coverCx = cardRect.left + leftZoneW * 0.52f
            val coverCy = cardRect.centerY()
            val coverRect = RectF(
                coverCx - coverSide / 2f,
                coverCy - coverSide / 2f,
                coverCx + coverSide / 2f,
                coverCy + coverSide / 2f
            )
            val coverR = (cfg.coverRadiusDp * density * radiusScale).coerceIn(4f, coverSide * 0.48f)

            if (coverBmp != null && !coverBmp.isRecycled) {
                drawCenterCropBitmap(canvas, coverBmp, coverRect, coverR)
            } else {
                drawMusicNotePlaceholder(canvas, coverRect, coverR, activeGlassColor, cfg.textColor)
            }

            // Тонкая рамка вокруг обложки
            val coverBorder = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                style = Paint.Style.STROKE
                strokeWidth = (1.1f * density * radiusScale).coerceIn(0.9f, 1.8f)
                color = Color.argb(75, 255, 255, 255)
            }
            canvas.drawRoundRect(coverRect, coverR, coverR, coverBorder)

            rightZoneLeft = cardRect.left + leftZoneW + pad * 0.25f
        } else {
            rightZoneLeft = cardRect.left + pad
        }

        val rightW = (rightZoneRight - rightZoneLeft).coerceAtLeast(80f)
        val topHalfTop = cardRect.top + pad * 0.85f
        val topHalfBottom = cardRect.centerY() + cardRect.height() * 0.02f
        val topHalfH = (topHalfBottom - topHalfTop).coerceAtLeast(24f)

        // Название трека и исполнитель (верхняя половина правой части)
        val titleSize = min(topHalfH * 0.44f, rightW * 0.115f).coerceIn(12f, 28f)
        val artistSize = (titleSize * 0.72f).coerceIn(10f, 19f)
        val textAlign = if (cfg.showCover) Paint.Align.LEFT else Paint.Align.CENTER
        val textX = if (cfg.showCover) rightZoneLeft else (rightZoneLeft + rightZoneRight) / 2f

        val titlePaint = buildTextPaint(
            context, cfg.fontId, "bold", cfg.fontItalic,
            cfg.textColor, titleSize, textAlign
        )
        val artistPaint = buildTextPaint(
            context, cfg.fontId, cfg.fontWeight, cfg.fontItalic,
            cfg.subColor, artistSize, textAlign
        )

        val fittedTitle = TextUtils.ellipsize(displayTitle, titlePaint, rightW, TextUtils.TruncateAt.END).toString()
        val fittedArtist = TextUtils.ellipsize(displayArtist, artistPaint, rightW, TextUtils.TruncateAt.END).toString()

        val tFm = titlePaint.fontMetrics
        val aFm = artistPaint.fontMetrics
        val tH = tFm.descent - tFm.ascent
        val aH = aFm.descent - aFm.ascent
        val textGap = (titleSize * 0.16f).coerceIn(2f, 7f)
        val textBlockTop = (topHalfTop + topHalfBottom) / 2f - (tH + textGap + aH) / 2f

        canvas.drawText(fittedTitle, textX, textBlockTop - tFm.ascent, titlePaint)
        canvas.drawText(fittedArtist, textX, textBlockTop + tH + textGap - aFm.ascent, artistPaint)

        // Нижняя половина — векторные кнопки управления (пропорции 1 : 1.15 : 1 совпадают с XML)
        val btnZoneLeft = if (cfg.showCover) cardRect.left + cardRect.width() * 0.36f else cardRect.left
        val btnZoneW = cardRect.right - btnZoneLeft
        val btnZoneTop = cardRect.centerY()
        val btnZoneBottom = cardRect.bottom - pad * 0.35f
        val btnZoneH = (btnZoneBottom - btnZoneTop).coerceAtLeast(28f)
        val btnCy = (btnZoneTop + btnZoneBottom) / 2f

        val totalWeight = 3.15f
        val prevCx = btnZoneLeft + btnZoneW * (0.5f / totalWeight)
        val playCx = btnZoneLeft + btnZoneW * ((1.0f + 0.575f) / totalWeight)
        val nextCx = btnZoneLeft + btnZoneW * ((2.15f + 0.5f) / totalWeight)

        val playRadius = min(btnZoneH * 0.42f, btnZoneW * 0.135f).coerceIn(13f, 34f)
        val skipSize = (playRadius * 1.10f).coerceIn(13f, 34f)

        drawPrevIcon(canvas, prevCx, btnCy, skipSize, cfg.buttonColor.withAlpha(0.88f))
        drawPlayPauseButton(canvas, playCx, btnCy, playRadius, rawState.isPlaying, cfg.buttonColor)
        drawNextIcon(canvas, nextCx, btnCy, skipSize, cfg.buttonColor.withAlpha(0.88f))

        canvas.restore()

        // 5. Тонкая стеклянная окантовка по периметру
        val borderWidth = (1.6f * density * radiusScale).coerceIn(1.2f, 2.5f)
        val borderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeWidth = borderWidth
            shader = LinearGradient(
                cardRect.left, cardRect.top, cardRect.right, cardRect.bottom,
                intArrayOf(
                    Color.argb(150, 255, 255, 255),
                    Color.argb(46, 255, 255, 255),
                    Color.argb(92, 255, 255, 255)
                ),
                floatArrayOf(0f, 0.55f, 1f),
                Shader.TileMode.CLAMP
            )
        }
        canvas.drawPath(cardPath, borderPaint)

        return output
    }
}
