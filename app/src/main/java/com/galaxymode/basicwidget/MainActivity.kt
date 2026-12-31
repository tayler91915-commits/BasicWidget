package com.galaxymode.basicwidget

import android.Manifest
import android.app.AlarmManager
import android.app.DatePickerDialog
import android.app.TimePickerDialog
import android.appwidget.AppWidgetManager
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Color as AndroidColor
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.os.PowerManager
import android.os.SystemClock
import android.provider.Settings
import android.util.LruCache
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsControllerCompat
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.File
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale
import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.max
import kotlin.math.roundToInt

private val BgObsidian = Color(0xFF070709)
private val SurfaceCard = Color(0xFF111116)
private val SurfaceElevated = Color(0xFF1A1A22)
private val Hairline = Color.White.copy(alpha = 0.08f)
private val TextPrimary = Color(0xFFF5F7FA)
private val TextSecondary = Color(0xFF8A8F9E)
private val TextMuted = Color(0xFF5D6270)
private val StatusGreen = Color(0xFF34D399)
private val StatusAmber = Color(0xFFFBBF24)
private val DangerTint = Color(0xFFFB7185)
private val WeekendRed = Color(0xFFFF4554)

private val GlassPalette = listOf(
    AndroidColor.WHITE,
    AndroidColor.parseColor("#CBD5E1"),
    AndroidColor.parseColor("#0B0B0F"),
    AndroidColor.parseColor("#1E293B"),
    AndroidColor.parseColor("#38BDF8"),
    AndroidColor.parseColor("#2563EB"),
    AndroidColor.parseColor("#8B5CF6"),
    AndroidColor.parseColor("#EC4899"),
    AndroidColor.parseColor("#10B981"),
    AndroidColor.parseColor("#14B8A6"),
    AndroidColor.parseColor("#F59E0B"),
    AndroidColor.parseColor("#EF4444")
)

private val TextPalette = listOf(
    AndroidColor.WHITE,
    AndroidColor.parseColor("#CBD5E1"),
    AndroidColor.parseColor("#FDE68A"),
    AndroidColor.parseColor("#67E8F9"),
    AndroidColor.parseColor("#38BDF8"),
    AndroidColor.parseColor("#A78BFA"),
    AndroidColor.parseColor("#FB7185"),
    AndroidColor.parseColor("#34D399"),
    AndroidColor.parseColor("#1E293B"),
    AndroidColor.parseColor("#0B0B0F")
)

private val AccentPalette = listOf(
    AndroidColor.parseColor("#34D399"),
    AndroidColor.parseColor("#38BDF8"),
    AndroidColor.parseColor("#A78BFA"),
    AndroidColor.parseColor("#FB7185"),
    AndroidColor.parseColor("#FBBF24"),
    AndroidColor.WHITE
)

private val BACKUP_PREF_NAMES = listOf(
    "basic_widget",
    "basic_media_widget",
    "basic_schedule_widget",
    "basic_reminder_widget",
    "basic_checklist_widget",
    "basic_countdown_widget",
    "basic_calendar_widget",
    "basic_battery_widget",
    "basic_music_widget",
    "basic_weather_widget",
    "basic_habits_widget",
    "basic_steps_water_widget",
    "basic_quick_actions_widget"
)

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        WindowCompat.setDecorFitsSystemWindows(window, false)
        window.statusBarColor = AndroidColor.TRANSPARENT
        window.navigationBarColor = AndroidColor.TRANSPARENT
        WindowInsetsControllerCompat(window, window.decorView).apply {
            isAppearanceLightStatusBars = false
            isAppearanceLightNavigationBars = false
        }

        val initialSection = when (intent?.getStringExtra("open_section")) {
            "media" -> 1
            "schedule" -> 2
            "reminder" -> 3
            "checklist" -> 4
            "countdown" -> 5
            "calendar" -> 6
            "battery" -> 7
            "music" -> 8
            "weather" -> 9
            "habits" -> 10
            "steps_water" -> 11
            "quick_actions" -> 12
            else -> 0
        }
        val initialWidgetId = intent?.getIntExtra(
            "widget_id",
            AppWidgetManager.INVALID_APPWIDGET_ID
        ) ?: AppWidgetManager.INVALID_APPWIDGET_ID

        setContent {
            val minimalScheme = darkColorScheme(
                primary = Color.White,
                onPrimary = Color.Black,
                background = BgObsidian,
                surface = SurfaceCard,
                onBackground = TextPrimary,
                onSurface = TextPrimary
            )
            MaterialTheme(colorScheme = minimalScheme) {
                BasicWidgetApp(
                    initialSection = initialSection,
                    initialWidgetId = initialWidgetId
                )
            }
        }
    }
}

private fun scaleDownBitmap(source: Bitmap, maxSide: Int = 1080): Bitmap {
    val longest = max(source.width, source.height)
    if (longest <= maxSide) return source
    val scale = maxSide.toFloat() / longest.toFloat()
    return Bitmap.createScaledBitmap(
        source,
        (source.width * scale).roundToInt(),
        (source.height * scale).roundToInt(),
        true
    )
}

private fun hasClockBackgroundFiles(context: Context): Boolean {
    return File(context.filesDir, "bg_photo.png").exists() ||
        File(context.filesDir, "subject_photo.png").exists()
}

private fun hasNotificationPermission(context: Context): Boolean {
    return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
        ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.POST_NOTIFICATIONS
        ) == PackageManager.PERMISSION_GRANTED
    } else {
        true
    }
}

private fun isBackgroundReady(context: Context): Boolean {
    val pm = context.getSystemService(Context.POWER_SERVICE) as PowerManager
    val am = context.getSystemService(Context.ALARM_SERVICE) as AlarmManager
    val alarmOk = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) am.canScheduleExactAlarms() else true
    val batteryOk = pm.isIgnoringBatteryOptimizations(context.packageName)
    val notifOk = hasNotificationPermission(context)
    return alarmOk && batteryOk && notifOk
}

private fun formatSpeed(speed: Float): String {
    return if (speed % 1f == 0f) {
        "${speed.toInt()}×"
    } else {
        "${String.format(Locale.US, "%.2f", speed).trimEnd('0').trimEnd('.')}×"
    }
}

private fun updateAllWidgetsSafe(context: Context) {
    try { ClockWidgetProvider.updateAll(context) } catch (_: Throwable) {}
    try { MediaWidgetProvider.updateAll(context) } catch (_: Throwable) {}
    try { ScheduleWidgetProvider.updateAll(context) } catch (_: Throwable) {}
    try { ReminderWidgetProvider.updateAll(context) } catch (_: Throwable) {}
    try { ChecklistWidgetProvider.updateAll(context) } catch (_: Throwable) {}
    try { CountdownWidgetProvider.updateAll(context) } catch (_: Throwable) {}
    try { CalendarWidgetProvider.updateAll(context) } catch (_: Throwable) {}
    try { BatteryWidgetProvider.updateAll(context) } catch (_: Throwable) {}
    try { MusicWidgetProvider.updateAll(context) } catch (_: Throwable) {}
    try { WeatherWidgetProvider.updateAll(context) } catch (_: Throwable) {}
    try { HabitsWidgetProvider.updateAll(context) } catch (_: Throwable) {}
    try { StepsWaterWidgetProvider.updateAll(context) } catch (_: Throwable) {}
    try { QuickActionsWidgetProvider.updateAll(context) } catch (_: Throwable) {}
}

private fun exportBackupJson(context: Context): String {
    val root = JSONObject()
    root.put("app", "BasicWidget")
    root.put("version", 8)
    root.put("exportedAt", System.currentTimeMillis())
    val prefsObj = JSONObject()
    for (prefName in BACKUP_PREF_NAMES) {
        val entries = context.getSharedPreferences(prefName, Context.MODE_PRIVATE).all
        val sectionObj = JSONObject()
        for ((k, v) in entries) {
            if (v == null) continue
            val item = JSONObject()
            when (v) {
                is Boolean -> { item.put("t", "b"); item.put("v", v) }
                is Int -> { item.put("t", "i"); item.put("v", v) }
                is Long -> { item.put("t", "l"); item.put("v", v) }
                is Float -> { item.put("t", "f"); item.put("v", v.toDouble()) }
                is String -> { item.put("t", "s"); item.put("v", v) }
                else -> continue
            }
            sectionObj.put(k, item)
        }
        prefsObj.put(prefName, sectionObj)
    }
    root.put("prefs", prefsObj)
    return root.toString(2)
}

private fun importBackupJson(context: Context, rawJson: String): Boolean {
    return try {
        val root = JSONObject(rawJson)
        val prefsObj = root.optJSONObject("prefs") ?: return false
        for (prefName in BACKUP_PREF_NAMES) {
            val sectionObj = prefsObj.optJSONObject(prefName) ?: continue
            val editor = context.getSharedPreferences(prefName, Context.MODE_PRIVATE).edit()
            editor.clear()
            val keys = sectionObj.keys()
            while (keys.hasNext()) {
                val k = keys.next()
                val item = sectionObj.optJSONObject(k) ?: continue
                when (item.optString("t")) {
                    "b" -> editor.putBoolean(k, item.optBoolean("v"))
                    "i" -> editor.putInt(k, item.optInt("v"))
                    "l" -> editor.putLong(k, item.optLong("v"))
                    "f" -> editor.putFloat(k, item.optDouble("v").toFloat())
                    "s" -> editor.putString(k, item.optString("v"))
                }
            }
            editor.apply()
        }

        val mediaCfg = MediaWidgetRenderer.loadConfig(context)
        if (mediaCfg.mediaType == "photo" && !MediaWidgetRenderer.getPhotoFile(context).exists()) {
            MediaWidgetRenderer.saveConfig(context, mediaCfg.copy(mediaType = "none", removePhotoBg = false))
        } else if (mediaCfg.mediaType == "video" && !MediaWidgetRenderer.hasFrames(context, mediaCfg.frameCount)) {
            MediaWidgetRenderer.saveConfig(context, mediaCfg.copy(mediaType = "none", isPlaying = false, frameCount = 0))
        }

        true
    } catch (_: Exception) {
        false
    }
}

private fun applyUnifiedGlassStyle(
    context: Context,
    rectColor: Int,
    glassAlpha: Float,
    cornerRadiusDp: Float,
    textColor: Int,
    timeColor: Int,
    textFontId: String,
    timeFontId: String,
    textWeight: String,
    timeWeight: String,
    textItalic: Boolean,
    timeItalic: Boolean
) {
    ScheduleWidgetRenderer.saveConfig(
        context,
        ScheduleWidgetRenderer.loadConfig(context).copy(
            rectColor = rectColor,
            glassAlpha = glassAlpha,
            cornerRadiusDp = cornerRadiusDp,
            textColor = textColor,
            timeColor = timeColor,
            textFontId = textFontId,
            timeFontId = timeFontId,
            textWeight = textWeight,
            timeWeight = timeWeight,
            textItalic = textItalic,
            timeItalic = timeItalic
        )
    )

    ReminderWidgetRenderer.saveConfig(
        context,
        ReminderWidgetRenderer.loadConfig(context).copy(
            rectColor = rectColor,
            glassAlpha = glassAlpha,
            cornerRadiusDp = cornerRadiusDp,
            textColor = textColor,
            timeColor = timeColor,
            textFontId = textFontId,
            timeFontId = timeFontId,
            textWeight = textWeight,
            timeWeight = timeWeight,
            textItalic = textItalic,
            timeItalic = timeItalic
        )
    )

    ChecklistWidgetRenderer.applyGlassStyleToAll(
        context = context,
        rectColor = rectColor,
        glassAlpha = glassAlpha,
        cornerRadiusDp = cornerRadiusDp,
        textColor = textColor,
        fontId = textFontId,
        fontWeight = textWeight,
        fontItalic = textItalic
    )

    CountdownWidgetRenderer.applyGlassStyleToAll(
        context = context,
        rectColor = rectColor,
        glassAlpha = glassAlpha,
        cornerRadiusDp = cornerRadiusDp,
        textColor = textColor,
        subColor = timeColor,
        labelFontId = textFontId,
        labelWeight = textWeight,
        labelItalic = textItalic
    )

    CalendarWidgetRenderer.saveConfig(
        context,
        CalendarWidgetRenderer.loadConfig(context).copy(
            rectColor = rectColor,
            glassAlpha = glassAlpha,
            cornerRadiusDp = cornerRadiusDp,
            textColor = textColor,
            fontId = textFontId,
            fontWeight = textWeight,
            fontItalic = textItalic
        )
    )

    BatteryWidgetRenderer.saveConfig(
        context,
        BatteryWidgetRenderer.loadConfig(context).copy(
            rectColor = rectColor,
            glassAlpha = glassAlpha,
            cornerRadiusDp = cornerRadiusDp,
            textColor = textColor,
            subColor = timeColor,
            fontId = textFontId,
            fontWeight = textWeight,
            fontItalic = textItalic
        )
    )

    MusicWidgetRenderer.saveConfig(
        context,
        MusicWidgetRenderer.loadConfig(context).copy(
            rectColor = rectColor,
            glassAlpha = glassAlpha,
            cornerRadiusDp = cornerRadiusDp,
            textColor = textColor,
            subColor = timeColor,
            fontId = textFontId,
            fontWeight = textWeight,
            fontItalic = textItalic
        )
    )

    WeatherWidgetRenderer.saveConfig(
        context,
        WeatherWidgetRenderer.loadConfig(context).copy(
            rectColor = rectColor,
            glassAlpha = glassAlpha,
            cornerRadiusDp = cornerRadiusDp,
            textColor = textColor,
            subColor = timeColor,
            fontId = textFontId,
            fontWeight = textWeight,
            fontItalic = textItalic
        )
    )

    HabitsWidgetRenderer.saveConfig(
        context,
        HabitsWidgetRenderer.loadConfig(context).copy(
            rectColor = rectColor,
            glassAlpha = glassAlpha,
            cornerRadiusDp = cornerRadiusDp,
            textColor = textColor,
            fontId = textFontId,
            fontWeight = textWeight,
            fontItalic = textItalic
        )
    )

    StepsWaterWidgetRenderer.saveConfig(
        context,
        StepsWaterWidgetRenderer.loadConfig(context).copy(
            rectColor = rectColor,
            glassAlpha = glassAlpha,
            cornerRadiusDp = cornerRadiusDp,
            textColor = textColor,
            subColor = timeColor,
            fontId = textFontId,
            fontWeight = textWeight,
            fontItalic = textItalic
        )
    )

    QuickActionsWidgetRenderer.saveConfig(
        context,
        QuickActionsWidgetRenderer.loadConfig(context).copy(
            rectColor = rectColor,
            glassAlpha = glassAlpha,
            cornerRadiusDp = cornerRadiusDp,
            textColor = textColor,
            fontId = textFontId,
            fontWeight = textWeight,
            fontItalic = textItalic
        )
    )

    try { ScheduleWidgetProvider.updateAll(context) } catch (_: Throwable) {}
    try { ReminderWidgetProvider.updateAll(context) } catch (_: Throwable) {}
    try { ChecklistWidgetProvider.updateAll(context) } catch (_: Throwable) {}
    try { CountdownWidgetProvider.updateAll(context) } catch (_: Throwable) {}
    try { CalendarWidgetProvider.updateAll(context) } catch (_: Throwable) {}
    try { BatteryWidgetProvider.updateAll(context) } catch (_: Throwable) {}
    try { MusicWidgetProvider.updateAll(context) } catch (_: Throwable) {}
    try { WeatherWidgetProvider.updateAll(context) } catch (_: Throwable) {}
    try { HabitsWidgetProvider.updateAll(context) } catch (_: Throwable) {}
    try { StepsWaterWidgetProvider.updateAll(context) } catch (_: Throwable) {}
    try { QuickActionsWidgetProvider.updateAll(context) } catch (_: Throwable) {}
}

@Composable
fun BasicWidgetApp(
    initialSection: Int = 0,
    initialWidgetId: Int = AppWidgetManager.INVALID_APPWIDGET_ID
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    var activeSection by rememberSaveable { mutableIntStateOf(initialSection) }
    var showSystemDialog by remember { mutableStateOf(false) }
    var showBackupDialog by remember { mutableStateOf(false) }
    var bgReady by remember { mutableStateOf(isBackgroundReady(context)) }
    var reloadVersion by remember { mutableIntStateOf(0) }

    val notifPermLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) {
        bgReady = isBackgroundReady(context)
    }

    val exportBackupLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("application/json")
    ) { uri: Uri? ->
        uri?.let {
            scope.launch {
                val ok = withContext(Dispatchers.IO) {
                    try {
                        val json = exportBackupJson(context)
                        context.contentResolver.openOutputStream(it)?.use { out ->
                            out.write(json.toByteArray(Charsets.UTF_8))
                        } != null
                    } catch (_: Exception) {
                        false
                    }
                }
                Toast.makeText(
                    context,
                    if (ok) "Бэкап сохранён" else "Не удалось сохранить бэкап",
                    Toast.LENGTH_SHORT
                ).show()
            }
        }
    }

    val importBackupLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocument()
    ) { uri: Uri? ->
        uri?.let {
            scope.launch {
                val ok = withContext(Dispatchers.IO) {
                    try {
                        val raw = context.contentResolver.openInputStream(it)?.use { input ->
                            input.bufferedReader(Charsets.UTF_8).readText()
                        } ?: return@withContext false
                        val restored = importBackupJson(context, raw)
                        if (restored) updateAllWidgetsSafe(context)
                        restored
                    } catch (_: Exception) {
                        false
                    }
                }
                if (ok) {
                    reloadVersion++
                    Toast.makeText(context, "Все настройки и виджеты восстановлены", Toast.LENGTH_LONG).show()
                } else {
                    Toast.makeText(context, "Неверный файл бэкапа", Toast.LENGTH_SHORT).show()
                }
            }
        }
    }

    LaunchedEffect(Unit) {
        withContext(Dispatchers.IO) {
            updateAllWidgetsSafe(context)
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(BgObsidian)
            .statusBarsPadding()
            .navigationBarsPadding()
            .padding(horizontal = 20.dp)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = 12.dp, bottom = 10.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column {
                Text(
                    text = "Basic Widget",
                    color = TextPrimary,
                    fontSize = 21.sp,
                    fontWeight = FontWeight.SemiBold,
                    letterSpacing = (-0.4).sp
                )
                Text(
                    text = "by Galaxy Mode",
                    color = TextMuted,
                    fontSize = 11.sp,
                    letterSpacing = 0.4.sp
                )
            }

            Row(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(
                    modifier = Modifier
                        .clip(CircleShape)
                        .background(SurfaceCard)
                        .border(1.dp, Hairline, CircleShape)
                        .clickable { showBackupDialog = true }
                        .padding(horizontal = 11.dp, vertical = 7.dp)
                ) {
                    Text("Бэкап", color = TextSecondary, fontSize = 12.sp, fontWeight = FontWeight.Medium)
                }

                Row(
                    modifier = Modifier
                        .clip(CircleShape)
                        .background(SurfaceCard)
                        .border(1.dp, Hairline, CircleShape)
                        .clickable {
                            bgReady = isBackgroundReady(context)
                            showSystemDialog = true
                        }
                        .padding(horizontal = 12.dp, vertical = 7.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(7.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(7.dp)
                            .clip(CircleShape)
                            .background(if (bgReady) StatusGreen else StatusAmber)
                    )
                    Text("Фон", color = TextSecondary, fontSize = 12.sp, fontWeight = FontWeight.Medium)
                }
            }
        }

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(14.dp))
                .background(SurfaceCard)
                .border(1.dp, Hairline, RoundedCornerShape(14.dp))
                .horizontalScroll(rememberScrollState())
                .padding(3.dp),
            horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            listOf(
                0 to "Часы",
                1 to "Фото/Видео",
                2 to "Расписание",
                3 to "Напоминания",
                4 to "Чек-лист",
                5 to "Отсчёт",
                6 to "Календарь",
                7 to "Заряд",
                8 to "Музыка",
                9 to "Погода",
                10 to "Привычки",
                11 to "Шаги/Вода",
                12 to "Команды"
            ).forEach { (sectionId, label) ->
                val selected = activeSection == sectionId
                val bgColor by animateColorAsState(if (selected) Color.White else Color.Transparent, label = "secBg")
                val txtColor by animateColorAsState(if (selected) Color.Black else TextSecondary, label = "secTxt")
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(11.dp))
                        .background(bgColor)
                        .clickable { activeSection = sectionId }
                        .padding(vertical = 8.dp, horizontal = 13.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = label,
                        color = txtColor,
                        fontSize = 12.sp,
                        fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
                        maxLines = 1,
                        softWrap = false
                    )
                }
            }
        }

        Spacer(Modifier.height(12.dp))

        when (activeSection) {
            0 -> ClockWidgetSection(Modifier.weight(1f), reloadVersion)
            1 -> MediaWidgetSection(
                Modifier.weight(1f),
                reloadVersion,
                if (initialSection == 1) initialWidgetId else AppWidgetManager.INVALID_APPWIDGET_ID
            )
            2 -> ScheduleWidgetSection(Modifier.weight(1f), reloadVersion) { reloadVersion++ }
            3 -> ReminderWidgetSection(Modifier.weight(1f), reloadVersion) { reloadVersion++ }
            4 -> ChecklistWidgetSection(
                Modifier.weight(1f),
                reloadVersion,
                if (initialSection == 4) initialWidgetId else AppWidgetManager.INVALID_APPWIDGET_ID
            ) { reloadVersion++ }
            5 -> CountdownWidgetSection(
                Modifier.weight(1f),
                reloadVersion,
                if (initialSection == 5) initialWidgetId else AppWidgetManager.INVALID_APPWIDGET_ID
            ) { reloadVersion++ }
            6 -> CalendarWidgetSection(Modifier.weight(1f), reloadVersion) { reloadVersion++ }
            7 -> BatteryWidgetSection(Modifier.weight(1f), reloadVersion) { reloadVersion++ }
            8 -> MusicWidgetSection(Modifier.weight(1f), reloadVersion) { reloadVersion++ }
            9 -> WeatherWidgetSection(Modifier.weight(1f), reloadVersion) { reloadVersion++ }
            10 -> HabitsWidgetSection(Modifier.weight(1f), reloadVersion) { reloadVersion++ }
            11 -> StepsWaterWidgetSection(Modifier.weight(1f), reloadVersion) { reloadVersion++ }
            else -> QuickActionsWidgetSection(Modifier.weight(1f), reloadVersion) { reloadVersion++ }
        }
    }

    if (showBackupDialog) {
        AlertDialog(
            onDismissRequest = { showBackupDialog = false },
            containerColor = SurfaceCard,
            shape = RoundedCornerShape(24.dp),
            title = {
                Text("Бэкап настроек", color = TextPrimary, fontSize = 18.sp, fontWeight = FontWeight.SemiBold)
            },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(
                        text = "Сохраняет все 13 виджетов: часы, стиль стекла, шрифты, расписание, напоминания, все копии чек-листа и отсчёта, календарь, заряд, музыку, погоду, привычки, цели шагов/воды и быстрые команды.",
                        color = TextSecondary,
                        fontSize = 13.sp,
                        lineHeight = 18.sp
                    )
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(14.dp))
                            .background(Color.White)
                            .clickable {
                                showBackupDialog = false
                                val stamp = SimpleDateFormat("yyyyMMdd_HHmm", Locale.US).format(Date())
                                exportBackupLauncher.launch("BasicWidget_backup_$stamp.json")
                            }
                            .padding(vertical = 12.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text("Экспорт в JSON", color = Color.Black, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                    }
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(14.dp))
                            .background(SurfaceElevated)
                            .border(1.dp, Hairline, RoundedCornerShape(14.dp))
                            .clickable {
                                showBackupDialog = false
                                importBackupLauncher.launch(arrayOf("application/json", "text/plain", "*/*"))
                            }
                            .padding(vertical = 12.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text("Импорт из JSON", color = TextPrimary, fontSize = 13.sp, fontWeight = FontWeight.Medium)
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { showBackupDialog = false }) {
                    Text("Закрыть", color = TextSecondary)
                }
            }
        )
    }

    if (showSystemDialog) {
        val pm = context.getSystemService(Context.POWER_SERVICE) as PowerManager
        val am = context.getSystemService(Context.ALARM_SERVICE) as AlarmManager
        val alarmOk = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) am.canScheduleExactAlarms() else true
        val batteryOk = pm.isIgnoringBatteryOptimizations(context.packageName)
        val notifOk = hasNotificationPermission(context)

        AlertDialog(
            onDismissRequest = {
                bgReady = isBackgroundReady(context)
                showSystemDialog = false
            },
            containerColor = SurfaceCard,
            shape = RoundedCornerShape(24.dp),
            title = {
                Text("Работа в фоне", color = TextPrimary, fontSize = 18.sp, fontWeight = FontWeight.SemiBold)
            },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(
                        text = "Для точного хода часов, смены суток в 00:00 (расписание, календарь, отсчёт, привычки, вода/шаги), погоды, пуш-уведомлений и видеовиджета (30 FPS) нужны разрешения:",
                        color = TextSecondary,
                        fontSize = 13.sp,
                        lineHeight = 18.sp
                    )
                    StatusRow("Точные будильники", alarmOk)
                    StatusRow("Без ограничений батареи", batteryOk)
                    StatusRow("Пуш-уведомления", notifOk)
                }
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        when {
                            Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU && !notifOk -> {
                                notifPermLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                            }
                            Build.VERSION.SDK_INT >= Build.VERSION_CODES.S && !alarmOk -> {
                                context.startActivity(
                                    Intent(Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM).apply {
                                        data = Uri.parse("package:${context.packageName}")
                                    }
                                )
                            }
                            !batteryOk -> {
                                context.startActivity(
                                    Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS).apply {
                                        data = Uri.parse("package:${context.packageName}")
                                    }
                                )
                            }
                            else -> {
                                Toast.makeText(context, "Все разрешения активны", Toast.LENGTH_SHORT).show()
                            }
                        }
                        showSystemDialog = false
                    }
                ) {
                    Text(if (alarmOk && batteryOk && notifOk) "Готово" else "Настроить", color = Color.White, fontWeight = FontWeight.SemiBold)
                }
            },
            dismissButton = {
                TextButton(onClick = { showSystemDialog = false }) {
                    Text("Закрыть", color = TextSecondary)
                }
            }
        )
    }
}

