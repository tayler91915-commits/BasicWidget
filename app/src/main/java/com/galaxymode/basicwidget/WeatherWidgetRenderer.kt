package com.galaxymode.basicwidget

import android.content.Context
import android.graphics.*
import android.text.TextPaint
import android.text.TextUtils
import org.json.JSONArray
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale
import kotlin.math.cos
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sin

data class WeatherCityOption(
    val name: String,
    val admin: String,
    val country: String,
    val lat: Double,
    val lon: Double
)

data class WeatherForecastSlot(
    val label: String,
    val tempC: Int,
    val minTempC: Int = Int.MIN_VALUE,
    val weatherCode: Int
)

data class WeatherCachedData(
    val tempC: Int = 0,
    val feelsLikeC: Int = 0,
    val weatherCode: Int = 0,
    val isDay: Boolean = true,
    val updatedAtMs: Long = 0L,
    val hourly: List<WeatherForecastSlot> = emptyList(),
    val daily: List<WeatherForecastSlot> = emptyList()
)

data class WeatherWidgetConfig(
    val cityName: String = "Москва",
    val lat: Double = 55.7558,
    val lon: Double = 37.6173,
    val forecastMode: String = "hourly", // "hourly" | "daily"
    val showFeelsLike: Boolean = true,
    val showGlassBg: Boolean = true,
    val rectColor: Int = Color.WHITE,
    val glassAlpha: Float = 0.22f,
    val cornerRadiusDp: Float = 22f,
    val textColor: Int = Color.WHITE,
    val subColor: Int = Color.parseColor("#CBD5E1"),
    val accentColor: Int = Color.parseColor("#38BDF8"),
    val fontId: String = "inter",
    val fontWeight: String = "regular",
    val fontItalic: Boolean = false
)

object WeatherWidgetRenderer {

    private const val PREFS_NAME = "basic_weather_widget"
    private const val CACHE_PREFS = "basic_weather_cache"

    private fun Int.withAlpha(alphaFraction: Float): Int {
        val a = (alphaFraction.coerceIn(0f, 1f) * 255).toInt()
        return (this and 0x00FFFFFF) or (a shl 24)
    }

    private fun luminance(color: Int): Float {
        return (0.299f * Color.red(color) + 0.587f * Color.green(color) + 0.114f * Color.blue(color)) / 255f
    }

