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
    "basic_steps_water_widget"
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
}

private fun exportBackupJson(context: Context): String {
    val root = JSONObject()
    root.put("app", "BasicWidget")
    root.put("version", 7)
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
    val sched = ScheduleWidgetRenderer.loadConfig(context).copy(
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
    ScheduleWidgetRenderer.saveConfig(context, sched)

    val rem = ReminderWidgetRenderer.loadConfig(context).copy(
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
    ReminderWidgetRenderer.saveConfig(context, rem)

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

    val cal = CalendarWidgetRenderer.loadConfig(context).copy(
        rectColor = rectColor,
        glassAlpha = glassAlpha,
        cornerRadiusDp = cornerRadiusDp,
        textColor = textColor,
        fontId = textFontId,
        fontWeight = textWeight,
        fontItalic = textItalic
    )
    CalendarWidgetRenderer.saveConfig(context, cal)

    val bat = BatteryWidgetRenderer.loadConfig(context).copy(
        rectColor = rectColor,
        glassAlpha = glassAlpha,
        cornerRadiusDp = cornerRadiusDp,
        textColor = textColor,
        subColor = timeColor,
        fontId = textFontId,
        fontWeight = textWeight,
        fontItalic = textItalic
    )
    BatteryWidgetRenderer.saveConfig(context, bat)

    val mus = MusicWidgetRenderer.loadConfig(context).copy(
        rectColor = rectColor,
        glassAlpha = glassAlpha,
        cornerRadiusDp = cornerRadiusDp,
        textColor = textColor,
        subColor = timeColor,
        fontId = textFontId,
        fontWeight = textWeight,
        fontItalic = textItalic
    )
    MusicWidgetRenderer.saveConfig(context, mus)

    val wea = WeatherWidgetRenderer.loadConfig(context).copy(
        rectColor = rectColor,
        glassAlpha = glassAlpha,
        cornerRadiusDp = cornerRadiusDp,
        textColor = textColor,
        subColor = timeColor,
        fontId = textFontId,
        fontWeight = textWeight,
        fontItalic = textItalic
    )
    WeatherWidgetRenderer.saveConfig(context, wea)

    val hab = HabitsWidgetRenderer.loadConfig(context).copy(
        rectColor = rectColor,
        glassAlpha = glassAlpha,
        cornerRadiusDp = cornerRadiusDp,
        textColor = textColor,
        fontId = textFontId,
        fontWeight = textWeight,
        fontItalic = textItalic
    )
    HabitsWidgetRenderer.saveConfig(context, hab)

    val sw = StepsWaterWidgetRenderer.loadConfig(context).copy(
        rectColor = rectColor,
        glassAlpha = glassAlpha,
        cornerRadiusDp = cornerRadiusDp,
        textColor = textColor,
        subColor = timeColor,
        fontId = textFontId,
        fontWeight = textWeight,
        fontItalic = textItalic
    )
    StepsWaterWidgetRenderer.saveConfig(context, sw)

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
                        if (restored) {
                            updateAllWidgetsSafe(context)
                        }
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
                    Text(
                        text = "Бэкап",
                        color = TextSecondary,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Medium
                    )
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
                    Text(
                        text = "Фон",
                        color = TextSecondary,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Medium
                    )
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
                11 to "Шаги/Вода"
            ).forEach { (sectionId, label) ->
                val selected = activeSection == sectionId
                val bgColor by animateColorAsState(
                    targetValue = if (selected) Color.White else Color.Transparent,
                    label = "secBg"
                )
                val txtColor by animateColorAsState(
                    targetValue = if (selected) Color.Black else TextSecondary,
                    label = "secTxt"
                )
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
            0 -> ClockWidgetSection(
                modifier = Modifier.weight(1f),
                reloadVersion = reloadVersion
            )
            1 -> MediaWidgetSection(
                modifier = Modifier.weight(1f),
                reloadVersion = reloadVersion,
                initialWidgetId = if (initialSection == 1) initialWidgetId else AppWidgetManager.INVALID_APPWIDGET_ID
            )
            2 -> ScheduleWidgetSection(
                modifier = Modifier.weight(1f),
                reloadVersion = reloadVersion,
                onGlobalReload = { reloadVersion++ }
            )
            3 -> ReminderWidgetSection(
                modifier = Modifier.weight(1f),
                reloadVersion = reloadVersion,
                onGlobalReload = { reloadVersion++ }
            )
            4 -> ChecklistWidgetSection(
                modifier = Modifier.weight(1f),
                reloadVersion = reloadVersion,
                initialWidgetId = if (initialSection == 4) initialWidgetId else AppWidgetManager.INVALID_APPWIDGET_ID,
                onGlobalReload = { reloadVersion++ }
            )
            5 -> CountdownWidgetSection(
                modifier = Modifier.weight(1f),
                reloadVersion = reloadVersion,
                initialWidgetId = if (initialSection == 5) initialWidgetId else AppWidgetManager.INVALID_APPWIDGET_ID,
                onGlobalReload = { reloadVersion++ }
            )
            6 -> CalendarWidgetSection(
                modifier = Modifier.weight(1f),
                reloadVersion = reloadVersion,
                onGlobalReload = { reloadVersion++ }
            )
            7 -> BatteryWidgetSection(
                modifier = Modifier.weight(1f),
                reloadVersion = reloadVersion,
                onGlobalReload = { reloadVersion++ }
            )
            8 -> MusicWidgetSection(
                modifier = Modifier.weight(1f),
                reloadVersion = reloadVersion,
                onGlobalReload = { reloadVersion++ }
            )
            9 -> WeatherWidgetSection(
                modifier = Modifier.weight(1f),
                reloadVersion = reloadVersion,
                onGlobalReload = { reloadVersion++ }
            )
            10 -> HabitsWidgetSection(
                modifier = Modifier.weight(1f),
                reloadVersion = reloadVersion,
                onGlobalReload = { reloadVersion++ }
            )
            else -> StepsWaterWidgetSection(
                modifier = Modifier.weight(1f),
                reloadVersion = reloadVersion,
                onGlobalReload = { reloadVersion++ }
            )
        }
    }

    if (showBackupDialog) {
        AlertDialog(
            onDismissRequest = { showBackupDialog = false },
            containerColor = SurfaceCard,
            shape = RoundedCornerShape(24.dp),
            title = {
                Text(
                    text = "Бэкап настроек",
                    color = TextPrimary,
                    fontSize = 18.sp,
                    fontWeight = FontWeight.SemiBold
                )
            },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(
                        text = "Сохраняет все 12 виджетов: часы, стиль стекла, шрифты, расписание, напоминания, все копии чек-листа и отсчёта, календарь, заряд, музыку, погоду, привычки и шаги/воду.",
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
                        Text(
                            text = "Экспорт в JSON",
                            color = Color.Black,
                            fontSize = 13.sp,
                            fontWeight = FontWeight.SemiBold
                        )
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
                        Text(
                            text = "Импорт из JSON",
                            color = TextPrimary,
                            fontSize = 13.sp,
                            fontWeight = FontWeight.Medium
                        )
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
                Text(
                    text = "Работа в фоне",
                    color = TextPrimary,
                    fontSize = 18.sp,
                    fontWeight = FontWeight.SemiBold
                )
            },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(
                        text = "Для точного хода часов, смены расписания, календаря, привычек и шагов/воды в 00:00, обновления погоды, пуш-уведомлений и видеовиджета (30 FPS) нужны разрешения:",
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
                    Text(
                        text = if (alarmOk && batteryOk && notifOk) "Готово" else "Настроить",
                        color = Color.White,
                        fontWeight = FontWeight.SemiBold
                    )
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
        if (reloadVersion > 0) {
            config = HabitsWidgetRenderer.loadConfig(context)
        }
    }

    val previewBitmap = remember(config) {
        HabitsWidgetRenderer.render(
            context = context,
            width = 900,
            height = 560,
            widthDp = 270f,
            heightDp = 168f,
            cfg = config
        )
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
            Image(
                bitmap = previewBitmap.asImageBitmap(),
                contentDescription = "Предпросмотр виджета привычек",
                modifier = Modifier.fillMaxSize().padding(10.dp),
                contentScale = ContentScale.Fit
            )
        }

        Spacer(Modifier.height(10.dp))

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(16.dp))
                .background(SurfaceCard)
                .border(1.dp, Hairline, RoundedCornerShape(16.dp))
                .padding(4.dp),
            horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            listOf("Привычки", "Шрифт", "Стиль").forEachIndexed { index, title ->
                val selected = activeTab == index
                val bgColor by animateColorAsState(targetValue = if (selected) Color.White else Color.Transparent, label = "habTabBg")
                val txtColor by animateColorAsState(targetValue = if (selected) Color.Black else TextSecondary, label = "habTabTxt")
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .clip(RoundedCornerShape(12.dp))
                        .background(bgColor)
                        .clickable { activeTab = index }
                        .padding(vertical = 9.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(title, color = txtColor, fontSize = 12.sp, fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium)
                }
            }
        }

        Spacer(Modifier.height(12.dp))

        Column(
            modifier = Modifier.weight(1f).verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            when (activeTab) {
                0 -> HabitsListTab(
                    config = config,
                    onUpdate = { config = it },
                    onPersist = { persistAndSync(it) }
                )
                1 -> SingleCyrillicFontTab(
                    fontId = config.fontId,
                    weight = config.fontWeight,
                    italic = config.fontItalic,
                    sampleText = "Спорт",
                    onSelectFont = { config = config.copy(fontId = it) },
                    onSelectWeight = { config = config.copy(fontWeight = it) },
                    onToggleItalic = { config = config.copy(fontItalic = it) }
                )
                2 -> HabitsStyleTab(
                    config = config,
                    onUpdate = { config = it },
                    onSyncGlassStyle = {
                        HabitsWidgetRenderer.saveConfig(context, config)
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
                    val msg = if (HabitsWidgetProvider.hasActiveWidgets(context)) {
                        "Виджет привычек обновлён"
                    } else {
                        "Сохранено! Добавь виджет «Basic Widget — Привычки» на рабочий стол"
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
private fun HabitsListTab(
    config: HabitsWidgetConfig,
    onUpdate: (HabitsWidgetConfig) -> Unit,
    onPersist: (HabitsWidgetConfig) -> Unit
) {
    val context = LocalContext.current
    var draftName by rememberSaveable { mutableStateOf("") }
    val today = remember { HabitsWidgetRenderer.todayKey() }
    val quickPresets = listOf("Вода", "Спорт", "Чтение", "Зарядка", "Английский", "Медитация")

    fun addHabit(raw: String) {
        val clean = raw.trim()
        if (clean.isEmpty()) {
            Toast.makeText(context, "Введите название привычки", Toast.LENGTH_SHORT).show()
            return
        }
        val nextId = maxOf(System.currentTimeMillis(), (config.items.maxOfOrNull { it.id } ?: 0L) + 1L)
        onPersist(config.copy(items = config.items + HabitItem(id = nextId, name = clean)))
    }

    MinimalSection {
        Text("Заголовок виджета", color = TextSecondary, fontSize = 12.sp)
        MinimalTextInput(config.title, "Привычки", Modifier.fillMaxWidth()) { onUpdate(config.copy(title = it)) }

        HorizontalDivider(color = Hairline, thickness = 1.dp)

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            MinimalTextInput(draftName, "Новая привычка…", Modifier.weight(1f)) { draftName = it }
            Box(
                modifier = Modifier
                    .size(42.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .background(Color.White)
                    .clickable {
                        addHabit(draftName)
                        draftName = ""
                    },
                contentAlignment = Alignment.Center
            ) {
                Text("+", color = Color.Black, fontSize = 20.sp, fontWeight = FontWeight.SemiBold)
            }
        }

        Row(
            modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            quickPresets.forEach { preset ->
                val alreadyExists = config.items.any { it.name.equals(preset, ignoreCase = true) }
                if (!alreadyExists) {
                    Box(
                        modifier = Modifier
                            .clip(CircleShape)
                            .background(SurfaceElevated)
                            .border(1.dp, Hairline, CircleShape)
                            .clickable { addHabit(preset) }
                            .padding(horizontal = 11.dp, vertical = 6.dp)
                    ) {
                        Text("+ $preset", color = TextSecondary, fontSize = 11.sp, fontWeight = FontWeight.Medium)
                    }
                }
            }
        }

        val doneToday = config.items.count { HabitsWidgetRenderer.isDoneToday(it, today) }
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = "Список (${config.items.size} / ${HabitsWidgetRenderer.MAX_VISIBLE_HABITS} на виджете)",
                color = TextSecondary,
                fontSize = 12.sp
            )
            if (doneToday > 0) {
                Text("Сегодня: $doneToday", color = StatusGreen, fontSize = 11.sp, fontWeight = FontWeight.Medium)
            }
        }

        if (config.items.isEmpty()) {
            Text(
                text = "Добавьте привычки выше — на рабочем столе их можно отмечать в одно касание, а серия дней будет расти автоматически.",
                color = TextMuted,
                fontSize = 12.sp,
                lineHeight = 17.sp
            )
        } else {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                config.items.forEach { item ->
                    val done = HabitsWidgetRenderer.isDoneToday(item, today)
                    val streak = HabitsWidgetRenderer.computeStreak(item)
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(13.dp))
                            .background(SurfaceElevated)
                            .border(1.dp, Hairline, RoundedCornerShape(13.dp))
                            .clickable {
                                val updated = config.copy(
                                    items = config.items.map { h ->
                                        if (h.id == item.id) {
                                            val dates = h.completedDates.toMutableSet()
                                            if (today in dates) dates.remove(today) else dates.add(today)
                                            h.copy(completedDates = dates)
                                        } else h
                                    }
                                )
                                onPersist(updated)
                            }
                            .padding(horizontal = 11.dp, vertical = 9.dp),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Box(
                            modifier = Modifier
                                .size(22.dp)
                                .clip(CircleShape)
                                .background(if (done) Color(config.accentColor) else Color.Transparent)
                                .border(1.6.dp, if (done) Color(config.accentColor) else TextSecondary, CircleShape),
                            contentAlignment = Alignment.Center
                        ) {
                            if (done) Text("✓", color = Color.Black, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                        }

                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = item.name,
                                color = TextPrimary,
                                fontSize = 13.sp,
                                fontWeight = if (done) FontWeight.SemiBold else FontWeight.Normal,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = if (streak > 0) "Серия: $streak дн." else "Пока без серии",
                                color = if (streak > 0) Color(config.streakColor) else TextMuted,
                                fontSize = 11.sp
                            )
                        }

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

        HorizontalDivider(color = Hairline, thickness = 1.dp)

        MinimalSwitchRow("7 точек прогресса за неделю", config.showWeekDots) {
            onPersist(config.copy(showWeekDots = it))
        }
    }

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(18.dp))
            .background(SurfaceCard.copy(alpha = 0.6f))
            .border(1.dp, Hairline, RoundedCornerShape(18.dp))
            .padding(14.dp)
    ) {
        Text(
            text = "Галочки автоматически обнуляются ровно в 00:00, а серия дней сохраняется, пока вы продолжаете отмечать привычку каждый день.",
            color = TextMuted,
            fontSize = 12.sp,
            lineHeight = 17.sp
        )
    }
}

@Composable
private fun HabitsStyleTab(
    config: HabitsWidgetConfig,
    onUpdate: (HabitsWidgetConfig) -> Unit,
    onSyncGlassStyle: () -> Unit
) {
    val glassPalette = listOf(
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

    val textPalette = listOf(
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

    MinimalSection {
        ColorSwatchRow("Цвет окна (стекла)", glassPalette, config.rectColor) { onUpdate(config.copy(rectColor = it)) }
        MinimalSlider("Плотность стекла", "${(config.glassAlpha * 100).roundToInt()}%", config.glassAlpha, 0.06f..0.80f) { onUpdate(config.copy(glassAlpha = it)) }
        MinimalSlider("Скругление углов", "${config.cornerRadiusDp.roundToInt()} dp", config.cornerRadiusDp, 4f..36f) { onUpdate(config.copy(cornerRadiusDp = it)) }
        HorizontalDivider(color = Hairline, thickness = 1.dp)
        MinimalSwitchRow("Тонкие разделители строк", config.showDividers) { onUpdate(config.copy(showDividers = it)) }
    }

    MinimalSection {
        ColorSwatchRow("Цвет текста", textPalette, config.textColor) { onUpdate(config.copy(textColor = it)) }
        HorizontalDivider(color = Hairline, thickness = 1.dp)
        ColorSwatchRow(
            label = "Цвет галочек и точек",
            palette = listOf(
                AndroidColor.parseColor("#34D399"),
                AndroidColor.parseColor("#38BDF8"),
                AndroidColor.parseColor("#A78BFA"),
                AndroidColor.parseColor("#FB7185"),
                AndroidColor.parseColor("#FBBF24"),
                AndroidColor.WHITE
            ),
            selectedColor = config.accentColor,
            onSelect = { onUpdate(config.copy(accentColor = it)) }
        )
        HorizontalDivider(color = Hairline, thickness = 1.dp)
        ColorSwatchRow(
            label = "Цвет серии (огонь)",
            palette = listOf(
                AndroidColor.parseColor("#FBBF24"),
                AndroidColor.parseColor("#FB7185"),
                AndroidColor.parseColor("#F97316"),
                AndroidColor.parseColor("#38BDF8"),
                AndroidColor.parseColor("#34D399"),
                AndroidColor.WHITE
            ),
            selectedColor = config.streakColor,
            onSelect = { onUpdate(config.copy(streakColor = it)) }
        )
    }

    MinimalSection {
        Text("Единый стиль стекла", color = TextPrimary, fontSize = 14.sp, fontWeight = FontWeight.Medium)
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
private fun StepsWaterWidgetSection(
    modifier: Modifier = Modifier,
    reloadVersion: Int,
    onGlobalReload: () -> Unit
) {
    val context = LocalContext.current

    var config by remember { mutableStateOf(StepsWaterWidgetRenderer.loadConfig(context)) }
    var dailyState by remember { mutableStateOf(StepsWaterWidgetRenderer.loadTodayState(context)) }
    var activeTab by remember { mutableIntStateOf(0) }
    var activityGranted by remember { mutableStateOf(StepsWaterWidgetRenderer.hasActivityPermission(context)) }
    val hasSensor = remember { StepsWaterWidgetRenderer.hasStepCounterSensor(context) }

    val activityPermLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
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

    LaunchedEffect(activityGranted) {
        if (activityGranted) {
            StepsWaterWidgetProvider.syncStepsFromSensor(context) {
                dailyState = StepsWaterWidgetRenderer.loadTodayState(context)
                StepsWaterWidgetProvider.updateAll(context)
            }
        }
    }

    val previewBitmap = remember(config, dailyState) {
        StepsWaterWidgetRenderer.render(
            context = context,
            width = 900,
            height = 480,
            widthDp = 270f,
            heightDp = 144f,
            cfg = config,
            stateOverride = dailyState
        )
    }

    Column(modifier = modifier.fillMaxWidth()) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(190.dp)
                .clip(RoundedCornerShape(26.dp))
                .border(1.dp, Color.White.copy(alpha = 0.1f), RoundedCornerShape(26.dp)),
            contentAlignment = Alignment.Center
        ) {
            if (config.showGlassBg) GlassPreviewBackdrop(modifier = Modifier.fillMaxSize())
            else TransparencyGrid(modifier = Modifier.fillMaxSize())

            Image(
                bitmap = previewBitmap.asImageBitmap(),
                contentDescription = "Предпросмотр виджета шагов и воды",
                modifier = Modifier.fillMaxSize().padding(10.dp),
                contentScale = ContentScale.Fit
            )
        }

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q && config.mode != "water" && !activityGranted) {
            Spacer(Modifier.height(10.dp))
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(14.dp))
                    .background(StatusAmber.copy(alpha = 0.12f))
                    .border(1.dp, StatusAmber.copy(alpha = 0.35f), RoundedCornerShape(14.dp))
                    .clickable { activityPermLauncher.launch(Manifest.permission.ACTIVITY_RECOGNITION) }
                    .padding(horizontal = 14.dp, vertical = 10.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("Разрешите доступ к физической активности для шагомера", color = TextPrimary, fontSize = 12.sp, modifier = Modifier.weight(1f))
                Text("Включить", color = StatusAmber, fontSize = 12.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.padding(start = 8.dp))
            }
        }

        Spacer(Modifier.height(10.dp))

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(16.dp))
                .background(SurfaceCard)
                .border(1.dp, Hairline, RoundedCornerShape(16.dp))
                .padding(4.dp),
            horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            listOf("Цели", "Шрифт", "Стиль").forEachIndexed { index, title ->
                val selected = activeTab == index
                val bgColor by animateColorAsState(targetValue = if (selected) Color.White else Color.Transparent, label = "swTabBg")
                val txtColor by animateColorAsState(targetValue = if (selected) Color.Black else TextSecondary, label = "swTabTxt")
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .clip(RoundedCornerShape(12.dp))
                        .background(bgColor)
                        .clickable { activeTab = index }
                        .padding(vertical = 9.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(title, color = txtColor, fontSize = 12.sp, fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium)
                }
            }
        }

        Spacer(Modifier.height(12.dp))

        Column(
            modifier = Modifier.weight(1f).verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            when (activeTab) {
                0 -> StepsWaterGoalsTab(
                    config = config,
                    dailyState = dailyState,
                    hasSensor = hasSensor,
                    onUpdateConfig = { config = it },
                    onAddWater = { delta ->
                        dailyState = StepsWaterWidgetRenderer.addWater(context, delta)
                        StepsWaterWidgetProvider.updateAll(context)
                    },
                    onResetWater = {
                        dailyState = StepsWaterWidgetRenderer.resetWaterToday(context)
                        StepsWaterWidgetProvider.updateAll(context)
                    },
                    onSyncSteps = {
                        StepsWaterWidgetProvider.syncStepsFromSensor(context) {
                            dailyState = StepsWaterWidgetRenderer.loadTodayState(context)
                            StepsWaterWidgetProvider.updateAll(context)
                        }
                    }
                )
                1 -> SingleCyrillicFontTab(
                    fontId = config.fontId,
                    weight = config.fontWeight,
                    italic = config.fontItalic,
                    sampleText = "2.0 л",
                    onSelectFont = { config = config.copy(fontId = it) },
                    onSelectWeight = { config = config.copy(fontWeight = it) },
                    onToggleItalic = { config = config.copy(fontItalic = it) }
                )
                2 -> StepsWaterStyleTab(
                    config = config,
                    onUpdate = { config = it },
                    onSyncGlassStyle = {
                        StepsWaterWidgetRenderer.saveConfig(context, config)
                        applyUnifiedGlassStyle(
                            context = context,
                            rectColor = config.rectColor,
                            glassAlpha = config.glassAlpha,
                            cornerRadiusDp = config.cornerRadiusDp,
                            textColor = config.textColor,
                            timeColor = config.subColor,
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
                    StepsWaterWidgetRenderer.saveConfig(context, config)
                    StepsWaterWidgetProvider.syncStepsFromSensor(context) {
                        dailyState = StepsWaterWidgetRenderer.loadTodayState(context)
                        StepsWaterWidgetProvider.updateAll(context)
                    }
                    val msg = if (StepsWaterWidgetProvider.hasActiveWidgets(context)) {
                        "Виджет шагов и воды обновлён"
                    } else {
                        "Сохранено! Добавь виджет «Basic Widget — Шаги/Вода» на рабочий стол"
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
private fun StepsWaterGoalsTab(
    config: StepsWaterConfig,
    dailyState: StepsWaterDailyState,
    hasSensor: Boolean,
    onUpdateConfig: (StepsWaterConfig) -> Unit,
    onAddWater: (Int) -> Unit,
    onResetWater: () -> Unit,
    onSyncSteps: () -> Unit
) {
    MinimalSection {
        Text("Режим виджета", color = TextSecondary, fontSize = 12.sp)
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            listOf(
                "both" to "Шаги + Вода",
                "water" to "Вода",
                "steps" to "Шаги"
            ).forEach { (modeId, label) ->
                val active = config.mode == modeId
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .clip(RoundedCornerShape(12.dp))
                        .background(if (active) Color.White else SurfaceElevated)
                        .border(1.dp, if (active) Color.White else Hairline, RoundedCornerShape(12.dp))
                        .clickable { onUpdateConfig(config.copy(mode = modeId)) }
                        .padding(vertical = 9.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(label, color = if (active) Color.Black else TextSecondary, fontSize = 12.sp, fontWeight = if (active) FontWeight.SemiBold else FontWeight.Medium)
                }
            }
        }
    }

    if (config.mode != "steps") {
        MinimalSection {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column {
                    Text("Вода сегодня", color = TextSecondary, fontSize = 12.sp)
                    Text(
                        text = "${StepsWaterWidgetRenderer.formatWaterAmount(dailyState.waterMl)} / ${StepsWaterWidgetRenderer.formatWaterAmount(config.waterGoalMl)}",
                        color = TextPrimary,
                        fontSize = 15.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                }
                Text(
                    text = "Сброс",
                    color = DangerTint,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Medium,
                    modifier = Modifier
                        .clip(RoundedCornerShape(8.dp))
                        .background(DangerTint.copy(alpha = 0.1f))
                        .clickable(onClick = onResetWater)
                        .padding(horizontal = 10.dp, vertical = 5.dp)
                )
            }

            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .clip(RoundedCornerShape(12.dp))
                        .background(SurfaceElevated)
                        .border(1.dp, Hairline, RoundedCornerShape(12.dp))
                        .clickable { onAddWater(-config.waterStepMl) }
                        .padding(vertical = 10.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text("−${config.waterStepMl} мл", color = TextPrimary, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                }
                Box(
                    modifier = Modifier
                        .weight(1.3f)
                        .clip(RoundedCornerShape(12.dp))
                        .background(Color.White)
                        .clickable { onAddWater(config.waterStepMl) }
                        .padding(vertical = 10.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text("+${config.waterStepMl} мл", color = Color.Black, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                }
            }

            HorizontalDivider(color = Hairline, thickness = 1.dp)

            Text("Дневная цель воды", color = TextSecondary, fontSize = 12.sp)
            Row(modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                listOf(1500, 2000, 2500, 3000, 3500).forEach { goal ->
                    val active = config.waterGoalMl == goal
                    Box(
                        modifier = Modifier
                            .clip(CircleShape)
                            .background(if (active) Color.White else SurfaceElevated)
                            .border(1.dp, if (active) Color.White else Hairline, CircleShape)
                            .clickable { onUpdateConfig(config.copy(waterGoalMl = goal)) }
                            .padding(horizontal = 11.dp, vertical = 6.dp)
                    ) {
                        Text(StepsWaterWidgetRenderer.formatWaterAmount(goal), color = if (active) Color.Black else TextSecondary, fontSize = 11.sp, fontWeight = if (active) FontWeight.SemiBold else FontWeight.Medium)
                    }
                }
            }

            Text("Порция по нажатию (+)", color = TextSecondary, fontSize = 12.sp)
            Row(modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                listOf(150, 200, 250, 300, 500).forEach { step ->
                    val active = config.waterStepMl == step
                    Box(
                        modifier = Modifier
                            .clip(CircleShape)
                            .background(if (active) Color.White else SurfaceElevated)
                            .border(1.dp, if (active) Color.White else Hairline, CircleShape)
                            .clickable { onUpdateConfig(config.copy(waterStepMl = step)) }
                            .padding(horizontal = 11.dp, vertical = 6.dp)
                    ) {
                        Text("$step мл", color = if (active) Color.Black else TextSecondary, fontSize = 11.sp, fontWeight = if (active) FontWeight.SemiBold else FontWeight.Medium)
                    }
                }
            }
        }
    }

    if (config.mode != "water") {
        MinimalSection {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column {
                    Text("Шаги сегодня", color = TextSecondary, fontSize = 12.sp)
                    Text(
                        text = "${StepsWaterWidgetRenderer.formatStepsNumber(dailyState.stepsToday)} / ${StepsWaterWidgetRenderer.formatStepsNumber(config.stepsGoal)}",
                        color = TextPrimary,
                        fontSize = 15.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                    if (!hasSensor) {
                        Text("Датчик шагов на устройстве не найден", color = StatusAmber, fontSize = 11.sp)
                    }
                }
                Text(
                    text = "Обновить",
                    color = TextSecondary,
                    fontSize = 12.sp,
                    modifier = Modifier
                        .clip(RoundedCornerShape(8.dp))
                        .background(SurfaceElevated)
                        .clickable(onClick = onSyncSteps)
                        .padding(horizontal = 10.dp, vertical = 6.dp)
                )
            }

            HorizontalDivider(color = Hairline, thickness = 1.dp)

            Text("Дневная цель шагов", color = TextSecondary, fontSize = 12.sp)
            Row(modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                listOf(5000, 6000, 8000, 10000, 12000, 15000).forEach { goal ->
                    val active = config.stepsGoal == goal
                    Box(
                        modifier = Modifier
                            .clip(CircleShape)
                            .background(if (active) Color.White else SurfaceElevated)
                            .border(1.dp, if (active) Color.White else Hairline, CircleShape)
                            .clickable { onUpdateConfig(config.copy(stepsGoal = goal)) }
                            .padding(horizontal = 11.dp, vertical = 6.dp)
                    ) {
                        Text(StepsWaterWidgetRenderer.formatStepsNumber(goal), color = if (active) Color.Black else TextSecondary, fontSize = 11.sp, fontWeight = if (active) FontWeight.SemiBold else FontWeight.Medium)
                    }
                }
            }
        }
    }

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(18.dp))
            .background(SurfaceCard.copy(alpha = 0.6f))
            .border(1.dp, Hairline, RoundedCornerShape(18.dp))
            .padding(14.dp)
    ) {
        Text(
            text = "На рабочем столе: кнопки «−» и «+» добавляют воду в одно касание, нажатие по бейджу «Шаги» обновляет показания датчика, а в 00:00 счётчики сбрасываются.",
            color = TextMuted,
            fontSize = 12.sp,
            lineHeight = 17.sp
        )
    }
}

@Composable
private fun StepsWaterStyleTab(
    config: StepsWaterConfig,
    onUpdate: (StepsWaterConfig) -> Unit,
    onSyncGlassStyle: () -> Unit
) {
    val glassPalette = listOf(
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

    val textPalette = listOf(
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

    MinimalSection {
        MinimalSwitchRow("Подложка из стекла", config.showGlassBg) { onUpdate(config.copy(showGlassBg = it)) }
        if (config.showGlassBg) {
            HorizontalDivider(color = Hairline, thickness = 1.dp)
            ColorSwatchRow("Цвет стекла", glassPalette, config.rectColor) { onUpdate(config.copy(rectColor = it)) }
            MinimalSlider("Плотность стекла", "${(config.glassAlpha * 100).roundToInt()}%", config.glassAlpha, 0.06f..0.80f) { onUpdate(config.copy(glassAlpha = it)) }
            MinimalSlider("Скругление углов", "${config.cornerRadiusDp.roundToInt()} dp", config.cornerRadiusDp, 4f..36f) { onUpdate(config.copy(cornerRadiusDp = it)) }
        }
    }

    MinimalSection {
        ColorSwatchRow("Цвет цифр", textPalette, config.textColor) { onUpdate(config.copy(textColor = it)) }
        HorizontalDivider(color = Hairline, thickness = 1.dp)
        ColorSwatchRow("Цвет подписей целей", textPalette, config.subColor) { onUpdate(config.copy(subColor = it)) }
        HorizontalDivider(color = Hairline, thickness = 1.dp)
        ColorSwatchRow(
            label = "Акцент воды",
            palette = listOf(
                AndroidColor.parseColor("#38BDF8"),
                AndroidColor.parseColor("#67E8F9"),
                AndroidColor.parseColor("#2563EB"),
                AndroidColor.parseColor("#A78BFA"),
                AndroidColor.parseColor("#34D399"),
                AndroidColor.WHITE
            ),
            selectedColor = config.waterAccentColor,
            onSelect = { onUpdate(config.copy(waterAccentColor = it)) }
        )
        HorizontalDivider(color = Hairline, thickness = 1.dp)
        ColorSwatchRow(
            label = "Акцент шагов",
            palette = listOf(
                AndroidColor.parseColor("#34D399"),
                AndroidColor.parseColor("#10B981"),
                AndroidColor.parseColor("#38BDF8"),
                AndroidColor.parseColor("#FBBF24"),
                AndroidColor.parseColor("#FB7185"),
                AndroidColor.WHITE
            ),
            selectedColor = config.stepsAccentColor,
            onSelect = { onUpdate(config.copy(stepsAccentColor = it)) }
        )
    }

    if (config.showGlassBg) {
        MinimalSection {
            Text("Единый стиль стекла", color = TextPrimary, fontSize = 14.sp, fontWeight = FontWeight.Medium)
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
}

@Composable
private fun WeatherWidgetSection(
    modifier: Modifier = Modifier,
    reloadVersion: Int,
    onGlobalReload: () -> Unit
) {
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
            val fresh = withContext(Dispatchers.IO) {
                WeatherWidgetRenderer.fetchWeather(context, config)
            }
            if (fresh != null) {
                cachedData = fresh
                WeatherWidgetProvider.updateAll(context)
            }
            isLoading = false
        }
    }

    fun fetchNow(targetCfg: WeatherWidgetConfig) {
        scope.launch {
            isLoading = true
            val fresh = withContext(Dispatchers.IO) {
                WeatherWidgetRenderer.fetchWeather(context, targetCfg)
            }
            if (fresh != null) {
                cachedData = fresh
                WeatherWidgetProvider.updateAll(context)
                Toast.makeText(context, "Погода обновлена: ${targetCfg.cityName}", Toast.LENGTH_SHORT).show()
            } else {
                Toast.makeText(context, "Не удалось загрузить погоду (проверьте интернет)", Toast.LENGTH_SHORT).show()
            }
            isLoading = false
        }
    }

    val previewBitmap = remember(config, cachedData) {
        WeatherWidgetRenderer.render(
            context = context,
            width = 900,
            height = 460,
            cfg = config,
            radiusScale = 1f,
            dataOverride = cachedData
        )
    }

    Column(modifier = modifier.fillMaxWidth()) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(190.dp)
                .clip(RoundedCornerShape(26.dp))
                .border(1.dp, Color.White.copy(alpha = 0.1f), RoundedCornerShape(26.dp)),
            contentAlignment = Alignment.Center
        ) {
            if (config.showGlassBg) GlassPreviewBackdrop(modifier = Modifier.fillMaxSize())
            else TransparencyGrid(modifier = Modifier.fillMaxSize())

            Image(
                bitmap = previewBitmap.asImageBitmap(),
                contentDescription = "Предпросмотр виджета погоды",
                modifier = Modifier.fillMaxSize().padding(10.dp),
                contentScale = ContentScale.Fit
            )

            if (isLoading) {
                Box(
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .padding(12.dp)
                        .clip(CircleShape)
                        .background(Color(0xB80A0A0E))
                        .padding(horizontal = 10.dp, vertical = 6.dp)
                ) {
                    Text("Обновление…", color = TextPrimary, fontSize = 11.sp)
                }
            }
        }

        Spacer(Modifier.height(10.dp))

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(16.dp))
                .background(SurfaceCard)
                .border(1.dp, Hairline, RoundedCornerShape(16.dp))
                .padding(4.dp),
            horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            listOf("Город", "Шрифт", "Стиль").forEachIndexed { index, title ->
                val selected = activeTab == index
                val bgColor by animateColorAsState(targetValue = if (selected) Color.White else Color.Transparent, label = "weaTabBg")
                val txtColor by animateColorAsState(targetValue = if (selected) Color.Black else TextSecondary, label = "weaTabTxt")
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .clip(RoundedCornerShape(12.dp))
                        .background(bgColor)
                        .clickable { activeTab = index }
                        .padding(vertical = 9.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(title, color = txtColor, fontSize = 12.sp, fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium)
                }
            }
        }

        Spacer(Modifier.height(12.dp))

        Column(
            modifier = Modifier.weight(1f).verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            when (activeTab) {
                0 -> WeatherCityTab(
                    config = config,
                    cachedData = cachedData,
                    isLoading = isLoading,
                    onUpdate = { config = it },
                    onSelectCity = { city ->
                        val updated = config.copy(cityName = city.name, lat = city.lat, lon = city.lon)
                        config = updated
                        WeatherWidgetRenderer.saveConfig(context, updated)
                        fetchNow(updated)
                    },
                    onRefreshNow = {
                        WeatherWidgetRenderer.saveConfig(context, config)
                        fetchNow(config)
                    }
                )
                1 -> SingleCyrillicFontTab(
                    fontId = config.fontId,
                    weight = config.fontWeight,
                    italic = config.fontItalic,
                    sampleText = "+18°",
                    onSelectFont = { config = config.copy(fontId = it) },
                    onSelectWeight = { config = config.copy(fontWeight = it) },
                    onToggleItalic = { config = config.copy(fontItalic = it) }
                )
                2 -> WeatherStyleTab(
                    config = config,
                    onUpdate = { config = it },
                    onSyncGlassStyle = {
                        WeatherWidgetRenderer.saveConfig(context, config)
                        applyUnifiedGlassStyle(
                            context = context,
                            rectColor = config.rectColor,
                            glassAlpha = config.glassAlpha,
                            cornerRadiusDp = config.cornerRadiusDp,
                            textColor = config.textColor,
                            timeColor = config.subColor,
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
                    WeatherWidgetRenderer.saveConfig(context, config)
                    WeatherWidgetProvider.refreshAsync(context, forceFetch = true)
                    val msg = if (WeatherWidgetProvider.hasActiveWidgets(context)) {
                        "Виджет погоды обновлён"
                    } else {
                        "Сохранено! Добавь виджет «Basic Widget — Погода» на рабочий стол"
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
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text("Текущий город", color = TextSecondary, fontSize = 12.sp)
                Text(config.cityName.ifBlank { "Не выбран" }, color = TextPrimary, fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
                if (cachedData != null && cachedData.updatedAtMs > 0L) {
                    val upd = SimpleDateFormat("HH:mm", Locale.getDefault()).format(Date(cachedData.updatedAtMs))
                    Text("${WeatherWidgetRenderer.describeWeatherCode(cachedData.weatherCode)} · обновлено в $upd", color = TextMuted, fontSize = 11.sp)
                }
            }

            Box(
                modifier = Modifier
                    .clip(RoundedCornerShape(11.dp))
                    .background(SurfaceElevated)
                    .border(1.dp, Hairline, RoundedCornerShape(11.dp))
                    .clickable(enabled = !isLoading, onClick = onRefreshNow)
                    .padding(horizontal = 12.dp, vertical = 8.dp)
            ) {
                Text(if (isLoading) "…" else "Обновить", color = TextPrimary, fontSize = 12.sp, fontWeight = FontWeight.Medium)
            }
        }

        HorizontalDivider(color = Hairline, thickness = 1.dp)

        Text("Поиск города", color = TextSecondary, fontSize = 12.sp)
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            MinimalTextInput(query, "Например: Москва, Салават, Уфа…", Modifier.weight(1f)) { query = it }
            Box(
                modifier = Modifier
                    .height(42.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .background(Color.White)
                    .clickable(enabled = !isSearching) {
                        val clean = query.trim()
                        if (clean.length < 2) {
                            Toast.makeText(context, "Введите минимум 2 буквы", Toast.LENGTH_SHORT).show()
                            return@clickable
                        }
                        scope.launch {
                            isSearching = true
                            val found = withContext(Dispatchers.IO) { WeatherWidgetRenderer.searchCities(clean) }
                            results = found
                            if (found.isEmpty()) Toast.makeText(context, "Город не найден", Toast.LENGTH_SHORT).show()
                            isSearching = false
                        }
                    }
                    .padding(horizontal = 14.dp),
                contentAlignment = Alignment.Center
            ) {
                Text(if (isSearching) "…" else "Найти", color = Color.Black, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
            }
        }

        if (results.isNotEmpty()) {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                results.forEach { city ->
                    val sub = listOf(city.admin, city.country).filter { it.isNotBlank() }.joinToString(", ")
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(12.dp))
                            .background(SurfaceElevated)
                            .border(1.dp, Hairline, RoundedCornerShape(12.dp))
                            .clickable {
                                onSelectCity(city)
                                results = emptyList()
                                query = ""
                            }
                            .padding(horizontal = 12.dp, vertical = 10.dp),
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
                    modifier = Modifier
                        .weight(1f)
                        .clip(RoundedCornerShape(12.dp))
                        .background(if (active) Color.White else SurfaceElevated)
                        .border(1.dp, if (active) Color.White else Hairline, RoundedCornerShape(12.dp))
                        .clickable { onUpdate(config.copy(forecastMode = modeId)) }
                        .padding(vertical = 9.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(label, color = if (active) Color.Black else TextSecondary, fontSize = 12.sp, fontWeight = if (active) FontWeight.SemiBold else FontWeight.Medium)
                }
            }
        }

        HorizontalDivider(color = Hairline, thickness = 1.dp)

        MinimalSwitchRow("Показывать «ощущается как»", config.showFeelsLike) { onUpdate(config.copy(showFeelsLike = it)) }
    }

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(18.dp))
            .background(SurfaceCard.copy(alpha = 0.6f))
            .border(1.dp, Hairline, RoundedCornerShape(18.dp))
            .padding(14.dp)
    ) {
        Text("Данные загружаются с Open-Meteo (без API-ключей) и автоматически обновляются каждые 30 минут.", color = TextMuted, fontSize = 12.sp, lineHeight = 17.sp)
    }
}

@Composable
private fun WeatherStyleTab(
    config: WeatherWidgetConfig,
    onUpdate: (WeatherWidgetConfig) -> Unit,
    onSyncGlassStyle: () -> Unit
) {
    val glassPalette = listOf(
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

    val textPalette = listOf(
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

    MinimalSection {
        MinimalSwitchRow("Подложка из стекла", config.showGlassBg) { onUpdate(config.copy(showGlassBg = it)) }
        if (config.showGlassBg) {
            HorizontalDivider(color = Hairline, thickness = 1.dp)
            ColorSwatchRow("Цвет стекла", glassPalette, config.rectColor) { onUpdate(config.copy(rectColor = it)) }
            MinimalSlider("Плотность стекла", "${(config.glassAlpha * 100).roundToInt()}%", config.glassAlpha, 0.06f..0.80f) { onUpdate(config.copy(glassAlpha = it)) }
            MinimalSlider("Скругление углов", "${config.cornerRadiusDp.roundToInt()} dp", config.cornerRadiusDp, 4f..36f) { onUpdate(config.copy(cornerRadiusDp = it)) }
        }
    }

    MinimalSection {
        ColorSwatchRow("Цвет температуры и облаков", textPalette, config.textColor) { onUpdate(config.copy(textColor = it)) }
        HorizontalDivider(color = Hairline, thickness = 1.dp)
        ColorSwatchRow("Цвет подписей и часов", textPalette, config.subColor) { onUpdate(config.copy(subColor = it)) }
        HorizontalDivider(color = Hairline, thickness = 1.dp)
        ColorSwatchRow(
            label = "Акцент осадков / луны",
            palette = listOf(
                AndroidColor.parseColor("#38BDF8"),
                AndroidColor.parseColor("#67E8F9"),
                AndroidColor.parseColor("#A78BFA"),
                AndroidColor.parseColor("#34D399"),
                AndroidColor.parseColor("#FBBF24"),
                AndroidColor.WHITE
            ),
            selectedColor = config.accentColor,
            onSelect = { onUpdate(config.copy(accentColor = it)) }
        )
    }

    if (config.showGlassBg) {
        MinimalSection {
            Text("Единый стиль стекла", color = TextPrimary, fontSize = 14.sp, fontWeight = FontWeight.Medium)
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
}

@Composable
private fun ClockWidgetSection(
    modifier: Modifier = Modifier,
    reloadVersion: Int
) {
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
            val delayToNextMinute = 60_000L - (now % 60_000L) + 150L
            delay(delayToNextMinute)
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
                    withContext(Dispatchers.IO) {
                        WidgetRenderer.saveBitmap(context, "bg_photo.png", bmp)
                    }
                    val subject = BgRemover.removeBackground(bmp)
                    withContext(Dispatchers.IO) {
                        if (subject != null) {
                            WidgetRenderer.saveBitmap(context, "subject_photo.png", subject)
                        } else {
                            WidgetRenderer.deleteBitmap(context, "subject_photo.png")
                        }
                    }
                    hasClockPhoto = true
                }
                isProcessingBg = false
                previewTrigger++
            }
        }
    }

    Column(modifier = modifier.fillMaxWidth()) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(212.dp)
                .clip(RoundedCornerShape(28.dp))
                .border(1.dp, Color.White.copy(alpha = 0.1f), RoundedCornerShape(28.dp))
        ) {
            TransparencyGrid(modifier = Modifier.fillMaxSize())
            Image(
                bitmap = previewBitmap.asImageBitmap(),
                contentDescription = "Предпросмотр виджета часов",
                modifier = Modifier.fillMaxSize(),
                contentScale = ContentScale.Crop
            )

            if (hasClockPhoto) {
                Box(modifier = Modifier.align(Alignment.TopEnd).padding(12.dp)) {
                    OverlayPill("Убрать фон", false) { clearClockBackground() }
                }
            }

            Row(
                modifier = Modifier.align(Alignment.BottomCenter).fillMaxWidth().padding(12.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                OverlayPill("Фото · ИИ", false) { imagePicker.launch("image/*") }
                if (hasClockPhoto) {
                    OverlayPill(
                        text = if (config.subjectInFront) "Слой: Поверх" else "Слой: За часами",
                        active = config.subjectInFront,
                        onClick = { config = config.copy(subjectInFront = !config.subjectInFront) }
                    )
                }
            }

            if (isProcessingBg) {
                Box(
                    modifier = Modifier.fillMaxSize().background(Color.Black.copy(alpha = 0.72f)),
                    contentAlignment = Alignment.Center
                ) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        CircularProgressIndicator(color = Color.White, strokeWidth = 2.dp, modifier = Modifier.size(28.dp))
                        Spacer(Modifier.height(10.dp))
                        Text("Сегментация объекта…", color = TextPrimary, fontSize = 13.sp, letterSpacing = 0.2.sp)
                    }
                }
            }
        }

        Spacer(Modifier.height(12.dp))

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(16.dp))
                .background(SurfaceCard)
                .border(1.dp, Hairline, RoundedCornerShape(16.dp))
                .padding(4.dp),
            horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            listOf("Шрифт", "Стиль", "Форма", "Цвет").forEachIndexed { index, title ->
                val selected = activeTab == index
                val bgColor by animateColorAsState(targetValue = if (selected) Color.White else Color.Transparent, label = "tabBg")
                val txtColor by animateColorAsState(targetValue = if (selected) Color.Black else TextSecondary, label = "tabTxt")
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .clip(RoundedCornerShape(12.dp))
                        .background(bgColor)
                        .clickable { activeTab = index }
                        .padding(vertical = 9.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(title, color = txtColor, fontSize = 12.sp, fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium)
                }
            }
        }

        Spacer(Modifier.height(12.dp))

        Column(
            modifier = Modifier.weight(1f).verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            when (activeTab) {
                0 -> FontTab(config) { config = it }
                1 -> StyleTab(
                    config = config,
                    hasClockPhoto = hasClockPhoto,
                    onUpdate = { config = it },
                    onClearPhoto = { clearClockBackground() }
                )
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

    var mediaConfig by remember(activeWidgetId, reloadVersion) {
        mutableStateOf(MediaWidgetRenderer.loadConfig(context, activeWidgetId))
    }
    var isProcessing by remember { mutableStateOf(false) }
    var processProgress by remember { mutableFloatStateOf(-1f) }
    var processStatusText by remember { mutableStateOf("") }
    var currentBitmap by remember { mutableStateOf<Bitmap?>(null) }

    val frameCache = remember {
        object : LruCache<Int, Bitmap>(16 * 1024) {
            override fun sizeOf(key: Int, value: Bitmap): Int = value.byteCount / 1024
        }
    }

    DisposableEffect(Unit) {
        onDispose { frameCache.evictAll() }
    }

    LaunchedEffect(activeWidgetId, mediaConfig.mediaVersion) {
        frameCache.evictAll()
    }

    LaunchedEffect(
        activeWidgetId,
        mediaConfig.mediaType,
        mediaConfig.mediaVersion,
        mediaConfig.frameCount,
        mediaConfig.removePhotoBg,
        isProcessing
    ) {
        if (isProcessing) return@LaunchedEffect
        currentBitmap = withContext(Dispatchers.IO) {
            when (mediaConfig.mediaType) {
                "photo" -> {
                    if (mediaConfig.removePhotoBg) {
                        MediaWidgetRenderer.loadPhotoCutoutBitmap(context, activeWidgetId)
                            ?: MediaWidgetRenderer.loadPhotoBitmap(context, activeWidgetId)
                    } else {
                        MediaWidgetRenderer.loadPhotoBitmap(context, activeWidgetId)
                    }
                }
                "video" -> {
                    if (MediaWidgetRenderer.hasFrames(context, mediaConfig.frameCount, activeWidgetId)) {
                        frameCache.get(0) ?: MediaWidgetRenderer.loadFrameBitmap(context, 0, activeWidgetId)?.also {
                            frameCache.put(0, it)
                        }
                    } else null
                }
                else -> null
            }
        }
    }

    val currentSpeed by rememberUpdatedState(mediaConfig.videoSpeed)
    LaunchedEffect(
        activeWidgetId,
        mediaConfig.mediaType,
        mediaConfig.mediaVersion,
        mediaConfig.frameCount,
        mediaConfig.isPlaying,
        isProcessing
    ) {
        if (mediaConfig.mediaType != "video" || !mediaConfig.isPlaying || mediaConfig.frameCount <= 0 || isProcessing) {
            return@LaunchedEffect
        }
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

            val bmp = frameCache.get(idx) ?: withContext(Dispatchers.IO) {
                MediaWidgetRenderer.loadFrameBitmap(context, idx, activeWidgetId)?.also {
                    frameCache.put(idx, it)
                }
            }
            if (bmp != null) currentBitmap = bmp

            nextScheduled += 1000.0 / MediaWidgetRenderer.TARGET_FPS
            val postNow = SystemClock.elapsedRealtime().toDouble()
            if (postNow - nextScheduled > 150.0) nextScheduled = postNow
            val waitMs = (nextScheduled - postNow).roundToInt().coerceIn(1, 40).toLong()
            delay(waitMs)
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
            val alreadyCut = withContext(Dispatchers.IO) {
                MediaWidgetRenderer.hasPhotoCutout(context, activeWidgetId)
            }
            if (alreadyCut) {
                val updated = mediaConfig.copy(removePhotoBg = true, cropMode = "fit")
                MediaWidgetRenderer.saveConfig(context, updated, activeWidgetId)
                mediaConfig = updated
                Toast.makeText(context, "Фон убран — остался главный объект", Toast.LENGTH_SHORT).show()
                return@launch
            }

            processStatusText = "Убираем фон с фото…"
            processProgress = -1f
            isProcessing = true

            val original = withContext(Dispatchers.IO) {
                MediaWidgetRenderer.loadPhotoBitmap(context, activeWidgetId)
            }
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
                val updated = mediaConfig.copy(
                    removePhotoBg = true,
                    cropMode = "fit",
                    mediaVersion = System.currentTimeMillis()
                )
                MediaWidgetRenderer.saveConfig(context, updated, activeWidgetId)
                mediaConfig = updated
                Toast.makeText(context, "Фон убран — остался главный объект", Toast.LENGTH_SHORT).show()
            } else {
                Toast.makeText(context, "Не удалось выделить объект на фото", Toast.LENGTH_SHORT).show()
            }
            isProcessing = false
        }
    }

    val photoPicker = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { uri: Uri? ->
        uri?.let {
            scope.launch {
                processStatusText = "Загрузка фото…"
                processProgress = -1f
                isProcessing = true
                val ok = withContext(Dispatchers.IO) {
                    MediaWidgetRenderer.savePhotoFromUri(context, it, activeWidgetId)
                }
                if (ok) {
                    val updated = mediaConfig.copy(
                        mediaType = "photo",
                        isPlaying = false,
                        removePhotoBg = false,
                        cropMode = "fill",
                        frameCount = 0,
                        videoDurationMs = 0L,
                        mediaVersion = System.currentTimeMillis()
                    )
                    MediaWidgetRenderer.saveConfig(context, updated, activeWidgetId)
                    mediaConfig = updated
                    Toast.makeText(context, "Фото загружено", Toast.LENGTH_SHORT).show()
                } else {
                    Toast.makeText(context, "Не удалось загрузить фото", Toast.LENGTH_SHORT).show()
                }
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
                    MediaWidgetRenderer.extractVideoFrames(
                        context = context,
                        uri = it,
                        widgetId = activeWidgetId,
                        onProgress = { p, saved, total ->
                            val now = SystemClock.elapsedRealtime()
                            if (now - lastUiUpdateMs >= 60L || saved == total) {
                                lastUiUpdateMs = now
                                mainHandler.post {
                                    processProgress = p
                                    processStatusText = "Кадр $saved / $total · 30 FPS"
                                }
                            }
                        }
                    )
                }
                if (result.frameCount > 0) {
                    val updated = mediaConfig.copy(
                        mediaType = "video",
                        isPlaying = true,
                        removePhotoBg = false,
                        cropMode = "fill",
                        frameCount = result.frameCount,
                        videoDurationMs = result.durationMs,
                        mediaVersion = System.currentTimeMillis()
                    )
                    MediaWidgetRenderer.saveConfig(context, updated, activeWidgetId)
                    mediaConfig = updated
                    Toast.makeText(context, "Видео готово (${result.frameCount} кадров, 30 FPS)", Toast.LENGTH_SHORT).show()
                } else {
                    Toast.makeText(context, result.error ?: "Ошибка загрузки видео", Toast.LENGTH_SHORT).show()
                }
                isProcessing = false
            }
        }
    }

    val speedPresets = listOf(0.25f, 0.5f, 0.75f, 1f, 1.5f, 2f, 3f, 4f)
    val isCutoutPhoto = mediaConfig.mediaType == "photo" && mediaConfig.removePhotoBg
    val previewBoxCorner = if (isCutoutPhoto) 26.dp else mediaConfig.cornerRadiusDp.dp

    Column(modifier = modifier.fillMaxWidth()) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(222.dp)
                .clip(RoundedCornerShape(previewBoxCorner))
                .border(1.dp, Color.White.copy(alpha = 0.1f), RoundedCornerShape(previewBoxCorner)),
            contentAlignment = Alignment.Center
        ) {
            TransparencyGrid(modifier = Modifier.fillMaxSize())

            val shown = currentBitmap
            if (shown != null && !shown.isRecycled) {
                Image(
                    bitmap = shown.asImageBitmap(),
                    contentDescription = "Предпросмотр фото/видео виджета",
                    modifier = Modifier
                        .fillMaxSize()
                        .then(
                            if (isCutoutPhoto) Modifier.padding(8.dp)
                            else Modifier.clip(RoundedCornerShape(previewBoxCorner))
                        ),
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
                Box(
                    modifier = Modifier.fillMaxSize().background(Color.Black.copy(alpha = 0.78f)),
                    contentAlignment = Alignment.Center
                ) {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        modifier = Modifier.padding(horizontal = 28.dp)
                    ) {
                        if (processProgress < 0f) {
                            CircularProgressIndicator(color = Color.White, strokeWidth = 2.dp, modifier = Modifier.size(28.dp))
                            Spacer(Modifier.height(10.dp))
                            Text(processStatusText, color = TextPrimary, fontSize = 13.sp, fontWeight = FontWeight.Medium)
                        } else {
                            Text(processStatusText, color = TextPrimary, fontSize = 13.sp, fontWeight = FontWeight.Medium)
                            Spacer(Modifier.height(12.dp))
                            Box(
                                modifier = Modifier.fillMaxWidth().height(4.dp).clip(CircleShape).background(Color.White.copy(alpha = 0.18f))
                            ) {
                                Box(
                                    modifier = Modifier.fillMaxWidth(processProgress.coerceIn(0.02f, 1f)).fillMaxHeight().clip(CircleShape).background(Color.White)
                                )
                            }
                        }
                    }
                }
            }
        }

        if (placedIds.size > 1) {
            Spacer(Modifier.height(8.dp))
            MultiWidgetInstanceBar(
                placedIds = placedIds,
                selectedId = activeWidgetId,
                labelForId = { idx, id ->
                    val cfg = MediaWidgetRenderer.loadConfig(context, id)
                    val tag = when {
                        cfg.mediaType == "video" -> "Видео"
                        cfg.mediaType == "photo" && cfg.removePhotoBg -> "Объект"
                        cfg.mediaType == "photo" -> "Фото"
                        else -> "Пусто"
                    }
                    "${idx + 1}. $tag"
                },
                onSelect = { if (!isProcessing) activeWidgetId = it }
            )
        }

        Spacer(Modifier.height(10.dp))

        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            ActionPill("Фото", mediaConfig.mediaType == "photo", Modifier.weight(0.9f)) {
                if (!isProcessing) photoPicker.launch("image/*")
            }
            ActionPill("Видео", mediaConfig.mediaType == "video", Modifier.weight(0.9f)) {
                if (!isProcessing) videoPicker.launch("video/*")
            }
            if (mediaConfig.mediaType == "photo") {
                ActionPill(
                    text = if (mediaConfig.removePhotoBg) "Вернуть фон" else "Убрать фон",
                    active = mediaConfig.removePhotoBg,
                    modifier = Modifier.weight(1.25f),
                    onClick = { togglePhotoBackground() }
                )
            } else if (mediaConfig.mediaType == "video" && mediaConfig.frameCount > 0) {
                ActionPill(
                    text = if (mediaConfig.isPlaying) "Пауза" else "Старт",
                    active = mediaConfig.isPlaying,
                    modifier = Modifier.weight(0.9f),
                    onClick = { mediaConfig = mediaConfig.copy(isPlaying = !mediaConfig.isPlaying) }
                )
            }
        }

        Spacer(Modifier.height(12.dp))

        Column(
            modifier = Modifier.weight(1f).verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            if (mediaConfig.mediaType == "video" && mediaConfig.frameCount > 0) {
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    InfoBadge("30 FPS")
                    InfoBadge("${String.format(Locale.US, "%.1f", mediaConfig.videoDurationMs / 1000f)} сек")
                    InfoBadge("${mediaConfig.frameCount} кадров")
                }
            }

            if (mediaConfig.mediaType == "photo") {
                MinimalSection {
                    MinimalSwitchRow("Убрать фон (только объект)", mediaConfig.removePhotoBg) { togglePhotoBackground() }
                    Text(
                        text = if (mediaConfig.removePhotoBg) {
                            "Фон удалён. На рабочем столе останется только главный объект поверх обоев."
                        } else {
                            "ИИ вырежет главный объект с фото и сделает фон виджета прозрачным."
                        },
                        color = TextMuted,
                        fontSize = 11.sp,
                        lineHeight = 16.sp
                    )
                }
            }

            if (mediaConfig.mediaType != "photo") {
                MinimalSection {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("Скорость видео", color = TextPrimary, fontSize = 14.sp, fontWeight = FontWeight.Medium)
                        Text(formatSpeed(mediaConfig.videoSpeed), color = Color.White, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        speedPresets.forEach { preset ->
                            val active = abs(mediaConfig.videoSpeed - preset) < 0.02f
                            Box(
                                modifier = Modifier
                                    .clip(CircleShape)
                                    .background(if (active) Color.White else SurfaceElevated)
                                    .border(1.dp, if (active) Color.White else Hairline, CircleShape)
                                    .clickable { mediaConfig = mediaConfig.copy(videoSpeed = preset) }
                                    .padding(horizontal = 12.dp, vertical = 6.dp)
                            ) {
                                Text(formatSpeed(preset), color = if (active) Color.Black else TextSecondary, fontSize = 12.sp, fontWeight = if (active) FontWeight.SemiBold else FontWeight.Medium)
                            }
                        }
                    }

                    Slider(
                        value = mediaConfig.videoSpeed,
                        onValueChange = {
                            val snapped = (it * 20f).roundToInt() / 20f
                            mediaConfig = mediaConfig.copy(videoSpeed = snapped.coerceIn(0.25f, 4.0f))
                        },
                        valueRange = 0.25f..4.0f,
                        colors = SliderDefaults.colors(
                            thumbColor = Color.White,
                            activeTrackColor = Color.White,
                            inactiveTrackColor = Color.White.copy(alpha = 0.14f)
                        )
                    )

                    Text("Вывод на рабочий стол всегда идёт в 30 кадров/с (без звука, до 15 сек).", color = TextMuted, fontSize = 11.sp, lineHeight = 16.sp)
                }
            }

            MinimalSection {
                if (!isCutoutPhoto) {
                    MinimalSlider("Скругление углов", "${mediaConfig.cornerRadiusDp.roundToInt()} dp", mediaConfig.cornerRadiusDp, 0f..90f) {
                        mediaConfig = mediaConfig.copy(cornerRadiusDp = it)
                    }
                    HorizontalDivider(color = Hairline, thickness = 1.dp)
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("Масштаб кадра", color = TextSecondary, fontSize = 13.sp)
                    Row(
                        modifier = Modifier.clip(RoundedCornerShape(10.dp)).background(SurfaceElevated).padding(3.dp),
                        horizontalArrangement = Arrangement.spacedBy(3.dp)
                    ) {
                        listOf("fill" to "Заполнить", "fit" to "Целиком").forEach { (mode, title) ->
                            val selected = mediaConfig.cropMode == mode
                            Box(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(8.dp))
                                    .background(if (selected) Color.White else Color.Transparent)
                                    .clickable { mediaConfig = mediaConfig.copy(cropMode = mode) }
                                    .padding(horizontal = 10.dp, vertical = 5.dp)
                            ) {
                                Text(title, color = if (selected) Color.Black else TextSecondary, fontSize = 11.sp, fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium)
                            }
                        }
                    }
                }

                if (mediaConfig.mediaType != "none") {
                    HorizontalDivider(color = Hairline, thickness = 1.dp)
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(12.dp))
                            .background(DangerTint.copy(alpha = 0.1f))
                            .border(1.dp, DangerTint.copy(alpha = 0.25f), RoundedCornerShape(12.dp))
                            .clickable {
                                MediaWidgetRenderer.clearAllMedia(context, activeWidgetId)
                                frameCache.evictAll()
                                val cleared = mediaConfig.copy(
                                    mediaType = "none",
                                    isPlaying = false,
                                    removePhotoBg = false,
                                    frameCount = 0,
                                    videoDurationMs = 0L,
                                    mediaVersion = System.currentTimeMillis()
                                )
                                MediaWidgetRenderer.saveConfig(context, cleared, activeWidgetId)
                                mediaConfig = cleared
                                currentBitmap = null
                                if (activeWidgetId <= 0) MediaWidgetProvider.updateAll(context)
                                else MediaWidgetProvider.updateWidgetById(context, activeWidgetId)
                                Toast.makeText(context, "Медиа удалено", Toast.LENGTH_SHORT).show()
                            }
                            .padding(vertical = 10.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text("Удалить фото / видео", color = DangerTint, fontSize = 13.sp, fontWeight = FontWeight.Medium)
                    }
                }
            }

            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(18.dp))
                    .background(SurfaceCard.copy(alpha = 0.6f))
                    .border(1.dp, Hairline, RoundedCornerShape(18.dp))
                    .padding(14.dp)
            ) {
                Text(
                    text = "Можно поставить сразу несколько разных виджетов «Фото/Видео» на рабочий стол — у каждого своё фото, вырезанный объект или видео 30 FPS.",
                    color = TextMuted,
                    fontSize = 12.sp,
                    lineHeight = 17.sp
                )
            }

            Spacer(Modifier.height(8.dp))
        }

        Box(modifier = Modifier.fillMaxWidth().padding(top = 10.dp, bottom = 14.dp)) {
            Button(
                onClick = {
                    MediaWidgetRenderer.saveConfig(context, mediaConfig, activeWidgetId)
                    if (activeWidgetId <= 0) MediaWidgetProvider.updateAll(context)
                    else MediaWidgetProvider.updateWidgetById(context, activeWidgetId)
                    val hasPlaced = MediaWidgetProvider.hasActiveWidgets(context)
                    val msg = when {
                        !hasPlaced -> "Сохранено! Добавь виджет «Basic Widget — Фото/Видео» на рабочий стол"
                        mediaConfig.mediaType == "video" && mediaConfig.isPlaying -> "Видеовиджет запущен (${formatSpeed(mediaConfig.videoSpeed)}, 30 FPS)"
                        mediaConfig.mediaType == "video" -> "Видеовиджет на паузе"
                        mediaConfig.mediaType == "photo" && mediaConfig.removePhotoBg -> "Объект без фона применён к виджету"
                        mediaConfig.mediaType == "photo" -> "Фото применено к виджету"
                        else -> "Настройки сохранены"
                    }
                    Toast.makeText(context, msg, Toast.LENGTH_LONG).show()
                },
                enabled = !isProcessing,
                modifier = Modifier.fillMaxWidth().height(54.dp),
                shape = RoundedCornerShape(18.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = Color.White,
                    contentColor = Color.Black,
                    disabledContainerColor = Color.White.copy(alpha = 0.35f),
                    disabledContentColor = Color.Black.copy(alpha = 0.6f)
                ),
                elevation = ButtonDefaults.buttonElevation(defaultElevation = 0.dp)
            ) {
                Text("Применить к виджету", fontSize = 15.sp, fontWeight = FontWeight.SemiBold, letterSpacing = (-0.2).sp)
            }
        }
    }
}