@Composable
private fun SectionTabBar(tabs: List<String>, activeTab: Int, onSelect: (Int) -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .background(SurfaceCard)
            .border(1.dp, Hairline, RoundedCornerShape(16.dp))
            .padding(4.dp),
        horizontalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        tabs.forEachIndexed { index, title ->
            val selected = activeTab == index
            val bgColor by animateColorAsState(if (selected) Color.White else Color.Transparent, label = "tabBg")
            val txtColor by animateColorAsState(if (selected) Color.Black else TextSecondary, label = "tabTxt")
            Box(
                modifier = Modifier
                    .weight(1f)
                    .clip(RoundedCornerShape(12.dp))
                    .background(bgColor)
                    .clickable { onSelect(index) }
                    .padding(vertical = 9.dp),
                contentAlignment = Alignment.Center
            ) {
                Text(title, color = txtColor, fontSize = 12.sp, fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium)
            }
        }
    }
}

@Composable
private fun UnifiedGlassStyleCard(onSyncGlassStyle: () -> Unit) {
    MinimalSection {
        Text("Единый стиль стекла", color = TextPrimary, fontSize = 14.sp, fontWeight = FontWeight.Medium)
        Text(
            text = "Скопировать цвет стекла, плотность, углы, цвета текста и шрифт сразу на все стеклянные виджеты.",
            color = TextMuted,
            fontSize = 11.sp,
            lineHeight = 16.sp
        )
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(12.dp))
                .background(SurfaceElevated)
                .border(1.dp, Color.White.copy(alpha = 0.16f), RoundedCornerShape(12.dp))
                .clickable(onClick = onSyncGlassStyle)
                .padding(vertical = 10.dp),
            contentAlignment = Alignment.Center
        ) {
            Text("Применить стиль ко всем стеклянным", color = TextPrimary, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
        }
    }
}

@Composable
private fun MultiWidgetInstanceBar(
    placedIds: List<Int>,
    selectedId: Int,
    labelForId: (Int, Int) -> String,
    onSelect: (Int) -> Unit
) {
    if (placedIds.size <= 1) return
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        placedIds.forEachIndexed { idx, id ->
            val active = selectedId == id
            Box(
                modifier = Modifier
                    .clip(CircleShape)
                    .background(if (active) Color.White else SurfaceCard)
                    .border(1.dp, if (active) Color.White else Hairline, CircleShape)
                    .clickable { onSelect(id) }
                    .padding(horizontal = 12.dp, vertical = 6.dp)
            ) {
                Text(
                    text = labelForId(idx, id),
                    color = if (active) Color.Black else TextSecondary,
                    fontSize = 11.sp,
                    fontWeight = if (active) FontWeight.SemiBold else FontWeight.Medium,
                    maxLines = 1
                )
            }
        }
    }
}

// ======================= РАЗДЕЛ 12: БЫСТРЫЕ КОМАНДЫ =======================

@Composable
private fun QuickActionsWidgetSection(
    modifier: Modifier = Modifier,
    reloadVersion: Int,
    onGlobalReload: () -> Unit
) {
    val context = LocalContext.current
    var config by remember { mutableStateOf(QuickActionsWidgetRenderer.loadConfig(context)) }
    var activeTab by remember { mutableIntStateOf(0) }

    LaunchedEffect(reloadVersion) {
        if (reloadVersion > 0) config = QuickActionsWidgetRenderer.loadConfig(context)
    }

    val previewBitmap = remember(config) {
        QuickActionsWidgetRenderer.render(
            context = context,
            width = 900,
            height = 380,
            widthDp = 280f,
            heightDp = 118f,
            cfg = config
        )
    }

    fun persistAndSync(updated: QuickActionsWidgetConfig) {
        config = updated
        QuickActionsWidgetRenderer.saveConfig(context, updated)
        QuickActionsWidgetProvider.updateAll(context)
    }

    Column(modifier = modifier.fillMaxWidth()) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(176.dp)
                .clip(RoundedCornerShape(26.dp))
                .border(1.dp, Color.White.copy(alpha = 0.1f), RoundedCornerShape(26.dp)),
            contentAlignment = Alignment.Center
        ) {
            if (config.showGlassBg) GlassPreviewBackdrop(modifier = Modifier.fillMaxSize())
            else TransparencyGrid(modifier = Modifier.fillMaxSize())
            Image(
                bitmap = previewBitmap.asImageBitmap(),
                contentDescription = "Предпросмотр виджета быстрых команд",
                modifier = Modifier.fillMaxSize().padding(10.dp),
                contentScale = ContentScale.Fit
            )
        }

        Spacer(Modifier.height(10.dp))
        SectionTabBar(listOf("Команды", "Шрифт", "Стиль"), activeTab) { activeTab = it }
        Spacer(Modifier.height(12.dp))

        Column(
            modifier = Modifier.weight(1f).verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            when (activeTab) {
                0 -> QuickActionsListTab(
                    config = config,
                    onUpdate = { config = it },
                    onPersist = { persistAndSync(it) }
                )
                1 -> SingleCyrillicFontTab(
                    fontId = config.fontId,
                    weight = config.fontWeight,
                    italic = config.fontItalic,
                    sampleText = "Чат",
                    onSelectFont = { config = config.copy(fontId = it) },
                    onSelectWeight = { config = config.copy(fontWeight = it) },
                    onToggleItalic = { config = config.copy(fontItalic = it) }
                )
                2 -> QuickActionsStyleTab(
                    config = config,
                    onUpdate = { config = it },
                    onSyncGlassStyle = {
                        QuickActionsWidgetRenderer.saveConfig(context, config)
                        applyUnifiedGlassStyle(
                            context = context,
                            rectColor = config.rectColor,
                            glassAlpha = config.glassAlpha,
                            cornerRadiusDp = config.cornerRadiusDp,
                            textColor = config.textColor,
                            timeColor = AndroidColor.parseColor("#CBD5E1"),
                            textFontId = config.fontId,
                            timeFontId = config.fontId,
                            textWeight = config.fontWeight,
                            timeWeight = "bold",
                            textItalic = config.fontItalic,
                            timeItalic = config.fontItalic
                        )
                        onGlobalReload()
                        Toast.makeText(context, "Единый стиль применён ко всем стеклянным виджетам", Toast.LENGTH_SHORT).show()
                    }
                )
            }
            Spacer(Modifier.height(8.dp))
        }

        Box(modifier = Modifier.fillMaxWidth().padding(top = 10.dp, bottom = 14.dp)) {
            Button(
                onClick = {
                    persistAndSync(config)
                    val msg = if (QuickActionsWidgetProvider.hasActiveWidgets(context)) {
                        "Виджет быстрых команд обновлён"
                    } else {
                        "Сохранено! Добавь виджет «Basic Widget — Команды» на рабочий стол"
                    }
                    Toast.makeText(context, msg, Toast.LENGTH_LONG).show()
                },
                modifier = Modifier.fillMaxWidth().height(54.dp),
                shape = RoundedCornerShape(18.dp),
                colors = ButtonDefaults.buttonColors(containerColor = Color.White, contentColor = Color.Black),
                elevation = ButtonDefaults.buttonElevation(defaultElevation = 0.dp)
            ) {
                Text("Применить к виджету", fontSize = 15.sp, fontWeight = FontWeight.SemiBold, letterSpacing = (-0.2).sp)
            }
        }
    }
}

@Composable
private fun QuickActionsListTab(
    config: QuickActionsWidgetConfig,
    onUpdate: (QuickActionsWidgetConfig) -> Unit,
    onPersist: (QuickActionsWidgetConfig) -> Unit
) {
    val context = LocalContext.current
    var draftType by rememberSaveable { mutableStateOf("app") }
    var draftLabel by rememberSaveable { mutableStateOf("") }
    var draftTarget by rememberSaveable { mutableStateOf("") }
    var draftIcon by rememberSaveable { mutableStateOf("auto") }
    var showAppPicker by remember { mutableStateOf(false) }

    val canAddMore = config.items.size < QuickActionsWidgetRenderer.MAX_ACTIONS

    MinimalSection {
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
            Text("Добавить команду", color = TextPrimary, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
            Text("${config.items.size} / ${QuickActionsWidgetRenderer.MAX_ACTIONS}", color = TextMuted, fontSize = 12.sp)
        }

        Row(modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            QuickActionsWidgetRenderer.ACTION_TYPES.forEach { (typeId, label) ->
                val active = draftType == typeId
                Box(
                    modifier = Modifier
                        .clip(CircleShape)
                        .background(if (active) Color.White else SurfaceElevated)
                        .border(1.dp, if (active) Color.White else Hairline, CircleShape)
                        .clickable {
                            draftType = typeId
                            draftTarget = ""
                            if (typeId == "app") draftIcon = "auto"
                        }
                        .padding(horizontal = 12.dp, vertical = 6.dp)
                ) {
                    Text(label, color = if (active) Color.Black else TextSecondary, fontSize = 11.sp, fontWeight = if (active) FontWeight.SemiBold else FontWeight.Medium)
                }
            }
        }

        if (draftType == "app") {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(42.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .background(SurfaceElevated)
                    .border(1.dp, Hairline, RoundedCornerShape(12.dp))
                    .clickable { showAppPicker = true }
                    .padding(horizontal = 12.dp),
                contentAlignment = Alignment.CenterStart
            ) {
                Text(
                    text = if (draftTarget.isBlank()) "Выбрать приложение со смартфона…" else "${draftLabel.ifBlank { draftTarget }} ($draftTarget)",
                    color = if (draftTarget.isBlank()) TextMuted else TextPrimary,
                    fontSize = 12.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        } else {
            val targetPlaceholder = when (draftType) {
                "telegram" -> "@username или ссылка t.me/..."
                "phone" -> "+7 999 000-00-00"
                else -> "https://example.com"
            }
            MinimalTextInput(draftTarget, targetPlaceholder, Modifier.fillMaxWidth()) { draftTarget = it }
        }

        MinimalTextInput(draftLabel, "Подпись на виджете (напр. Мама, TG, Камера)", Modifier.fillMaxWidth()) { draftLabel = it }

        Text("Иконка", color = TextSecondary, fontSize = 12.sp)
        Row(modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            QuickActionsWidgetRenderer.ICON_OPTIONS.forEach { (key, label) ->
                val active = draftIcon == key
                Box(
                    modifier = Modifier
                        .clip(CircleShape)
                        .background(if (active) Color.White else SurfaceElevated)
                        .border(1.dp, if (active) Color.White else Hairline, CircleShape)
                        .clickable { draftIcon = key }
                        .padding(horizontal = 11.dp, vertical = 6.dp)
                ) {
                    Text(label, color = if (active) Color.Black else TextSecondary, fontSize = 11.sp, fontWeight = if (active) FontWeight.SemiBold else FontWeight.Medium)
                }
            }
        }

        Box(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(14.dp))
                .background(if (canAddMore) Color.White else SurfaceElevated)
                .clickable(enabled = canAddMore) {
                    val cleanTarget = draftTarget.trim()
                    if (cleanTarget.isEmpty()) {
                        val msg = if (draftType == "app") "Выберите приложение" else "Заполните поле цели"
                        Toast.makeText(context, msg, Toast.LENGTH_SHORT).show()
                        return@clickable
                    }
                    val finalLabel = draftLabel.trim().ifEmpty {
                        when (draftType) {
                            "telegram" -> cleanTarget.removePrefix("https://t.me/").removePrefix("@")
                            "phone" -> "Звонок"
                            "url" -> cleanTarget.removePrefix("https://").removePrefix("http://").substringBefore("/")
                            else -> cleanTarget.substringAfterLast('.')
                        }
                    }
                    val nextId = maxOf(System.currentTimeMillis(), (config.items.maxOfOrNull { it.id } ?: 0L) + 1L)
                    val newItem = QuickActionItem(
                        id = nextId,
                        label = finalLabel,
                        type = draftType,
                        target = cleanTarget,
                        iconKey = draftIcon
                    )
                    onPersist(config.copy(items = config.items + newItem))
                    draftLabel = ""
                    draftTarget = ""
                    draftIcon = "auto"
                }
                .padding(vertical = 11.dp),
            contentAlignment = Alignment.Center
        ) {
            Text(
                text = if (canAddMore) "+  Добавить команду" else "Максимум 4 команды на виджете",
                color = if (canAddMore) Color.Black else TextMuted,
                fontSize = 13.sp,
                fontWeight = FontWeight.SemiBold
            )
        }
    }

    if (config.items.isNotEmpty()) {
        MinimalSection {
            Text("Активные команды (${config.items.size})", color = TextPrimary, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                config.items.forEach { item ->
                    val typeName = QuickActionsWidgetRenderer.ACTION_TYPES.firstOrNull { it.first == item.type }?.second ?: item.type
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(13.dp))
                            .background(SurfaceElevated)
                            .border(1.dp, Hairline, RoundedCornerShape(13.dp))
                            .clickable {
                                val intent = QuickActionsWidgetProvider.buildActionIntent(context, item)
                                if (intent != null) {
                                    try { context.startActivity(intent) } catch (_: Throwable) {
                                        Toast.makeText(context, "Не удалось открыть", Toast.LENGTH_SHORT).show()
                                    }
                                }
                            }
                            .padding(horizontal = 12.dp, vertical = 10.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(item.label.ifBlank { typeName }, color = TextPrimary, fontSize = 13.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            Text("$typeName · ${item.target}", color = TextMuted, fontSize = 11.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                        Spacer(Modifier.width(8.dp))
                        Box(
                            modifier = Modifier
                                .size(30.dp)
                                .clip(RoundedCornerShape(9.dp))
                                .background(SurfaceCard)
                                .border(1.dp, Hairline, RoundedCornerShape(9.dp))
                                .clickable { onPersist(config.copy(items = config.items.filterNot { it.id == item.id })) },
                            contentAlignment = Alignment.Center
                        ) {
                            Text("×", color = TextSecondary, fontSize = 15.sp, fontWeight = FontWeight.Medium)
                        }
                    }
                }
            }
        }
    }

    MinimalSection {
        MinimalSwitchRow("Показывать подписи под иконками", config.showLabels) { onPersist(config.copy(showLabels = it)) }
        HorizontalDivider(color = Hairline, thickness = 1.dp)
        MinimalSwitchRow("Реальные иконки приложений", config.useRealAppIcons) { onPersist(config.copy(useRealAppIcons = it)) }
        HorizontalDivider(color = Hairline, thickness = 1.dp)
        MinimalSwitchRow("Показывать заголовок сверху", config.showHeader) { onPersist(config.copy(showHeader = it)) }
        if (config.showHeader) {
            MinimalTextInput(config.title, "Быстрые команды", Modifier.fillMaxWidth()) { onUpdate(config.copy(title = it)) }
        }
    }

    if (showAppPicker) {
        InstalledAppPickerDialog(
            onDismiss = { showAppPicker = false },
            onSelect = { entry ->
                draftTarget = entry.packageName
                if (draftLabel.isBlank()) draftLabel = entry.label
                showAppPicker = false
            }
        )
    }
}

@Composable
private fun InstalledAppPickerDialog(
    onDismiss: () -> Unit,
    onSelect: (InstalledAppEntry) -> Unit
) {
    val context = LocalContext.current
    var search by remember { mutableStateOf("") }
    var apps by remember { mutableStateOf<List<InstalledAppEntry>>(emptyList()) }
    var loading by remember { mutableStateOf(true) }

    LaunchedEffect(Unit) {
        apps = withContext(Dispatchers.IO) { QuickActionsWidgetRenderer.loadInstalledApps(context) }
        loading = false
    }

    val filtered = remember(apps, search) {
        val q = search.trim().lowercase()
        if (q.isEmpty()) apps
        else apps.filter { it.label.lowercase().contains(q) || it.packageName.lowercase().contains(q) }
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = SurfaceCard,
        shape = RoundedCornerShape(24.dp),
        title = { Text("Выбор приложения", color = TextPrimary, fontSize = 17.sp, fontWeight = FontWeight.SemiBold) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
                MinimalTextInput(search, "Поиск приложения…", Modifier.fillMaxWidth()) { search = it }
                if (loading) {
                    Box(modifier = Modifier.fillMaxWidth().height(160.dp), contentAlignment = Alignment.Center) {
                        CircularProgressIndicator(color = Color.White, strokeWidth = 2.dp, modifier = Modifier.size(26.dp))
                    }
                } else if (filtered.isEmpty()) {
                    Text("Ничего не найдено", color = TextMuted, fontSize = 12.sp)
                } else {
                    Column(
                        modifier = Modifier.fillMaxWidth().heightIn(max = 300.dp).verticalScroll(rememberScrollState()),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        filtered.take(80).forEach { app ->
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(12.dp))
                                    .background(SurfaceElevated)
                                    .border(1.dp, Hairline, RoundedCornerShape(12.dp))
                                    .clickable { onSelect(app) }
                                    .padding(horizontal = 12.dp, vertical = 9.dp)
                            ) {
                                Text(app.label, color = TextPrimary, fontSize = 13.sp, fontWeight = FontWeight.Medium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                Text(app.packageName, color = TextMuted, fontSize = 10.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) { Text("Закрыть", color = TextSecondary) }
        }
    )
}

@Composable
private fun QuickActionsStyleTab(
    config: QuickActionsWidgetConfig,
    onUpdate: (QuickActionsWidgetConfig) -> Unit,
    onSyncGlassStyle: () -> Unit
) {
    MinimalSection {
        MinimalSwitchRow("Подложка из стекла", config.showGlassBg) { onUpdate(config.copy(showGlassBg = it)) }
        if (config.showGlassBg) {
            HorizontalDivider(color = Hairline, thickness = 1.dp)
            ColorSwatchRow("Цвет стекла", GlassPalette, config.rectColor) { onUpdate(config.copy(rectColor = it)) }
            MinimalSlider("Плотность стекла", "${(config.glassAlpha * 100).roundToInt()}%", config.glassAlpha, 0.06f..0.80f) { onUpdate(config.copy(glassAlpha = it)) }
            MinimalSlider("Скругление углов", "${config.cornerRadiusDp.roundToInt()} dp", config.cornerRadiusDp, 4f..36f) { onUpdate(config.copy(cornerRadiusDp = it)) }
        }
    }
    MinimalSection {
        ColorSwatchRow("Цвет иконок и подписей", TextPalette, config.textColor) { onUpdate(config.copy(textColor = it)) }
        HorizontalDivider(color = Hairline, thickness = 1.dp)
        ColorSwatchRow("Цвет плиток под иконками", AccentPalette, config.accentColor) { onUpdate(config.copy(accentColor = it)) }
    }
    if (config.showGlassBg) UnifiedGlassStyleCard(onSyncGlassStyle)
}

// ======================= РАЗДЕЛ 10: ПРИВЫЧКИ =======================

@Composable
private fun HabitsWidgetSection(
    modifier: Modifier = Modifier,
    reloadVersion: Int,
    onGlobalReload: () -> Unit
) {
    val context = LocalContext.current
    var config by remember { mutableStateOf(HabitsWidgetRenderer.loadConfig(context)) }
    var activeTab by remember { mutableIntStateOf(0) }

    LaunchedEffect(reloadVersion) {
        if (reloadVersion > 0) config = HabitsWidgetRenderer.loadConfig(context)
    }

    val previewBitmap = remember(config) {
        HabitsWidgetRenderer.render(context, 900, 580, 260f, 168f, config)
    }

    fun persistAndSync(updated: HabitsWidgetConfig) {
        config = updated
        HabitsWidgetRenderer.saveConfig(context, updated)
        HabitsWidgetProvider.updateAll(context)
    }

    Column(modifier = modifier.fillMaxWidth()) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(194.dp)
                .clip(RoundedCornerShape(26.dp))
                .border(1.dp, Color.White.copy(alpha = 0.1f), RoundedCornerShape(26.dp)),
            contentAlignment = Alignment.Center
        ) {
            GlassPreviewBackdrop(modifier = Modifier.fillMaxSize())
            Image(bitmap = previewBitmap.asImageBitmap(), contentDescription = "Предпросмотр виджета привычек", modifier = Modifier.fillMaxSize().padding(10.dp), contentScale = ContentScale.Fit)
        }

        Spacer(Modifier.height(10.dp))
        SectionTabBar(listOf("Привычки", "Шрифт", "Стиль"), activeTab) { activeTab = it }
        Spacer(Modifier.height(12.dp))

        Column(modifier = Modifier.weight(1f).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            when (activeTab) {
                0 -> HabitsListTab(config, { config = it }, { persistAndSync(it) })
                1 -> SingleCyrillicFontTab(
                    config.fontId, config.fontWeight, config.fontItalic, "Серия",
                    { config = config.copy(fontId = it) },
                    { config = config.copy(fontWeight = it) },
                    { config = config.copy(fontItalic = it) }
                )
                2 -> HabitsStyleTab(config, { config = it }) {
                    HabitsWidgetRenderer.saveConfig(context, config)
                    applyUnifiedGlassStyle(
                        context, config.rectColor, config.glassAlpha, config.cornerRadiusDp,
                        config.textColor, AndroidColor.parseColor("#CBD5E1"),
                        config.fontId, config.fontId, config.fontWeight, "bold", config.fontItalic, config.fontItalic
                    )
                    onGlobalReload()
                    Toast.makeText(context, "Единый стиль применён ко всем стеклянным виджетам", Toast.LENGTH_SHORT).show()
                }
            }
            Spacer(Modifier.height(8.dp))
        }

        Box(modifier = Modifier.fillMaxWidth().padding(top = 10.dp, bottom = 14.dp)) {
            Button(
                onClick = {
                    persistAndSync(config)
                    val msg = if (HabitsWidgetProvider.hasActiveWidgets(context)) "Виджет привычек обновлён" else "Сохранено! Добавь виджет «Basic Widget — Привычки» на рабочий стол"
                    Toast.makeText(context, msg, Toast.LENGTH_LONG).show()
                },
                modifier = Modifier.fillMaxWidth().height(54.dp),
                shape = RoundedCornerShape(18.dp),
                colors = ButtonDefaults.buttonColors(containerColor = Color.White, contentColor = Color.Black),
                elevation = ButtonDefaults.buttonElevation(defaultElevation = 0.dp)
            ) {
                Text("Применить к виджету", fontSize = 15.sp, fontWeight = FontWeight.SemiBold, letterSpacing = (-0.2).sp)
            }
        }
    }
}

@Composable
private fun HabitsListTab(config: HabitsWidgetConfig, onUpdate: (HabitsWidgetConfig) -> Unit, onPersist: (HabitsWidgetConfig) -> Unit) {
    val context = LocalContext.current
    var draftHabit by rememberSaveable { mutableStateOf("") }
    val today = remember { HabitsWidgetRenderer.todayKey() }

    MinimalSection {
        Text("Заголовок виджета", color = TextSecondary, fontSize = 12.sp)
        MinimalTextInput(config.title, "Привычки", Modifier.fillMaxWidth()) { onUpdate(config.copy(title = it)) }
        HorizontalDivider(color = Hairline, thickness = 1.dp)

        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
            MinimalTextInput(draftHabit, "Новая привычка (напр. Спорт, Чтение)…", Modifier.weight(1f)) { draftHabit = it }
            Box(
                modifier = Modifier.size(42.dp).clip(RoundedCornerShape(12.dp)).background(Color.White)
                    .clickable {
                        val clean = draftHabit.trim()
                        if (clean.isEmpty()) { Toast.makeText(context, "Введите название привычки", Toast.LENGTH_SHORT).show(); return@clickable }
                        if (config.items.size >= HabitsWidgetRenderer.MAX_VISIBLE_HABITS) {
                            Toast.makeText(context, "Максимум ${HabitsWidgetRenderer.MAX_VISIBLE_HABITS} привычек на виджете", Toast.LENGTH_SHORT).show()
                            return@clickable
                        }
                        val nextId = maxOf(System.currentTimeMillis(), (config.items.maxOfOrNull { it.id } ?: 0L) + 1L)
                        onPersist(config.copy(items = config.items + HabitItem(id = nextId, name = clean)))
                        draftHabit = ""
                    },
                contentAlignment = Alignment.Center
            ) { Text("+", color = Color.Black, fontSize = 20.sp, fontWeight = FontWeight.SemiBold) }
        }

        val doneToday = config.items.count { HabitsWidgetRenderer.isDoneToday(it, today) }
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
            Text("Список (${config.items.size} / ${HabitsWidgetRenderer.MAX_VISIBLE_HABITS})", color = TextSecondary, fontSize = 12.sp)
            if (config.items.isNotEmpty()) Text("Сегодня: $doneToday/${config.items.size}", color = StatusGreen, fontSize = 11.sp, fontWeight = FontWeight.Medium)
        }

        if (config.items.isEmpty()) {
            Text("Добавьте первую привычку — её можно будет отмечать прямо с рабочего стола, а серия дней (стрик) посчитается автоматически.", color = TextMuted, fontSize = 12.sp, lineHeight = 17.sp)
        } else {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                config.items.forEach { item ->
                    val isDone = HabitsWidgetRenderer.isDoneToday(item, today)
                    val streak = HabitsWidgetRenderer.computeStreak(item)
                    Row(
                        modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(13.dp)).background(SurfaceElevated).border(1.dp, Hairline, RoundedCornerShape(13.dp))
                            .clickable {
                                val updated = config.copy(
                                    items = config.items.map { h ->
                                        if (h.id == item.id) {
                                            val next = h.completedDates.toMutableSet()
                                            if (today in next) next.remove(today) else next.add(today)
                                            h.copy(completedDates = next)
                                        } else h
                                    }
                                )
                                onPersist(updated)
                            }.padding(horizontal = 11.dp, vertical = 9.dp),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Box(
                            modifier = Modifier.size(22.dp).clip(CircleShape)
                                .background(if (isDone) Color(config.accentColor) else Color.Transparent)
                                .border(1.6.dp, if (isDone) Color(config.accentColor) else TextSecondary, CircleShape),
                            contentAlignment = Alignment.Center
                        ) { if (isDone) Text("✓", color = Color.Black, fontSize = 12.sp, fontWeight = FontWeight.Bold) }

                        Column(modifier = Modifier.weight(1f)) {
                            Text(item.name, color = TextPrimary, fontSize = 13.sp, fontWeight = FontWeight.Medium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            Text(if (streak > 0) "Серия: $streak дн." else "Ещё не отмечено", color = if (streak > 0) Color(config.streakColor) else TextMuted, fontSize = 11.sp)
                        }

                        Box(
                            modifier = Modifier.size(30.dp).clip(RoundedCornerShape(9.dp)).background(SurfaceCard).border(1.dp, Hairline, RoundedCornerShape(9.dp))
                                .clickable { onPersist(config.copy(items = config.items.filterNot { it.id == item.id })) },
                            contentAlignment = Alignment.Center
                        ) { Text("×", color = TextSecondary, fontSize = 15.sp, fontWeight = FontWeight.Medium) }
                    }
                }
            }
        }
        HorizontalDivider(color = Hairline, thickness = 1.dp)
        MinimalSwitchRow("7 точек прогресса за неделю", config.showWeekDots) { onPersist(config.copy(showWeekDots = it)) }
        MinimalSwitchRow("Тонкие разделители строк", config.showDividers) { onPersist(config.copy(showDividers = it)) }
    }
}

