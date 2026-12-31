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
                        text = "Сохраняет все 12 виджетов: часы, стиль стекла, шрифты, расписание на 7 дней, напоминания, все копии чек-листа и отсчёта, календарь, заряд, музыку, погоду, привычки и цели шагов/воды.",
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
                        text = "Для точного хода часов, автосброса привычек, воды и расписания в 00:00, обновления погоды, пуш-уведомлений и видеовиджета (30 FPS) нужны разрешения:",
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
                contentDescription = "Предпросмотр трекера привычек",
                modifier = Modifier
                    .fillMaxSize()
                    .padding(10.dp),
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
                val bgColor by animateColorAsState(
                    targetValue = if (selected) Color.White else Color.Transparent,
                    label = "habTabBg"
                )
                val txtColor by animateColorAsState(
                    targetValue = if (selected) Color.Black else TextSecondary,
                    label = "habTabTxt"
                )
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .clip(RoundedCornerShape(12.dp))
                        .background(bgColor)
                        .clickable { activeTab = index }
                        .padding(vertical = 9.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = title,
                        color = txtColor,
                        fontSize = 12.sp,
                        fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium
                    )
                }
            }
        }

        Spacer(Modifier.height(12.dp))

        Column(
            modifier = Modifier
                .weight(1f)
                .verticalScroll(rememberScrollState()),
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

        Box(
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = 10.dp, bottom = 14.dp)
        ) {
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
                modifier = Modifier
                    .fillMaxWidth()
                    .height(54.dp),
                shape = RoundedCornerShape(18.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = Color.White,
                    contentColor = Color.Black
                ),
                elevation = ButtonDefaults.buttonElevation(defaultElevation = 0.dp)
            ) {
                Text(
                    text = "Применить к виджету",
                    fontSize = 15.sp,
                    fontWeight = FontWeight.SemiBold,
                    letterSpacing = (-0.2).sp
                )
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

    MinimalSection {
        Text("Заголовок карточки", color = TextSecondary, fontSize = 12.sp)
        MinimalTextInput(config.title, "Привычки", Modifier.fillMaxWidth()) { onUpdate(config.copy(title = it)) }

        HorizontalDivider(color = Hairline, thickness = 1.dp)

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            MinimalTextInput(draftName, "Новая привычка (напр. Спорт, Чтение)…", Modifier.weight(1f)) { draftName = it }
            Box(
                modifier = Modifier
                    .size(42.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .background(Color.White)
                    .clickable {
                        val clean = draftName.trim()
                        if (clean.isEmpty()) {
                            Toast.makeText(context, "Введите название привычки", Toast.LENGTH_SHORT).show()
                            return@clickable
                        }
                        if (config.items.size >= HabitsWidgetRenderer.MAX_VISIBLE_HABITS) {
                            Toast.makeText(context, "Максимум ${HabitsWidgetRenderer.MAX_VISIBLE_HABITS} привычек на виджете", Toast.LENGTH_SHORT).show()
                            return@clickable
                        }
                        val nextId = maxOf(System.currentTimeMillis(), (config.items.maxOfOrNull { it.id } ?: 0L) + 1L)
                        onPersist(config.copy(items = config.items + HabitItem(id = nextId, name = clean)))
                        draftName = ""
                    },
                contentAlignment = Alignment.Center
            ) {
                Text("+", color = Color.Black, fontSize = 20.sp, fontWeight = FontWeight.SemiBold)
            }
        }

        val doneToday = config.items.count { HabitsWidgetRenderer.isDoneToday(it, today) }
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = "Список (${config.items.size} / ${HabitsWidgetRenderer.MAX_VISIBLE_HABITS})",
                color = TextSecondary,
                fontSize = 12.sp
            )
            if (config.items.isNotEmpty()) {
                Text(
                    text = "Сегодня: $doneToday/${config.items.size}",
                    color = StatusGreen,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Medium
                )
            }
        }

        if (config.items.isEmpty()) {
            Text(
                text = "Добавьте привычки — на рабочем столе их можно будет отмечать галочкой в одно касание, а серия (стрик) будет расти сама.",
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
                                val nextItems = config.items.map { h ->
                                    if (h.id == item.id) {
                                        val nextDates = h.completedDates.toMutableSet()
                                        if (today in nextDates) nextDates.remove(today) else nextDates.add(today)
                                        h.copy(completedDates = nextDates)
                                    } else h
                                }
                                onPersist(config.copy(items = nextItems))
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
                                text = if (streak > 0) "Серия: $streak дн." else "Серия: 0 дн.",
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
                                .clickable {
                                    onPersist(config.copy(items = config.items.filterNot { it.id == item.id }))
                                },
                            contentAlignment = Alignment.Center
                        ) {
                            Text("×", color = TextSecondary, fontSize = 15.sp, fontWeight = FontWeight.Medium)
                        }
                    }
                }
            }
        }

        HorizontalDivider(color = Hairline, thickness = 1.dp)

        MinimalSwitchRow(
            title = "Мини-точки прогресса за 7 дней",
            checked = config.showWeekDots,
            onCheckedChange = { onPersist(config.copy(showWeekDots = it)) }
        )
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
            text = "В 00:00 галочки нового дня сбрасываются автоматически, а накопленный стрик и точки за неделю сохраняются.",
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
            label = "Цвет стрика (огня)",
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

    LaunchedEffect(Unit) {
        if (activityGranted && hasSensor) {
            StepsWaterWidgetProvider.syncStepsFromSensor(context) {
                dailyState = StepsWaterWidgetRenderer.loadTodayState(context)
            }
        }
    }

    val previewBitmap = remember(config, dailyState) {
        StepsWaterWidgetRenderer.render(
            context = context,
            width = 900,
            height = 500,
            widthDp = 260f,
            heightDp = 152f,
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
                modifier = Modifier
                    .fillMaxSize()
                    .padding(10.dp),
                contentScale = ContentScale.Fit
            )
        }

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q && hasSensor && config.mode != "water" && !activityGranted) {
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
                Text(
                    text = "Разрешите «Физическая активность» для подсчёта шагов",
                    color = TextPrimary,
                    fontSize = 12.sp,
                    modifier = Modifier.weight(1f)
                )
                Text(
                    text = "Включить",
                    color = StatusAmber,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.padding(start = 8.dp)
                )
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
                val bgColor by animateColorAsState(
                    targetValue = if (selected) Color.White else Color.Transparent,
                    label = "swTabBg"
                )
                val txtColor by animateColorAsState(
                    targetValue = if (selected) Color.Black else TextSecondary,
                    label = "swTabTxt"
                )
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .clip(RoundedCornerShape(12.dp))
                        .background(bgColor)
                        .clickable { activeTab = index }
                        .padding(vertical = 9.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = title,
                        color = txtColor,
                        fontSize = 12.sp,
                        fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium
                    )
                }
            }
        }

        Spacer(Modifier.height(12.dp))

        Column(
            modifier = Modifier
                .weight(1f)
                .verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            when (activeTab) {
                0 -> StepsWaterGoalsTab(
                    config = config,
                    dailyState = dailyState,
                    hasSensor = hasSensor,
                    onUpdate = { config = it },
                    onWaterDelta = { delta ->
                        dailyState = StepsWaterWidgetRenderer.addWater(context, delta)
                        StepsWaterWidgetProvider.updateAll(context)
                    },
                    onWaterReset = {
                        dailyState = StepsWaterWidgetRenderer.resetWaterToday(context)
                        StepsWaterWidgetProvider.updateAll(context)
                    },
                    onSyncSteps = {
                        StepsWaterWidgetProvider.syncStepsFromSensor(context) {
                            dailyState = StepsWaterWidgetRenderer.loadTodayState(context)
                            StepsWaterWidgetProvider.updateAll(context)
                        }
                        Toast.makeText(context, "Шаги синхронизированы", Toast.LENGTH_SHORT).show()
                    }
                )
                1 -> SingleCyrillicFontTab(
                    fontId = config.fontId,
                    weight = config.fontWeight,
                    italic = config.fontItalic,
                    sampleText = "2 л",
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

        Box(
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = 10.dp, bottom = 14.dp)
        ) {
            Button(
                onClick = {
                    StepsWaterWidgetRenderer.saveConfig(context, config)
                    StepsWaterWidgetProvider.updateAll(context)
                    val msg = if (StepsWaterWidgetProvider.hasActiveWidgets(context)) {
                        "Виджет «Шаги/Вода» обновлён"
                    } else {
                        "Сохранено! Добавь виджет «Basic Widget — Шаги/Вода» на рабочий стол"
                    }
                    Toast.makeText(context, msg, Toast.LENGTH_LONG).show()
                },
                modifier = Modifier
                    .fillMaxWidth()
                    .height(54.dp),
                shape = RoundedCornerShape(18.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = Color.White,
                    contentColor = Color.Black
                ),
                elevation = ButtonDefaults.buttonElevation(defaultElevation = 0.dp)
            ) {
                Text(
                    text = "Применить к виджету",
                    fontSize = 15.sp,
                    fontWeight = FontWeight.SemiBold,
                    letterSpacing = (-0.2).sp
                )
            }
        }
    }
}