@Composable
private fun ScheduleWidgetSection(
    modifier: Modifier = Modifier,
    reloadVersion: Int,
    onGlobalReload: () -> Unit
) {
    val context = LocalContext.current

    val todayIndex = remember { ScheduleWidgetRenderer.getCurrentDayIndex() }
    var selectedDay by rememberSaveable { mutableIntStateOf(todayIndex) }
    var scheduleConfig by remember { mutableStateOf(ScheduleWidgetRenderer.loadConfig(context)) }
    var activeTab by remember { mutableIntStateOf(0) }
    var tickTrigger by remember { mutableIntStateOf(0) }

    LaunchedEffect(reloadVersion) {
        if (reloadVersion > 0) {
            scheduleConfig = ScheduleWidgetRenderer.loadConfig(context)
            tickTrigger++
        }
    }

    LaunchedEffect(Unit) {
        while (true) {
            delay(30_000L)
            tickTrigger++
        }
    }

    val previewBitmap = remember(scheduleConfig, selectedDay, tickTrigger) {
        ScheduleWidgetRenderer.render(
            context = context,
            width = 900,
            height = 560,
            cfg = scheduleConfig,
            radiusScale = 1f,
            dayIndex = selectedDay
        )
    }

    Column(modifier = modifier.fillMaxWidth()) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(190.dp)
                .clip(RoundedCornerShape(26.dp))
                .border(1.dp, Color.White.copy(alpha = 0.1f), RoundedCornerShape(26.dp)),
            contentAlignment = Alignment.Center
        ) {
            GlassPreviewBackdrop(modifier = Modifier.fillMaxSize())
            Image(
                bitmap = previewBitmap.asImageBitmap(),
                contentDescription = "Предпросмотр виджета расписания",
                modifier = Modifier.fillMaxSize().padding(10.dp),
                contentScale = ContentScale.Fit
            )
        }

        Spacer(Modifier.height(10.dp))

        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(5.dp)) {
            ScheduleWidgetRenderer.DAYS_SHORT.forEachIndexed { dayIdx, label ->
                val isWeekend = dayIdx >= 5
                val isSelected = selectedDay == dayIdx
                val isToday = todayIndex == dayIdx

                val bgColor by animateColorAsState(
                    targetValue = when {
                        isSelected && isWeekend -> WeekendRed
                        isSelected -> Color.White
                        isWeekend -> WeekendRed.copy(alpha = 0.14f)
                        else -> SurfaceCard
                    },
                    label = "dayBg"
                )
                val borderColor = when {
                    isSelected && isWeekend -> WeekendRed
                    isSelected -> Color.White
                    isWeekend -> WeekendRed.copy(alpha = 0.45f)
                    else -> Hairline
                }
                val txtColor by animateColorAsState(
                    targetValue = when {
                        isSelected && isWeekend -> Color.White
                        isSelected -> Color.Black
                        isWeekend -> WeekendRed
                        else -> TextSecondary
                    },
                    label = "dayTxt"
                )
                val dotColor = when {
                    isSelected && isWeekend -> Color.White
                    isSelected -> Color.Black
                    isWeekend -> WeekendRed
                    else -> Color.White.copy(alpha = 0.65f)
                }

                Column(
                    modifier = Modifier
                        .weight(1f)
                        .height(42.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .background(bgColor)
                        .border(1.dp, borderColor, RoundedCornerShape(12.dp))
                        .clickable { selectedDay = dayIdx },
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center
                ) {
                    Text(label, color = txtColor, fontSize = 12.sp, fontWeight = if (isSelected || isWeekend) FontWeight.SemiBold else FontWeight.Medium, maxLines = 1, softWrap = false)
                    if (isToday) {
                        Spacer(Modifier.height(2.dp))
                        Box(modifier = Modifier.size(4.dp).clip(CircleShape).background(dotColor))
                    }
                }
            }
        }

        Spacer(Modifier.height(10.dp))

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(16.dp))
                .background(SurfaceCard)
                .border(1.dp, Hairline, RoundedCornerShape(16.dp))
                .padding(4.dp),
            horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            listOf("События", "Шрифт", "Стиль").forEachIndexed { index, title ->
                val selected = activeTab == index
                val bgColor by animateColorAsState(targetValue = if (selected) Color.White else Color.Transparent, label = "schedTabBg")
                val txtColor by animateColorAsState(targetValue = if (selected) Color.Black else TextSecondary, label = "schedTabTxt")
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .clip(RoundedCornerShape(12.dp))
                        .background(bgColor)
                        .clickable { activeTab = index }
                        .padding(vertical = 9.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(title, color = txtColor, fontSize = 12.sp, fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium)
                }
            }
        }

        Spacer(Modifier.height(12.dp))

        Column(
            modifier = Modifier.weight(1f).verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            when (activeTab) {
                0 -> ScheduleEventsTab(scheduleConfig, selectedDay) { scheduleConfig = it }
                1 -> ScheduleFontTab(scheduleConfig) { scheduleConfig = it }
                2 -> ScheduleStyleTab(
                    config = scheduleConfig,
                    onUpdate = { scheduleConfig = it },
                    onSyncGlassStyle = {
                        ScheduleWidgetRenderer.saveConfig(context, scheduleConfig)
                        applyUnifiedGlassStyle(
                            context = context,
                            rectColor = scheduleConfig.rectColor,
                            glassAlpha = scheduleConfig.glassAlpha,
                            cornerRadiusDp = scheduleConfig.cornerRadiusDp,
                            textColor = scheduleConfig.textColor,
                            timeColor = scheduleConfig.timeColor,
                            textFontId = scheduleConfig.textFontId,
                            timeFontId = scheduleConfig.timeFontId,
                            textWeight = scheduleConfig.textWeight,
                            timeWeight = scheduleConfig.timeWeight,
                            textItalic = scheduleConfig.textItalic,
                            timeItalic = scheduleConfig.timeItalic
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
                    ScheduleWidgetRenderer.saveConfig(context, scheduleConfig)
                    ScheduleWidgetProvider.updateAll(context)
                    val todayShort = ScheduleWidgetRenderer.DAYS_SHORT[ScheduleWidgetRenderer.getCurrentDayIndex()]
                    val msg = if (ScheduleWidgetProvider.hasActiveWidgets(context)) {
                        "Расписание сохранено (на виджете — $todayShort)"
                    } else {
                        "Сохранено! Добавь виджет «Basic Widget — Расписание» на рабочий стол"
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
private fun ReminderWidgetSection(
    modifier: Modifier = Modifier,
    reloadVersion: Int,
    onGlobalReload: () -> Unit
) {
    val context = LocalContext.current

    var reminderConfig by remember { mutableStateOf(ReminderWidgetRenderer.loadConfig(context)) }
    var activeTab by remember { mutableIntStateOf(0) }
    var nowMs by remember { mutableLongStateOf(System.currentTimeMillis()) }
    var notifGranted by remember { mutableStateOf(hasNotificationPermission(context)) }

    LaunchedEffect(reloadVersion) {
        if (reloadVersion > 0) {
            reminderConfig = ReminderWidgetRenderer.loadConfig(context)
            nowMs = System.currentTimeMillis()
        }
    }

    val notifPermLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        notifGranted = granted || hasNotificationPermission(context)
        if (notifGranted) Toast.makeText(context, "Пуш-уведомления включены", Toast.LENGTH_SHORT).show()
    }

    LaunchedEffect(Unit) {
        while (true) {
            delay(15_000L)
            nowMs = System.currentTimeMillis()
            ReminderWidgetProvider.processDueReminders(context)
            reminderConfig = ReminderWidgetRenderer.loadConfig(context)
        }
    }

    val previewBitmap = remember(reminderConfig, nowMs) {
        ReminderWidgetRenderer.render(
            context = context,
            width = 900,
            height = 360,
            cfg = reminderConfig,
            radiusScale = 1f,
            nowMs = nowMs
        )
    }

    fun persistAndSync(updated: ReminderWidgetConfig) {
        reminderConfig = updated
        ReminderWidgetRenderer.saveConfig(context, updated)
        ReminderWidgetProvider.updateAll(context)
        try { CalendarWidgetProvider.updateAll(context) } catch (_: Throwable) {}
        nowMs = System.currentTimeMillis()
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
            GlassPreviewBackdrop(modifier = Modifier.fillMaxSize())
            Image(
                bitmap = previewBitmap.asImageBitmap(),
                contentDescription = "Предпросмотр виджета напоминаний",
                modifier = Modifier.fillMaxSize().padding(12.dp),
                contentScale = ContentScale.Fit
            )
        }

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU && !notifGranted) {
            Spacer(Modifier.height(10.dp))
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(14.dp))
                    .background(StatusAmber.copy(alpha = 0.12f))
                    .border(1.dp, StatusAmber.copy(alpha = 0.35f), RoundedCornerShape(14.dp))
                    .clickable { notifPermLauncher.launch(Manifest.permission.POST_NOTIFICATIONS) }
                    .padding(horizontal = 14.dp, vertical = 10.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("Разрешите пуш-уведомления для напоминаний", color = TextPrimary, fontSize = 12.sp, modifier = Modifier.weight(1f))
                Text("Включить", color = StatusAmber, fontSize = 12.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.padding(start = 8.dp))
            }
        }

        Spacer(Modifier.height(10.dp))

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(16.dp))
                .background(SurfaceCard)
                .border(1.dp, Hairline, RoundedCornerShape(16.dp))
                .padding(4.dp),
            horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            listOf("Список", "Шрифт", "Стиль").forEachIndexed { index, title ->
                val selected = activeTab == index
                val bgColor by animateColorAsState(targetValue = if (selected) Color.White else Color.Transparent, label = "remTabBg")
                val txtColor by animateColorAsState(targetValue = if (selected) Color.Black else TextSecondary, label = "remTabTxt")
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .clip(RoundedCornerShape(12.dp))
                        .background(bgColor)
                        .clickable { activeTab = index }
                        .padding(vertical = 9.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(title, color = txtColor, fontSize = 12.sp, fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium)
                }
            }
        }

        Spacer(Modifier.height(12.dp))

        Column(
            modifier = Modifier.weight(1f).verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            when (activeTab) {
                0 -> ReminderListTab(config = reminderConfig, nowMs = nowMs, onPersist = { persistAndSync(it) })
                1 -> ReminderFontTab(reminderConfig) { reminderConfig = it }
                2 -> ReminderStyleTab(
                    config = reminderConfig,
                    onUpdate = { reminderConfig = it },
                    onSyncGlassStyle = {
                        ReminderWidgetRenderer.saveConfig(context, reminderConfig)
                        applyUnifiedGlassStyle(
                            context = context,
                            rectColor = reminderConfig.rectColor,
                            glassAlpha = reminderConfig.glassAlpha,
                            cornerRadiusDp = reminderConfig.cornerRadiusDp,
                            textColor = reminderConfig.textColor,
                            timeColor = reminderConfig.timeColor,
                            textFontId = reminderConfig.textFontId,
                            timeFontId = reminderConfig.timeFontId,
                            textWeight = reminderConfig.textWeight,
                            timeWeight = reminderConfig.timeWeight,
                            textItalic = reminderConfig.textItalic,
                            timeItalic = reminderConfig.timeItalic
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
                    persistAndSync(reminderConfig)
                    val msg = if (ReminderWidgetProvider.hasActiveWidgets(context)) {
                        "Виджет напоминаний обновлён"
                    } else {
                        "Сохранено! Добавь виджет «Basic Widget — Напоминания» на рабочий стол"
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

    var config by remember(activeWidgetId, reloadVersion) {
        mutableStateOf(ChecklistWidgetRenderer.loadConfig(context, activeWidgetId))
    }
    var activeTab by remember { mutableIntStateOf(0) }

    val previewBitmap = remember(config) {
        ChecklistWidgetRenderer.render(
            context = context,
            width = 900,
            height = 560,
            widthDp = 270f,
            heightDp = 168f,
            cfg = config
        )
    }

    fun persistAndSync(updated: ChecklistWidgetConfig) {
        config = updated
        ChecklistWidgetRenderer.saveConfig(context, updated, activeWidgetId)
        if (activeWidgetId <= 0) ChecklistWidgetProvider.updateAll(context)
        else ChecklistWidgetProvider.updateWidgetById(context, activeWidgetId)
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
            Image(
                bitmap = previewBitmap.asImageBitmap(),
                contentDescription = "Предпросмотр виджета чек-листа",
                modifier = Modifier.fillMaxSize().padding(10.dp),
                contentScale = ContentScale.Fit
            )
        }

        if (placedIds.size > 1) {
            Spacer(Modifier.height(8.dp))
            MultiWidgetInstanceBar(
                placedIds = placedIds,
                selectedId = activeWidgetId,
                labelForId = { idx, id ->
                    val title = ChecklistWidgetRenderer.loadConfig(context, id).title.trim()
                    if (title.isNotEmpty()) "${idx + 1}. $title" else "Чек-лист ${idx + 1}"
                },
                onSelect = { activeWidgetId = it }
            )
        }

        Spacer(Modifier.height(10.dp))

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(16.dp))
                .background(SurfaceCard)
                .border(1.dp, Hairline, RoundedCornerShape(16.dp))
                .padding(4.dp),
            horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            listOf("Задачи", "Шрифт", "Стиль").forEachIndexed { index, title ->
                val selected = activeTab == index
                val bgColor by animateColorAsState(targetValue = if (selected) Color.White else Color.Transparent, label = "chkTabBg")
                val txtColor by animateColorAsState(targetValue = if (selected) Color.Black else TextSecondary, label = "chkTabTxt")
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .clip(RoundedCornerShape(12.dp))
                        .background(bgColor)
                        .clickable { activeTab = index }
                        .padding(vertical = 9.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(title, color = txtColor, fontSize = 12.sp, fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium)
                }
            }
        }

        Spacer(Modifier.height(12.dp))

        Column(
            modifier = Modifier.weight(1f).verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            when (activeTab) {
                0 -> ChecklistTasksTab(config = config, onUpdate = { config = it }, onPersist = { persistAndSync(it) })
                1 -> ChecklistFontTab(config) { config = it }
                2 -> ChecklistStyleTab(
                    config = config,
                    onUpdate = { config = it },
                    onSyncGlassStyle = {
                        ChecklistWidgetRenderer.saveConfig(context, config, activeWidgetId)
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
                    val msg = if (ChecklistWidgetProvider.hasActiveWidgets(context)) {
                        "Виджет чек-листа обновлён"
                    } else {
                        "Сохранено! Добавь виджет «Basic Widget — Чек-лист» на рабочий стол"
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
private fun CalendarWidgetSection(
    modifier: Modifier = Modifier,
    reloadVersion: Int,
    onGlobalReload: () -> Unit
) {
    val context = LocalContext.current

    var config by remember { mutableStateOf(CalendarWidgetRenderer.loadConfig(context)) }
    var activeTab by remember { mutableIntStateOf(0) }

    LaunchedEffect(reloadVersion) {
        if (reloadVersion > 0) config = CalendarWidgetRenderer.loadConfig(context)
    }

    val targetCal = remember(config.monthOffset) { CalendarWidgetRenderer.getTargetMonthCalendar(config.monthOffset) }
    val monthTitle = remember(targetCal) { CalendarWidgetRenderer.formatMonthTitle(targetCal) }

    val previewBitmap = remember(config, reloadVersion) {
        CalendarWidgetRenderer.render(
            context = context,
            width = 900,
            height = 680,
            widthDp = 280f,
            heightDp = 212f,
            cfg = config
        )
    }

    Column(modifier = modifier.fillMaxWidth()) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(206.dp)
                .clip(RoundedCornerShape(26.dp))
                .border(1.dp, Color.White.copy(alpha = 0.1f), RoundedCornerShape(26.dp)),
            contentAlignment = Alignment.Center
        ) {
            GlassPreviewBackdrop(modifier = Modifier.fillMaxSize())
            Image(
                bitmap = previewBitmap.asImageBitmap(),
                contentDescription = "Предпросмотр виджета календаря",
                modifier = Modifier.fillMaxSize().padding(10.dp),
                contentScale = ContentScale.Fit
            )
        }

        Spacer(Modifier.height(10.dp))

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .size(38.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .background(SurfaceCard)
                    .border(1.dp, Hairline, RoundedCornerShape(12.dp))
                    .clickable { config = config.copy(monthOffset = (config.monthOffset - 1).coerceIn(-120, 120)) },
                contentAlignment = Alignment.Center
            ) {
                Text("‹", color = TextPrimary, fontSize = 19.sp, fontWeight = FontWeight.Medium)
            }

            Box(
                modifier = Modifier
                    .weight(1f)
                    .height(38.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .background(SurfaceCard)
                    .border(
                        1.dp,
                        if (config.monthOffset != 0) Color(config.accentColor).copy(alpha = 0.45f) else Hairline,
                        RoundedCornerShape(12.dp)
                    )
                    .clickable { if (config.monthOffset != 0) config = config.copy(monthOffset = 0) },
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = if (config.monthOffset == 0) monthTitle else "$monthTitle · Сегодня",
                    color = TextPrimary,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }

            Box(
                modifier = Modifier
                    .size(38.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .background(SurfaceCard)
                    .border(1.dp, Hairline, RoundedCornerShape(12.dp))
                    .clickable { config = config.copy(monthOffset = (config.monthOffset + 1).coerceIn(-120, 120)) },
                contentAlignment = Alignment.Center
            ) {
                Text("›", color = TextPrimary, fontSize = 19.sp, fontWeight = FontWeight.Medium)
            }
        }

        Spacer(Modifier.height(10.dp))

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(16.dp))
                .background(SurfaceCard)
                .border(1.dp, Hairline, RoundedCornerShape(16.dp))
                .padding(4.dp),
            horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            listOf("Опции", "Шрифт", "Стиль").forEachIndexed { index, title ->
                val selected = activeTab == index
                val bgColor by animateColorAsState(targetValue = if (selected) Color.White else Color.Transparent, label = "calTabBg")
                val txtColor by animateColorAsState(targetValue = if (selected) Color.Black else TextSecondary, label = "calTabTxt")
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .clip(RoundedCornerShape(12.dp))
                        .background(bgColor)
                        .clickable { activeTab = index }
                        .padding(vertical = 9.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(title, color = txtColor, fontSize = 12.sp, fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium)
                }
            }
        }

        Spacer(Modifier.height(12.dp))

        Column(
            modifier = Modifier.weight(1f).verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            when (activeTab) {
                0 -> CalendarOptionsTab(config) { config = it }
                1 -> SingleCyrillicFontTab(
                    fontId = config.fontId,
                    weight = config.fontWeight,
                    italic = config.fontItalic,
                    sampleText = "31 дек",
                    onSelectFont = { config = config.copy(fontId = it) },
                    onSelectWeight = { config = config.copy(fontWeight = it) },
                    onToggleItalic = { config = config.copy(fontItalic = it) }
                )
                2 -> CalendarStyleTab(
                    config = config,
                    onUpdate = { config = it },
                    onSyncGlassStyle = {
                        CalendarWidgetRenderer.saveConfig(context, config)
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
                    CalendarWidgetRenderer.saveConfig(context, config)
                    CalendarWidgetProvider.updateAll(context)
                    val msg = if (CalendarWidgetProvider.hasActiveWidgets(context)) {
                        "Виджет календаря обновлён"
                    } else {
                        "Сохранено! Добавь виджет «Basic Widget — Календарь» на рабочий стол"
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
private fun CalendarOptionsTab(
    config: CalendarWidgetConfig,
    onUpdate: (CalendarWidgetConfig) -> Unit
) {
    MinimalSection {
        MinimalSwitchRow("Точки на датах с напоминаниями", config.showReminderDots) { onUpdate(config.copy(showReminderDots = it)) }
        HorizontalDivider(color = Hairline, thickness = 1.dp)
        MinimalSwitchRow("Дни соседних месяцев", config.showOtherMonthDays) { onUpdate(config.copy(showOtherMonthDays = it)) }
    }

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(18.dp))
            .background(SurfaceCard.copy(alpha = 0.6f))
            .border(1.dp, Hairline, RoundedCornerShape(18.dp))
            .padding(14.dp)
    ) {
        Text(
            text = "На рабочем столе стрелки ‹ и › листают месяцы, а нажатие по названию месяца мгновенно возвращает к сегодняшней дате.",
            color = TextMuted,
            fontSize = 12.sp,
            lineHeight = 17.sp
        )
    }
}

@Composable
private fun CalendarStyleTab(
    config: CalendarWidgetConfig,
    onUpdate: (CalendarWidgetConfig) -> Unit,
    onSyncGlassStyle: () -> Unit
) {
    val glassPalette = listOf(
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

    val textPalette = listOf(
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

    MinimalSection {
        ColorSwatchRow("Цвет окна (стекла)", glassPalette, config.rectColor) { onUpdate(config.copy(rectColor = it)) }
        MinimalSlider("Плотность стекла", "${(config.glassAlpha * 100).roundToInt()}%", config.glassAlpha, 0.06f..0.80f) { onUpdate(config.copy(glassAlpha = it)) }
        MinimalSlider("Скругление углов", "${config.cornerRadiusDp.roundToInt()} dp", config.cornerRadiusDp, 4f..36f) { onUpdate(config.copy(cornerRadiusDp = it)) }
    }

    MinimalSection {
        ColorSwatchRow("Цвет чисел и заголовка", textPalette, config.textColor) { onUpdate(config.copy(textColor = it)) }
        HorizontalDivider(color = Hairline, thickness = 1.dp)
        ColorSwatchRow(
            label = "Цвет выходных (Сб, Вс)",
            palette = listOf(
                AndroidColor.parseColor("#FF4554"),
                AndroidColor.parseColor("#FB7185"),
                AndroidColor.parseColor("#F59E0B"),
                AndroidColor.parseColor("#A78BFA"),