@Composable
private fun HabitsStyleTab(config: HabitsWidgetConfig, onUpdate: (HabitsWidgetConfig) -> Unit, onSyncGlassStyle: () -> Unit) {
    MinimalSection {
        ColorSwatchRow("Цвет окна (стекла)", GlassPalette, config.rectColor) { onUpdate(config.copy(rectColor = it)) }
        MinimalSlider("Плотность стекла", "${(config.glassAlpha * 100).roundToInt()}%", config.glassAlpha, 0.06f..0.80f) { onUpdate(config.copy(glassAlpha = it)) }
        MinimalSlider("Скругление углов", "${config.cornerRadiusDp.roundToInt()} dp", config.cornerRadiusDp, 4f..36f) { onUpdate(config.copy(cornerRadiusDp = it)) }
    }
    MinimalSection {
        ColorSwatchRow("Цвет текста", TextPalette, config.textColor) { onUpdate(config.copy(textColor = it)) }
        HorizontalDivider(color = Hairline, thickness = 1.dp)
        ColorSwatchRow("Цвет галочек и точек", AccentPalette, config.accentColor) { onUpdate(config.copy(accentColor = it)) }
        HorizontalDivider(color = Hairline, thickness = 1.dp)
        ColorSwatchRow("Цвет огня и серии", AccentPalette, config.streakColor) { onUpdate(config.copy(streakColor = it)) }
    }
    UnifiedGlassStyleCard(onSyncGlassStyle)
}

// ======================= РАЗДЕЛ 11: ШАГИ И ВОДА =======================

@Composable
private fun StepsWaterWidgetSection(modifier: Modifier = Modifier, reloadVersion: Int, onGlobalReload: () -> Unit) {
    val context = LocalContext.current
    var config by remember { mutableStateOf(StepsWaterWidgetRenderer.loadConfig(context)) }
    var dailyState by remember { mutableStateOf(StepsWaterWidgetRenderer.loadTodayState(context)) }
    var activeTab by remember { mutableIntStateOf(0) }
    var activityGranted by remember { mutableStateOf(StepsWaterWidgetRenderer.hasActivityPermission(context)) }
    val hasSensor = remember { StepsWaterWidgetRenderer.hasStepCounterSensor(context) }

    val activityPermLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        activityGranted = granted || StepsWaterWidgetRenderer.hasActivityPermission(context)
        if (activityGranted) {
            StepsWaterWidgetProvider.syncStepsFromSensor(context) {
                dailyState = StepsWaterWidgetRenderer.loadTodayState(context)
                StepsWaterWidgetProvider.updateAll(context)
            }
            Toast.makeText(context, "Доступ к шагомеру включён", Toast.LENGTH_SHORT).show()
        }
    }

    LaunchedEffect(reloadVersion) {
        if (reloadVersion > 0) {
            config = StepsWaterWidgetRenderer.loadConfig(context)
            dailyState = StepsWaterWidgetRenderer.loadTodayState(context)
        }
    }

    LaunchedEffect(Unit) {
        if (activityGranted && hasSensor) {
            StepsWaterWidgetProvider.syncStepsFromSensor(context) {
                dailyState = StepsWaterWidgetRenderer.loadTodayState(context)
            }
        }
    }

    val previewBitmap = remember(config, dailyState) {
        StepsWaterWidgetRenderer.render(context, 900, 540, 260f, 156f, config, dailyState)
    }

    Column(modifier = modifier.fillMaxWidth()) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(194.dp)
                .clip(RoundedCornerShape(26.dp))
                .border(1.dp, Color.White.copy(alpha = 0.1f), RoundedCornerShape(26.dp)),
            contentAlignment = Alignment.Center
        ) {
            if (config.showGlassBg) GlassPreviewBackdrop(modifier = Modifier.fillMaxSize())
            else TransparencyGrid(modifier = Modifier.fillMaxSize())
            Image(bitmap = previewBitmap.asImageBitmap(), contentDescription = "Предпросмотр виджета шагов и воды", modifier = Modifier.fillMaxSize().padding(10.dp), contentScale = ContentScale.Fit)
        }

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q && config.mode != "water" && !activityGranted) {
            Spacer(Modifier.height(10.dp))
            Row(
                modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(StatusAmber.copy(alpha = 0.12f)).border(1.dp, StatusAmber.copy(alpha = 0.35f), RoundedCornerShape(14.dp))
                    .clickable { activityPermLauncher.launch(Manifest.permission.ACTIVITY_RECOGNITION) }.padding(horizontal = 14.dp, vertical = 10.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("Разрешите доступ к физической активности для шагомера", color = TextPrimary, fontSize = 12.sp, modifier = Modifier.weight(1f))
                Text("Включить", color = StatusAmber, fontSize = 12.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.padding(start = 8.dp))
            }
        }

        Spacer(Modifier.height(10.dp))
        SectionTabBar(listOf("Цели", "Шрифт", "Стиль"), activeTab) { activeTab = it }
        Spacer(Modifier.height(12.dp))

        Column(modifier = Modifier.weight(1f).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            when (activeTab) {
                0 -> StepsWaterSettingsTab(
                    config, dailyState, hasSensor, { config = it },
                    { delta -> dailyState = StepsWaterWidgetRenderer.addWater(context, delta); StepsWaterWidgetProvider.updateAll(context) },
                    { dailyState = StepsWaterWidgetRenderer.resetWaterToday(context); StepsWaterWidgetProvider.updateAll(context) },
                    { StepsWaterWidgetProvider.syncStepsFromSensor(context) { dailyState = StepsWaterWidgetRenderer.loadTodayState(context); StepsWaterWidgetProvider.updateAll(context) } }
                )
                1 -> SingleCyrillicFontTab(
                    config.fontId, config.fontWeight, config.fontItalic, "2.0 л",
                    { config = config.copy(fontId = it) },
                    { config = config.copy(fontWeight = it) },
                    { config = config.copy(fontItalic = it) }
                )
                2 -> StepsWaterStyleTab(config, { config = it }) {
                    StepsWaterWidgetRenderer.saveConfig(context, config)
                    applyUnifiedGlassStyle(
                        context, config.rectColor, config.glassAlpha, config.cornerRadiusDp,
                        config.textColor, config.subColor, config.fontId, config.fontId,
                        config.fontWeight, "bold", config.fontItalic, config.fontItalic
                    )
                    onGlobalReload()
                    Toast.makeText(context, "Единый стиль применён ко всем стеклянным виджетам", Toast.LENGTH_SHORT).show()
                }
            }
            Spacer(Modifier.height(8.dp))
        }

        Box(modifier = Modifier.fillMaxWidth().padding(top = 10.dp, bottom = 14.dp)) {
            Button(
                onClick = {
                    StepsWaterWidgetRenderer.saveConfig(context, config)
                    StepsWaterWidgetProvider.updateAll(context)
                    val msg = if (StepsWaterWidgetProvider.hasActiveWidgets(context)) "Виджет шагов и воды обновлён" else "Сохранено! Добавь виджет «Basic Widget — Шаги/Вода» на рабочий стол"
                    Toast.makeText(context, msg, Toast.LENGTH_LONG).show()
                },
                modifier = Modifier.fillMaxWidth().height(54.dp),
                shape = RoundedCornerShape(18.dp),
                colors = ButtonDefaults.buttonColors(containerColor = Color.White, contentColor = Color.Black),
                elevation = ButtonDefaults.buttonElevation(defaultElevation = 0.dp)
            ) {
                Text("Применить к виджету", fontSize = 15.sp, fontWeight = FontWeight.SemiBold, letterSpacing = (-0.2).sp)
            }
        }
    }
}

@Composable
private fun StepsWaterSettingsTab(
    config: StepsWaterConfig,
    dailyState: StepsWaterDailyState,
    hasSensor: Boolean,
    onUpdate: (StepsWaterConfig) -> Unit,
    onAddWater: (Int) -> Unit,
    onResetWater: () -> Unit,
    onSyncSteps: () -> Unit
) {
    MinimalSection {
        Text("Режим отображения", color = TextSecondary, fontSize = 12.sp)
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            listOf("both" to "Шаги + Вода", "water" to "Вода", "steps" to "Шаги").forEach { (modeId, label) ->
                val active = config.mode == modeId
                Box(
                    modifier = Modifier.weight(1f).clip(RoundedCornerShape(12.dp))
                        .background(if (active) Color.White else SurfaceElevated)
                        .border(1.dp, if (active) Color.White else Hairline, RoundedCornerShape(12.dp))
                        .clickable { onUpdate(config.copy(mode = modeId)) }.padding(vertical = 9.dp),
                    contentAlignment = Alignment.Center
                ) { Text(label, color = if (active) Color.Black else TextSecondary, fontSize = 11.sp, fontWeight = if (active) FontWeight.SemiBold else FontWeight.Medium, maxLines = 1) }
            }
        }
    }

    if (config.mode != "steps") {
        MinimalSection {
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                Text("Вода сегодня", color = TextPrimary, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
                Text("${StepsWaterWidgetRenderer.formatWaterAmount(dailyState.waterMl)} / ${StepsWaterWidgetRenderer.formatWaterAmount(config.waterGoalMl)}", color = Color(config.waterAccentColor), fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
            }
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Box(modifier = Modifier.weight(0.8f).clip(RoundedCornerShape(12.dp)).background(SurfaceElevated).border(1.dp, Hairline, RoundedCornerShape(12.dp)).clickable { onAddWater(-config.waterStepMl) }.padding(vertical = 10.dp), contentAlignment = Alignment.Center) {
                    Text("−${config.waterStepMl}", color = TextPrimary, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                }
                Box(modifier = Modifier.weight(1.2f).clip(RoundedCornerShape(12.dp)).background(Color.White).clickable { onAddWater(config.waterStepMl) }.padding(vertical = 10.dp), contentAlignment = Alignment.Center) {
                    Text("+${config.waterStepMl} мл", color = Color.Black, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                }
                Box(modifier = Modifier.weight(0.8f).clip(RoundedCornerShape(12.dp)).background(DangerTint.copy(alpha = 0.1f)).border(1.dp, DangerTint.copy(alpha = 0.25f), RoundedCornerShape(12.dp)).clickable(onClick = onResetWater).padding(vertical = 10.dp), contentAlignment = Alignment.Center) {
                    Text("Сброс", color = DangerTint, fontSize = 12.sp, fontWeight = FontWeight.Medium)
                }
            }
            HorizontalDivider(color = Hairline, thickness = 1.dp)
            Text("Дневная цель воды", color = TextSecondary, fontSize = 12.sp)
            Row(modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                listOf(1500, 2000, 2500, 3000, 3500).forEach { goal ->
                    val active = config.waterGoalMl == goal
                    Box(modifier = Modifier.clip(CircleShape).background(if (active) Color.White else SurfaceElevated).border(1.dp, if (active) Color.White else Hairline, CircleShape).clickable { onUpdate(config.copy(waterGoalMl = goal)) }.padding(horizontal = 12.dp, vertical = 6.dp)) {
                        Text(StepsWaterWidgetRenderer.formatWaterAmount(goal), color = if (active) Color.Black else TextSecondary, fontSize = 11.sp, fontWeight = if (active) FontWeight.SemiBold else FontWeight.Medium)
                    }
                }
            }
            Text("Шаг одного нажатия (+)", color = TextSecondary, fontSize = 12.sp)
            Row(modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                listOf(100, 150, 200, 250, 300, 500).forEach { step ->
                    val active = config.waterStepMl == step
                    Box(modifier = Modifier.clip(CircleShape).background(if (active) Color.White else SurfaceElevated).border(1.dp, if (active) Color.White else Hairline, CircleShape).clickable { onUpdate(config.copy(waterStepMl = step)) }.padding(horizontal = 11.dp, vertical = 6.dp)) {
                        Text("$step мл", color = if (active) Color.Black else TextSecondary, fontSize = 11.sp, fontWeight = if (active) FontWeight.SemiBold else FontWeight.Medium)
                    }
                }
            }
        }
    }

    if (config.mode != "water") {
        MinimalSection {
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                Column {
                    Text("Шаги сегодня", color = TextPrimary, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
                    Text("${StepsWaterWidgetRenderer.formatStepsNumber(dailyState.stepsToday)} / ${StepsWaterWidgetRenderer.formatStepsNumber(config.stepsGoal)}", color = Color(config.stepsAccentColor), fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                }
                Box(modifier = Modifier.clip(RoundedCornerShape(10.dp)).background(SurfaceElevated).border(1.dp, Hairline, RoundedCornerShape(10.dp)).clickable(onClick = onSyncSteps).padding(horizontal = 11.dp, vertical = 7.dp)) {
                    Text("Обновить", color = TextPrimary, fontSize = 12.sp, fontWeight = FontWeight.Medium)
                }
            }
            if (!hasSensor) Text("На этом устройстве не найден аппаратный датчик шагов.", color = StatusAmber, fontSize = 11.sp)
            HorizontalDivider(color = Hairline, thickness = 1.dp)
            Text("Дневная цель шагов", color = TextSecondary, fontSize = 12.sp)
            Row(modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                listOf(5000, 6000, 8000, 10000, 12000, 15000).forEach { goal ->
                    val active = config.stepsGoal == goal
                    Box(modifier = Modifier.clip(CircleShape).background(if (active) Color.White else SurfaceElevated).border(1.dp, if (active) Color.White else Hairline, CircleShape).clickable { onUpdate(config.copy(stepsGoal = goal)) }.padding(horizontal = 12.dp, vertical = 6.dp)) {
                        Text(StepsWaterWidgetRenderer.formatStepsNumber(goal), color = if (active) Color.Black else TextSecondary, fontSize = 11.sp, fontWeight = if (active) FontWeight.SemiBold else FontWeight.Medium)
                    }
                }
            }
        }
    }
}

@Composable
private fun StepsWaterStyleTab(config: StepsWaterConfig, onUpdate: (StepsWaterConfig) -> Unit, onSyncGlassStyle: () -> Unit) {
    MinimalSection {
        MinimalSwitchRow("Подложка из стекла", config.showGlassBg) { onUpdate(config.copy(showGlassBg = it)) }
        if (config.showGlassBg) {
            HorizontalDivider(color = Hairline, thickness = 1.dp)
            ColorSwatchRow("Цвет стекла", GlassPalette, config.rectColor) { onUpdate(config.copy(rectColor = it)) }
            MinimalSlider("Плотность стекла", "${(config.glassAlpha * 100).roundToInt()}%", config.glassAlpha, 0.06f..0.80f) { onUpdate(config.copy(glassAlpha = it)) }
            MinimalSlider("Скругление углов", "${config.cornerRadiusDp.roundToInt()} dp", config.cornerRadiusDp, 4f..36f) { onUpdate(config.copy(cornerRadiusDp = it)) }
        }
    }
    MinimalSection {
        ColorSwatchRow("Цвет значений", TextPalette, config.textColor) { onUpdate(config.copy(textColor = it)) }
        HorizontalDivider(color = Hairline, thickness = 1.dp)
        ColorSwatchRow("Цвет подписей целей", TextPalette, config.subColor) { onUpdate(config.copy(subColor = it)) }
        HorizontalDivider(color = Hairline, thickness = 1.dp)
        ColorSwatchRow("Цвет кольца воды", AccentPalette, config.waterAccentColor) { onUpdate(config.copy(waterAccentColor = it)) }
        HorizontalDivider(color = Hairline, thickness = 1.dp)
        ColorSwatchRow("Цвет кольца шагов", AccentPalette, config.stepsAccentColor) { onUpdate(config.copy(stepsAccentColor = it)) }
    }
    if (config.showGlassBg) UnifiedGlassStyleCard(onSyncGlassStyle)
}

// ======================= РАЗДЕЛ 9: ПОГОДА =======================

@Composable
private fun WeatherWidgetSection(modifier: Modifier = Modifier, reloadVersion: Int, onGlobalReload: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var config by remember { mutableStateOf(WeatherWidgetRenderer.loadConfig(context)) }
    var cachedData by remember { mutableStateOf(WeatherWidgetRenderer.loadCache(context)) }
    var activeTab by remember { mutableIntStateOf(0) }
    var isLoading by remember { mutableStateOf(false) }

    LaunchedEffect(reloadVersion) {
        if (reloadVersion > 0) {
            config = WeatherWidgetRenderer.loadConfig(context)
            cachedData = WeatherWidgetRenderer.loadCache(context)
        }
    }

    LaunchedEffect(Unit) {
        if (cachedData == null) {
            isLoading = true
            val fresh = withContext(Dispatchers.IO) { WeatherWidgetRenderer.fetchWeather(context, config) }
            if (fresh != null) { cachedData = fresh; WeatherWidgetProvider.updateAll(context) }
            isLoading = false
        }
    }

    fun fetchNow(targetCfg: WeatherWidgetConfig) {
        scope.launch {
            isLoading = true
            val fresh = withContext(Dispatchers.IO) { WeatherWidgetRenderer.fetchWeather(context, targetCfg) }
            if (fresh != null) {
                cachedData = fresh
                WeatherWidgetProvider.updateAll(context)
                Toast.makeText(context, "Погода обновлена: ${targetCfg.cityName}", Toast.LENGTH_SHORT).show()
            } else Toast.makeText(context, "Не удалось загрузить погоду (проверьте интернет)", Toast.LENGTH_SHORT).show()
            isLoading = false
        }
    }

    val previewBitmap = remember(config, cachedData) { WeatherWidgetRenderer.render(context, 900, 460, config, 1f, cachedData) }

    Column(modifier = modifier.fillMaxWidth()) {
        Box(
            modifier = Modifier.fillMaxWidth().height(190.dp).clip(RoundedCornerShape(26.dp)).border(1.dp, Color.White.copy(alpha = 0.1f), RoundedCornerShape(26.dp)),
            contentAlignment = Alignment.Center
        ) {
            if (config.showGlassBg) GlassPreviewBackdrop(modifier = Modifier.fillMaxSize())
            else TransparencyGrid(modifier = Modifier.fillMaxSize())
            Image(bitmap = previewBitmap.asImageBitmap(), contentDescription = "Предпросмотр виджета погоды", modifier = Modifier.fillMaxSize().padding(10.dp), contentScale = ContentScale.Fit)
            if (isLoading) {
                Box(modifier = Modifier.align(Alignment.TopEnd).padding(12.dp).clip(CircleShape).background(Color(0xB80A0A0E)).padding(horizontal = 10.dp, vertical = 6.dp)) {
                    Text("Обновление…", color = TextPrimary, fontSize = 11.sp)
                }
            }
        }

        Spacer(Modifier.height(10.dp))
        SectionTabBar(listOf("Город", "Шрифт", "Стиль"), activeTab) { activeTab = it }
        Spacer(Modifier.height(12.dp))

        Column(modifier = Modifier.weight(1f).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            when (activeTab) {
                0 -> WeatherCityTab(
                    config, cachedData, isLoading, { config = it },
                    { city ->
                        val updated = config.copy(cityName = city.name, lat = city.lat, lon = city.lon)
                        config = updated
                        WeatherWidgetRenderer.saveConfig(context, updated)
                        fetchNow(updated)
                    },
                    { WeatherWidgetRenderer.saveConfig(context, config); fetchNow(config) }
                )
                1 -> SingleCyrillicFontTab(
                    config.fontId, config.fontWeight, config.fontItalic, "+18°",
                    { config = config.copy(fontId = it) },
                    { config = config.copy(fontWeight = it) },
                    { config = config.copy(fontItalic = it) }
                )
                2 -> WeatherStyleTab(config, { config = it }) {
                    WeatherWidgetRenderer.saveConfig(context, config)
                    applyUnifiedGlassStyle(
                        context, config.rectColor, config.glassAlpha, config.cornerRadiusDp,
                        config.textColor, config.subColor, config.fontId, config.fontId,
                        config.fontWeight, "bold", config.fontItalic, config.fontItalic
                    )
                    onGlobalReload()
                    Toast.makeText(context, "Единый стиль применён ко всем стеклянным виджетам", Toast.LENGTH_SHORT).show()
                }
            }
            Spacer(Modifier.height(8.dp))
        }

        Box(modifier = Modifier.fillMaxWidth().padding(top = 10.dp, bottom = 14.dp)) {
            Button(
                onClick = {
                    WeatherWidgetRenderer.saveConfig(context, config)
                    WeatherWidgetProvider.refreshAsync(context, forceFetch = true)
                    val msg = if (WeatherWidgetProvider.hasActiveWidgets(context)) "Виджет погоды обновлён" else "Сохранено! Добавь виджет «Basic Widget — Погода» на рабочий стол"
                    Toast.makeText(context, msg, Toast.LENGTH_LONG).show()
                },
                modifier = Modifier.fillMaxWidth().height(54.dp),
                shape = RoundedCornerShape(18.dp),
                colors = ButtonDefaults.buttonColors(containerColor = Color.White, contentColor = Color.Black),
                elevation = ButtonDefaults.buttonElevation(defaultElevation = 0.dp)
            ) {
                Text("Применить к виджету", fontSize = 15.sp, fontWeight = FontWeight.SemiBold, letterSpacing = (-0.2).sp)
            }
        }
    }
}

@Composable
private fun WeatherCityTab(
    config: WeatherWidgetConfig,
    cachedData: WeatherCachedData?,
    isLoading: Boolean,
    onUpdate: (WeatherWidgetConfig) -> Unit,
    onSelectCity: (WeatherCityOption) -> Unit,
    onRefreshNow: () -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var query by rememberSaveable { mutableStateOf("") }
    var isSearching by remember { mutableStateOf(false) }
    var results by remember { mutableStateOf<List<WeatherCityOption>>(emptyList()) }

    MinimalSection {
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
            Column(modifier = Modifier.weight(1f)) {
                Text("Текущий город", color = TextSecondary, fontSize = 12.sp)
                Text(config.cityName.ifBlank { "Не выбран" }, color = TextPrimary, fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
                if (cachedData != null && cachedData.updatedAtMs > 0L) {
                    val upd = SimpleDateFormat("HH:mm", Locale.getDefault()).format(Date(cachedData.updatedAtMs))
                    Text("${WeatherWidgetRenderer.describeWeatherCode(cachedData.weatherCode)} · обновлено в $upd", color = TextMuted, fontSize = 11.sp)
                }
            }
            Box(modifier = Modifier.clip(RoundedCornerShape(11.dp)).background(SurfaceElevated).border(1.dp, Hairline, RoundedCornerShape(11.dp)).clickable(enabled = !isLoading, onClick = onRefreshNow).padding(horizontal = 12.dp, vertical = 8.dp)) {
                Text(if (isLoading) "…" else "Обновить", color = TextPrimary, fontSize = 12.sp, fontWeight = FontWeight.Medium)
            }
        }
        HorizontalDivider(color = Hairline, thickness = 1.dp)
        Text("Поиск города", color = TextSecondary, fontSize = 12.sp)
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
            MinimalTextInput(query, "Например: Москва, Салават, Уфа…", Modifier.weight(1f)) { query = it }
            Box(
                modifier = Modifier.height(42.dp).clip(RoundedCornerShape(12.dp)).background(Color.White)
                    .clickable(enabled = !isSearching) {
                        val clean = query.trim()
                        if (clean.length < 2) { Toast.makeText(context, "Введите минимум 2 буквы", Toast.LENGTH_SHORT).show(); return@clickable }
                        scope.launch {
                            isSearching = true
                            val found = withContext(Dispatchers.IO) { WeatherWidgetRenderer.searchCities(clean) }
                            results = found
                            if (found.isEmpty()) Toast.makeText(context, "Город не найден", Toast.LENGTH_SHORT).show()
                            isSearching = false
                        }
                    }.padding(horizontal = 14.dp),
                contentAlignment = Alignment.Center
            ) { Text(if (isSearching) "…" else "Найти", color = Color.Black, fontSize = 12.sp, fontWeight = FontWeight.SemiBold) }
        }
        if (results.isNotEmpty()) {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                results.forEach { city ->
                    val sub = listOf(city.admin, city.country).filter { it.isNotBlank() }.joinToString(", ")
                    Row(
                        modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(SurfaceElevated).border(1.dp, Hairline, RoundedCornerShape(12.dp))
                            .clickable { onSelectCity(city); results = emptyList(); query = "" }.padding(horizontal = 12.dp, vertical = 10.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(city.name, color = TextPrimary, fontSize = 13.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            if (sub.isNotEmpty()) Text(sub, color = TextMuted, fontSize = 11.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                        Text("Выбрать", color = StatusGreen, fontSize = 11.sp, fontWeight = FontWeight.SemiBold)
                    }
                }
            }
        }
    }

    MinimalSection {
        Text("Нижняя строка прогноза", color = TextSecondary, fontSize = 12.sp)
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            listOf("hourly" to "По часам (4)", "daily" to "На 4 дня").forEach { (modeId, label) ->
                val active = config.forecastMode == modeId
                Box(
                    modifier = Modifier.weight(1f).clip(RoundedCornerShape(12.dp)).background(if (active) Color.White else SurfaceElevated)
                        .border(1.dp, if (active) Color.White else Hairline, RoundedCornerShape(12.dp))
                        .clickable { onUpdate(config.copy(forecastMode = modeId)) }.padding(vertical = 9.dp),
                    contentAlignment = Alignment.Center
                ) { Text(label, color = if (active) Color.Black else TextSecondary, fontSize = 12.sp, fontWeight = if (active) FontWeight.SemiBold else FontWeight.Medium) }
            }
        }
        HorizontalDivider(color = Hairline, thickness = 1.dp)
        MinimalSwitchRow("Показывать «ощущается как»", config.showFeelsLike) { onUpdate(config.copy(showFeelsLike = it)) }
    }
}

@Composable
private fun WeatherStyleTab(config: WeatherWidgetConfig, onUpdate: (WeatherWidgetConfig) -> Unit, onSyncGlassStyle: () -> Unit) {
    MinimalSection {
        MinimalSwitchRow("Подложка из стекла", config.showGlassBg) { onUpdate(config.copy(showGlassBg = it)) }
        if (config.showGlassBg) {
            HorizontalDivider(color = Hairline, thickness = 1.dp)
            ColorSwatchRow("Цвет стекла", GlassPalette, config.rectColor) { onUpdate(config.copy(rectColor = it)) }
            MinimalSlider("Плотность стекла", "${(config.glassAlpha * 100).roundToInt()}%", config.glassAlpha, 0.06f..0.80f) { onUpdate(config.copy(glassAlpha = it)) }
            MinimalSlider("Скругление углов", "${config.cornerRadiusDp.roundToInt()} dp", config.cornerRadiusDp, 4f..36f) { onUpdate(config.copy(cornerRadiusDp = it)) }
        }
    }
    MinimalSection {
        ColorSwatchRow("Цвет температуры и облаков", TextPalette, config.textColor) { onUpdate(config.copy(textColor = it)) }
        HorizontalDivider(color = Hairline, thickness = 1.dp)
        ColorSwatchRow("Цвет подписей и часов", TextPalette, config.subColor) { onUpdate(config.copy(subColor = it)) }
        HorizontalDivider(color = Hairline, thickness = 1.dp)
        ColorSwatchRow("Акцент осадков / луны", AccentPalette, config.accentColor) { onUpdate(config.copy(accentColor = it)) }
    }
    if (config.showGlassBg) UnifiedGlassStyleCard(onSyncGlassStyle)
}

// ======================= РАЗДЕЛ 0: ЧАСЫ =======================

@Composable
private fun ClockWidgetSection(modifier: Modifier = Modifier, reloadVersion: Int) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var config by remember { mutableStateOf(WidgetRenderer.loadConfig(context)) }
    var hasClockPhoto by remember { mutableStateOf(hasClockBackgroundFiles(context)) }
    var isProcessingBg by remember { mutableStateOf(false) }
    var previewTrigger by remember { mutableIntStateOf(0) }
    var activeTab by remember { mutableIntStateOf(0) }

    LaunchedEffect(reloadVersion) {
        if (reloadVersion > 0) {
            config = WidgetRenderer.loadConfig(context)
            hasClockPhoto = hasClockBackgroundFiles(context)
            previewTrigger++
        }
    }

    LaunchedEffect(Unit) {
        while (true) {
            val now = System.currentTimeMillis()
            delay(60_000L - (now % 60_000L) + 150L)
            previewTrigger++
            ClockWidgetProvider.updateAll(context)
        }
    }

    val previewBitmap = remember(config, previewTrigger) {
        WidgetRenderer.render(context, 900, 560, config, includeBackgroundPhoto = true)
    }

    fun clearClockBackground() {
        WidgetRenderer.deleteBitmap(context, "bg_photo.png")
        WidgetRenderer.deleteBitmap(context, "subject_photo.png")
        hasClockPhoto = false
        previewTrigger++
        WidgetRenderer.saveConfig(context, config)
        ClockWidgetProvider.updateAll(context)
        Toast.makeText(context, "Фон убран — прозрачные часы", Toast.LENGTH_SHORT).show()
    }

    val imagePicker = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { uri: Uri? ->
        uri?.let {
            scope.launch {
                isProcessingBg = true
                val bmp = withContext(Dispatchers.IO) {
                    context.contentResolver.openInputStream(it)?.use { stream ->
                        BitmapFactory.decodeStream(stream)?.let { raw -> scaleDownBitmap(raw, 1080) }
                    }
                }
                if (bmp != null) {
                    withContext(Dispatchers.IO) { WidgetRenderer.saveBitmap(context, "bg_photo.png", bmp) }
                    val subject = BgRemover.removeBackground(bmp)
                    withContext(Dispatchers.IO) {
                        if (subject != null) WidgetRenderer.saveBitmap(context, "subject_photo.png", subject)
                        else WidgetRenderer.deleteBitmap(context, "subject_photo.png")
                    }
                    hasClockPhoto = true
                }
                isProcessingBg = false
                previewTrigger++
            }
        }
    }

    Column(modifier = modifier.fillMaxWidth()) {
        Box(modifier = Modifier.fillMaxWidth().height(212.dp).clip(RoundedCornerShape(28.dp)).border(1.dp, Color.White.copy(alpha = 0.1f), RoundedCornerShape(28.dp))) {
            TransparencyGrid(modifier = Modifier.fillMaxSize())
            Image(bitmap = previewBitmap.asImageBitmap(), contentDescription = "Предпросмотр виджета часов", modifier = Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
            if (hasClockPhoto) {
                Box(modifier = Modifier.align(Alignment.TopEnd).padding(12.dp)) { OverlayPill("Убрать фон", false) { clearClockBackground() } }
            }
            Row(modifier = Modifier.align(Alignment.BottomCenter).fillMaxWidth().padding(12.dp), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                OverlayPill("Фото · ИИ", false) { imagePicker.launch("image/*") }
                if (hasClockPhoto) {
                    OverlayPill(if (config.subjectInFront) "Слой: Поверх" else "Слой: За часами", config.subjectInFront) { config = config.copy(subjectInFront = !config.subjectInFront) }
                }
            }
            if (isProcessingBg) {
                Box(modifier = Modifier.fillMaxSize().background(Color.Black.copy(alpha = 0.72f)), contentAlignment = Alignment.Center) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        CircularProgressIndicator(color = Color.White, strokeWidth = 2.dp, modifier = Modifier.size(28.dp))
                        Spacer(Modifier.height(10.dp))
                        Text("Сегментация объекта…", color = TextPrimary, fontSize = 13.sp)
                    }
                }
            }
        }

        Spacer(Modifier.height(12.dp))
        SectionTabBar(listOf("Шрифт", "Стиль", "Форма", "Цвет"), activeTab) { activeTab = it }
        Spacer(Modifier.height(12.dp))

        Column(modifier = Modifier.weight(1f).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            when (activeTab) {
                0 -> FontTab(config) { config = it }
                1 -> StyleTab(config, hasClockPhoto, { config = it }, { clearClockBackground() })
                2 -> ShapeTab(config) { config = it }
                3 -> ColorTab(config) { config = it }
            }
            Spacer(Modifier.height(8.dp))
        }

        Box(modifier = Modifier.fillMaxWidth().padding(top = 10.dp, bottom = 14.dp)) {
            Button(
                onClick = {
                    WidgetRenderer.saveConfig(context, config)
                    ClockWidgetProvider.updateAll(context)
                    Toast.makeText(context, "Виджет часов обновлён", Toast.LENGTH_SHORT).show()
                },
                modifier = Modifier.fillMaxWidth().height(54.dp),
                shape = RoundedCornerShape(18.dp),
                colors = ButtonDefaults.buttonColors(containerColor = Color.White, contentColor = Color.Black),
                elevation = ButtonDefaults.buttonElevation(defaultElevation = 0.dp)
            ) {
                Text("Применить к виджету", fontSize = 15.sp, fontWeight = FontWeight.SemiBold, letterSpacing = (-0.2).sp)
            }
        }
    }
}

