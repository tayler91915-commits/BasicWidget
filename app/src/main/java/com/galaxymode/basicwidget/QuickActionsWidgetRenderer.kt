package com.galaxymode.basicwidget

import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.*
import android.graphics.drawable.Drawable
import android.os.Build
import android.text.TextPaint
import android.text.TextUtils
import org.json.JSONArray
import org.json.JSONObject
import kotlin.math.cos
import kotlin.math.min
import kotlin.math.sin

data class QuickActionItem(
    val id: Long = System.currentTimeMillis(),
    val label: String = "",
    val type: String = "app",    // "app" | "telegram" | "phone" | "url"
    val target: String = "",     // packageName | @username | +7... | https://...
    val iconKey: String = "auto" // "auto" | "app" | "telegram" | "phone" | "web" | "bolt" | "star" | "heart" | "chat"
)

data class InstalledAppEntry(
    val label: String,
    val packageName: String
)

data class QuickActionsWidgetConfig(
    val title: String = "Быстрые команды",
    val showHeader: Boolean = false,
    val showLabels: Boolean = true,
    val useRealAppIcons: Boolean = true,
    val items: List<QuickActionItem> = emptyList(),
    val showGlassBg: Boolean = true,
    val rectColor: Int = Color.WHITE,
    val glassAlpha: Float = 0.20f,
    val cornerRadiusDp: Float = 22f,
    val textColor: Int = Color.WHITE,
    val accentColor: Int = Color.parseColor("#38BDF8"),
    val fontId: String = "inter",
    val fontWeight: String = "regular", // "thin", "regular", "bold"
    val fontItalic: Boolean = false
)

object QuickActionsWidgetRenderer {

    const val MAX_ACTIONS = 4
    const val OUTER_PADDING_DP = 4f
    const val HEADER_HEIGHT_DP = 28f
    private const val PREFS_NAME = "basic_quick_actions_widget"

    val ACTION_TYPES = listOf(
        "app" to "Приложение",
        "telegram" to "Telegram",
        "phone" to "Звонок",
        "url" to "Сайт"
    )

    val ICON_OPTIONS = listOf(
        "auto" to "Авто",
        "bolt" to "Молния",
        "telegram" to "TG",
        "phone" to "Звонок",
        "web" to "Сайт",
        "chat" to "Чат",
        "star" to "Звезда",
        "heart" to "Сердце",
        "app" to "Сетка"
    )

    private fun Int.withAlpha(alphaFraction: Float): Int {
        val a = (alphaFraction.coerceIn(0f, 1f) * 255).toInt()
        return (this and 0x00FFFFFF) or (a shl 24)
    }

    private fun luminance(color: Int): Float {
        return (0.299f * Color.red(color) + 0.587f * Color.green(color) + 0.114f * Color.blue(color)) / 255f
    }

    fun getDisplayedItems(cfg: QuickActionsWidgetConfig): List<QuickActionItem> {
        return cfg.items.filter { it.target.isNotBlank() || it.label.isNotBlank() }.take(MAX_ACTIONS)
    }