@Composable
private fun StepsWaterGoalsTab(
    config: StepsWaterConfig,
    dailyState: StepsWaterDailyState,
    hasSensor: Boolean,
    onUpdate: (StepsWaterConfig) -> Unit,
    onWaterDelta: (Int) -> Unit,
    onWaterReset: () -> Unit,
    onSyncSteps: () -> Unit
) {
    MinimalSection {
        Text("Режим виджета", color = TextSecondary, fontSize = 12.sp)
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            listOf(
                "both" to "Шаги + Вода",
                "water" to "Только Вода",
                "steps" to "Только Шаги"
            ).forEach { (modeId, label) ->
                val active = config.mode == modeId
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .clip(RoundedCornerShape(12.dp))
                        .background(if (active) Color.White else SurfaceElevated)
                        .border(1.dp, if (active) Color.White else Hairline, RoundedCornerShape(12.dp))
                        .clickable { onUpdate(config.copy(mode = modeId)) }
                        .padding(vertical = 9.dp, horizontal = 4.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = label,
                        color = if (active) Color.Black else TextSecondary,
                        fontSize = 11.sp,
                        fontWeight = if (active) FontWeight.SemiBold else FontWeight.Medium,
                        maxLines = 1
                    )
                }
            }
        }

        if (config.mode != "steps") {
            HorizontalDivider(color = Hairline, thickness = 1.dp)
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column {
                    Text("Вода сегодня", color = TextSecondary, fontSize = 12.sp)
                    Text(
                        text = "${StepsWaterWidgetRenderer.formatWaterAmount(dailyState.waterMl)} из ${StepsWaterWidgetRenderer.formatWaterAmount(config.waterGoalMl)}",
                        color = TextPrimary,
                        fontSize = 14.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                }
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(10.dp))
                            .background(SurfaceElevated)
                            .border(1.dp, Hairline, RoundedCornerShape(10.dp))
                            .clickable { onWaterDelta(-config.waterStepMl) }
                            .padding(horizontal = 12.dp, vertical = 7.dp)
                    ) {
                        Text("−", color = TextPrimary, fontSize = 13.sp, fontWeight = FontWeight.Bold)
                    }
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(10.dp))
                            .background(Color.White)
                            .clickable { onWaterDelta(config.waterStepMl) }
                            .padding(horizontal = 11.dp, vertical = 7.dp)
                    ) {
                        Text("+${config.waterStepMl}", color = Color.Black, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                    }
                    if (dailyState.waterMl > 0) {
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(10.dp))
                                .background(DangerTint.copy(alpha = 0.12f))
                                .clickable(onClick = onWaterReset)
                                .padding(horizontal = 9.dp, vertical = 7.dp)
                        ) {
                            Text("0", color = DangerTint, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                        }
                    }
                }
            }
        }

        if (config.mode != "water") {
            HorizontalDivider(color = Hairline, thickness = 1.dp)
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column {
                    Text("Шаги сегодня", color = TextSecondary, fontSize = 12.sp)
                    Text(
                        text = "${StepsWaterWidgetRenderer.formatStepsNumber(dailyState.stepsToday)} из ${StepsWaterWidgetRenderer.formatStepsNumber(config.stepsGoal)}",
                        color = TextPrimary,
                        fontSize = 14.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                }
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(10.dp))
                        .background(SurfaceElevated)
                        .border(1.dp, Hairline, RoundedCornerShape(10.dp))
                        .clickable(enabled = hasSensor, onClick = onSyncSteps)
                        .padding(horizontal = 11.dp, vertical = 7.dp)
                ) {
                    Text(
                        text = if (hasSensor) "Обновить" else "Нет датчика",
                        color = if (hasSensor) TextPrimary else TextMuted,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Medium
                    )
                }
            }
        }
    }

    if (config.mode != "steps") {
        MinimalSection {
            MinimalSlider(
                label = "Цель воды в день",
                valueText = StepsWaterWidgetRenderer.formatWaterAmount(config.waterGoalMl),
                value = config.waterGoalMl.toFloat(),
                range = 500f..5000f,
                onValueChange = {
                    val snapped = ((it / 100f).roundToInt() * 100).coerceIn(500, 5000)
                    onUpdate(config.copy(waterGoalMl = snapped))
                }
            )

            Text("Порция по кнопке «+»", color = TextSecondary, fontSize = 12.sp)
            Row(
                modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                listOf(150, 200, 250, 300, 350, 500).forEach { step ->
                    val active = config.waterStepMl == step
                    Box(
                        modifier = Modifier
                            .clip(CircleShape)
                            .background(if (active) Color.White else SurfaceElevated)
                            .border(1.dp, if (active) Color.White else Hairline, CircleShape)
                            .clickable { onUpdate(config.copy(waterStepMl = step)) }
                            .padding(horizontal = 11.dp, vertical = 6.dp)
                    ) {
                        Text(
                            text = "+$step мл",
                            color = if (active) Color.Black else TextSecondary,
                            fontSize = 11.sp,
                            fontWeight = if (active) FontWeight.SemiBold else FontWeight.Medium
                        )
                    }
                }
            }
        }
    }

    if (config.mode != "water") {
        MinimalSection {
            MinimalSlider(
                label = "Цель шагов в день",
                valueText = StepsWaterWidgetRenderer.formatStepsNumber(config.stepsGoal),
                value = config.stepsGoal.toFloat(),
                range = 2000f..20000f,
                onValueChange = {
                    val snapped = ((it / 500f).roundToInt() * 500).coerceIn(2000, 20000)
                    onUpdate(config.copy(stepsGoal = snapped))
                }
            )
            Row(
                modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                listOf(5000, 8000, 10000, 12000, 15000).forEach { goal ->
                    val active = config.stepsGoal == goal
                    Box(
                        modifier = Modifier
                            .clip(CircleShape)
                            .background(if (active) Color.White else SurfaceElevated)
                            .border(1.dp, if (active) Color.White else Hairline, CircleShape)
                            .clickable { onUpdate(config.copy(stepsGoal = goal)) }
                            .padding(horizontal = 11.dp, vertical = 6.dp)
                    ) {
                        Text(
                            text = "${goal / 1000}к",
                            color = if (active) Color.Black else TextSecondary,
                            fontSize = 11.sp,
                            fontWeight = if (active) FontWeight.SemiBold else FontWeight.Medium
                        )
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
            text = "На рабочем столе: кнопки «−» и «+» меняют воду в одно касание, нажатие по бейджу «Шаги · %» обновляет шагомер, а в 00:00 дневной прогресс сбрасывается.",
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
        AndroidColor.parseColor("#