// ======================= РАЗДЕЛ 1: ФОТО / ВИДЕО =======================

@Composable
private fun MediaWidgetSection(
    modifier: Modifier = Modifier,
    reloadVersion: Int,
    initialWidgetId: Int = AppWidgetManager.INVALID_APPWIDGET_ID
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val mainHandler = remember { Handler(Looper.getMainLooper()) }

    val placedIds = remember(reloadVersion) { MediaWidgetRenderer.getPlacedWidgetIds(context) }
    var activeWidgetId by rememberSaveable {
        mutableIntStateOf(
            when {
                initialWidgetId > 0 && initialWidgetId in placedIds -> initialWidgetId
                placedIds.isNotEmpty() -> placedIds.first()
                else -> MediaWidgetRenderer.DEFAULT_WIDGET_ID
            }
        )
    }

    LaunchedEffect(placedIds) {
        if (placedIds.isEmpty()) activeWidgetId = MediaWidgetRenderer.DEFAULT_WIDGET_ID
        else if (activeWidgetId !in placedIds) activeWidgetId = placedIds.first()
    }

    var mediaConfig by remember(activeWidgetId, reloadVersion) { mutableStateOf(MediaWidgetRenderer.loadConfig(context, activeWidgetId)) }
    var isProcessing by remember { mutableStateOf(false) }
    var processProgress by remember { mutableFloatStateOf(-1f) }
    var processStatusText by remember { mutableStateOf("") }
    var currentBitmap by remember { mutableStateOf<Bitmap?>(null) }

    val frameCache = remember { object : LruCache<Int, Bitmap>(16 * 1024) { override fun sizeOf(key: Int, value: Bitmap): Int = value.byteCount / 1024 } }
    DisposableEffect(Unit) { onDispose { frameCache.evictAll() } }
    LaunchedEffect(activeWidgetId, mediaConfig.mediaVersion) { frameCache.evictAll() }

    LaunchedEffect(activeWidgetId, mediaConfig.mediaType, mediaConfig.mediaVersion, mediaConfig.frameCount, mediaConfig.removePhotoBg, isProcessing) {
        if (isProcessing) return@LaunchedEffect
        currentBitmap = withContext(Dispatchers.IO) {
            when (mediaConfig.mediaType) {
                "photo" -> if (mediaConfig.removePhotoBg) MediaWidgetRenderer.loadPhotoCutoutBitmap(context, activeWidgetId) ?: MediaWidgetRenderer.loadPhotoBitmap(context, activeWidgetId) else MediaWidgetRenderer.loadPhotoBitmap(context, activeWidgetId)
                "video" -> if (MediaWidgetRenderer.hasFrames(context, mediaConfig.frameCount, activeWidgetId)) frameCache.get(0) ?: MediaWidgetRenderer.loadFrameBitmap(context, 0, activeWidgetId)?.also { frameCache.put(0, it) } else null
                else -> null
            }
        }
    }

    val currentSpeed by rememberUpdatedState(mediaConfig.videoSpeed)
    LaunchedEffect(activeWidgetId, mediaConfig.mediaType, mediaConfig.mediaVersion, mediaConfig.frameCount, mediaConfig.isPlaying, isProcessing) {
        if (mediaConfig.mediaType != "video" || !mediaConfig.isPlaying || mediaConfig.frameCount <= 0 || isProcessing) return@LaunchedEffect
        val count = mediaConfig.frameCount
        var cursor = 0.0
        var lastElapsed = SystemClock.elapsedRealtime()
        var nextScheduled = lastElapsed.toDouble()
        while (true) {
            val now = SystemClock.elapsedRealtime()
            val deltaSec = (now - lastElapsed).coerceIn(0L, 200L) / 1000.0
            lastElapsed = now
            cursor = (cursor + deltaSec * currentSpeed.toDouble() * MediaWidgetRenderer.TARGET_FPS) % count
            val idx = cursor.toInt().coerceIn(0, count - 1)
            val bmp = frameCache.get(idx) ?: withContext(Dispatchers.IO) { MediaWidgetRenderer.loadFrameBitmap(context, idx, activeWidgetId)?.also { frameCache.put(idx, it) } }
            if (bmp != null) currentBitmap = bmp
            nextScheduled += 1000.0 / MediaWidgetRenderer.TARGET_FPS
            val postNow = SystemClock.elapsedRealtime().toDouble()
            if (postNow - nextScheduled > 150.0) nextScheduled = postNow
            delay((nextScheduled - postNow).roundToInt().coerceIn(1, 40).toLong())
        }
    }

    fun togglePhotoBackground() {
        if (isProcessing || mediaConfig.mediaType != "photo") return
        if (mediaConfig.removePhotoBg) {
            val restored = mediaConfig.copy(removePhotoBg = false, cropMode = "fill")
            MediaWidgetRenderer.saveConfig(context, restored, activeWidgetId)
            mediaConfig = restored
            Toast.makeText(context, "Фон возвращён", Toast.LENGTH_SHORT).show()
            return
        }
        scope.launch {
            if (withContext(Dispatchers.IO) { MediaWidgetRenderer.hasPhotoCutout(context, activeWidgetId) }) {
                val updated = mediaConfig.copy(removePhotoBg = true, cropMode = "fit")
                MediaWidgetRenderer.saveConfig(context, updated, activeWidgetId)
                mediaConfig = updated
                Toast.makeText(context, "Фон убран — остался главный объект", Toast.LENGTH_SHORT).show()
                return@launch
            }
            processStatusText = "Убираем фон с фото…"
            processProgress = -1f
            isProcessing = true
            val original = withContext(Dispatchers.IO) { MediaWidgetRenderer.loadPhotoBitmap(context, activeWidgetId) }
            val rawCutout = if (original != null) BgRemover.removeBackground(original) else null
            val savedOk = withContext(Dispatchers.IO) {
                if (rawCutout != null) {
                    val trimmed = MediaWidgetRenderer.trimTransparentBounds(rawCutout)
                    val ok = if (trimmed != null) {
                        val saved = MediaWidgetRenderer.savePhotoCutout(context, trimmed, activeWidgetId)
                        if (trimmed !== rawCutout) trimmed.recycle()
                        saved
                    } else false
                    rawCutout.recycle()
                    ok
                } else false
            }
            original?.recycle()
            if (savedOk) {
                val updated = mediaConfig.copy(removePhotoBg = true, cropMode = "fit", mediaVersion = System.currentTimeMillis())
                MediaWidgetRenderer.saveConfig(context, updated, activeWidgetId)
                mediaConfig = updated
                Toast.makeText(context, "Фон убран — остался главный объект", Toast.LENGTH_SHORT).show()
            } else Toast.makeText(context, "Не удалось выделить объект на фото", Toast.LENGTH_SHORT).show()
            isProcessing = false
        }
    }

    val photoPicker = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { uri: Uri? ->
        uri?.let {
            scope.launch {
                processStatusText = "Загрузка фото…"
                processProgress = -1f
                isProcessing = true
                if (withContext(Dispatchers.IO) { MediaWidgetRenderer.savePhotoFromUri(context, it, activeWidgetId) }) {
                    val updated = mediaConfig.copy(mediaType = "photo", isPlaying = false, removePhotoBg = false, cropMode = "fill", frameCount = 0, videoDurationMs = 0L, mediaVersion = System.currentTimeMillis())
                    MediaWidgetRenderer.saveConfig(context, updated, activeWidgetId)
                    mediaConfig = updated
                    Toast.makeText(context, "Фото загружено", Toast.LENGTH_SHORT).show()
                } else Toast.makeText(context, "Не удалось загрузить фото", Toast.LENGTH_SHORT).show()
                isProcessing = false
            }
        }
    }

    val videoPicker = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { uri: Uri? ->
        uri?.let {
            scope.launch {
                processStatusText = "Подготовка 30 FPS…"
                processProgress = 0f
                isProcessing = true
                var lastUiUpdateMs = 0L
                val result = withContext(Dispatchers.IO) {
                    MediaWidgetRenderer.extractVideoFrames(context, it, activeWidgetId) { p, saved, total ->
                        val now = SystemClock.elapsedRealtime()
                        if (now - lastUiUpdateMs >= 60L || saved == total) {
                            lastUiUpdateMs = now
                            mainHandler.post { processProgress = p; processStatusText = "Кадр $saved / $total · 30 FPS" }
                        }
                    }
                }
                if (result.frameCount > 0) {
                    val updated = mediaConfig.copy(mediaType = "video", isPlaying = true, removePhotoBg = false, cropMode = "fill", frameCount = result.frameCount, videoDurationMs = result.durationMs, mediaVersion = System.currentTimeMillis())
                    MediaWidgetRenderer.saveConfig(context, updated, activeWidgetId)
                    mediaConfig = updated
                    Toast.makeText(context, "Видео готово (${result.frameCount} кадров, 30 FPS)", Toast.LENGTH_SHORT).show()
                } else Toast.makeText(context, result.error ?: "Ошибка загрузки видео", Toast.LENGTH_SHORT).show()
                isProcessing = false
            }
        }
    }

    val speedPresets = listOf(0.25f, 0.5f, 0.75f, 1f, 1.5f, 2f, 3f, 4f)
    val isCutoutPhoto = mediaConfig.mediaType == "photo" && mediaConfig.removePhotoBg
    val previewBoxCorner = if (isCutoutPhoto) 26.dp else mediaConfig.cornerRadiusDp.dp

    Column(modifier = modifier.fillMaxWidth()) {
        Box(modifier = Modifier.fillMaxWidth().height(222.dp).clip(RoundedCornerShape(previewBoxCorner)).border(1.dp, Color.White.copy(alpha = 0.1f), RoundedCornerShape(previewBoxCorner)), contentAlignment = Alignment.Center) {
            TransparencyGrid(modifier = Modifier.fillMaxSize())
            val shown = currentBitmap
            if (shown != null && !shown.isRecycled) {
                Image(
                    bitmap = shown.asImageBitmap(),
                    contentDescription = "Предпросмотр фото/видео виджета",
                    modifier = Modifier.fillMaxSize().then(if (isCutoutPhoto) Modifier.padding(8.dp) else Modifier.clip(RoundedCornerShape(previewBoxCorner))),
                    contentScale = if (mediaConfig.cropMode == "fit") ContentScale.Fit else ContentScale.Crop
                )
            } else if (!isProcessing) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text("Виджет - фото/видео", color = TextPrimary, fontSize = 16.sp, fontWeight = FontWeight.SemiBold)
                    Spacer(Modifier.height(4.dp))
                    Text("Выберите фото или видео ниже", color = TextMuted, fontSize = 12.sp)
                }
            }
            if (isProcessing) {
                Box(modifier = Modifier.fillMaxSize().background(Color.Black.copy(alpha = 0.78f)), contentAlignment = Alignment.Center) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.padding(horizontal = 28.dp)) {
                        if (processProgress < 0f) {
                            CircularProgressIndicator(color = Color.White, strokeWidth = 2.dp, modifier = Modifier.size(28.dp))
                            Spacer(Modifier.height(10.dp))
                            Text(processStatusText, color = TextPrimary, fontSize = 13.sp, fontWeight = FontWeight.Medium)
                        } else {
                            Text(processStatusText, color = TextPrimary, fontSize = 13.sp, fontWeight = FontWeight.Medium)
                            Spacer(Modifier.height(12.dp))
                            Box(modifier = Modifier.fillMaxWidth().height(4.dp).clip(CircleShape).background(Color.White.copy(alpha = 0.18f))) {
                                Box(modifier = Modifier.fillMaxWidth(processProgress.coerceIn(0.02f, 1f)).fillMaxHeight().clip(CircleShape).background(Color.White))
                            }
                        }
                    }
                }
            }
        }

        if (placedIds.size > 1) {
            Spacer(Modifier.height(8.dp))
            MultiWidgetInstanceBar(
                placedIds, activeWidgetId,
                { idx, id ->
                    val cfg = MediaWidgetRenderer.loadConfig(context, id)
                    val tag = when {
                        cfg.mediaType == "video" -> "Видео"
                        cfg.mediaType == "photo" && cfg.removePhotoBg -> "Объект"
                        cfg.mediaType == "photo" -> "Фото"
                        else -> "Пусто"
                    }
                    "${idx + 1}. $tag"
                },
                { if (!isProcessing) activeWidgetId = it }
            )
        }

        Spacer(Modifier.height(10.dp))

        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            ActionPill("Фото", mediaConfig.mediaType == "photo", Modifier.weight(0.9f)) { if (!isProcessing) photoPicker.launch("image/*") }
            ActionPill("Видео", mediaConfig.mediaType == "video", Modifier.weight(0.9f)) { if (!isProcessing) videoPicker.launch("video/*") }
            if (mediaConfig.mediaType == "photo") ActionPill(if (mediaConfig.removePhotoBg) "Вернуть фон" else "Убрать фон", mediaConfig.removePhotoBg, Modifier.weight(1.25f)) { togglePhotoBackground() }
            else if (mediaConfig.mediaType == "video" && mediaConfig.frameCount > 0) ActionPill(if (mediaConfig.isPlaying) "Пауза" else "Старт", mediaConfig.isPlaying, Modifier.weight(0.9f)) { mediaConfig = mediaConfig.copy(isPlaying = !mediaConfig.isPlaying) }
        }

        Spacer(Modifier.height(12.dp))

        Column(modifier = Modifier.weight(1f).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            if (mediaConfig.mediaType == "video" && mediaConfig.frameCount > 0) {
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    InfoBadge("30 FPS")
                    InfoBadge("${String.format(Locale.US, "%.1f", mediaConfig.videoDurationMs / 1000f)} сек")
                    InfoBadge("${mediaConfig.frameCount} кадров")
                }
            }
            if (mediaConfig.mediaType == "photo") MinimalSection { MinimalSwitchRow("Убрать фон (только объект)", mediaConfig.removePhotoBg) { togglePhotoBackground() } }
            if (mediaConfig.mediaType != "photo") {
                MinimalSection {
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                        Text("Скорость видео", color = TextPrimary, fontSize = 14.sp, fontWeight = FontWeight.Medium)
                        Text(formatSpeed(mediaConfig.videoSpeed), color = Color.White, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                    }
                    Row(modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        speedPresets.forEach { preset ->
                            val active = abs(mediaConfig.videoSpeed - preset) < 0.02f
                            Box(modifier = Modifier.clip(CircleShape).background(if (active) Color.White else SurfaceElevated).border(1.dp, if (active) Color.White else Hairline, CircleShape).clickable { mediaConfig = mediaConfig.copy(videoSpeed = preset) }.padding(horizontal = 12.dp, vertical = 6.dp)) {
                                Text(formatSpeed(preset), color = if (active) Color.Black else TextSecondary, fontSize = 12.sp, fontWeight = if (active) FontWeight.SemiBold else FontWeight.Medium)
                            }
                        }
                    }
                    Slider(
                        value = mediaConfig.videoSpeed,
                        onValueChange = { mediaConfig = mediaConfig.copy(videoSpeed = ((it * 20f).roundToInt() / 20f).coerceIn(0.25f, 4.0f)) },
                        valueRange = 0.25f..4.0f,
                        colors = SliderDefaults.colors(thumbColor = Color.White, activeTrackColor = Color.White, inactiveTrackColor = Color.White.copy(alpha = 0.14f))
                    )
                }
            }
            MinimalSection {
                if (!isCutoutPhoto) {
                    MinimalSlider("Скругление углов", "${mediaConfig.cornerRadiusDp.roundToInt()} dp", mediaConfig.cornerRadiusDp, 0f..90f) { mediaConfig = mediaConfig.copy(cornerRadiusDp = it) }
                    HorizontalDivider(color = Hairline, thickness = 1.dp)
                }
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                    Text("Масштаб кадра", color = TextSecondary, fontSize = 13.sp)
                    Row(modifier = Modifier.clip(RoundedCornerShape(10.dp)).background(SurfaceElevated).padding(3.dp), horizontalArrangement = Arrangement.spacedBy(3.dp)) {
                        listOf("fill" to "Заполнить", "fit" to "Целиком").forEach { (mode, title) ->
                            val selected = mediaConfig.cropMode == mode
                            Box(modifier = Modifier.clip(RoundedCornerShape(8.dp)).background(if (selected) Color.White else Color.Transparent).clickable { mediaConfig = mediaConfig.copy(cropMode = mode) }.padding(horizontal = 10.dp, vertical = 5.dp)) {
                                Text(title, color = if (selected) Color.Black else TextSecondary, fontSize = 11.sp, fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium)
                            }
                        }
                    }
                }
                if (mediaConfig.mediaType != "none") {
                    HorizontalDivider(color = Hairline, thickness = 1.dp)
                    Box(
                        modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(DangerTint.copy(alpha = 0.1f)).border(1.dp, DangerTint.copy(alpha = 0.25f), RoundedCornerShape(12.dp))
                            .clickable {
                                MediaWidgetRenderer.clearAllMedia(context, activeWidgetId)
                                frameCache.evictAll()
                                val cleared = mediaConfig.copy(mediaType = "none", isPlaying = false, removePhotoBg = false, frameCount = 0, videoDurationMs = 0L, mediaVersion = System.currentTimeMillis())
                                MediaWidgetRenderer.saveConfig(context, cleared, activeWidgetId)
                                mediaConfig = cleared
                                currentBitmap = null
                                if (activeWidgetId <= 0) MediaWidgetProvider.updateAll(context) else MediaWidgetProvider.updateWidgetById(context, activeWidgetId)
                                Toast.makeText(context, "Медиа удалено", Toast.LENGTH_SHORT).show()
                            }.padding(vertical = 10.dp),
                        contentAlignment = Alignment.Center
                    ) { Text("Удалить фото / видео", color = DangerTint, fontSize = 13.sp, fontWeight = FontWeight.Medium) }
                }
            }
            Spacer(Modifier.height(8.dp))
        }

        Box(modifier = Modifier.fillMaxWidth().padding(top = 10.dp, bottom = 14.dp)) {
            Button(
                onClick = {
                    MediaWidgetRenderer.saveConfig(context, mediaConfig, activeWidgetId)
                    if (activeWidgetId <= 0) MediaWidgetProvider.updateAll(context) else MediaWidgetProvider.updateWidgetById(context, activeWidgetId)
                    val msg = if (!MediaWidgetProvider.hasActiveWidgets(context)) "Сохранено! Добавь виджет «Basic Widget — Фото/Видео» на рабочий стол" else "Виджет Фото/Видео обновлён"
                    Toast.makeText(context, msg, Toast.LENGTH_LONG).show()
                },
                enabled = !isProcessing,
                modifier = Modifier.fillMaxWidth().height(54.dp),
                shape = RoundedCornerShape(18.dp),
                colors = ButtonDefaults.buttonColors(containerColor = Color.White, contentColor = Color.Black),
                elevation = ButtonDefaults.buttonElevation(defaultElevation = 0.dp)
            ) { Text("Применить к виджету", fontSize = 15.sp, fontWeight = FontWeight.SemiBold, letterSpacing = (-0.2).sp) }
        }
    }
}