    fun saveConfig(context: Context, cfg: WeatherWidgetConfig) {
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE).edit()
            .putString("cityName", cfg.cityName)
            .putString("lat", cfg.lat.toString())
            .putString("lon", cfg.lon.toString())
            .putString("forecastMode", cfg.forecastMode)
            .putBoolean("showFeelsLike", cfg.showFeelsLike)
            .putBoolean("showGlassBg", cfg.showGlassBg)
            .putInt("rectColor", cfg.rectColor)
            .putFloat("glassAlpha", cfg.glassAlpha.coerceIn(0.06f, 0.80f))
            .putFloat("cornerRadiusDp", cfg.cornerRadiusDp.coerceIn(4f, 36f))
            .putInt("textColor", cfg.textColor)
            .putInt("subColor", cfg.subColor)
            .putInt("accentColor", cfg.accentColor)
            .putString("fontId", cfg.fontId)
            .putString("fontWeight", cfg.fontWeight)
            .putBoolean("fontItalic", cfg.fontItalic)
            .apply()
    }

    fun loadConfig(context: Context): WeatherWidgetConfig {
        val p = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        return WeatherWidgetConfig(
            cityName = p.getString("cityName", "Москва") ?: "Москва",
            lat = p.getString("lat", "55.7558")?.toDoubleOrNull() ?: 55.7558,
            lon = p.getString("lon", "37.6173")?.toDoubleOrNull() ?: 37.6173,
            forecastMode = p.getString("forecastMode", "hourly") ?: "hourly",
            showFeelsLike = p.getBoolean("showFeelsLike", true),
            showGlassBg = p.getBoolean("showGlassBg", true),
            rectColor = p.getInt("rectColor", Color.WHITE),
            glassAlpha = p.getFloat("glassAlpha", 0.22f).coerceIn(0.06f, 0.80f),
            cornerRadiusDp = p.getFloat("cornerRadiusDp", 22f).coerceIn(4f, 36f),
            textColor = p.getInt("textColor", Color.WHITE),
            subColor = p.getInt("subColor", Color.parseColor("#CBD5E1")),
            accentColor = p.getInt("accentColor", Color.parseColor("#38BDF8")),
            fontId = p.getString("fontId", "inter") ?: "inter",
            fontWeight = p.getString("fontWeight", "regular") ?: "regular",
            fontItalic = p.getBoolean("fontItalic", false)
        )
    }

    fun saveCache(context: Context, data: WeatherCachedData) {
        val root = JSONObject().apply {
            put("tempC", data.tempC)
            put("feelsLikeC", data.feelsLikeC)
            put("weatherCode", data.weatherCode)
            put("isDay", data.isDay)
            put("updatedAtMs", data.updatedAtMs)
            put("hourly", JSONArray().apply {
                for (s in data.hourly) {
                    put(JSONObject().apply {
                        put("l", s.label)
                        put("t", s.tempC)
                        put("c", s.weatherCode)
                    })
                }
            })
            put("daily", JSONArray().apply {
                for (s in data.daily) {
                    put(JSONObject().apply {
                        put("l", s.label)
                        put("t", s.tempC)
                        put("m", s.minTempC)
                        put("c", s.weatherCode)
                    })
                }
            })
        }
        context.getSharedPreferences(CACHE_PREFS, Context.MODE_PRIVATE).edit()
            .putString("json", root.toString())
            .apply()
    }

    fun loadCache(context: Context): WeatherCachedData? {
        val raw = context.getSharedPreferences(CACHE_PREFS, Context.MODE_PRIVATE)
            .getString("json", null) ?: return null
        return try {
            val root = JSONObject(raw)
            val hourly = mutableListOf<WeatherForecastSlot>()
            val hArr = root.optJSONArray("hourly")
            if (hArr != null) {
                for (i in 0 until hArr.length()) {
                    val o = hArr.optJSONObject(i) ?: continue
                    hourly.add(
                        WeatherForecastSlot(
                            label = o.optString("l", ""),
                            tempC = o.optInt("t", 0),
                            weatherCode = o.optInt("c", 0)
                        )
                    )
                }
            }
            val daily = mutableListOf<WeatherForecastSlot>()
            val dArr = root.optJSONArray("daily")
            if (dArr != null) {
                for (i in 0 until dArr.length()) {
                    val o = dArr.optJSONObject(i) ?: continue
                    daily.add(
                        WeatherForecastSlot(
                            label = o.optString("l", ""),
                            tempC = o.optInt("t", 0),
                            minTempC = o.optInt("m", Int.MIN_VALUE),
                            weatherCode = o.optInt("c", 0)
                        )
                    )
                }
            }
            WeatherCachedData(
                tempC = root.optInt("tempC", 0),
                feelsLikeC = root.optInt("feelsLikeC", 0),
                weatherCode = root.optInt("weatherCode", 0),
                isDay = root.optBoolean("isDay", true),
                updatedAtMs = root.optLong("updatedAtMs", 0L),
                hourly = hourly,
                daily = daily
            )
        } catch (_: Throwable) {
            null
        }
    }

    private fun httpGet(urlStr: String): String? {
        var conn: HttpURLConnection? = null
        return try {
            conn = (URL(urlStr).openConnection() as HttpURLConnection).apply {
                requestMethod = "GET"
                connectTimeout = 8000
                readTimeout = 8000
                setRequestProperty("User-Agent", "BasicWidget/1.0")
            }
            if (conn.responseCode in 200..299) {
                conn.inputStream.bufferedReader(Charsets.UTF_8).use { it.readText() }
            } else {
                null
            }
        } catch (_: Throwable) {
            null
        } finally {
            try { conn?.disconnect() } catch (_: Throwable) {}
        }
    }

    fun searchCities(query: String): List<WeatherCityOption> {
        val clean = query.trim()
        if (clean.length < 2) return emptyList()
        val encoded = URLEncoder.encode(clean, "UTF-8")
        val url = "https://geocoding-api.open-meteo.com/v1/search?name=$encoded&count=5&language=ru&format=json"
        val raw = httpGet(url) ?: return emptyList()
        return try {
            val arr = JSONObject(raw).optJSONArray("results") ?: return emptyList()
            val out = mutableListOf<WeatherCityOption>()
            for (i in 0 until arr.length()) {
                val o = arr.optJSONObject(i) ?: continue
                val name = o.optString("name", "").trim()
                if (name.isEmpty()) continue
                out.add(
                    WeatherCityOption(
                        name = name,
                        admin = o.optString("admin1", ""),
                        country = o.optString("country", ""),
                        lat = o.optDouble("latitude", 0.0),
                        lon = o.optDouble("longitude", 0.0)
                    )
                )
            }
            out
        } catch (_: Throwable) {
            emptyList()
        }
    }

    fun fetchWeather(context: Context, cfg: WeatherWidgetConfig): WeatherCachedData? {
        val latStr = String.format(Locale.US, "%.4f", cfg.lat)
        val lonStr = String.format(Locale.US, "%.4f", cfg.lon)
        val url = "https://api.open-meteo.com/v1/forecast" +
            "?latitude=$latStr&longitude=$lonStr" +
            "&current=temperature_2m,apparent_temperature,weather_code,is_day" +
            "&hourly=temperature_2m,weather_code" +
            "&daily=weather_code,temperature_2m_max,temperature_2m_min" +
            "&timezone=auto&forecast_days=5"
        val raw = httpGet(url) ?: return null
        return try {
            val root = JSONObject(raw)
            val current = root.optJSONObject("current") ?: return null
            val tempC = current.optDouble("temperature_2m", 0.0).roundToInt()
            val feelsC = current.optDouble("apparent_temperature", tempC.toDouble()).roundToInt()
            val wCode = current.optInt("weather_code", 0)
            val isDay = current.optInt("is_day", 1) == 1
            val currentIso = current.optString("time", "")

            // Почасовой прогноз: 4 слота с шагом 3 часа от текущего времени
            val hourlySlots = mutableListOf<WeatherForecastSlot>()
            val hourlyObj = root.optJSONObject("hourly")
            if (hourlyObj != null) {
                val times = hourlyObj.optJSONArray("time")
                val temps = hourlyObj.optJSONArray("temperature_2m")
                val codes = hourlyObj.optJSONArray("weather_code")
                if (times != null && temps != null && codes != null) {
                    val curPrefix = if (currentIso.length >= 13) currentIso.substring(0, 13) else ""
                    var startIdx = 0
                    if (curPrefix.isNotEmpty()) {
                        for (i in 0 until times.length()) {
                            if (times.optString(i, "").startsWith(curPrefix)) {
                                startIdx = i
                                break
                            }
                        }
                    }
                    for (step in 1..4) {
                        val idx = startIdx + step * 3
                        if (idx < times.length() && idx < temps.length() && idx < codes.length()) {
                            val tStr = times.optString(idx, "")
                            val hhmm = if (tStr.length >= 16) tStr.substring(11, 16) else "+${step * 3}ч"
                            hourlySlots.add(
                                WeatherForecastSlot(
                                    label = hhmm,
                                    tempC = temps.optDouble(idx, 0.0).roundToInt(),
                                    weatherCode = codes.optInt(idx, 0)
                                )
                            )
                        }
                    }
                }
            }

            // Прогноз по дням: 4 следующих дня
            val dailySlots = mutableListOf<WeatherForecastSlot>()
            val dailyObj = root.optJSONObject("daily")
            val dayNames = arrayOf("Вс", "Пн", "Вт", "Ср", "Чт", "Пт", "Сб")
            val dateParser = SimpleDateFormat("yyyy-MM-dd", Locale.US)
            if (dailyObj != null) {
                val times = dailyObj.optJSONArray("time")
                val maxT = dailyObj.optJSONArray("temperature_2m_max")
                val minT = dailyObj.optJSONArray("temperature_2m_min")
                val codes = dailyObj.optJSONArray("weather_code")
                if (times != null && maxT != null && minT != null && codes != null) {
                    val cal = Calendar.getInstance()
                    for (i in 1..4) {
                        if (i < times.length() && i < maxT.length() && i < minT.length() && i < codes.length()) {
                            val dStr = times.optString(i, "")
                            val label = try {
                                val parsed = dateParser.parse(dStr)
                                if (parsed != null) {
                                    cal.time = parsed
                                    dayNames[(cal.get(Calendar.DAY_OF_WEEK) - 1).coerceIn(0, 6)]
                                } else dStr
                            } catch (_: Throwable) {
                                dStr
                            }
                            dailySlots.add(
                                WeatherForecastSlot(
                                    label = label,
                                    tempC = maxT.optDouble(i, 0.0).roundToInt(),
                                    minTempC = minT.optDouble(i, 0.0).roundToInt(),
                                    weatherCode = codes.optInt(i, 0)
                                )
                            )
                        }
                    }
                }
            }

            val data = WeatherCachedData(
                tempC = tempC,
                feelsLikeC = feelsC,
                weatherCode = wCode,
                isDay = isDay,
                updatedAtMs = System.currentTimeMillis(),
                hourly = hourlySlots,
                daily = dailySlots
            )
            saveCache(context, data)
            data
        } catch (_: Throwable) {
            null
        }
    }

    fun describeWeatherCode(code: Int): String {
        return when (code) {
            0 -> "Ясно"
            1 -> "Малооблачно"
            2 -> "Переменная облачность"
            3 -> "Пасмурно"
            45, 48 -> "Туман"
            51, 53, 55, 56, 57 -> "Морось"
            61, 63, 65, 66, 67, 80, 81, 82 -> "Дождь"
            71, 73, 75, 77, 85, 86 -> "Снег"
            95, 96, 99 -> "Гроза"
            else -> "Облачно"
        }
    }

    private fun formatTemp(t: Int): String = if (t > 0) "+$t°" else "$t°"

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
                    Color.argb(105, 0, 0, 0)
                )
            }
        }
    }

    private fun drawCloudShape(canvas: Canvas, cx: Float, cy: Float, size: Float, paint: Paint) {
        val rMain = size * 0.25f
        val rLeft = size * 0.19f
        val rRight = size * 0.17f
        val baseY = cy + size * 0.16f
        val path = Path().apply {
            addCircle(cx - size * 0.18f, baseY - rLeft * 0.65f, rLeft, Path.Direction.CW)
            addCircle(cx + size * 0.02f, baseY - rMain * 0.95f, rMain, Path.Direction.CW)
            addCircle(cx + size * 0.23f, baseY - rRight * 0.62f, rRight, Path.Direction.CW)
            addRoundRect(
                RectF(cx - size * 0.36f, baseY - rLeft * 0.85f, cx + size * 0.39f, baseY + size * 0.04f),
                rLeft * 0.5f,
                rLeft * 0.5f,
                Path.Direction.CW
            )
        }
        canvas.drawPath(path, paint)
    }

    private fun drawWeatherIcon(
        canvas: Canvas,
        cx: Float,
        cy: Float,
        size: Float,
        code: Int,
        isDay: Boolean,
        mainColor: Int,
        accentColor: Int
    ) {
        val sunColor = Color.parseColor("#FBBF24")
        val fillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }
        val strokePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeWidth = (size * 0.075f).coerceIn(1.4f, 3.6f)
            strokeCap = Paint.Cap.ROUND
        }

        when (code) {
            0 -> {
                if (isDay) {
                    fillPaint.color = sunColor
                    strokePaint.color = sunColor
                    val r = size * 0.23f
                    canvas.drawCircle(cx, cy, r, fillPaint)
                    for (i in 0 until 8) {
                        val angle = Math.toRadians(i * 45.0)
                        val x1 = cx + (r * 1.42f * cos(angle)).toFloat()
                        val y1 = cy + (r * 1.42f * sin(angle)).toFloat()
                        val x2 = cx + (r * 1.88f * cos(angle)).toFloat()
                        val y2 = cy + (r * 1.88f * sin(angle)).toFloat()
                        canvas.drawLine(x1, y1, x2, y2, strokePaint)
                    }
                } else {
                    fillPaint.color = accentColor
                    val moonR = size * 0.30f
                    val path = Path().apply {
                        addCircle(cx, cy, moonR, Path.Direction.CW)
                        val cut = Path().apply {
                            addCircle(cx + moonR * 0.48f, cy - moonR * 0.32f, moonR * 0.85f, Path.Direction.CW)
                        }
                        op(cut, Path.Op.DIFFERENCE)
                    }
                    canvas.drawPath(path, fillPaint)
                }
            }
            1, 2 -> {
                fillPaint.color = if (isDay) sunColor else accentColor
                canvas.drawCircle(cx + size * 0.16f, cy - size * 0.15f, size * 0.20f, fillPaint)
                fillPaint.color = mainColor.withAlpha(0.95f)
                drawCloudShape(canvas, cx - size * 0.04f, cy + size * 0.06f, size * 0.92f, fillPaint)
            }
            45, 48 -> {
                fillPaint.color = mainColor.withAlpha(0.85f)
                drawCloudShape(canvas, cx, cy - size * 0.08f, size * 0.88f, fillPaint)
                strokePaint.color = mainColor.withAlpha(0.65f)
                canvas.drawLine(cx - size * 0.26f, cy + size * 0.22f, cx + size * 0.26f, cy + size * 0.22f, strokePaint)
                canvas.drawLine(cx - size * 0.18f, cy + size * 0.34f, cx + size * 0.18f, cy + size * 0.34f, strokePaint)
            }
            51, 53, 55, 56, 57, 61, 63, 65, 66, 67, 80, 81, 82 -> {
                fillPaint.color = mainColor.withAlpha(0.92f)
                drawCloudShape(canvas, cx, cy - size * 0.10f, size * 0.90f, fillPaint)
                strokePaint.color = accentColor
                val dropTop = cy + size * 0.17f
                val dropBot = cy + size * 0.34f
                for (dx in listOf(-0.18f, 0f, 0.18f)) {
                    canvas.drawLine(
                        cx + size * dx,
                        dropTop,
                        cx + size * (dx - 0.05f),
                        dropBot,
                        strokePaint
                    )
                }
            }
            71, 73, 75, 77, 85, 86 -> {
                fillPaint.color = mainColor.withAlpha(0.92f)
                drawCloudShape(canvas, cx, cy - size * 0.10f, size * 0.90f, fillPaint)
                fillPaint.color = accentColor
                val dotR = (size * 0.055f).coerceIn(1.8f, 4.2f)
                canvas.drawCircle(cx - size * 0.18f, cy + size * 0.24f, dotR, fillPaint)
                canvas.drawCircle(cx, cy + size * 0.32f, dotR, fillPaint)
                canvas.drawCircle(cx + size * 0.18f, cy + size * 0.24f, dotR, fillPaint)
            }
            95, 96, 99 -> {
                fillPaint.color = mainColor.withAlpha(0.90f)
                drawCloudShape(canvas, cx, cy - size * 0.12f, size * 0.90f, fillPaint)
                fillPaint.color = sunColor
                val bolt = Path().apply {
                    moveTo(cx + size * 0.04f, cy + size * 0.10f)
                    lineTo(cx - size * 0.10f, cy + size * 0.26f)
                    lineTo(cx + size * 0.01f, cy + size * 0.26f)
                    lineTo(cx - size * 0.06f, cy + size * 0.42f)
                    lineTo(cx + size * 0.12f, cy + size * 0.22f)
                    lineTo(cx + size * 0.01f, cy + size * 0.22f)
                    close()
                }
                canvas.drawPath(bolt, fillPaint)
            }
            else -> {
                fillPaint.color = mainColor.withAlpha(0.92f)
                drawCloudShape(canvas, cx, cy, size * 0.95f, fillPaint)
            }
        }
    }

    fun render(
        context: Context,
        width: Int,
        height: Int,
        cfg: WeatherWidgetConfig,
        radiusScale: Float = 1f,
        dataOverride: WeatherCachedData? = null
    ): Bitmap {
        val w = width.coerceAtLeast(220)
        val h = height.coerceAtLeast(120)
        val output = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(output)

        val density = context.resources.displayMetrics.density
        val inset = if (cfg.showGlassBg) (min(w, h) * 0.045f).coerceIn(5f, 12f) else 4f
        val cardRect = RectF(inset, inset, w - inset, h - inset)
        val maxRadius = (min(cardRect.width(), cardRect.height()) * 0.42f).coerceAtLeast(6f)
        val radius = (cfg.cornerRadiusDp * density * radiusScale).coerceIn(4f, maxRadius)
        val cardPath = Path().apply { addRoundRect(cardRect, radius, radius, Path.Direction.CW) }

        if (cfg.showGlassBg) {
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

        val data = dataOverride ?: loadCache(context)
        val padX = (cardRect.width() * 0.075f).coerceIn(12f, 28f)
        val padY = (cardRect.height() * 0.10f).coerceIn(10f, 22f)
        val inner = RectF(
            cardRect.left + padX,
            cardRect.top + padY,
            cardRect.right - padX,
            cardRect.bottom - padY
        )

        val slots = if (data != null) {
            if (cfg.forecastMode == "daily") data.daily else data.hourly
        } else {
            emptyList()
        }
        val showForecastRow = slots.isNotEmpty() && inner.height() >= 105f

        val topSectionBottom = if (showForecastRow) inner.top + inner.height() * 0.56f else inner.bottom
        val topH = (topSectionBottom - inner.top).coerceAtLeast(40f)

        // Левая часть шапки: температура + город + описание
        val tempSize = min(topH * 0.62f, inner.width() * 0.24f).coerceIn(22f, 56f)
        val citySize = (tempSize * 0.36f).coerceIn(11f, 22f)
        val descSize = (tempSize * 0.27f).coerceIn(9.5f, 16f)

        val tempPaint = buildTextPaint(context, cfg.fontId, "bold", cfg.fontItalic, cfg.textColor, tempSize, Paint.Align.LEFT)
        val cityPaint = buildTextPaint(context, cfg.fontId, "bold", cfg.fontItalic, cfg.textColor.withAlpha(0.94f), citySize, Paint.Align.LEFT)
        val descPaint = buildTextPaint(context, cfg.fontId, cfg.fontWeight, cfg.fontItalic, cfg.subColor, descSize, Paint.Align.LEFT)

        val tempStr = if (data != null) formatTemp(data.tempC) else "--°"
        val tempW = tempPaint.measureText(tempStr)
        val tFm = tempPaint.fontMetrics
        val topCenterY = (inner.top + topSectionBottom) / 2f
        canvas.drawText(tempStr, inner.left, topCenterY - (tFm.ascent + tFm.descent) / 2f, tempPaint)

        // Иконка справа
        val iconSize = min(topH * 0.80f, inner.width() * 0.22f).coerceIn(28f, 68f)
        val iconCx = inner.right - iconSize * 0.52f
        drawWeatherIcon(
            canvas = canvas,
            cx = iconCx,
            cy = topCenterY,
            size = iconSize,
            code = data?.weatherCode ?: 2,
            isDay = data?.isDay ?: true,
            mainColor = cfg.textColor,
            accentColor = cfg.accentColor
        )

        // Город и описание между температурой и иконкой
        val midLeft = inner.left + tempW + (inner.width() * 0.045f).coerceIn(8f, 18f)
        val midRight = iconCx - iconSize * 0.58f
        val midW = (midRight - midLeft).coerceAtLeast(30f)

        val cityFitted = TextUtils.ellipsize(cfg.cityName.ifBlank { "Город" }, cityPaint, midW, TextUtils.TruncateAt.END).toString()
        val descStr = if (data != null) {
            val base = describeWeatherCode(data.weatherCode)
            if (cfg.showFeelsLike) "$base · ощущ. ${formatTemp(data.feelsLikeC)}" else base
        } else {
            "Нажмите для обновления"
        }
        val descFitted = TextUtils.ellipsize(descStr, descPaint, midW, TextUtils.TruncateAt.END).toString()

        val cFm = cityPaint.fontMetrics
        val dFm = descPaint.fontMetrics
        val cH = cFm.descent - cFm.ascent
        val dH = dFm.descent - dFm.ascent
        val midGap = (topH * 0.05f).coerceIn(2f, 6f)
        val midTop = topCenterY - (cH + midGap + dH) / 2f

        canvas.drawText(cityFitted, midLeft, midTop - cFm.ascent, cityPaint)
        canvas.drawText(descFitted, midLeft, midTop + cH + midGap - dFm.ascent, descPaint)

        // Нижняя строка прогноза (4 слота)
        if (showForecastRow) {
            val divPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.argb(40, 255, 255, 255)
                strokeWidth = (0.9f * density * radiusScale).coerceIn(0.8f, 1.4f)
            }
            val divY = topSectionBottom + (inner.height() * 0.02f)
            canvas.drawLine(inner.left, divY, inner.right, divY, divPaint)

            val rowTop = divY + (inner.height() * 0.04f)
            val rowH = (inner.bottom - rowTop).coerceAtLeast(32f)
            val count = slots.size.coerceAtMost(4)
            val colW = inner.width() / count.toFloat()

            val slotLabelSize = min(rowH * 0.25f, colW * 0.24f).coerceIn(9f, 15f)
            val slotTempSize = min(rowH * 0.28f, colW * 0.26f).coerceIn(10f, 17f)
            val slotLabelPaint = buildTextPaint(context, cfg.fontId, cfg.fontWeight, false, cfg.subColor, slotLabelSize, Paint.Align.CENTER)
            val slotTempPaint = buildTextPaint(context, cfg.fontId, "bold", false, cfg.textColor, slotTempSize, Paint.Align.CENTER)
            val slFm = slotLabelPaint.fontMetrics
            val stFm = slotTempPaint.fontMetrics
            val miniIconSize = min(rowH * 0.36f, colW * 0.34f).coerceIn(14f, 28f)

            for (i in 0 until count) {
                val slot = slots[i]
                val cx = inner.left + colW * (i + 0.5f)

                canvas.drawText(slot.label, cx, rowTop - slFm.ascent, slotLabelPaint)
                drawWeatherIcon(
                    canvas = canvas,
                    cx = cx,
                    cy = rowTop + rowH * 0.50f,
                    size = miniIconSize,
                    code = slot.weatherCode,
                    isDay = true,
                    mainColor = cfg.textColor,
                    accentColor = cfg.accentColor
                )
                val tLabel = if (cfg.forecastMode == "daily" && slot.minTempC != Int.MIN_VALUE) {
                    "${formatTemp(slot.tempC)}/${formatTemp(slot.minTempC)}"
                } else {
                    formatTemp(slot.tempC)
                }
                canvas.drawText(tLabel, cx, inner.bottom - stFm.descent, slotTempPaint)
            }
        }

        if (cfg.showGlassBg) {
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
        }

        return output
    }
}