    fun loadInstalledApps(context: Context): List<InstalledAppEntry> {
        return try {
            val pm = context.packageManager
            val mainIntent = Intent(Intent.ACTION_MAIN, null).apply {
                addCategory(Intent.CATEGORY_LAUNCHER)
            }
            val resolved = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                pm.queryIntentActivities(mainIntent, PackageManager.ResolveInfoFlags.of(0L))
            } else {
                @Suppress("DEPRECATION")
                pm.queryIntentActivities(mainIntent, 0)
            }
            val seen = HashSet<String>()
            val out = mutableListOf<InstalledAppEntry>()
            for (ri in resolved) {
                val pkg = ri.activityInfo?.packageName ?: continue
                if (pkg == context.packageName || !seen.add(pkg)) continue
                val label = try {
                    ri.loadLabel(pm)?.toString()?.trim().orEmpty()
                } catch (_: Throwable) {
                    ""
                }.ifEmpty { pkg.substringAfterLast('.') }
                out.add(InstalledAppEntry(label = label, packageName = pkg))
            }
            out.sortedBy { it.label.lowercase() }
        } catch (_: Throwable) {
            emptyList()
        }
    }

    fun saveConfig(context: Context, cfg: QuickActionsWidgetConfig) {
        val arr = JSONArray()
        for (item in cfg.items.take(MAX_ACTIONS)) {
            arr.put(
                JSONObject().apply {
                    put("id", item.id)
                    put("label", item.label)
                    put("type", item.type)
                    put("target", item.target)
                    put("iconKey", item.iconKey)
                }
            )
        }
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE).edit()
            .putString("title", cfg.title)
            .putBoolean("showHeader", cfg.showHeader)
            .putBoolean("showLabels", cfg.showLabels)
            .putBoolean("useRealAppIcons", cfg.useRealAppIcons)
            .putString("itemsJson", arr.toString())
            .putBoolean("showGlassBg", cfg.showGlassBg)
            .putInt("rectColor", cfg.rectColor)
            .putFloat("glassAlpha", cfg.glassAlpha.coerceIn(0.06f, 0.80f))
            .putFloat("cornerRadiusDp", cfg.cornerRadiusDp.coerceIn(4f, 36f))
            .putInt("textColor", cfg.textColor)
            .putInt("accentColor", cfg.accentColor)
            .putString("fontId", cfg.fontId)
            .putString("fontWeight", cfg.fontWeight)
            .putBoolean("fontItalic", cfg.fontItalic)
            .apply()
    }

    fun loadConfig(context: Context): QuickActionsWidgetConfig {
        val p = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val raw = p.getString("itemsJson", null)
        val items = mutableListOf<QuickActionItem>()
        if (!raw.isNullOrBlank()) {
            try {
                val arr = JSONArray(raw)
                for (i in 0 until arr.length()) {
                    val o = arr.optJSONObject(i) ?: continue
                    items.add(
                        QuickActionItem(
                            id = o.optLong("id", System.currentTimeMillis() + i),
                            label = o.optString("label", ""),
                            type = o.optString("type", "app"),
                            target = o.optString("target", ""),
                            iconKey = o.optString("iconKey", "auto")
                        )
                    )
                }
            } catch (_: Throwable) {
            }
        }
        return QuickActionsWidgetConfig(
            title = p.getString("title", "Быстрые команды") ?: "Быстрые команды",
            showHeader = p.getBoolean("showHeader", false),
            showLabels = p.getBoolean("showLabels", true),
            useRealAppIcons = p.getBoolean("useRealAppIcons", true),
            items = items.take(MAX_ACTIONS),
            showGlassBg = p.getBoolean("showGlassBg", true),
            rectColor = p.getInt("rectColor", Color.WHITE),
            glassAlpha = p.getFloat("glassAlpha", 0.20f).coerceIn(0.06f, 0.80f),
            cornerRadiusDp = p.getFloat("cornerRadiusDp", 22f).coerceIn(4f, 36f),
            textColor = p.getInt("textColor", Color.WHITE),
            accentColor = p.getInt("accentColor", Color.parseColor("#38BDF8")),
            fontId = p.getString("fontId", "inter") ?: "inter",
            fontWeight = p.getString("fontWeight", "regular") ?: "regular",
            fontItalic = p.getBoolean("fontItalic", false)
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
                    (sizePx * 0.08f).coerceIn(1.0f, 2.6f),
                    0f,
                    (sizePx * 0.04f).coerceIn(0.6f, 1.8f),
                    Color.argb(105, 0, 0, 0)
                )
            }
        }
    }

    private fun drawableToBitmap(drawable: Drawable, sizePx: Int): Bitmap? {
        return try {
            val s = sizePx.coerceIn(32, 160)
            val bmp = Bitmap.createBitmap(s, s, Bitmap.Config.ARGB_8888)
            val c = Canvas(bmp)
            drawable.setBounds(0, 0, s, s)
            drawable.draw(c)
            bmp
        } catch (_: Throwable) {
            null
        }
    }

    private fun drawVectorIcon(
        canvas: Canvas,
        cx: Float,
        cy: Float,
        size: Float,
        iconKey: String,
        color: Int
    ) {
        val fillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.FILL
            this.color = color
        }
        val strokePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeWidth = (size * 0.11f).coerceIn(1.6f, 4.2f)
            strokeCap = Paint.Cap.ROUND
            strokeJoin = Paint.Join.ROUND
            this.color = color
        }

        when (iconKey) {
            "telegram" -> {
                val p = Path().apply {
                    moveTo(cx - size * 0.44f, cy - size * 0.02f)
                    lineTo(cx + size * 0.42f, cy - size * 0.36f)
                    lineTo(cx + size * 0.24f, cy + size * 0.38f)
                    lineTo(cx - size * 0.04f, cy + size * 0.14f)
                    lineTo(cx - size * 0.18f, cy + size * 0.24f)
                    lineTo(cx - size * 0.16f, cy + size * 0.06f)
                    close()
                }
                canvas.drawPath(p, fillPaint)
            }
            "phone" -> {
                val p = Path().apply {
                    moveTo(cx - size * 0.26f, cy - size * 0.38f)
                    lineTo(cx - size * 0.08f, cy - size * 0.38f)
                    lineTo(cx - size * 0.02f, cy - size * 0.14f)
                    lineTo(cx - size * 0.16f, cy - size * 0.02f)
                    quadTo(cx - size * 0.06f, cy + size * 0.14f, cx + size * 0.08f, cy + size * 0.18f)
                    lineTo(cx + size * 0.20f, cy + size * 0.04f)
                    lineTo(cx + size * 0.40f, cy + size * 0.12f)
                    lineTo(cx + size * 0.38f, cy + size * 0.34f)
                    quadTo(cx + size * 0.02f, cy + size * 0.42f, cx - size * 0.24f, cy + size * 0.16f)
                    quadTo(cx - size * 0.42f, cy - size * 0.08f, cx - size * 0.26f, cy - size * 0.38f)
                    close()
                }
                canvas.drawPath(p, fillPaint)
            }
            "web" -> {
                val r = size * 0.38f
                canvas.drawCircle(cx, cy, r, strokePaint)
                canvas.drawOval(RectF(cx - r * 0.50f, cy - r, cx + r * 0.50f, cy + r), strokePaint)
                canvas.drawLine(cx - r, cy, cx + r, cy, strokePaint)
            }
            "bolt" -> {
                val p = Path().apply {
                    moveTo(cx + size * 0.08f, cy - size * 0.44f)
                    lineTo(cx - size * 0.28f, cy + size * 0.04f)
                    lineTo(cx + size * 0.02f, cy + size * 0.04f)
                    lineTo(cx - size * 0.08f, cy + size * 0.44f)
                    lineTo(cx + size * 0.28f, cy - size * 0.06f)
                    lineTo(cx - size * 0.02f, cy - size * 0.06f)
                    close()
                }
                canvas.drawPath(p, fillPaint)
            }
            "star" -> {
                val p = Path()
                val outerR = size * 0.42f
                val innerR = size * 0.19f
                for (i in 0 until 10) {
                    val angle = Math.toRadians((i * 36 - 90).toDouble())
                    val rad = if (i % 2 == 0) outerR else innerR
                    val x = cx + (rad * cos(angle)).toFloat()
                    val y = cy + (rad * sin(angle)).toFloat()
                    if (i == 0) p.moveTo(x, y) else p.lineTo(x, y)
                }
                p.close()
                canvas.drawPath(p, fillPaint)
            }
            "heart" -> {
                val p = Path().apply {
                    moveTo(cx, cy + size * 0.38f)
                    cubicTo(cx - size * 0.52f, cy + size * 0.04f, cx - size * 0.44f, cy - size * 0.42f, cx, cy - size * 0.14f)
                    cubicTo(cx + size * 0.44f, cy - size * 0.42f, cx + size * 0.52f, cy + size * 0.04f, cx, cy + size * 0.38f)
                    close()
                }
                canvas.drawPath(p, fillPaint)
            }
            "chat" -> {
                val rect = RectF(cx - size * 0.38f, cy - size * 0.32f, cx + size * 0.38f, cy + size * 0.22f)
                val p = Path().apply {
                    addRoundRect(rect, size * 0.16f, size * 0.16f, Path.Direction.CW)
                    moveTo(cx - size * 0.18f, cy + size * 0.20f)
                    lineTo(cx - size * 0.30f, cy + size * 0.40f)
                    lineTo(cx + size * 0.02f, cy + size * 0.20f)
                    close()
                }
                canvas.drawPath(p, fillPaint)
            }
            else -> {
                // Сетка 2x2 (приложения / по умолчанию)
                val gap = size * 0.10f
                val cell = size * 0.30f
                val cr = size * 0.08f
                val left1 = cx - gap / 2f - cell
                val left2 = cx + gap / 2f
                val top1 = cy - gap / 2f - cell
                val top2 = cy + gap / 2f
                canvas.drawRoundRect(RectF(left1, top1, left1 + cell, top1 + cell), cr, cr, fillPaint)
                canvas.drawRoundRect(RectF(left2, top1, left2 + cell, top1 + cell), cr, cr, fillPaint)
                canvas.drawRoundRect(RectF(left1, top2, left1 + cell, top2 + cell), cr, cr, fillPaint)
                canvas.drawRoundRect(RectF(left2, top2, left2 + cell, top2 + cell), cr, cr, fillPaint)
            }
        }
    }

    private fun resolveIconKey(item: QuickActionItem): String {
        if (item.iconKey != "auto" && item.iconKey.isNotBlank()) return item.iconKey
        return when (item.type) {
            "telegram" -> "telegram"
            "phone" -> "phone"
            "url" -> "web"
            else -> "app"
        }
    }

    fun render(
        context: Context,
        width: Int,
        height: Int,
        widthDp: Float,
        heightDp: Float,
        cfg: QuickActionsWidgetConfig
    ): Bitmap {
        val w = width.coerceAtLeast(200)
        val h = height.coerceAtLeast(100)
        val safeWDp = widthDp.coerceAtLeast(120f)
        val safeHDp = heightDp.coerceAtLeast(70f)
        val pxPerDpX = w.toFloat() / safeWDp
        val pxPerDpY = h.toFloat() / safeHDp
        val pxPerDp = min(pxPerDpX, pxPerDpY)

        val output = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(output)

        val insetX = OUTER_PADDING_DP * pxPerDpX
        val insetY = OUTER_PADDING_DP * pxPerDpY
        val cardRect = RectF(insetX, insetY, w - insetX, h - insetY)
        val maxRadius = (min(cardRect.width(), cardRect.height()) * 0.42f).coerceAtLeast(6f)
        val radius = (cfg.cornerRadiusDp * pxPerDp).coerceIn(4f, maxRadius)
        val cardPath = Path().apply { addRoundRect(cardRect, radius, radius, Path.Direction.CW) }

        if (cfg.showGlassBg) {
            val shadowPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }
            val shadowStepUnit = (min(insetX, insetY) * 0.28f).coerceIn(1.2f, 3.5f)
            for (step in 3 downTo 1) {
                val spread = step * shadowStepUnit
                shadowPaint.color = Color.argb(14 * (4 - step), 0, 0, 0)
                val sRect = RectF(
                    cardRect.left - spread * 0.4f,
                    cardRect.top + spread * 0.35f,
                    cardRect.right + spread * 0.4f,
                    cardRect.bottom + spread
                )
                canvas.drawRoundRect(sRect, radius + spread * 0.25f, radius + spread * 0.25f, shadowPaint)
            }

            val topAlpha = (cfg.glassAlpha * 1.15f).coerceIn(0.08f, 0.88f)
            val bottomAlpha = (cfg.glassAlpha * 0.72f).coerceIn(0.05f, 0.75f)
            val glassBodyPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                style = Paint.Style.FILL
                shader = LinearGradient(
                    cardRect.left, cardRect.top, cardRect.right, cardRect.bottom,
                    cfg.rectColor.withAlpha(topAlpha),
                    cfg.rectColor.withAlpha(bottomAlpha),
                    Shader.TileMode.CLAMP
                )
            }
            canvas.drawPath(cardPath, glassBodyPaint)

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
            canvas.restore()
        }

        val padX = (10f * pxPerDpX).coerceIn(8f, 24f)
        val innerLeft = cardRect.left + padX
        val innerRight = cardRect.right - padX
        val innerW = (innerRight - innerLeft).coerceAtLeast(60f)

        var bodyTop = cardRect.top
        if (cfg.showHeader) {
            val headerH = (HEADER_HEIGHT_DP * pxPerDpY).coerceAtMost(cardRect.height() * 0.34f)
            val headerBottom = cardRect.top + headerH
            val headerTextSize = (headerH * 0.44f).coerceIn(10f, 18f)
            val headerPaint = buildTextPaint(
                context, cfg.fontId, "bold", false,
                cfg.textColor.withAlpha(0.92f), headerTextSize, Paint.Align.LEFT
            )
            val fm = headerPaint.fontMetrics
            val safeTitle = cfg.title.trim().ifEmpty { "Быстрые команды" }
            val fitted = TextUtils.ellipsize(safeTitle, headerPaint, innerW, TextUtils.TruncateAt.END).toString()
            canvas.drawText(
                fitted,
                innerLeft,
                (cardRect.top + headerBottom) / 2f - (fm.ascent + fm.descent) / 2f,
                headerPaint
            )

            val divPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.argb(38, 255, 255, 255)
                strokeWidth = (0.9f * pxPerDp).coerceIn(0.8f, 1.4f)
            }
            canvas.drawLine(innerLeft, headerBottom, innerRight, headerBottom, divPaint)
            bodyTop = headerBottom
        }

        val displayed = getDisplayedItems(cfg)
        val bodyBottom = cardRect.bottom
        val bodyH = (bodyBottom - bodyTop).coerceAtLeast(36f)

        if (displayed.isEmpty()) {
            val emptySize = min(bodyH * 0.22f, innerW * 0.068f).coerceIn(11f, 20f)
            val emptyPaint = buildTextPaint(
                context, cfg.fontId, "regular", false,
                cfg.textColor.withAlpha(0.75f), emptySize, Paint.Align.CENTER
            )
            val fm = emptyPaint.fontMetrics
            canvas.drawText(
                "Нажмите, чтобы добавить команды",
                cardRect.centerX(),
                (bodyTop + bodyBottom) / 2f - (fm.ascent + fm.descent) / 2f,
                emptyPaint
            )
        } else {
            val count = displayed.size
            val colW = cardRect.width() / count.toFloat()
            val showLbl = cfg.showLabels && bodyH >= (50f * pxPerDpY)
            val labelSpace = if (showLbl) (bodyH * 0.26f).coerceIn(13f, 24f) else 0f
            val tileSpaceH = (bodyH - labelSpace - 10f * pxPerDpY).coerceAtLeast(24f)
            val tileSize = min(colW * 0.64f, tileSpaceH * 0.86f).coerceIn(28f, 92f)
            val tileR = (tileSize * 0.30f).coerceAtLeast(8f)

            val labelSize = min(labelSpace * 0.62f, colW * 0.165f).coerceIn(9.5f, 16f)
            val labelPaint = buildTextPaint(
                context, cfg.fontId, cfg.fontWeight, cfg.fontItalic,
                cfg.textColor.withAlpha(0.92f), labelSize, Paint.Align.CENTER
            )
            val lFm = labelPaint.fontMetrics
            val labelH = lFm.descent - lFm.ascent
            val gapY = if (showLbl) (4f * pxPerDpY).coerceIn(3f, 8f) else 0f
            val totalBlockH = tileSize + (if (showLbl) gapY + labelH else 0f)
            val blockTop = (bodyTop + bodyBottom) / 2f - totalBlockH / 2f

            val tileFillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                style = Paint.Style.FILL
                color = cfg.accentColor.withAlpha(0.20f)
            }
            val tileBorderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                style = Paint.Style.STROKE
                strokeWidth = (1.1f * pxPerDp).coerceIn(0.9f, 1.8f)
                color = cfg.textColor.withAlpha(0.28f)
            }
            val bmpPaint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)

            for (i in displayed.indices) {
                val item = displayed[i]
                val cx = cardRect.left + colW * (i + 0.5f)
                val tileRect = RectF(
                    cx - tileSize / 2f,
                    blockTop,
                    cx + tileSize / 2f,
                    blockTop + tileSize
                )

                var drewAppIcon = false
                if (cfg.useRealAppIcons && item.type == "app" && item.target.isNotBlank() && item.iconKey == "auto") {
                    try {
                        val iconDrawable = context.packageManager.getApplicationIcon(item.target)
                        val iconBmp = drawableToBitmap(iconDrawable, (tileSize * 1.15f).toInt())
                        if (iconBmp != null) {
                            canvas.save()
                            val clipPath = Path().apply {
                                addRoundRect(tileRect, tileR, tileR, Path.Direction.CW)
                            }
                            canvas.clipPath(clipPath)
                            canvas.drawBitmap(iconBmp, null, tileRect, bmpPaint)
                            canvas.restore()
                            canvas.drawRoundRect(tileRect, tileR, tileR, tileBorderPaint)
                            iconBmp.recycle()
                            drewAppIcon = true
                        }
                    } catch (_: Throwable) {
                    }
                }

                if (!drewAppIcon) {
                    canvas.drawRoundRect(tileRect, tileR, tileR, tileFillPaint)
                    canvas.drawRoundRect(tileRect, tileR, tileR, tileBorderPaint)
                    drawVectorIcon(
                        canvas = canvas,
                        cx = tileRect.centerX(),
                        cy = tileRect.centerY(),
                        size = tileSize * 0.56f,
                        iconKey = resolveIconKey(item),
                        color = cfg.textColor
                    )
                }

                if (showLbl) {
                    val text = item.label.trim().ifEmpty {
                        when (item.type) {
                            "telegram" -> "Telegram"
                            "phone" -> "Звонок"
                            "url" -> "Сайт"
                            else -> "App"
                        }
                    }
                    val fittedLbl = TextUtils.ellipsize(text, labelPaint, colW * 0.88f, TextUtils.TruncateAt.END).toString()
                    val labelTop = tileRect.bottom + gapY
                    canvas.drawText(fittedLbl, cx, labelTop - lFm.ascent, labelPaint)
                }
            }
        }

        if (cfg.showGlassBg) {
            val borderWidth = (1.6f * pxPerDp).coerceIn(1.2f, 2.5f)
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
        }

        return output
    }
}