// ======================= РАЗДЕЛ 2: РАСПИСАНИЕ =======================

@Composable
private fun ScheduleWidgetSection(modifier: Modifier = Modifier, reloadVersion: Int, onGlobalReload: () -> Unit) {
    val context = LocalContext.current
    val todayIndex = remember { ScheduleWidgetRenderer.getCurrentDayIndex() }
    var selectedDay by rememberSaveable { mutableIntStateOf(todayIndex) }
    var scheduleConfig by remember { mutableStateOf(ScheduleWidgetRenderer.loadConfig(context)) }
    var activeTab by remember { mutableIntStateOf(0) }
    var tickTrigger by remember { mutableIntStateOf(0) }

    LaunchedEffect(reloadVersion) { if (reloadVersion > 0) { scheduleConfig = ScheduleWidgetRenderer.loadConfig(context); tickTrigger++ } }
    LaunchedEffect(Unit) { while (true) { delay(30_000L); tickTrigger++ } }

    val previewBitmap = remember(scheduleConfig, selectedDay, tickTrigger) { ScheduleWidgetRenderer.render(context, 900, 560, scheduleConfig, 1f, selectedDay) }

    Column(modifier = modifier.fillMaxWidth()) {
        Box(modifier = Modifier.fillMaxWidth().height(190.dp).clip(RoundedCornerShape(26.dp)).border(1.dp, Color.White.copy(alpha = 0.1f), RoundedCornerShape(26.dp)), contentAlignment = Alignment.Center) {
            GlassPreviewBackdrop(modifier = Modifier.fillMaxSize())
            Image(bitmap = previewBitmap.asImageBitmap(), contentDescription = "Предпросмотр виджета расписания", modifier = Modifier.fillMaxSize().padding(10.dp), contentScale = ContentScale.Fit)
        }
        Spacer(Modifier.height(10.dp))
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(5.dp)) {
            ScheduleWidgetRenderer.DAYS_SHORT.forEachIndexed { dayIdx, label ->
                val isWeekend = dayIdx >= 5
                val isSelected = selectedDay == dayIdx
                val isToday = todayIndex == dayIdx
                val bgColor by animateColorAsState(when { isSelected && isWeekend -> WeekendRed; isSelected -> Color.White; isWeekend -> WeekendRed.copy(alpha = 0.14f); else -> SurfaceCard }, label = "dayBg")
                val borderColor = when { isSelected && isWeekend -> WeekendRed; isSelected -> Color.White; isWeekend -> WeekendRed.copy(alpha = 0.45f); else -> Hairline }
                val txtColor by animateColorAsState(when { isSelected && isWeekend -> Color.White; isSelected -> Color.Black; isWeekend -> WeekendRed; else -> TextSecondary }, label = "dayTxt")
                val dotColor = when { isSelected && isWeekend -> Color.White; isSelected -> Color.Black; isWeekend -> WeekendRed; else -> Color.White.copy(alpha = 0.65f) }

                Column(
                    modifier = Modifier.weight(1f).height(42.dp).clip(RoundedCornerShape(12.dp)).background(bgColor).border(1.dp, borderColor, RoundedCornerShape(12.dp)).clickable { selectedDay = dayIdx },
                    horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center
                ) {
                    Text(label, color = txtColor, fontSize = 12.sp, fontWeight = if (isSelected || isWeekend) FontWeight.SemiBold else FontWeight.Medium, maxLines = 1, softWrap = false)
                    if (isToday) { Spacer(Modifier.height(2.dp)); Box(modifier = Modifier.size(4.dp).clip(CircleShape).background(dotColor)) }
                }
            }
        }
        Spacer(Modifier.height(10.dp))
        SectionTabBar(listOf("События", "Шрифт", "Стиль"), activeTab) { activeTab = it }
        Spacer(Modifier.height(12.dp))
        Column(modifier = Modifier.weight(1f).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            when (activeTab) {
                0 -> ScheduleEventsTab(scheduleConfig, selectedDay) { scheduleConfig = it }
                1 -> ScheduleFontTab(scheduleConfig) { scheduleConfig = it }
                2 -> ScheduleStyleTab(scheduleConfig, { scheduleConfig = it }) {
                    ScheduleWidgetRenderer.saveConfig(context, scheduleConfig)
                    applyUnifiedGlassStyle(
                        context, scheduleConfig.rectColor, scheduleConfig.glassAlpha, scheduleConfig.cornerRadiusDp,
                        scheduleConfig.textColor, scheduleConfig.timeColor, scheduleConfig.textFontId, scheduleConfig.timeFontId,
                        scheduleConfig.textWeight, scheduleConfig.timeWeight, scheduleConfig.textItalic, scheduleConfig.timeItalic
                    )
                    onGlobalReload()
                    Toast.makeText(context, "Единый стиль применён ко всем стеклянным виджетам", Toast.LENGTH_SHORT).show()
                }
            }
            Spacer(Modifier.height(8.dp))
        }
        Box(modifier = Modifier.fillMaxWidth().padding(top = 10.dp, bottom = 14.dp)) {
            Button(
                onClick = {
                    ScheduleWidgetRenderer.saveConfig(context, scheduleConfig)
                    ScheduleWidgetProvider.updateAll(context)
                    val todayShort = ScheduleWidgetRenderer.DAYS_SHORT[ScheduleWidgetRenderer.getCurrentDayIndex()]
                    val msg = if (ScheduleWidgetProvider.hasActiveWidgets(context)) "Расписание сохранено (на виджете — $todayShort)" else "Сохранено! Добавь виджет «Basic Widget — Расписание» на рабочий стол"
                    Toast.makeText(context, msg, Toast.LENGTH_LONG).show()
                },
                modifier = Modifier.fillMaxWidth().height(54.dp),
                shape = RoundedCornerShape(18.dp),
                colors = ButtonDefaults.buttonColors(containerColor = Color.White, contentColor = Color.Black),
                elevation = ButtonDefaults.buttonElevation(defaultElevation = 0.dp)
            ) { Text("Применить к виджету", fontSize = 15.sp, fontWeight = FontWeight.SemiBold, letterSpacing = (-0.2).sp) }
        }
    }
}

// ======================= РАЗДЕЛ 3: НАПОМИНАНИЯ =======================

@Composable
private fun ReminderWidgetSection(modifier: Modifier = Modifier, reloadVersion: Int, onGlobalReload: () -> Unit) {
    val context = LocalContext.current
    var reminderConfig by remember { mutableStateOf(ReminderWidgetRenderer.loadConfig(context)) }
    var activeTab by remember { mutableIntStateOf(0) }
    var nowMs by remember { mutableLongStateOf(System.currentTimeMillis()) }
    var notifGranted by remember { mutableStateOf(hasNotificationPermission(context)) }

    LaunchedEffect(reloadVersion) { if (reloadVersion > 0) { reminderConfig = ReminderWidgetRenderer.loadConfig(context); nowMs = System.currentTimeMillis() } }
    val notifPermLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        notifGranted = granted || hasNotificationPermission(context)
        if (notifGranted) Toast.makeText(context, "Пуш-уведомления включены", Toast.LENGTH_SHORT).show()
    }
    LaunchedEffect(Unit) { while (true) { delay(15_000L); nowMs = System.currentTimeMillis(); ReminderWidgetProvider.processDueReminders(context); reminderConfig = ReminderWidgetRenderer.loadConfig(context) } }

    val previewBitmap = remember(reminderConfig, nowMs) { ReminderWidgetRenderer.render(context, 900, 360, reminderConfig, 1f, nowMs) }
    fun persistAndSync(updated: ReminderWidgetConfig) {
        reminderConfig = updated
        ReminderWidgetRenderer.saveConfig(context, updated)
        ReminderWidgetProvider.updateAll(context)
        try { CalendarWidgetProvider.updateAll(context) } catch (_: Throwable) {}
        nowMs = System.currentTimeMillis()
    }

    Column(modifier = modifier.fillMaxWidth()) {
        Box(modifier = Modifier.fillMaxWidth().height(176.dp).clip(RoundedCornerShape(26.dp)).border(1.dp, Color.White.copy(alpha = 0.1f), RoundedCornerShape(26.dp)), contentAlignment = Alignment.Center) {
            GlassPreviewBackdrop(modifier = Modifier.fillMaxSize())
            Image(bitmap = previewBitmap.asImageBitmap(), contentDescription = "Предпросмотр виджета напоминаний", modifier = Modifier.fillMaxSize().padding(12.dp), contentScale = ContentScale.Fit)
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU && !notifGranted) {
            Spacer(Modifier.height(10.dp))
            Row(
                modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(StatusAmber.copy(alpha = 0.12f)).border(1.dp, StatusAmber.copy(alpha = 0.35f), RoundedCornerShape(14.dp))
                    .clickable { notifPermLauncher.launch(Manifest.permission.POST_NOTIFICATIONS) }.padding(horizontal = 14.dp, vertical = 10.dp),
                horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically
            ) {
                Text("Разрешите пуш-уведомления для напоминаний", color = TextPrimary, fontSize = 12.sp, modifier = Modifier.weight(1f))
                Text("Включить", color = StatusAmber, fontSize = 12.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.padding(start = 8.dp))
            }
        }
        Spacer(Modifier.height(10.dp))
        SectionTabBar(listOf("Список", "Шрифт", "Стиль"), activeTab) { activeTab = it }
        Spacer(Modifier.height(12.dp))
        Column(modifier = Modifier.weight(1f).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            when (activeTab) {
                0 -> ReminderListTab(reminderConfig, nowMs) { persistAndSync(it) }
                1 -> ReminderFontTab(reminderConfig) { reminderConfig = it }
                2 -> ReminderStyleTab(reminderConfig, { reminderConfig = it }) {
                    ReminderWidgetRenderer.saveConfig(context, reminderConfig)
                    applyUnifiedGlassStyle(
                        context, reminderConfig.rectColor, reminderConfig.glassAlpha, reminderConfig.cornerRadiusDp,
                        reminderConfig.textColor, reminderConfig.timeColor, reminderConfig.textFontId, reminderConfig.timeFontId,
                        reminderConfig.textWeight, reminderConfig.timeWeight, reminderConfig.textItalic, reminderConfig.timeItalic
                    )
                    onGlobalReload()
                    Toast.makeText(context, "Единый стиль применён ко всем стеклянным виджетам", Toast.LENGTH_SHORT).show()
                }
            }
            Spacer(Modifier.height(8.dp))
        }
        Box(modifier = Modifier.fillMaxWidth().padding(top = 10.dp, bottom = 14.dp)) {
            Button(
                onClick = {
                    persistAndSync(reminderConfig)
                    val msg = if (ReminderWidgetProvider.hasActiveWidgets(context)) "Виджет напоминаний обновлён" else "Сохранено! Добавь виджет «Basic Widget — Напоминания» на рабочий стол"
                    Toast.makeText(context, msg, Toast.LENGTH_LONG).show()
                },
                modifier = Modifier.fillMaxWidth().height(54.dp),
                shape = RoundedCornerShape(18.dp),
                colors = ButtonDefaults.buttonColors(containerColor = Color.White, contentColor = Color.Black),
                elevation = ButtonDefaults.buttonElevation(defaultElevation = 0.dp)
            ) { Text("Применить к виджету", fontSize = 15.sp, fontWeight = FontWeight.SemiBold, letterSpacing = (-0.2).sp) }
        }
    }
}

// ======================= РАЗДЕЛ 4: ЧЕК-ЛИСТ =======================

@Composable
private fun ChecklistWidgetSection(
    modifier: Modifier = Modifier,
    reloadVersion: Int,
    initialWidgetId: Int = AppWidgetManager.INVALID_APPWIDGET_ID,
    onGlobalReload: () -> Unit
) {
    val context = LocalContext.current
    val placedIds = remember(reloadVersion) { ChecklistWidgetRenderer.getPlacedWidgetIds(context) }
    var activeWidgetId by rememberSaveable {
        mutableIntStateOf(
            when {
                initialWidgetId > 0 && initialWidgetId in placedIds -> initialWidgetId
                placedIds.isNotEmpty() -> placedIds.first()
                else -> ChecklistWidgetRenderer.DEFAULT_WIDGET_ID
            }
        )
    }
    LaunchedEffect(placedIds) {
        if (placedIds.isEmpty()) activeWidgetId = ChecklistWidgetRenderer.DEFAULT_WIDGET_ID
        else if (activeWidgetId !in placedIds) activeWidgetId = placedIds.first()
    }

    var config by remember(activeWidgetId, reloadVersion) { mutableStateOf(ChecklistWidgetRenderer.loadConfig(context, activeWidgetId)) }
    var activeTab by remember { mutableIntStateOf(0) }
    val previewBitmap = remember(config) { ChecklistWidgetRenderer.render(context, 900, 560, 270f, 168f, config) }

    fun persistAndSync(updated: ChecklistWidgetConfig) {
        config = updated
        ChecklistWidgetRenderer.saveConfig(context, updated, activeWidgetId)
        if (activeWidgetId <= 0) ChecklistWidgetProvider.updateAll(context) else ChecklistWidgetProvider.updateWidgetById(context, activeWidgetId)
    }

    Column(modifier = modifier.fillMaxWidth()) {
        Box(modifier = Modifier.fillMaxWidth().height(194.dp).clip(RoundedCornerShape(26.dp)).border(1.dp, Color.White.copy(alpha = 0.1f), RoundedCornerShape(26.dp)), contentAlignment = Alignment.Center) {
            GlassPreviewBackdrop(modifier = Modifier.fillMaxSize())
            Image(bitmap = previewBitmap.asImageBitmap(), contentDescription = "Предпросмотр виджета чек-листа", modifier = Modifier.fillMaxSize().padding(10.dp), contentScale = ContentScale.Fit)
        }
        if (placedIds.size > 1) {
            Spacer(Modifier.height(8.dp))
            MultiWidgetInstanceBar(placedIds, activeWidgetId, { idx, id -> val t = ChecklistWidgetRenderer.loadConfig(context, id).title.trim(); if (t.isNotEmpty()) "${idx + 1}. $t" else "Чек-лист ${idx + 1}" }, { activeWidgetId = it })
        }
        Spacer(Modifier.height(10.dp))
        SectionTabBar(listOf("Задачи", "Шрифт", "Стиль"), activeTab) { activeTab = it }
        Spacer(Modifier.height(12.dp))
        Column(modifier = Modifier.weight(1f).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            when (activeTab) {
                0 -> ChecklistTasksTab(config, { config = it }, { persistAndSync(it) })
                1 -> SingleCyrillicFontTab(config.fontId, config.fontWeight, config.fontItalic, "Задача", { config = config.copy(fontId = it) }, { config = config.copy(fontWeight = it) }, { config = config.copy(fontItalic = it) })
                2 -> ChecklistStyleTab(config, { config = it }) {
                    ChecklistWidgetRenderer.saveConfig(context, config, activeWidgetId)
                    applyUnifiedGlassStyle(
                        context, config.rectColor, config.glassAlpha, config.cornerRadiusDp,
                        config.textColor, AndroidColor.parseColor("#CBD5E1"),
                        config.fontId, config.fontId, config.fontWeight, "bold", config.fontItalic, config.fontItalic
                    )
                    onGlobalReload()
                    Toast.makeText(context, "Единый стиль применён ко всем стеклянным виджетам", Toast.LENGTH_SHORT).show()
                }
            }
            Spacer(Modifier.height(8.dp))
        }
        Box(modifier = Modifier.fillMaxWidth().padding(top = 10.dp, bottom = 14.dp)) {
            Button(
                onClick = {
                    persistAndSync(config)
                    val msg = if (ChecklistWidgetProvider.hasActiveWidgets(context)) "Виджет чек-листа обновлён" else "Сохранено! Добавь виджет «Basic Widget — Чек-лист» на рабочий стол"
                    Toast.makeText(context, msg, Toast.LENGTH_LONG).show()
                },
                modifier = Modifier.fillMaxWidth().height(54.dp),
                shape = RoundedCornerShape(18.dp),
                colors = ButtonDefaults.buttonColors(containerColor = Color.White, contentColor = Color.Black),
                elevation = ButtonDefaults.buttonElevation(defaultElevation = 0.dp)
            ) { Text("Применить к виджету", fontSize = 15.sp, fontWeight = FontWeight.SemiBold, letterSpacing = (-0.2).sp) }
        }
    }
}

// ======================= РАЗДЕЛ 5: ОБРАТНЫЙ ОТСЧЁТ =======================

@Composable
private fun CountdownWidgetSection(
    modifier: Modifier = Modifier,
    reloadVersion: Int,
    initialWidgetId: Int = AppWidgetManager.INVALID_APPWIDGET_ID,
    onGlobalReload: () -> Unit
) {
    val context = LocalContext.current
    val placedIds = remember(reloadVersion) { CountdownWidgetRenderer.getPlacedWidgetIds(context) }
    var activeWidgetId by rememberSaveable {
        mutableIntStateOf(
            when {
                initialWidgetId > 0 && initialWidgetId in placedIds -> initialWidgetId
                placedIds.isNotEmpty() -> placedIds.first()
                else -> CountdownWidgetRenderer.DEFAULT_WIDGET_ID
            }
        )
    }
    LaunchedEffect(placedIds) {
        if (placedIds.isEmpty()) activeWidgetId = CountdownWidgetRenderer.DEFAULT_WIDGET_ID
        else if (activeWidgetId !in placedIds) activeWidgetId = placedIds.first()
    }

    var config by remember(activeWidgetId, reloadVersion) { mutableStateOf(CountdownWidgetRenderer.loadConfig(context, activeWidgetId)) }
    var activeTab by remember { mutableIntStateOf(0) }
    val previewBitmap = remember(config) { CountdownWidgetRenderer.render(context, 900, 520, config, 1f) }

    Column(modifier = modifier.fillMaxWidth()) {
        Box(modifier = Modifier.fillMaxWidth().height(194.dp).clip(RoundedCornerShape(26.dp)).border(1.dp, Color.White.copy(alpha = 0.1f), RoundedCornerShape(26.dp)), contentAlignment = Alignment.Center) {
            if (config.showGlassBg) GlassPreviewBackdrop(modifier = Modifier.fillMaxSize()) else TransparencyGrid(modifier = Modifier.fillMaxSize())
            Image(bitmap = previewBitmap.asImageBitmap(), contentDescription = "Предпросмотр виджета обратного отсчёта", modifier = Modifier.fillMaxSize().padding(10.dp), contentScale = ContentScale.Fit)
        }
        if (placedIds.size > 1) {
            Spacer(Modifier.height(8.dp))
            MultiWidgetInstanceBar(placedIds, activeWidgetId, { idx, id -> val t = CountdownWidgetRenderer.loadConfig(context, id).title.trim(); if (t.isNotEmpty()) "${idx + 1}. $t" else "Отсчёт ${idx + 1}" }, { activeWidgetId = it })
        }
        Spacer(Modifier.height(10.dp))
        SectionTabBar(listOf("Событие", "Шрифт", "Стиль"), activeTab) { activeTab = it }
        Spacer(Modifier.height(12.dp))
        Column(modifier = Modifier.weight(1f).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            when (activeTab) {
                0 -> CountdownEventTab(config) { config = it }
                1 -> CountdownFontTab(config) { config = it }
                2 -> CountdownStyleTab(config, { config = it }) {
                    CountdownWidgetRenderer.saveConfig(context, config, activeWidgetId)
                    applyUnifiedGlassStyle(
                        context, config.rectColor, config.glassAlpha, config.cornerRadiusDp,
                        config.textColor, config.subColor, config.labelFontId, config.labelFontId,
                        config.labelWeight, "bold", config.labelItalic, config.labelItalic
                    )
                    onGlobalReload()
                    Toast.makeText(context, "Единый стиль применён ко всем стеклянным виджетам", Toast.LENGTH_SHORT).show()
                }
            }
            Spacer(Modifier.height(8.dp))
        }
        Box(modifier = Modifier.fillMaxWidth().padding(top = 10.dp, bottom = 14.dp)) {
            Button(
                onClick = {
                    CountdownWidgetRenderer.saveConfig(context, config, activeWidgetId)
                    if (activeWidgetId <= 0) CountdownWidgetProvider.updateAll(context) else CountdownWidgetProvider.updateWidgetById(context, activeWidgetId)
                    val msg = if (CountdownWidgetProvider.hasActiveWidgets(context)) "Виджет отсчёта обновлён" else "Сохранено! Добавь виджет «Basic Widget — Отсчёт» на рабочий стол"
                    Toast.makeText(context, msg, Toast.LENGTH_LONG).show()
                },
                modifier = Modifier.fillMaxWidth().height(54.dp),
                shape = RoundedCornerShape(18.dp),
                colors = ButtonDefaults.buttonColors(containerColor = Color.White, contentColor = Color.Black),
                elevation = ButtonDefaults.buttonElevation(defaultElevation = 0.dp)
            ) { Text("Применить к виджету", fontSize = 15.sp, fontWeight = FontWeight.SemiBold, letterSpacing = (-0.2).sp) }
        }
    }
}

// ======================= РАЗДЕЛ 6: КАЛЕНДАРЬ =======================

@Composable
private fun CalendarWidgetSection(modifier: Modifier = Modifier, reloadVersion: Int, onGlobalReload: () -> Unit) {
    val context = LocalContext.current
    var config by remember { mutableStateOf(CalendarWidgetRenderer.loadConfig(context)) }
    var activeTab by remember { mutableIntStateOf(0) }
    LaunchedEffect(reloadVersion) { if (reloadVersion > 0) config = CalendarWidgetRenderer.loadConfig(context) }

    val targetCal = remember(config.monthOffset) { CalendarWidgetRenderer.getTargetMonthCalendar(config.monthOffset) }
    val monthTitle = remember(targetCal) { CalendarWidgetRenderer.formatMonthTitle(targetCal) }
    val previewBitmap = remember(config, reloadVersion) { CalendarWidgetRenderer.render(context, 900, 680, 280f, 212f, config) }

    Column(modifier = modifier.fillMaxWidth()) {
        Box(modifier = Modifier.fillMaxWidth().height(206.dp).clip(RoundedCornerShape(26.dp)).border(1.dp, Color.White.copy(alpha = 0.1f), RoundedCornerShape(26.dp)), contentAlignment = Alignment.Center) {
            GlassPreviewBackdrop(modifier = Modifier.fillMaxSize())
            Image(bitmap = previewBitmap.asImageBitmap(), contentDescription = "Предпросмотр виджета календаря", modifier = Modifier.fillMaxSize().padding(10.dp), contentScale = ContentScale.Fit)
        }
        Spacer(Modifier.height(10.dp))
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
            Box(modifier = Modifier.size(38.dp).clip(RoundedCornerShape(12.dp)).background(SurfaceCard).border(1.dp, Hairline, RoundedCornerShape(12.dp)).clickable { config = config.copy(monthOffset = (config.monthOffset - 1).coerceIn(-120, 120)) }, contentAlignment = Alignment.Center) {
                Text("‹", color = TextPrimary, fontSize = 19.sp, fontWeight = FontWeight.Medium)
            }
            Box(
                modifier = Modifier.weight(1f).height(38.dp).clip(RoundedCornerShape(12.dp)).background(SurfaceCard).border(1.dp, if (config.monthOffset != 0) Color(config.accentColor).copy(alpha = 0.45f) else Hairline, RoundedCornerShape(12.dp)).clickable { if (config.monthOffset != 0) config = config.copy(monthOffset = 0) },
                contentAlignment = Alignment.Center
            ) { Text(if (config.monthOffset == 0) monthTitle else "$monthTitle · Сегодня", color = TextPrimary, fontSize = 12.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis) }
            Box(modifier = Modifier.size(38.dp).clip(RoundedCornerShape(12.dp)).background(SurfaceCard).border(1.dp, Hairline, RoundedCornerShape(12.dp)).clickable { config = config.copy(monthOffset = (config.monthOffset + 1).coerceIn(-120, 120)) }, contentAlignment = Alignment.Center) {
                Text("›", color = TextPrimary, fontSize = 19.sp, fontWeight = FontWeight.Medium)
            }
        }
        Spacer(Modifier.height(10.dp))
        SectionTabBar(listOf("Опции", "Шрифт", "Стиль"), activeTab) { activeTab = it }
        Spacer(Modifier.height(12.dp))
        Column(modifier = Modifier.weight(1f).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            when (activeTab) {
                0 -> CalendarOptionsTab(config) { config = it }
                1 -> SingleCyrillicFontTab(config.fontId, config.fontWeight, config.fontItalic, "31 дек", { config = config.copy(fontId = it) }, { config = config.copy(fontWeight = it) }, { config = config.copy(fontItalic = it) })
                2 -> CalendarStyleTab(config, { config = it }) {
                    CalendarWidgetRenderer.saveConfig(context, config)
                    applyUnifiedGlassStyle(
                        context, config.rectColor, config.glassAlpha, config.cornerRadiusDp,
                        config.textColor, AndroidColor.parseColor("#CBD5E1"),
                        config.fontId, config.fontId, config.fontWeight, "bold", config.fontItalic, config.fontItalic
                    )
                    onGlobalReload()
                    Toast.makeText(context, "Единый стиль применён ко всем стеклянным виджетам", Toast.LENGTH_SHORT).show()
                }
            }
            Spacer(Modifier.height(8.dp))
        }
        Box(modifier = Modifier.fillMaxWidth().padding(top = 10.dp, bottom = 14.dp)) {
            Button(
                onClick = {
                    CalendarWidgetRenderer.saveConfig(context, config)
                    CalendarWidgetProvider.updateAll(context)
                    val msg = if (CalendarWidgetProvider.hasActiveWidgets(context)) "Виджет календаря обновлён" else "Сохранено! Добавь виджет «Basic Widget — Календарь» на рабочий стол"
                    Toast.makeText(context, msg, Toast.LENGTH_LONG).show()
                },
                modifier = Modifier.fillMaxWidth().height(54.dp),
                shape = RoundedCornerShape(18.dp),
                colors = ButtonDefaults.buttonColors(containerColor = Color.White, contentColor = Color.Black),
                elevation = ButtonDefaults.buttonElevation(defaultElevation = 0.dp)
            ) { Text("Применить к виджету", fontSize = 15.sp, fontWeight = FontWeight.SemiBold, letterSpacing = (-0.2).sp) }
        }
    }
}

// ======================= РАЗДЕЛ 7: ЗАРЯД =======================

@Composable
private fun BatteryWidgetSection(modifier: Modifier = Modifier, reloadVersion: Int, onGlobalReload: () -> Unit) {
    val context = LocalContext.current
    var config by remember { mutableStateOf(BatteryWidgetRenderer.loadConfig(context)) }
    var activeTab by remember { mutableIntStateOf(0) }
    var refreshTrigger by remember { mutableIntStateOf(0) }
    var btGranted by remember { mutableStateOf(BatteryWidgetRenderer.hasBluetoothPermission(context)) }

    val btPermLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        btGranted = granted || BatteryWidgetRenderer.hasBluetoothPermission(context)
        refreshTrigger++
        if (btGranted) { BatteryWidgetProvider.updateAll(context); Toast.makeText(context, "Доступ к Bluetooth-устройствам включён", Toast.LENGTH_SHORT).show() }
    }

    LaunchedEffect(reloadVersion) { if (reloadVersion > 0) { config = BatteryWidgetRenderer.loadConfig(context); refreshTrigger++ } }
    LaunchedEffect(Unit) { while (true) { delay(15_000L); refreshTrigger++ } }

    val detectedDevices = remember(config.showBluetooth, config.phoneName, btGranted, refreshTrigger) { BatteryWidgetRenderer.collectDevices(context, config) }
    val previewBitmap = remember(config, detectedDevices) { BatteryWidgetRenderer.render(context, 900, 420, config, 1f, detectedDevices) }

    Column(modifier = modifier.fillMaxWidth()) {
        Box(modifier = Modifier.fillMaxWidth().height(184.dp).clip(RoundedCornerShape(26.dp)).border(1.dp, Color.White.copy(alpha = 0.1f), RoundedCornerShape(26.dp)), contentAlignment = Alignment.Center) {
            if (config.showGlassBg) GlassPreviewBackdrop(modifier = Modifier.fillMaxSize()) else TransparencyGrid(modifier = Modifier.fillMaxSize())
            Image(bitmap = previewBitmap.asImageBitmap(), contentDescription = "Предпросмотр виджета заряда", modifier = Modifier.fillMaxSize().padding(10.dp), contentScale = ContentScale.Fit)
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S && config.showBluetooth && !btGranted) {
            Spacer(Modifier.height(10.dp))
            Row(
                modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(StatusAmber.copy(alpha = 0.12f)).border(1.dp, StatusAmber.copy(alpha = 0.35f), RoundedCornerShape(14.dp))
                    .clickable { btPermLauncher.launch(Manifest.permission.BLUETOOTH_CONNECT) }.padding(horizontal = 14.dp, vertical = 10.dp),
                horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically
            ) {
                Text("Разрешите доступ к Bluetooth для наушников и часов", color = TextPrimary, fontSize = 12.sp, modifier = Modifier.weight(1f))
                Text("Включить", color = StatusAmber, fontSize = 12.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.padding(start = 8.dp))
            }
        }
        Spacer(Modifier.height(10.dp))
        SectionTabBar(listOf("Устройства", "Шрифт", "Стиль"), activeTab) { activeTab = it }
        Spacer(Modifier.height(12.dp))
        Column(modifier = Modifier.weight(1f).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            when (activeTab) {
                0 -> BatteryDevicesTab(config, detectedDevices, { config = it }, { refreshTrigger++ })
                1 -> SingleCyrillicFontTab(config.fontId, config.fontWeight, config.fontItalic, "85%", { config = config.copy(fontId = it) }, { config = config.copy(fontWeight = it) }, { config = config.copy(fontItalic = it) })
                2 -> BatteryStyleTab(config, { config = it }) {
                    BatteryWidgetRenderer.saveConfig(context, config)
                    applyUnifiedGlassStyle(
                        context, config.rectColor, config.glassAlpha, config.cornerRadiusDp,
                        config.textColor, config.subColor, config.fontId, config.fontId,
                        config.fontWeight, "bold", config.fontItalic, config.fontItalic
                    )
                    onGlobalReload()
                    Toast.makeText(context, "Единый стиль применён ко всем стеклянным виджетам", Toast.LENGTH_SHORT).show()
                }
            }
            Spacer(Modifier.height(8.dp))
        }
        Box(modifier = Modifier.fillMaxWidth().padding(top = 10.dp, bottom = 14.dp)) {
            Button(
                onClick = {
                    BatteryWidgetRenderer.saveConfig(context, config)
                    BatteryWidgetProvider.updateAll(context)
                    val msg = if (BatteryWidgetProvider.hasActiveWidgets(context)) "Виджет заряда обновлён" else "Сохранено! Добавь виджет «Basic Widget — Заряд» на рабочий стол"
                    Toast.makeText(context, msg, Toast.LENGTH_LONG).show()
                },
                modifier = Modifier.fillMaxWidth().height(54.dp),
                shape = RoundedCornerShape(18.dp),
                colors = ButtonDefaults.buttonColors(containerColor = Color.White, contentColor = Color.Black),
                elevation = ButtonDefaults.buttonElevation(defaultElevation = 0.dp)
            ) { Text("Применить к виджету", fontSize = 15.sp, fontWeight = FontWeight.SemiBold, letterSpacing = (-0.2).sp) }
        }
    }
}

// ======================= РАЗДЕЛ 8: МУЗЫКА =======================

@Composable
private fun MusicWidgetSection(modifier: Modifier = Modifier, reloadVersion: Int, onGlobalReload: () -> Unit) {
    val context = LocalContext.current
    var config by remember { mutableStateOf(MusicWidgetRenderer.loadConfig(context)) }
    var activeTab by remember { mutableIntStateOf(0) }
    var hasAccess by remember { mutableStateOf(MusicNotificationListener.hasNotificationListenerAccess(context)) }
    var trackState by remember { mutableStateOf(MusicNotificationListener.loadState(context)) }
    var refreshTrigger by remember { mutableIntStateOf(0) }

    LaunchedEffect(reloadVersion) { if (reloadVersion > 0) { config = MusicWidgetRenderer.loadConfig(context); refreshTrigger++ } }
    LaunchedEffect(Unit) {
        while (true) {
            hasAccess = MusicNotificationListener.hasNotificationListenerAccess(context)
            trackState = withContext(Dispatchers.IO) { MusicNotificationListener.refreshFromSystem(context) }
            delay(3_000L)
        }
    }

    val previewBitmap = remember(config, trackState, refreshTrigger) { MusicWidgetRenderer.render(context, 900, 380, config, 1f, trackState, isPreviewMode = true) }

    Column(modifier = modifier.fillMaxWidth()) {
        Box(modifier = Modifier.fillMaxWidth().height(176.dp).clip(RoundedCornerShape(26.dp)).border(1.dp, Color.White.copy(alpha = 0.1f), RoundedCornerShape(26.dp)), contentAlignment = Alignment.Center) {
            GlassPreviewBackdrop(modifier = Modifier.fillMaxSize())
            Image(bitmap = previewBitmap.asImageBitmap(), contentDescription = "Предпросмотр музыкального мини-плеера", modifier = Modifier.fillMaxSize().padding(10.dp), contentScale = ContentScale.Fit)
        }
        if (!hasAccess) {
            Spacer(Modifier.height(10.dp))
            Row(
                modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(StatusAmber.copy(alpha = 0.12f)).border(1.dp, StatusAmber.copy(alpha = 0.35f), RoundedCornerShape(14.dp))
                    .clickable { try { context.startActivity(Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS)) } catch (_: Throwable) {} }.padding(horizontal = 14.dp, vertical = 10.dp),
                horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically
            ) {
                Text("Включите «Доступ к уведомлениям» для Basic Widget", color = TextPrimary, fontSize = 12.sp, modifier = Modifier.weight(1f))
                Text("Открыть", color = StatusAmber, fontSize = 12.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.padding(start = 8.dp))
            }
        }
        Spacer(Modifier.height(10.dp))
        SectionTabBar(listOf("Плеер", "Шрифт", "Стиль"), activeTab) { activeTab = it }
        Spacer(Modifier.height(12.dp))
        Column(modifier = Modifier.weight(1f).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            when (activeTab) {
                0 -> MusicOptionsTab(config, trackState, { config = it }) { cmd -> MusicNotificationListener.sendMediaCommand(context, cmd); refreshTrigger++ }
                1 -> SingleCyrillicFontTab(config.fontId, config.fontWeight, config.fontItalic, "Трек", { config = config.copy(fontId = it) }, { config = config.copy(fontWeight = it) }, { config = config.copy(fontItalic = it) })
                2 -> MusicStyleTab(config, { config = it }) {
                    MusicWidgetRenderer.saveConfig(context, config)
                    applyUnifiedGlassStyle(
                        context, config.rectColor, config.glassAlpha, config.cornerRadiusDp,
                        config.textColor, config.subColor, config.fontId, config.fontId,
                        config.fontWeight, "bold", config.fontItalic, config.fontItalic
                    )
                    onGlobalReload()
                    Toast.makeText(context, "Единый стиль применён ко всем стеклянным виджетам", Toast.LENGTH_SHORT).show()
                }
            }
            Spacer(Modifier.height(8.dp))
        }
        Box(modifier = Modifier.fillMaxWidth().padding(top = 10.dp, bottom = 14.dp)) {
            Button(
                onClick = {
                    MusicWidgetRenderer.saveConfig(context, config)
                    MusicWidgetProvider.updateAll(context)
                    val msg = if (MusicWidgetProvider.hasActiveWidgets(context)) "Музыкальный виджет обновлён" else "Сохранено! Добавь виджет «Basic Widget — Музыка» на рабочий стол"
                    Toast.makeText(context, msg, Toast.LENGTH_LONG).show()
                },
                modifier = Modifier.fillMaxWidth().height(54.dp),
                shape = RoundedCornerShape(18.dp),
                colors = ButtonDefaults.buttonColors(containerColor = Color.White, contentColor = Color.Black),
                elevation = ButtonDefaults.buttonElevation(defaultElevation = 0.dp)
            ) { Text("Применить к виджету", fontSize = 15.sp, fontWeight = FontWeight.SemiBold, letterSpacing = (-0.2).sp) }
        }
    }
}

// ======================= ВКЛАДКИ НАСТРОЕК =======================

@Composable
private fun CalendarOptionsTab(config: CalendarWidgetConfig, onUpdate: (CalendarWidgetConfig) -> Unit) {
    MinimalSection {
        MinimalSwitchRow("Точки на датах с напоминаниями", config.showReminderDots) { onUpdate(config.copy(showReminderDots = it)) }
        HorizontalDivider(color = Hairline, thickness = 1.dp)
        MinimalSwitchRow("Дни соседних месяцев", config.showOtherMonthDays) { onUpdate(config.copy(showOtherMonthDays = it)) }
    }
}

@Composable
private fun CalendarStyleTab(config: CalendarWidgetConfig, onUpdate: (CalendarWidgetConfig) -> Unit, onSyncGlassStyle: () -> Unit) {
    MinimalSection {
        ColorSwatchRow("Цвет окна (стекла)", GlassPalette, config.rectColor) { onUpdate(config.copy(rectColor = it)) }
        MinimalSlider("Плотность стекла", "${(config.glassAlpha * 100).roundToInt()}%", config.glassAlpha, 0.06f..0.80f) { onUpdate(config.copy(glassAlpha = it)) }
        MinimalSlider("Скругление углов", "${config.cornerRadiusDp.roundToInt()} dp", config.cornerRadiusDp, 4f..36f) { onUpdate(config.copy(cornerRadiusDp = it)) }
    }
    MinimalSection {
        ColorSwatchRow("Цвет чисел и заголовка", TextPalette, config.textColor) { onUpdate(config.copy(textColor = it)) }
        HorizontalDivider(color = Hairline, thickness = 1.dp)
        ColorSwatchRow(
            "Цвет выходных (Сб, Вс)",
            listOf(AndroidColor.parseColor("#FF4554"), AndroidColor.parseColor("#FB7185"), AndroidColor.parseColor("#F59E0B"), AndroidColor.parseColor("#A78BFA"), AndroidColor.parseColor("#38BDF8"), AndroidColor.WHITE),
            config.weekendColor
        ) { onUpdate(config.copy(weekendColor = it)) }
        HorizontalDivider(color = Hairline, thickness = 1.dp)
        ColorSwatchRow("Цвет акцента (сегодня и точки)", AccentPalette, config.accentColor) { onUpdate(config.copy(accentColor = it)) }
    }
    UnifiedGlassStyleCard(onSyncGlassStyle)
}

@Composable
private fun MusicOptionsTab(config: MusicWidgetConfig, trackState: MusicTrackState, onUpdate: (MusicWidgetConfig) -> Unit, onCommand: (String) -> Unit) {
    MinimalSection {
        Text("Управление прямо сейчас", color = TextSecondary, fontSize = 12.sp)
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            listOf("prev" to "‹ Назад", "play_pause" to if (trackState.isPlaying) "Пауза" else "Играть", "next" to "Вперёд ›").forEach { (cmd, label) ->
                val isPrimary = cmd == "play_pause"
                Box(
                    modifier = Modifier.weight(1f).clip(RoundedCornerShape(12.dp))
                        .background(if (isPrimary) Color.White else SurfaceElevated)
                        .border(1.dp, if (isPrimary) Color.White else Hairline, RoundedCornerShape(12.dp))
                        .clickable { onCommand(cmd) }.padding(vertical = 10.dp),
                    contentAlignment = Alignment.Center
                ) { Text(label, color = if (isPrimary) Color.Black else TextPrimary, fontSize = 12.sp, fontWeight = FontWeight.SemiBold) }
            }
        }
        HorizontalDivider(color = Hairline, thickness = 1.dp)
        MinimalSwitchRow("Показывать обложку трека", config.showCover) { onUpdate(config.copy(showCover = it)) }
        if (config.showCover) MinimalSlider("Скругление обложки", "${config.coverRadiusDp.roundToInt()} dp", config.coverRadiusDp, 4f..32f) { onUpdate(config.copy(coverRadiusDp = it)) }
        HorizontalDivider(color = Hairline, thickness = 1.dp)
        MinimalSwitchRow("Адаптивный цвет стекла под обложку", config.adaptiveColor) { onUpdate(config.copy(adaptiveColor = it)) }
    }
}

@Composable
private fun MusicStyleTab(config: MusicWidgetConfig, onUpdate: (MusicWidgetConfig) -> Unit, onSyncGlassStyle: () -> Unit) {
    MinimalSection {
        if (!config.adaptiveColor) ColorSwatchRow("Цвет стекла", GlassPalette, config.rectColor) { onUpdate(config.copy(rectColor = it)) }
        else Text("Цвет стекла подстраивается под обложку автоматически.", color = TextMuted, fontSize = 11.sp)
        MinimalSlider("Плотность стекла", "${(config.glassAlpha * 100).roundToInt()}%", config.glassAlpha, 0.06f..0.80f) { onUpdate(config.copy(glassAlpha = it)) }
        MinimalSlider("Скругление углов", "${config.cornerRadiusDp.roundToInt()} dp", config.cornerRadiusDp, 4f..36f) { onUpdate(config.copy(cornerRadiusDp = it)) }
    }
    MinimalSection {
        ColorSwatchRow("Цвет названия трека", TextPalette, config.textColor) { onUpdate(config.copy(textColor = it)) }
        HorizontalDivider(color = Hairline, thickness = 1.dp)
        ColorSwatchRow("Цвет исполнителя", TextPalette, config.subColor) { onUpdate(config.copy(subColor = it)) }
        HorizontalDivider(color = Hairline, thickness = 1.dp)
        ColorSwatchRow("Цвет кнопок управления", TextPalette, config.buttonColor) { onUpdate(config.copy(buttonColor = it)) }
    }
    UnifiedGlassStyleCard(onSyncGlassStyle)
}

@Composable
private fun BatteryDevicesTab(config: BatteryWidgetConfig, devices: List<BatteryDeviceInfo>, onUpdate: (BatteryWidgetConfig) -> Unit, onRefresh: () -> Unit) {
    MinimalSection {
        Text("Вид индикаторов", color = TextSecondary, fontSize = 12.sp)
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            listOf("rings" to "Кольца", "bars" to "Полосы").forEach { (styleId, label) ->
                val active = config.style == styleId
                Box(
                    modifier = Modifier.weight(1f).clip(RoundedCornerShape(12.dp))
                        .background(if (active) Color.White else SurfaceElevated)
                        .border(1.dp, if (active) Color.White else Hairline, RoundedCornerShape(12.dp))
                        .clickable { onUpdate(config.copy(style = styleId)) }.padding(vertical = 9.dp),
                    contentAlignment = Alignment.Center
                ) { Text(label, color = if (active) Color.Black else TextSecondary, fontSize = 12.sp, fontWeight = if (active) FontWeight.SemiBold else FontWeight.Medium) }
            }
        }
        HorizontalDivider(color = Hairline, thickness = 1.dp)
        Text("Подпись телефона", color = TextSecondary, fontSize = 12.sp)
        MinimalTextInput(config.phoneName, "Телефон", Modifier.fillMaxWidth()) { onUpdate(config.copy(phoneName = it)) }
        MinimalSwitchRow("Показывать Bluetooth-устройства", config.showBluetooth) { onUpdate(config.copy(showBluetooth = it)) }
        if (config.style == "rings") MinimalSwitchRow("Названия под кольцами", config.showDeviceNames) { onUpdate(config.copy(showDeviceNames = it)) }
    }
    MinimalSection {
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
            Text("Найденные устройства (${devices.size})", color = TextPrimary, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
            Text("Обновить", color = TextSecondary, fontSize = 12.sp, modifier = Modifier.clip(RoundedCornerShape(8.dp)).background(SurfaceElevated).clickable(onClick = onRefresh).padding(horizontal = 10.dp, vertical = 5.dp))
        }
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            devices.forEach { dev ->
                val badge = when (dev.kind) {
                    "phone" -> if (dev.isCharging) "Заряжается" else "Смартфон"
                    "headphones" -> "Наушники"
                    "watch" -> "Часы / браслет"
                    else -> "Bluetooth"
                }
                Row(
                    modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(SurfaceElevated).border(1.dp, Hairline, RoundedCornerShape(12.dp)).padding(horizontal = 12.dp, vertical = 10.dp),
                    horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(dev.name, color = TextPrimary, fontSize = 13.sp, fontWeight = FontWeight.Medium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Text(badge, color = TextMuted, fontSize = 11.sp)
                    }
                    Text(
                        if (dev.level >= 0) "${dev.level}%" else "Подкл.",
                        color = when { dev.isCharging -> StatusGreen; dev.level in 0..20 -> DangerTint; dev.level in 21..45 -> StatusAmber; else -> StatusGreen },
                        fontSize = 13.sp, fontWeight = FontWeight.SemiBold
                    )
                }
            }
        }
    }
}

@Composable
private fun BatteryStyleTab(config: BatteryWidgetConfig, onUpdate: (BatteryWidgetConfig) -> Unit, onSyncGlassStyle: () -> Unit) {
    MinimalSection {
        MinimalSwitchRow("Подложка из стекла", config.showGlassBg) { onUpdate(config.copy(showGlassBg = it)) }
        if (config.showGlassBg) {
            HorizontalDivider(color = Hairline, thickness = 1.dp)
            ColorSwatchRow("Цвет стекла", GlassPalette, config.rectColor) { onUpdate(config.copy(rectColor = it)) }
            MinimalSlider("Плотность стекла", "${(config.glassAlpha * 100).roundToInt()}%", config.glassAlpha, 0.06f..0.80f) { onUpdate(config.copy(glassAlpha = it)) }
            MinimalSlider("Скругление углов", "${config.cornerRadiusDp.roundToInt()} dp", config.cornerRadiusDp, 4f..36f) { onUpdate(config.copy(cornerRadiusDp = it)) }
        }
    }
    MinimalSection {
        MinimalSwitchRow("Автоцвет по уровню заряда", config.autoBatteryColor) { onUpdate(config.copy(autoBatteryColor = it)) }
        if (!config.autoBatteryColor) ColorSwatchRow("Цвет индикатора", AccentPalette, config.accentColor) { onUpdate(config.copy(accentColor = it)) }
        HorizontalDivider(color = Hairline, thickness = 1.dp)
        ColorSwatchRow("Цвет процентов и иконок", TextPalette, config.textColor) { onUpdate(config.copy(textColor = it)) }
        HorizontalDivider(color = Hairline, thickness = 1.dp)
        ColorSwatchRow("Цвет подписей", TextPalette, config.subColor) { onUpdate(config.copy(subColor = it)) }
    }
    if (config.showGlassBg) UnifiedGlassStyleCard(onSyncGlassStyle)
}

@Composable
private fun SingleCyrillicFontTab(
    fontId: String,
    weight: String,
    italic: Boolean,
    sampleText: String,
    onSelectFont: (String) -> Unit,
    onSelectWeight: (String) -> Unit,
    onToggleItalic: (Boolean) -> Unit
) {
    val context = LocalContext.current
    val rows = remember { ScheduleWidgetRenderer.FONT_PRESETS.chunked(3) }

    MinimalSection {
        Text("Начертание", color = TextSecondary, fontSize = 12.sp)
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            listOf("thin" to "Тонкий", "regular" to "Обычный", "bold" to "Жирный").forEach { (wId, label) ->
                val active = weight == wId
                Box(
                    modifier = Modifier.weight(1f).clip(RoundedCornerShape(11.dp))
                        .background(if (active) Color.White else SurfaceElevated)
                        .border(1.dp, if (active) Color.White else Hairline, RoundedCornerShape(11.dp))
                        .clickable { onSelectWeight(wId) }.padding(vertical = 8.dp),
                    contentAlignment = Alignment.Center
                ) { Text(label, color = if (active) Color.Black else TextSecondary, fontSize = 12.sp, fontWeight = if (active) FontWeight.SemiBold else FontWeight.Medium) }
            }
        }
        MinimalSwitchRow("Курсив", italic, onToggleItalic)
    }

    Column(verticalArrangement = Arrangement.spacedBy(9.dp)) {
        rows.forEach { rowPresets ->
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(9.dp)) {
                rowPresets.forEach { preset ->
                    val selected = fontId == preset.id
                    val resolved = remember(preset.id, weight) { ScheduleWidgetRenderer.resolveFont(context, preset.id, weight) }
                    val fontFamily = remember(resolved.typeface) { FontFamily(resolved.typeface) }
                    Column(
                        modifier = Modifier.weight(1f).height(78.dp).clip(RoundedCornerShape(18.dp))
                            .background(if (selected) Color.White else SurfaceCard)
                            .border(1.dp, if (selected) Color.White else Hairline, RoundedCornerShape(18.dp))
                            .clickable { onSelectFont(preset.id) }.padding(horizontal = 6.dp, vertical = 10.dp),
                        horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.SpaceBetween
                    ) {
                        Box(modifier = Modifier.weight(1f), contentAlignment = Alignment.Center) {
                            Text(
                                sampleText, fontFamily = fontFamily,
                                fontStyle = if (italic) FontStyle.Italic else FontStyle.Normal,
                                fontWeight = if (resolved.needsFakeBold) FontWeight.Bold else FontWeight.Normal,
                                color = if (selected) Color.Black else TextPrimary,
                                fontSize = if (preset.id in listOf("unbounded", "jetbrains", "ibmplex", "firacode", "russo")) 14.sp else 17.sp,
                                maxLines = 1, softWrap = false, overflow = TextOverflow.Clip
                            )
                        }
                        Text(preset.title, color = if (selected) Color.Black.copy(alpha = 0.65f) else TextMuted, fontSize = 10.sp, fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                }
                repeat(3 - rowPresets.size) { Spacer(Modifier.weight(1f)) }
            }
        }
    }
}

@Composable
private fun ChecklistTasksTab(config: ChecklistWidgetConfig, onUpdate: (ChecklistWidgetConfig) -> Unit, onPersist: (ChecklistWidgetConfig) -> Unit) {
    val context = LocalContext.current
    var draftTask by rememberSaveable { mutableStateOf("") }

    MinimalSection {
        Text("Заголовок списка", color = TextSecondary, fontSize = 12.sp)
        MinimalTextInput(config.title, "Задачи", Modifier.fillMaxWidth()) { onUpdate(config.copy(title = it)) }
        HorizontalDivider(color = Hairline, thickness = 1.dp)
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
            MinimalTextInput(draftTask, "Новая задача…", Modifier.weight(1f)) { draftTask = it }
            Box(
                modifier = Modifier.size(42.dp).clip(RoundedCornerShape(12.dp)).background(Color.White)
                    .clickable {
                        val clean = draftTask.trim()
                        if (clean.isEmpty()) { Toast.makeText(context, "Введите текст задачи", Toast.LENGTH_SHORT).show(); return@clickable }
                        val nextId = maxOf(System.currentTimeMillis(), (config.items.maxOfOrNull { it.id } ?: 0L) + 1L)
                        onPersist(config.copy(items = config.items + ChecklistItem(id = nextId, text = clean, done = false)))
                        draftTask = ""
                    },
                contentAlignment = Alignment.Center
            ) { Text("+", color = Color.Black, fontSize = 20.sp, fontWeight = FontWeight.SemiBold) }
        }
        val doneCount = config.items.count { it.done }
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
            Text("Пункты (${config.items.size} / ${ChecklistWidgetRenderer.MAX_VISIBLE_ITEMS})", color = TextSecondary, fontSize = 12.sp)
            if (doneCount > 0) Text("Выполнено: $doneCount", color = StatusGreen, fontSize = 11.sp, fontWeight = FontWeight.Medium)
        }
        if (config.items.isEmpty()) {
            Text("Добавьте первую задачу сверху — на рабочем столе её можно будет отмечать галочкой в одно касание.", color = TextMuted, fontSize = 12.sp, lineHeight = 17.sp)
        } else {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                config.items.forEach { item ->
                    Row(
                        modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(13.dp)).background(SurfaceElevated).border(1.dp, Hairline, RoundedCornerShape(13.dp))
                            .clickable { onPersist(config.copy(items = config.items.map { if (it.id == item.id) it.copy(done = !it.done) else it })) }
                            .padding(horizontal = 11.dp, vertical = 9.dp),
                        horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically
                    ) {
                        Box(
                            modifier = Modifier.size(22.dp).clip(CircleShape)
                                .background(if (item.done) Color(config.accentColor) else Color.Transparent)
                                .border(1.6.dp, if (item.done) Color(config.accentColor) else TextSecondary, CircleShape),
                            contentAlignment = Alignment.Center
                        ) { if (item.done) Text("✓", color = Color.Black, fontSize = 12.sp, fontWeight = FontWeight.Bold) }
                        Text(item.text, color = if (item.done) TextMuted else TextPrimary, fontSize = 13.sp, textDecoration = if (item.done) TextDecoration.LineThrough else TextDecoration.None, maxLines = 2, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
                        Box(
                            modifier = Modifier.size(30.dp).clip(RoundedCornerShape(9.dp)).background(SurfaceCard).border(1.dp, Hairline, RoundedCornerShape(9.dp))
                                .clickable { onPersist(config.copy(items = config.items.filterNot { it.id == item.id })) },
                            contentAlignment = Alignment.Center
                        ) { Text("×", color = TextSecondary, fontSize = 15.sp, fontWeight = FontWeight.Medium) }
                    }
                }
            }
        }
        if (doneCount > 0) {
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Box(modifier = Modifier.weight(1f).clip(RoundedCornerShape(11.dp)).background(SurfaceElevated).border(1.dp, Hairline, RoundedCornerShape(11.dp)).clickable { onPersist(config.copy(items = config.items.map { it.copy(done = false) })) }.padding(vertical = 8.dp), contentAlignment = Alignment.Center) {
                    Text("Снять галочки", color = TextSecondary, fontSize = 11.sp, fontWeight = FontWeight.Medium)
                }
                Box(modifier = Modifier.weight(1f).clip(RoundedCornerShape(11.dp)).background(DangerTint.copy(alpha = 0.1f)).border(1.dp, DangerTint.copy(alpha = 0.25f), RoundedCornerShape(11.dp)).clickable { onPersist(config.copy(items = config.items.filterNot { it.done })) }.padding(vertical = 8.dp), contentAlignment = Alignment.Center) {
                    Text("Удалить готовые", color = DangerTint, fontSize = 11.sp, fontWeight = FontWeight.Medium)
                }
            }
        }
        HorizontalDivider(color = Hairline, thickness = 1.dp)
        MinimalSwitchRow("Убирать выполненные вниз", config.sortDoneToBottom) { onPersist(config.copy(sortDoneToBottom = it)) }
    }
}

@Composable
private fun ChecklistStyleTab(config: ChecklistWidgetConfig, onUpdate: (ChecklistWidgetConfig) -> Unit, onSyncGlassStyle: () -> Unit) {
    MinimalSection {
        ColorSwatchRow("Цвет окна (стекла)", GlassPalette, config.rectColor) { onUpdate(config.copy(rectColor = it)) }
        MinimalSlider("Плотность стекла", "${(config.glassAlpha * 100).roundToInt()}%", config.glassAlpha, 0.06f..0.80f) { onUpdate(config.copy(glassAlpha = it)) }
        MinimalSlider("Скругление углов", "${config.cornerRadiusDp.roundToInt()} dp", config.cornerRadiusDp, 4f..36f) { onUpdate(config.copy(cornerRadiusDp = it)) }
        HorizontalDivider(color = Hairline, thickness = 1.dp)
        MinimalSwitchRow("Тонкие разделители строк", config.showDividers) { onUpdate(config.copy(showDividers = it)) }
    }
    MinimalSection {
        ColorSwatchRow("Цвет текста задач", TextPalette, config.textColor) { onUpdate(config.copy(textColor = it)) }
        HorizontalDivider(color = Hairline, thickness = 1.dp)
        ColorSwatchRow("Цвет галочек", AccentPalette, config.accentColor) { onUpdate(config.copy(accentColor = it)) }
    }
    UnifiedGlassStyleCard(onSyncGlassStyle)
}

@Composable
private fun CountdownEventTab(config: CountdownWidgetConfig, onUpdate: (CountdownWidgetConfig) -> Unit) {
    val context = LocalContext.current
    val info = remember(config.targetDateMs, config.mode) { CountdownWidgetRenderer.computeDisplayInfo(config) }
    MinimalSection {
        Text("Название события", color = TextSecondary, fontSize = 12.sp)
        MinimalTextInput(config.title, "Например: Отпуск, Экзамен, Вместе", Modifier.fillMaxWidth()) { onUpdate(config.copy(title = it)) }
        Text("Режим счёта", color = TextSecondary, fontSize = 12.sp)
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            listOf("until" to "До события", "since" to "С события").forEach { (modeId, label) ->
                val active = config.mode == modeId
                Box(modifier = Modifier.weight(1f).clip(RoundedCornerShape(12.dp)).background(if (active) Color.White else SurfaceElevated).border(1.dp, if (active) Color.White else Hairline, RoundedCornerShape(12.dp)).clickable { onUpdate(config.copy(mode = modeId)) }.padding(vertical = 9.dp), contentAlignment = Alignment.Center) {
                    Text(label, color = if (active) Color.Black else TextSecondary, fontSize = 12.sp, fontWeight = if (active) FontWeight.SemiBold else FontWeight.Medium)
                }
            }
        }
        HorizontalDivider(color = Hairline, thickness = 1.dp)
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
            Column {
                Text("Целевая дата", color = TextSecondary, fontSize = 12.sp)
                Text("${CountdownWidgetRenderer.formatDateShort(config.targetDateMs)} · ${info.numberText} (${info.subtitleText})", color = TextPrimary, fontSize = 13.sp, fontWeight = FontWeight.Medium)
            }
            Box(
                modifier = Modifier.clip(RoundedCornerShape(11.dp)).background(Color.White).clickable {
                    val cal = Calendar.getInstance().apply { timeInMillis = config.targetDateMs }
                    DatePickerDialog(context, { _, y, m, d ->
                        val picked = Calendar.getInstance().apply { set(y, m, d, 12, 0, 0); set(Calendar.MILLISECOND, 0) }.timeInMillis
                        onUpdate(config.copy(targetDateMs = picked))
                    }, cal.get(Calendar.YEAR), cal.get(Calendar.MONTH), cal.get(Calendar.DAY_OF_MONTH)).show()
                }.padding(horizontal = 12.dp, vertical = 8.dp)
            ) { Text("Выбрать", color = Color.Black, fontSize = 12.sp, fontWeight = FontWeight.SemiBold) }
        }
        MinimalSwitchRow("Показывать дату в подписи", config.showTargetDate) { onUpdate(config.copy(showTargetDate = it)) }
    }
}

@Composable
private fun CountdownFontTab(config: CountdownWidgetConfig, onUpdate: (CountdownWidgetConfig) -> Unit) {
    val context = LocalContext.current
    var editingLabel by remember { mutableStateOf(false) }
    var selectedCategory by remember { mutableStateOf("Все") }

    MinimalSection {
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            listOf(false to "Цифра (48)", true to "Подпись (24)").forEach { (isLbl, title) ->
                val active = editingLabel == isLbl
                Box(modifier = Modifier.weight(1f).clip(RoundedCornerShape(12.dp)).background(if (active) Color.White else SurfaceElevated).border(1.dp, if (active) Color.White else Hairline, RoundedCornerShape(12.dp)).clickable { editingLabel = isLbl }.padding(vertical = 8.dp), contentAlignment = Alignment.Center) {
                    Text(title, color = if (active) Color.Black else TextSecondary, fontSize = 12.sp, fontWeight = if (active) FontWeight.SemiBold else FontWeight.Medium)
                }
            }
        }
    }

    if (!editingLabel) {
        val filtered = remember(selectedCategory) { if (selectedCategory == "Все") WidgetRenderer.FONT_PRESETS else WidgetRenderer.FONT_PRESETS.filter { it.category == selectedCategory } }
        val rows = remember(filtered) { filtered.chunked(3) }
        Row(modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            WidgetRenderer.FONT_CATEGORIES.forEach { category ->
                val active = selectedCategory == category
                Box(modifier = Modifier.clip(CircleShape).background(if (active) Color.White else SurfaceCard).border(1.dp, if (active) Color.White else Hairline, CircleShape).clickable { selectedCategory = category }.padding(horizontal = 12.dp, vertical = 6.dp)) {
                    Text(category, color = if (active) Color.Black else TextSecondary, fontSize = 11.sp, fontWeight = if (active) FontWeight.SemiBold else FontWeight.Medium)
                }
            }
        }
        Column(verticalArrangement = Arrangement.spacedBy(9.dp)) {
            rows.forEach { rowPresets ->
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(9.dp)) {
                    rowPresets.forEach { preset ->
                        val selected = config.numberFontId == preset.id
                        val fontFamily = remember(preset.id) { FontFamily(WidgetRenderer.loadTypeface(context, preset.id)) }
                        Column(
                            modifier = Modifier.weight(1f).height(78.dp).clip(RoundedCornerShape(18.dp)).background(if (selected) Color.White else SurfaceCard).border(1.dp, if (selected) Color.White else Hairline, RoundedCornerShape(18.dp))
                                .clickable { onUpdate(config.copy(numberFontId = preset.id)) }.padding(horizontal = 6.dp, vertical = 10.dp),
                            horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.SpaceBetween
                        ) {
                            Box(modifier = Modifier.weight(1f), contentAlignment = Alignment.Center) { Text("24", fontFamily = fontFamily, color = if (selected) Color.Black else TextPrimary, fontSize = if (preset.compactPreview) 18.sp else 25.sp, maxLines = 1) }
                            Text(preset.title, color = if (selected) Color.Black.copy(alpha = 0.65f) else TextMuted, fontSize = 10.sp, fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                    }
                    repeat(3 - rowPresets.size) { Spacer(Modifier.weight(1f)) }
                }
            }
        }
    } else {
        SingleCyrillicFontTab(config.labelFontId, config.labelWeight, config.labelItalic, "Дней", { onUpdate(config.copy(labelFontId = it)) }, { onUpdate(config.copy(labelWeight = it)) }, { onUpdate(config.copy(labelItalic = it)) })
    }
}

@Composable
private fun CountdownStyleTab(config: CountdownWidgetConfig, onUpdate: (CountdownWidgetConfig) -> Unit, onSyncGlassStyle: () -> Unit) {
    MinimalSection {
        MinimalSwitchRow("Подложка из стекла", config.showGlassBg) { onUpdate(config.copy(showGlassBg = it)) }
        if (config.showGlassBg) {
            HorizontalDivider(color = Hairline, thickness = 1.dp)
            ColorSwatchRow("Цвет стекла", GlassPalette, config.rectColor) { onUpdate(config.copy(rectColor = it)) }
            MinimalSlider("Плотность стекла", "${(config.glassAlpha * 100).roundToInt()}%", config.glassAlpha, 0.06f..0.80f) { onUpdate(config.copy(glassAlpha = it)) }
            MinimalSlider("Скругление углов", "${config.cornerRadiusDp.roundToInt()} dp", config.cornerRadiusDp, 4f..36f) { onUpdate(config.copy(cornerRadiusDp = it)) }
        }
    }
    MinimalSection {
        MinimalSwitchRow("Стекло и неон для цифры", config.numberGlassEffect) { onUpdate(config.copy(numberGlassEffect = it)) }
        if (config.numberGlassEffect) {
            MinimalSlider("Обводка цифры", "${config.numberStrokeWidth.roundToInt()} px", config.numberStrokeWidth, 0f..10f) { onUpdate(config.copy(numberStrokeWidth = it)) }
            MinimalSlider("Свечение (неон)", "${(config.numberGlowIntensity * 100).roundToInt()}%", config.numberGlowIntensity, 0f..0.9f) { onUpdate(config.copy(numberGlowIntensity = it)) }
        }
        HorizontalDivider(color = Hairline, thickness = 1.dp)
        MinimalSwitchRow("Градиент цифры", config.useGradient) { onUpdate(config.copy(useGradient = it)) }
        ColorSwatchRow(if (config.useGradient) "Верхний цвет цифры" else "Цвет цифры", TextPalette, config.numberColorStart) { onUpdate(config.copy(numberColorStart = it)) }
        if (config.useGradient) ColorSwatchRow("Нижний цвет цифры", TextPalette, config.numberColorEnd) { onUpdate(config.copy(numberColorEnd = it)) }
    }
    MinimalSection {
        ColorSwatchRow("Цвет названия", TextPalette, config.textColor) { onUpdate(config.copy(textColor = it)) }
        HorizontalDivider(color = Hairline, thickness = 1.dp)
        ColorSwatchRow("Цвет подписи и даты", TextPalette, config.subColor) { onUpdate(config.copy(subColor = it)) }
    }
    if (config.showGlassBg) UnifiedGlassStyleCard(onSyncGlassStyle)
}

@Composable
private fun ReminderListTab(config: ReminderWidgetConfig, nowMs: Long, onPersist: (ReminderWidgetConfig) -> Unit) {
    val context = LocalContext.current
    var draftTitle by rememberSaveable { mutableStateOf("") }
    var draftNotifyText by rememberSaveable { mutableStateOf("") }
    var draftRepeatMode by rememberSaveable { mutableStateOf("none") }
    var draftIntervalHours by rememberSaveable { mutableIntStateOf(2) }
    var draftQuietNight by rememberSaveable { mutableStateOf(true) }

    val defaultCal = remember { Calendar.getInstance().apply { add(Calendar.HOUR_OF_DAY, 1); set(Calendar.SECOND, 0); set(Calendar.MILLISECOND, 0) } }
    var selYear by rememberSaveable { mutableIntStateOf(defaultCal.get(Calendar.YEAR)) }
    var selMonth by rememberSaveable { mutableIntStateOf(defaultCal.get(Calendar.MONTH)) }
    var selDay by rememberSaveable { mutableIntStateOf(defaultCal.get(Calendar.DAY_OF_MONTH)) }
    var selHour by rememberSaveable { mutableIntStateOf(defaultCal.get(Calendar.HOUR_OF_DAY)) }
    var selMinute by rememberSaveable { mutableIntStateOf(defaultCal.get(Calendar.MINUTE)) }

    val selectedTriggerMs = remember(selYear, selMonth, selDay, selHour, selMinute) {
        Calendar.getInstance().apply { set(selYear, selMonth, selDay, selHour, selMinute, 0); set(Calendar.MILLISECOND, 0) }.timeInMillis
    }
    val dateDisplay = remember(selectedTriggerMs, nowMs) {
        val label = ReminderWidgetRenderer.formatEventDateLabel(selectedTriggerMs, nowMs)
        val numeric = SimpleDateFormat("dd.MM", Locale.getDefault()).format(Date(selectedTriggerMs))
        if (label == numeric) numeric else "$label · $numeric"
    }
    val timeDisplay = remember(selHour, selMinute) { String.format(Locale.US, "%02d:%02d", selHour, selMinute) }

    MinimalSection {
        Text("Новое напоминание", color = TextPrimary, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
        MinimalTextInput(draftTitle, "Событие", Modifier.fillMaxWidth()) { draftTitle = it }
        MinimalTextInput(draftNotifyText, "Текст пуш-уведомления (напр. Пей воду)", Modifier.fillMaxWidth()) { draftNotifyText = it }
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Box(
                modifier = Modifier.weight(1.25f).height(42.dp).clip(RoundedCornerShape(12.dp)).background(SurfaceElevated).border(1.dp, Hairline, RoundedCornerShape(12.dp))
                    .clickable { DatePickerDialog(context, { _, y, m, d -> selYear = y; selMonth = m; selDay = d }, selYear, selMonth, selDay).show() }.padding(horizontal = 12.dp),
                contentAlignment = Alignment.CenterStart
            ) { Text("Дата: $dateDisplay", color = TextPrimary, fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis) }
            Box(
                modifier = Modifier.weight(0.85f).height(42.dp).clip(RoundedCornerShape(12.dp)).background(SurfaceElevated).border(1.dp, Hairline, RoundedCornerShape(12.dp))
                    .clickable { TimePickerDialog(context, { _, h, min -> selHour = h; selMinute = min }, selHour, selMinute, true).show() }.padding(horizontal = 12.dp),
                contentAlignment = Alignment.Center
            ) { Text("Время: $timeDisplay", color = TextPrimary, fontSize = 12.sp, fontWeight = FontWeight.Medium, maxLines = 1) }
        }
        Text("Повтор", color = TextSecondary, fontSize = 12.sp)
        Row(modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            ReminderWidgetRenderer.REPEAT_MODES.forEach { (modeId, label) ->
                val active = draftRepeatMode == modeId
                Box(modifier = Modifier.clip(CircleShape).background(if (active) Color.White else SurfaceElevated).border(1.dp, if (active) Color.White else Hairline, CircleShape).clickable { draftRepeatMode = modeId }.padding(horizontal = 12.dp, vertical = 6.dp)) {
                    Text(label, color = if (active) Color.Black else TextSecondary, fontSize = 11.sp, fontWeight = if (active) FontWeight.SemiBold else FontWeight.Medium, maxLines = 1)
                }
            }
        }
        if (draftRepeatMode == "interval") {
            Row(modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                Text("Интервал:", color = TextSecondary, fontSize = 12.sp)
                listOf(1, 2, 3, 4, 6, 8, 12).forEach { hrs ->
                    val active = draftIntervalHours == hrs
                    Box(modifier = Modifier.clip(CircleShape).background(if (active) Color.White else SurfaceElevated).border(1.dp, if (active) Color.White else Hairline, CircleShape).clickable { draftIntervalHours = hrs }.padding(horizontal = 10.dp, vertical = 5.dp)) {
                        Text("$hrs ч", color = if (active) Color.Black else TextSecondary, fontSize = 11.sp, fontWeight = if (active) FontWeight.SemiBold else FontWeight.Medium)
                    }
                }
            }
            MinimalSwitchRow("Тихая ночь (23:00–08:00)", draftQuietNight) { draftQuietNight = it }
        }
        Box(
            modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(Color.White).clickable {
                val cleanTitle = draftTitle.trim()
                if (cleanTitle.isEmpty()) { Toast.makeText(context, "Введите название события", Toast.LENGTH_SHORT).show(); return@clickable }
                val nowCheck = System.currentTimeMillis()
                val candidateItem = ReminderItem(nowCheck, cleanTitle, draftNotifyText.trim(), selectedTriggerMs, false, draftRepeatMode, draftIntervalHours, draftQuietNight)
                val finalTriggerMs = if (selectedTriggerMs <= nowCheck) {
                    if (draftRepeatMode != "none") ReminderWidgetRenderer.computeNextOccurrence(candidateItem, nowCheck) ?: run { Toast.makeText(context, "Выберите будущее время", Toast.LENGTH_SHORT).show(); return@clickable }
                    else { Toast.makeText(context, "Выберите будущее время", Toast.LENGTH_SHORT).show(); return@clickable }
                } else selectedTriggerMs
                onPersist(config.copy(items = (config.items + candidateItem.copy(triggerAtMs = finalTriggerMs)).sortedBy { it.triggerAtMs }))
                draftTitle = ""
                draftNotifyText = ""
                Toast.makeText(context, "Напоминание добавлено", Toast.LENGTH_SHORT).show()
            }.padding(vertical = 11.dp),
            contentAlignment = Alignment.Center
        ) { Text("+  Добавить напоминание", color = Color.Black, fontSize = 13.sp, fontWeight = FontWeight.SemiBold) }
    }

    val upcoming = config.items.filter { !it.notified && it.triggerAtMs > nowMs }
    val past = config.items.filter { it.notified || it.triggerAtMs <= nowMs }

    MinimalSection {
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
            Text("Очередь напоминаний", color = TextPrimary, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
            Text("${upcoming.size}", color = TextMuted, fontSize = 12.sp, fontWeight = FontWeight.Medium)
        }
        if (upcoming.isEmpty()) {
            Text("Активных напоминаний нет — виджет покажет «Напоминаний не найдено».", color = TextMuted, fontSize = 12.sp, lineHeight = 17.sp)
        } else {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                upcoming.forEachIndexed { idx, item ->
                    Row(
                        modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(SurfaceElevated).border(1.dp, if (idx == 0) Color.White.copy(alpha = 0.28f) else Hairline, RoundedCornerShape(14.dp)).padding(horizontal = 12.dp, vertical = 10.dp),
                        horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            Text(item.title, color = TextPrimary, fontSize = 13.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            if (item.notifyText.isNotBlank()) Text("Пуш: ${item.notifyText}", color = TextSecondary, fontSize = 11.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            Text("${ReminderWidgetRenderer.formatEventDateLabel(item.triggerAtMs, nowMs)} · ${ReminderWidgetRenderer.formatEventTime(item.triggerAtMs)} (${ReminderWidgetRenderer.formatTimeRemaining(item.triggerAtMs, nowMs)})", color = if (idx == 0) StatusGreen else TextMuted, fontSize = 11.sp)
                            if (item.repeatMode != "none") Text("↻ ${ReminderWidgetRenderer.formatRepeatLabel(item)}", color = TextSecondary, fontSize = 10.sp)
                        }
                        Spacer(Modifier.width(8.dp))
                        Box(modifier = Modifier.size(32.dp).clip(RoundedCornerShape(10.dp)).background(SurfaceCard).border(1.dp, Hairline, RoundedCornerShape(10.dp)).clickable { onPersist(config.copy(items = config.items.filterNot { it.id == item.id })) }, contentAlignment = Alignment.Center) {
                            Text("×", color = TextSecondary, fontSize = 16.sp, fontWeight = FontWeight.Medium)
                        }
                    }
                }
            }
        }
        if (past.isNotEmpty()) {
            HorizontalDivider(color = Hairline, thickness = 1.dp)
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                Text("Завершённые (${past.size})", color = TextMuted, fontSize = 12.sp)
                Text("Очистить", color = DangerTint, fontSize = 12.sp, fontWeight = FontWeight.Medium, modifier = Modifier.clip(RoundedCornerShape(8.dp)).background(DangerTint.copy(alpha = 0.1f)).clickable { onPersist(config.copy(items = upcoming)) }.padding(horizontal = 10.dp, vertical = 5.dp))
            }
        }
    }
}

@Composable
private fun ReminderFontTab(config: ReminderWidgetConfig, onUpdate: (ReminderWidgetConfig) -> Unit) {
    var editingTime by remember { mutableStateOf(false) }
    MinimalSection {
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            listOf(false to "Текст события", true to "Время и таймер").forEach { (isTime, label) ->
                val active = editingTime == isTime
                Box(modifier = Modifier.weight(1f).clip(RoundedCornerShape(12.dp)).background(if (active) Color.White else SurfaceElevated).border(1.dp, if (active) Color.White else Hairline, RoundedCornerShape(12.dp)).clickable { editingTime = isTime }.padding(vertical = 8.dp), contentAlignment = Alignment.Center) {
                    Text(label, color = if (active) Color.Black else TextSecondary, fontSize = 12.sp, fontWeight = if (active) FontWeight.SemiBold else FontWeight.Medium)
                }
            }
        }
    }
    SingleCyrillicFontTab(
        if (editingTime) config.timeFontId else config.textFontId,
        if (editingTime) config.timeWeight else config.textWeight,
        if (editingTime) config.timeItalic else config.textItalic,
        if (editingTime) "18:30" else "Текст",
        { onUpdate(if (editingTime) config.copy(timeFontId = it) else config.copy(textFontId = it)) },
        { onUpdate(if (editingTime) config.copy(timeWeight = it) else config.copy(textWeight = it)) },
        { onUpdate(if (editingTime) config.copy(timeItalic = it) else config.copy(textItalic = it)) }
    )
}

@Composable
private fun ReminderStyleTab(config: ReminderWidgetConfig, onUpdate: (ReminderWidgetConfig) -> Unit, onSyncGlassStyle: () -> Unit) {
    MinimalSection {
        ColorSwatchRow("Цвет окна (стекла)", GlassPalette, config.rectColor) { onUpdate(config.copy(rectColor = it)) }
        MinimalSlider("Плотность стекла", "${(config.glassAlpha * 100).roundToInt()}%", config.glassAlpha, 0.06f..0.80f) { onUpdate(config.copy(glassAlpha = it)) }
        MinimalSlider("Скругление углов", "${config.cornerRadiusDp.roundToInt()} dp", config.cornerRadiusDp, 4f..36f) { onUpdate(config.copy(cornerRadiusDp = it)) }
    }
    MinimalSection {
        ColorSwatchRow("Цвет текста события", TextPalette, config.textColor) { onUpdate(config.copy(textColor = it)) }
        HorizontalDivider(color = Hairline, thickness = 1.dp)
        ColorSwatchRow("Цвет времени", TextPalette, config.timeColor) { onUpdate(config.copy(timeColor = it)) }
        HorizontalDivider(color = Hairline, thickness = 1.dp)
        ColorSwatchRow("Цвет таймера", TextPalette, config.countdownColor) { onUpdate(config.copy(countdownColor = it)) }
    }
    UnifiedGlassStyleCard(onSyncGlassStyle)
}

@Composable
private fun ScheduleEventsTab(config: ScheduleWidgetConfig, selectedDay: Int, onUpdate: (ScheduleWidgetConfig) -> Unit) {
    val dayItems = config.itemsForDay(selectedDay)
    val canAddMore = dayItems.size < ScheduleWidgetRenderer.MAX_ITEMS
    val isWeekend = selectedDay >= 5
    val dayTitle = ScheduleWidgetRenderer.DAYS_FULL[selectedDay.coerceIn(0, 6)]

    MinimalSection {
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
            Text(dayTitle, color = if (isWeekend) WeekendRed else TextPrimary, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
            Text("${dayItems.size} / ${ScheduleWidgetRenderer.MAX_ITEMS}", color = TextMuted, fontSize = 11.sp, fontWeight = FontWeight.Medium)
        }
        key(selectedDay) {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                dayItems.forEachIndexed { index, item ->
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                        MinimalTextInput(item.title, "Событие", Modifier.weight(1.55f)) { newTitle ->
                            val updated = dayItems.toMutableList()
                            updated[index] = item.copy(title = newTitle)
                            onUpdate(config.withDayItems(selectedDay, updated))
                        }
                        MinimalTextInput(item.time, "08:30", Modifier.weight(0.85f)) { newTime ->
                            val updated = dayItems.toMutableList()
                            updated[index] = item.copy(time = newTime)
                            onUpdate(config.withDayItems(selectedDay, updated))
                        }
                        Box(
                            modifier = Modifier.size(34.dp).clip(RoundedCornerShape(10.dp)).background(SurfaceElevated).border(1.dp, Hairline, RoundedCornerShape(10.dp))
                                .clickable {
                                    if (dayItems.size > 1) { val updated = dayItems.toMutableList(); updated.removeAt(index); onUpdate(config.withDayItems(selectedDay, updated)) }
                                    else onUpdate(config.withDayItems(selectedDay, listOf(ScheduleItem("", ""))))
                                },
                            contentAlignment = Alignment.Center
                        ) { Text("×", color = TextSecondary, fontSize = 16.sp, fontWeight = FontWeight.Medium) }
                    }
                }
            }
        }
        Box(
            modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(if (canAddMore) SurfaceElevated else SurfaceElevated.copy(alpha = 0.45f))
                .border(1.dp, if (canAddMore) Color.White.copy(alpha = 0.16f) else Hairline, RoundedCornerShape(14.dp))
                .clickable(enabled = canAddMore) { val updated = dayItems.toMutableList(); updated.add(ScheduleItem("", "")); onUpdate(config.withDayItems(selectedDay, updated)) }.padding(vertical = 11.dp),
            contentAlignment = Alignment.Center
        ) { Text(if (canAddMore) "+  Добавить строку" else "Достигнут предел (15 строк)", color = if (canAddMore) TextPrimary else TextMuted, fontSize = 13.sp, fontWeight = FontWeight.SemiBold) }
    }
}

@Composable
private fun ScheduleFontTab(config: ScheduleWidgetConfig, onUpdate: (ScheduleWidgetConfig) -> Unit) {
    var editingTime by remember { mutableStateOf(false) }
    MinimalSection {
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            listOf(false to "Текст событий", true to "Время").forEach { (isTime, label) ->
                val active = editingTime == isTime
                Box(modifier = Modifier.weight(1f).clip(RoundedCornerShape(12.dp)).background(if (active) Color.White else SurfaceElevated).border(1.dp, if (active) Color.White else Hairline, RoundedCornerShape(12.dp)).clickable { editingTime = isTime }.padding(vertical = 8.dp), contentAlignment = Alignment.Center) {
                    Text(label, color = if (active) Color.Black else TextSecondary, fontSize = 12.sp, fontWeight = if (active) FontWeight.SemiBold else FontWeight.Medium)
                }
            }
        }
    }
    SingleCyrillicFontTab(
        if (editingTime) config.timeFontId else config.textFontId,
        if (editingTime) config.timeWeight else config.textWeight,
        if (editingTime) config.timeItalic else config.textItalic,
        if (editingTime) "08:30" else "Текст",
        { onUpdate(if (editingTime) config.copy(timeFontId = it) else config.copy(textFontId = it)) },
        { onUpdate(if (editingTime) config.copy(timeWeight = it) else config.copy(textWeight = it)) },
        { onUpdate(if (editingTime) config.copy(timeItalic = it) else config.copy(textItalic = it)) }
    )
}

@Composable
private fun ScheduleStyleTab(config: ScheduleWidgetConfig, onUpdate: (ScheduleWidgetConfig) -> Unit, onSyncGlassStyle: () -> Unit) {
    MinimalSection {
        ColorSwatchRow("Цвет прямоугольника (стекла)", GlassPalette, config.rectColor) { onUpdate(config.copy(rectColor = it)) }
        MinimalSlider("Плотность стекла", "${(config.glassAlpha * 100).roundToInt()}%", config.glassAlpha, 0.08f..0.75f) { onUpdate(config.copy(glassAlpha = it)) }
        MinimalSlider("Скругление углов", "${config.cornerRadiusDp.roundToInt()} dp", config.cornerRadiusDp, 4f..36f) { onUpdate(config.copy(cornerRadiusDp = it)) }
        HorizontalDivider(color = Hairline, thickness = 1.dp)
        MinimalSwitchRow("Тонкие разделители строк", config.showDividers) { onUpdate(config.copy(showDividers = it)) }
        HorizontalDivider(color = Hairline, thickness = 1.dp)
        MinimalSwitchRow("Подсветка текущего события", config.highlightActive) { onUpdate(config.copy(highlightActive = it)) }
        if (config.highlightActive) ColorSwatchRow("Цвет акцента", AccentPalette, config.accentColor) { onUpdate(config.copy(accentColor = it)) }
    }
    MinimalSection {
        ColorSwatchRow("Цвет текста событий", TextPalette, config.textColor) { onUpdate(config.copy(textColor = it)) }
        HorizontalDivider(color = Hairline, thickness = 1.dp)
        ColorSwatchRow("Цвет времени", TextPalette, config.timeColor) { onUpdate(config.copy(timeColor = it)) }
    }
    UnifiedGlassStyleCard(onSyncGlassStyle)
}

// ======================= ОБЩИЕ UI-КОМПОНЕНТЫ =======================

@Composable
private fun GlassPreviewBackdrop(modifier: Modifier = Modifier) {
    Canvas(modifier = modifier) {
        drawRect(Brush.linearGradient(listOf(Color(0xFF0E1320), Color(0xFF191528), Color(0xFF0C1720)), Offset.Zero, Offset(size.width, size.height)))
        drawCircle(Brush.radialGradient(listOf(Color(0x5538BDF8), Color.Transparent), Offset(size.width * 0.22f, size.height * 0.28f), size.width * 0.36f), size.width * 0.36f, Offset(size.width * 0.22f, size.height * 0.28f))
        drawCircle(Brush.radialGradient(listOf(Color(0x55A78BFA), Color.Transparent), Offset(size.width * 0.78f, size.height * 0.74f), size.width * 0.40f), size.width * 0.40f, Offset(size.width * 0.78f, size.height * 0.74f))
    }
}

@Composable
private fun MinimalTextInput(value: String, placeholder: String, modifier: Modifier = Modifier, onValueChange: (String) -> Unit) {
    Box(
        modifier = modifier.height(42.dp).clip(RoundedCornerShape(12.dp)).background(SurfaceElevated).border(1.dp, Hairline, RoundedCornerShape(12.dp)).padding(horizontal = 11.dp),
        contentAlignment = Alignment.CenterStart
    ) {
        if (value.isEmpty()) Text(placeholder, color = TextMuted, fontSize = 13.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
        BasicTextField(
            value = value, onValueChange = onValueChange, singleLine = true, cursorBrush = SolidColor(Color.White),
            textStyle = TextStyle(color = TextPrimary, fontSize = 13.sp, fontWeight = FontWeight.Normal),
            modifier = Modifier.fillMaxWidth()
        )
    }
}

@Composable
private fun OverlayPill(text: String, active: Boolean, onClick: () -> Unit) {
    Row(
        modifier = Modifier.clip(CircleShape).background(Color(0xB80A0A0E)).border(1.dp, if (active) Color.White.copy(alpha = 0.45f) else Color.White.copy(alpha = 0.14f), CircleShape)
            .clickable(onClick = onClick).padding(horizontal = 13.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        if (active) Box(modifier = Modifier.size(6.dp).clip(CircleShape).background(Color.White))
        Text(text, color = TextPrimary, fontSize = 12.sp, fontWeight = FontWeight.Medium)
    }
}

@Composable
private fun InfoBadge(text: String) {
    Box(modifier = Modifier.clip(CircleShape).background(SurfaceCard).border(1.dp, Hairline, CircleShape).padding(horizontal = 10.dp, vertical = 5.dp)) {
        Text(text, color = TextSecondary, fontSize = 11.sp, fontWeight = FontWeight.Medium)
    }
}

@Composable
private fun TransparencyGrid(modifier: Modifier = Modifier) {
    Canvas(modifier = modifier) {
        val cellPx = 14.dp.toPx()
        val cols = ceil(size.width / cellPx).toInt()
        val rows = ceil(size.height / cellPx).toInt()
        val darkA = Color(0xFF0E1016)
        val darkB = Color(0xFF171A24)
        for (r in 0..rows) for (c in 0..cols) drawRect(if ((r + c) % 2 == 0) darkA else darkB, Offset(c * cellPx, r * cellPx), Size(cellPx, cellPx))
    }
}

@Composable
private fun ActionPill(text: String, active: Boolean, modifier: Modifier = Modifier, onClick: () -> Unit) {
    Box(
        modifier = modifier.clip(RoundedCornerShape(14.dp)).background(if (active) Color.White else SurfaceCard).border(1.dp, if (active) Color.White else Hairline, RoundedCornerShape(14.dp))
            .clickable(onClick = onClick).padding(horizontal = 6.dp, vertical = 10.dp),
        contentAlignment = Alignment.Center
    ) { Text(text, color = if (active) Color.Black else TextPrimary, fontSize = 11.sp, fontWeight = if (active) FontWeight.SemiBold else FontWeight.Medium, maxLines = 1, softWrap = false, overflow = TextOverflow.Ellipsis) }
}

@Composable
private fun FontTab(config: WidgetConfig, onUpdate: (WidgetConfig) -> Unit) {
    val context = LocalContext.current
    var selectedCategory by remember { mutableStateOf("Все") }
    val sampleText = if (config.hideColon) "2145" else "21:45"
    val filteredPresets = remember(selectedCategory) { if (selectedCategory == "Все") WidgetRenderer.FONT_PRESETS else WidgetRenderer.FONT_PRESETS.filter { it.category == selectedCategory } }
    val rows = remember(filteredPresets) { filteredPresets.chunked(3) }

    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Row(modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
            WidgetRenderer.FONT_CATEGORIES.forEach { category ->
                val active = selectedCategory == category
                val label = if (category == "Все") "Все · ${WidgetRenderer.FONT_PRESETS.size}" else category
                Box(modifier = Modifier.clip(CircleShape).background(if (active) Color.White else SurfaceCard).border(1.dp, if (active) Color.White else Hairline, CircleShape).clickable { selectedCategory = category }.padding(horizontal = 12.dp, vertical = 6.dp)) {
                    Text(label, color = if (active) Color.Black else TextSecondary, fontSize = 11.sp, fontWeight = if (active) FontWeight.SemiBold else FontWeight.Medium, maxLines = 1)
                }
            }
        }
        Column(verticalArrangement = Arrangement.spacedBy(9.dp)) {
            rows.forEach { rowPresets ->
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(9.dp)) {
                    rowPresets.forEach { preset ->
                        val selected = config.presetNumber == preset.id
                        val fontFamily = remember(preset.id) { FontFamily(WidgetRenderer.loadTypeface(context, preset.id)) }
                        Column(
                            modifier = Modifier.weight(1f).height(78.dp).clip(RoundedCornerShape(18.dp)).background(if (selected) Color.White else SurfaceCard).border(1.dp, if (selected) Color.White else Hairline, RoundedCornerShape(18.dp))
                                .clickable { onUpdate(config.copy(presetNumber = preset.id)) }.padding(horizontal = 6.dp, vertical = 10.dp),
                            horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.SpaceBetween
                        ) {
                            Box(modifier = Modifier.weight(1f), contentAlignment = Alignment.Center) {
                                Text(sampleText, fontFamily = fontFamily, color = if (selected) Color.Black else TextPrimary, fontSize = if (preset.compactPreview) 15.sp else 23.sp, maxLines = 1, softWrap = false, overflow = TextOverflow.Clip)
                            }
                            Text(preset.title, color = if (selected) Color.Black.copy(alpha = 0.65f) else TextMuted, fontSize = 10.sp, fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                    }
                    repeat(3 - rowPresets.size) { Spacer(Modifier.weight(1f)) }
                }
            }
        }
    }
}

@Composable
private fun StatusRow(label: String, ok: Boolean) {
    Row(modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(SurfaceElevated).padding(horizontal = 12.dp, vertical = 10.dp), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
        Text(label, color = TextPrimary, fontSize = 13.sp)
        Text(if (ok) "Активно" else "Требуется", color = if (ok) StatusGreen else StatusAmber, fontSize = 12.sp, fontWeight = FontWeight.Medium)
    }
}

@Composable
private fun MinimalSection(content: @Composable ColumnScope.() -> Unit) {
    Column(modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(22.dp)).background(SurfaceCard).border(1.dp, Hairline, RoundedCornerShape(22.dp)).padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp), content = content)
}

@Composable
private fun MinimalSwitchRow(title: String, checked: Boolean, onCheckedChange: (Boolean) -> Unit) {
    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
        Text(title, color = TextPrimary, fontSize = 14.sp, fontWeight = FontWeight.Normal)
        Switch(checked = checked, onCheckedChange = onCheckedChange, colors = SwitchDefaults.colors(checkedThumbColor = Color.Black, checkedTrackColor = Color.White, uncheckedThumbColor = TextSecondary, uncheckedTrackColor = SurfaceElevated, uncheckedBorderColor = Hairline))
    }
}

@Composable
private fun MinimalSlider(label: String, valueText: String, value: Float, range: ClosedFloatingPointRange<Float>, onValueChange: (Float) -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
            Text(label, color = TextSecondary, fontSize = 13.sp)
            Text(valueText, color = TextPrimary, fontSize = 13.sp, fontWeight = FontWeight.Medium)
        }
        Slider(value = value, onValueChange = onValueChange, valueRange = range, colors = SliderDefaults.colors(thumbColor = Color.White, activeTrackColor = Color.White, inactiveTrackColor = Color.White.copy(alpha = 0.14f)))
    }
}

@Composable
private fun StyleTab(config: WidgetConfig, hasClockPhoto: Boolean, onUpdate: (WidgetConfig) -> Unit, onClearPhoto: () -> Unit) {
    MinimalSection {
        MinimalSwitchRow("Без двоеточия (2145)", config.hideColon) { onUpdate(config.copy(hideColon = it)) }
        HorizontalDivider(color = Hairline, thickness = 1.dp)
        MinimalSwitchRow("Эффект стекла и контура", config.glassEffect) { onUpdate(config.copy(glassEffect = it)) }
    }
    if (config.glassEffect) {
        MinimalSection {
            MinimalSlider("Заливка стекла", "${(config.fillAlpha * 100).roundToInt()}%", config.fillAlpha, 0f..0.7f) { onUpdate(config.copy(fillAlpha = it)) }
            MinimalSlider("Обводка по периметру", "${config.strokeWidth.roundToInt()} px", config.strokeWidth, 0f..14f) { onUpdate(config.copy(strokeWidth = it)) }
            MinimalSlider("Внешний неон", "${(config.glowIntensity * 100).roundToInt()}%", config.glowIntensity, 0f..0.9f) { onUpdate(config.copy(glowIntensity = it)) }
        }
    }
    MinimalSection {
        MinimalSwitchRow("Дата и день недели", config.showDate) { onUpdate(config.copy(showDate = it)) }
        if (config.showDate) {
            HorizontalDivider(color = Hairline, thickness = 1.dp)
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                listOf("top" to "Сверху", "bottom" to "Снизу").forEach { (pos, label) ->
                    val active = config.datePosition == pos
                    Box(modifier = Modifier.weight(1f).clip(RoundedCornerShape(11.dp)).background(if (active) Color.White else SurfaceElevated).border(1.dp, if (active) Color.White else Hairline, RoundedCornerShape(11.dp)).clickable { onUpdate(config.copy(datePosition = pos)) }.padding(vertical = 8.dp), contentAlignment = Alignment.Center) {
                        Text(label, color = if (active) Color.Black else TextSecondary, fontSize = 12.sp, fontWeight = if (active) FontWeight.SemiBold else FontWeight.Medium)
                    }
                }
            }
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                listOf("short" to "Кратко", "full" to "Полная", "numeric" to "Цифрами").forEach { (fmt, label) ->
                    val active = config.dateFormat == fmt
                    Box(modifier = Modifier.weight(1f).clip(RoundedCornerShape(11.dp)).background(if (active) Color.White else SurfaceElevated).border(1.dp, if (active) Color.White else Hairline, RoundedCornerShape(11.dp)).clickable { onUpdate(config.copy(dateFormat = fmt)) }.padding(vertical = 8.dp), contentAlignment = Alignment.Center) {
                        Text(label, color = if (active) Color.Black else TextSecondary, fontSize = 11.sp, fontWeight = if (active) FontWeight.SemiBold else FontWeight.Medium)
                    }
                }
            }
            MinimalSlider("Размер даты", "${(config.dateScale * 100).roundToInt()}%", config.dateScale, 0.65f..1.5f) { onUpdate(config.copy(dateScale = it)) }
        }
    }
    if (hasClockPhoto) {
        MinimalSection {
            Box(modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(DangerTint.copy(alpha = 0.1f)).border(1.dp, DangerTint.copy(alpha = 0.25f), RoundedCornerShape(12.dp)).clickable(onClick = onClearPhoto).padding(vertical = 10.dp), contentAlignment = Alignment.Center) {
                Text("Убрать фон (прозрачные часы)", color = DangerTint, fontSize = 13.sp, fontWeight = FontWeight.Medium)
            }
        }
    }
}

@Composable
private fun ShapeTab(config: WidgetConfig, onUpdate: (WidgetConfig) -> Unit) {
    MinimalSection {
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
            Text("Пропорции и интервал", color = TextPrimary, fontSize = 14.sp, fontWeight = FontWeight.Medium)
            Text(
                "Сбросить", color = TextSecondary, fontSize = 12.sp,
                modifier = Modifier.clip(RoundedCornerShape(8.dp)).background(SurfaceElevated).clickable {
                    val defaultX = if (config.presetNumber == "glass") 0.85f else 1.0f
                    val defaultY = if (config.presetNumber == "glass") 1.35f else 1.0f
                    onUpdate(config.copy(scaleX = defaultX, scaleY = defaultY, letterSpacing = 0f))
                }.padding(horizontal = 10.dp, vertical = 5.dp)
            )
        }
        MinimalSlider("Ширина", "${"%.2f".format(config.scaleX)}×", config.scaleX, 0.45f..2.2f) { onUpdate(config.copy(scaleX = it)) }
        MinimalSlider("Высота", "${"%.2f".format(config.scaleY)}×", config.scaleY, 0.5f..2.5f) { onUpdate(config.copy(scaleY = it)) }
        MinimalSlider("Интервал между цифрами", "${(config.letterSpacing * 100).roundToInt()}%", config.letterSpacing, -0.08f..0.22f) { onUpdate(config.copy(letterSpacing = it)) }
    }
}

@Composable
private fun ColorTab(config: WidgetConfig, onUpdate: (WidgetConfig) -> Unit) {
    MinimalSection {
        MinimalSwitchRow("Градиент для часов", config.useGradient) { onUpdate(config.copy(useGradient = it)) }
        HorizontalDivider(color = Hairline, thickness = 1.dp)
        ColorSwatchRow(if (config.useGradient) "Верхний цвет" else "Основной цвет", TextPalette, config.colorStart) { onUpdate(config.copy(colorStart = it)) }
        if (config.useGradient) ColorSwatchRow("Нижний цвет", TextPalette, config.colorEnd) { onUpdate(config.copy(colorEnd = it)) }
    }
}

@Composable
private fun ColorSwatchRow(label: String, palette: List<Int>, selectedColor: Int, onSelect: (Int) -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Text(label, color = TextSecondary, fontSize = 13.sp)
        Row(modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            palette.forEach { colorInt ->
                val isSelected = selectedColor == colorInt
                Box(
                    modifier = Modifier.size(34.dp).clip(CircleShape)
                        .then(if (isSelected) Modifier.border(2.dp, Color.White, CircleShape) else Modifier.border(1.dp, Hairline, CircleShape))
                        .padding(3.dp).clip(CircleShape).background(Color(colorInt)).clickable { onSelect(colorInt) }
                )
            }
        }
    }
}
