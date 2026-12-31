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
    "basic_music_widget"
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
}

private fun exportBackupJson(context: Context): String {
    val root = JSONObject()
    root.put("app", "BasicWidget")
    root.put("version", 5)
    root.put("exportedAt", System.currentTimeMillis())
    val prefsObj = JSONObject()
    for (prefName in BACKUP_PREF_NAMES) {
        val entries = context.getSharedPreferences(prefName, Context.MODE_PRIVATE).all
        val sectionObj = JSONObject()
        for ((k, v) in entries) {
            if (v == null) continue
            val item = JSONObject()
            when (v) {
                is Boolean -> {
                    item.put("t", "b")
                    item.put("v", v)
                }
                is Int -> {
                    item.put("t", "i")
                    item.put("v", v)
                }
                is Long -> {
                    item.put("t", "l")
                    item.put("v", v)
                }
                is Float -> {
                    item.put("t", "f")
                    item.put("v", v.toDouble())
                }
                is String -> {
                    item.put("t", "s")
                    item.put("v", v)
                }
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

    try { ScheduleWidgetProvider.updateAll(context) } catch (_: Throwable) {}
    try { ReminderWidgetProvider.updateAll(context) } catch (_: Throwable) {}
    try { ChecklistWidgetProvider.updateAll(context) } catch (_: Throwable) {}
    try { CountdownWidgetProvider.updateAll(context) } catch (_: Throwable) {}
    try { CalendarWidgetProvider.updateAll(context) } catch (_: Throwable) {}
    try { BatteryWidgetProvider.updateAll(context) } catch (_: Throwable) {}
    try { MusicWidgetProvider.updateAll(context) } catch (_: Throwable) {}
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
        // Минималистичная шапка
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

        // Прокручиваемый переключатель всех 9 независимых разделов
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
                8 to "Музыка"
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
            else -> MusicWidgetSection(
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
                        text = "Сохраняет все 9 виджетов: часы, стиль стекла, шрифты, расписание на 7 дней, напоминания, все копии чек-листа и отсчёта, календарь, заряд и музыку.",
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
                        text = "Для точного хода часов, смены расписания, календаря и отсчёта в 00:00, пуш-уведомлений и видеовиджета (30 FPS) нужны разрешения:",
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
                Box(
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .padding(12.dp)
                ) {
                    OverlayPill(
                        text = "Убрать фон",
                        active = false,
                        onClick = { clearClockBackground() }
                    )
                }
            }

            Row(
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .fillMaxWidth()
                    .padding(12.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                OverlayPill(
                    text = "Фото · ИИ",
                    active = false,
                    onClick = { imagePicker.launch("image/*") }
                )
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
                    modifier = Modifier
                        .fillMaxSize()
                        .background(Color.Black.copy(alpha = 0.72f)),
                    contentAlignment = Alignment.Center
                ) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        CircularProgressIndicator(
                            color = Color.White,
                            strokeWidth = 2.dp,
                            modifier = Modifier.size(28.dp)
                        )
                        Spacer(Modifier.height(10.dp))
                        Text(
                            text = "Сегментация объекта…",
                            color = TextPrimary,
                            fontSize = 13.sp,
                            letterSpacing = 0.2.sp
                        )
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
                val bgColor by animateColorAsState(
                    targetValue = if (selected) Color.White else Color.Transparent,
                    label = "tabBg"
                )
                val txtColor by animateColorAsState(
                    targetValue = if (selected) Color.Black else TextSecondary,
                    label = "tabTxt"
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

        Box(
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = 10.dp, bottom = 14.dp)
        ) {
            Button(
                onClick = {
                    WidgetRenderer.saveConfig(context, config)
                    ClockWidgetProvider.updateAll(context)
                    Toast.makeText(context, "Виджет часов обновлён", Toast.LENGTH_SHORT).show()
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
        if (placedIds.isEmpty()) {
            activeWidgetId = MediaWidgetRenderer.DEFAULT_WIDGET_ID
        } else if (activeWidgetId !in placedIds) {
            activeWidgetId = placedIds.first()
        }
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
            val restored = mediaConfig.copy(
                removePhotoBg = false,
                cropMode = "fill"
            )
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
                val updated = mediaConfig.copy(
                    removePhotoBg = true,
                    cropMode = "fit"
                )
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
            val rawCutout = if (original != null) {
                BgRemover.removeBackground(original)
            } else {
                null
            }
            val savedOk = withContext(Dispatchers.IO) {
                if (rawCutout != null) {
                    val trimmed = MediaWidgetRenderer.trimTransparentBounds(rawCutout)
                    val ok = if (trimmed != null) {
                        val saved = MediaWidgetRenderer.savePhotoCutout(context, trimmed, activeWidgetId)
                        if (trimmed !== rawCutout) trimmed.recycle()
                        saved
                    } else {
                        false
                    }
                    rawCutout.recycle()
                    ok
                } else {
                    false
                }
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
                            if (isCutoutPhoto) {
                                Modifier.padding(8.dp)
                            } else {
                                Modifier.clip(RoundedCornerShape(previewBoxCorner))
                            }
                        ),
                    contentScale = if (mediaConfig.cropMode == "fit") ContentScale.Fit else ContentScale.Crop
                )
            } else if (!isProcessing) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(
                        text = "Виджет - фото/видео",
                        color = TextPrimary,
                        fontSize = 16.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                    Spacer(Modifier.height(4.dp))
                    Text(
                        text = "Выберите фото или видео ниже",
                        color = TextMuted,
                        fontSize = 12.sp
                    )
                }
            }

            if (isProcessing) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(Color.Black.copy(alpha = 0.78f)),
                    contentAlignment = Alignment.Center
                ) {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        modifier = Modifier.padding(horizontal = 28.dp)
                    ) {
                        if (processProgress < 0f) {
                            CircularProgressIndicator(
                                color = Color.White,
                                strokeWidth = 2.dp,
                                modifier = Modifier.size(28.dp)
                            )
                            Spacer(Modifier.height(10.dp))
                            Text(
                                text = processStatusText,
                                color = TextPrimary,
                                fontSize = 13.sp,
                                fontWeight = FontWeight.Medium
                            )
                        } else {
                            Text(
                                text = processStatusText,
                                color = TextPrimary,
                                fontSize = 13.sp,
                                fontWeight = FontWeight.Medium
                            )
                            Spacer(Modifier.height(12.dp))
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(4.dp)
                                    .clip(CircleShape)
                                    .background(Color.White.copy(alpha = 0.18f))
                            ) {
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth(processProgress.coerceIn(0.02f, 1f))
                                        .fillMaxHeight()
                                        .clip(CircleShape)
                                        .background(Color.White)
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

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            ActionPill(
                text = "Фото",
                active = mediaConfig.mediaType == "photo",
                modifier = Modifier.weight(0.9f),
                onClick = { if (!isProcessing) photoPicker.launch("image/*") }
            )
            ActionPill(
                text = "Видео",
                active = mediaConfig.mediaType == "video",
                modifier = Modifier.weight(0.9f),
                onClick = { if (!isProcessing) videoPicker.launch("video/*") }
            )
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
                    onClick = {
                        mediaConfig = mediaConfig.copy(isPlaying = !mediaConfig.isPlaying)
                    }
                )
            }
        }

        Spacer(Modifier.height(12.dp))

        Column(
            modifier = Modifier
                .weight(1f)
                .verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            if (mediaConfig.mediaType == "video" && mediaConfig.frameCount > 0) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    InfoBadge("30 FPS")
                    InfoBadge("${String.format(Locale.US, "%.1f", mediaConfig.videoDurationMs / 1000f)} сек")
                    InfoBadge("${mediaConfig.frameCount} кадров")
                }
            }

            if (mediaConfig.mediaType == "photo") {
                MinimalSection {
                    MinimalSwitchRow(
                        title = "Убрать фон (только объект)",
                        checked = mediaConfig.removePhotoBg,
                        onCheckedChange = { togglePhotoBackground() }
                    )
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
                        Text(
                            text = "Скорость видео",
                            color = TextPrimary,
                            fontSize = 14.sp,
                            fontWeight = FontWeight.Medium
                        )
                        Text(
                            text = formatSpeed(mediaConfig.videoSpeed),
                            color = Color.White,
                            fontSize = 13.sp,
                            fontWeight = FontWeight.SemiBold
                        )
                    }

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        speedPresets.forEach { preset ->
                            val active = abs(mediaConfig.videoSpeed - preset) < 0.02f
                            Box(
                                modifier = Modifier
                                    .clip(CircleShape)
                                    .background(if (active) Color.White else SurfaceElevated)
                                    .border(
                                        1.dp,
                                        if (active) Color.White else Hairline,
                                        CircleShape
                                    )
                                    .clickable { mediaConfig = mediaConfig.copy(videoSpeed = preset) }
                                    .padding(horizontal = 12.dp, vertical = 6.dp)
                            ) {
                                Text(
                                    text = formatSpeed(preset),
                                    color = if (active) Color.Black else TextSecondary,
                                    fontSize = 12.sp,
                                    fontWeight = if (active) FontWeight.SemiBold else FontWeight.Medium
                                )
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

                    Text(
                        text = "Вывод на рабочий стол всегда идёт в 30 кадров/с (без звука, до 15 сек).",
                        color = TextMuted,
                        fontSize = 11.sp,
                        lineHeight = 16.sp
                    )
                }
            }

            MinimalSection {
                if (!isCutoutPhoto) {
                    MinimalSlider(
                        label = "Скругление углов",
                        valueText = "${mediaConfig.cornerRadiusDp.roundToInt()} dp",
                        value = mediaConfig.cornerRadiusDp,
                        range = 0f..90f,
                        onValueChange = { mediaConfig = mediaConfig.copy(cornerRadiusDp = it) }
                    )
                    HorizontalDivider(color = Hairline, thickness = 1.dp)
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("Масштаб кадра", color = TextSecondary, fontSize = 13.sp)
                    Row(
                        modifier = Modifier
                            .clip(RoundedCornerShape(10.dp))
                            .background(SurfaceElevated)
                            .padding(3.dp),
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
                                Text(
                                    text = title,
                                    color = if (selected) Color.Black else TextSecondary,
                                    fontSize = 11.sp,
                                    fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium
                                )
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
                                if (activeWidgetId <= 0) {
                                    MediaWidgetProvider.updateAll(context)
                                } else {
                                    MediaWidgetProvider.updateWidgetById(context, activeWidgetId)
                                }
                                Toast.makeText(context, "Медиа удалено", Toast.LENGTH_SHORT).show()
                            }
                            .padding(vertical = 10.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = "Удалить фото / видео",
                            color = DangerTint,
                            fontSize = 13.sp,
                            fontWeight = FontWeight.Medium
                        )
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

        Box(
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = 10.dp, bottom = 14.dp)
        ) {
            Button(
                onClick = {
                    MediaWidgetRenderer.saveConfig(context, mediaConfig, activeWidgetId)
                    if (activeWidgetId <= 0) {
                        MediaWidgetProvider.updateAll(context)
                    } else {
                        MediaWidgetProvider.updateWidgetById(context, activeWidgetId)
                    }
                    val hasPlaced = MediaWidgetProvider.hasActiveWidgets(context)
                    val msg = when {
                        !hasPlaced ->
                            "Сохранено! Добавь виджет «Basic Widget — Фото/Видео» на рабочий стол"
                        mediaConfig.mediaType == "video" && mediaConfig.isPlaying ->
                            "Видеовиджет запущен (${formatSpeed(mediaConfig.videoSpeed)}, 30 FPS)"
                        mediaConfig.mediaType == "video" ->
                            "Видеовиджет на паузе"
                        mediaConfig.mediaType == "photo" && mediaConfig.removePhotoBg ->
                            "Объект без фона применён к виджету"
                        mediaConfig.mediaType == "photo" ->
                            "Фото применено к виджету"
                        else ->
                            "Настройки сохранены"
                    }
                    Toast.makeText(context, msg, Toast.LENGTH_LONG).show()
                },
                enabled = !isProcessing,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(54.dp),
                shape = RoundedCornerShape(18.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = Color.White,
                    contentColor = Color.Black,
                    disabledContainerColor = Color.White.copy(alpha = 0.35f),
                    disabledContentColor = Color.Black.copy(alpha = 0.6f)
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
                modifier = Modifier
                    .fillMaxSize()
                    .padding(10.dp),
                contentScale = ContentScale.Fit
            )
        }

        Spacer(Modifier.height(10.dp))

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(5.dp)
        ) {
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
                    Text(
                        text = label,
                        color = txtColor,
                        fontSize = 12.sp,
                        fontWeight = if (isSelected || isWeekend) FontWeight.SemiBold else FontWeight.Medium,
                        maxLines = 1,
                        softWrap = false
                    )
                    if (isToday) {
                        Spacer(Modifier.height(2.dp))
                        Box(
                            modifier = Modifier
                                .size(4.dp)
                                .clip(CircleShape)
                                .background(dotColor)
                        )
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
                val bgColor by animateColorAsState(
                    targetValue = if (selected) Color.White else Color.Transparent,
                    label = "schedTabBg"
                )
                val txtColor by animateColorAsState(
                    targetValue = if (selected) Color.Black else TextSecondary,
                    label = "schedTabTxt"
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

        Box(
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = 10.dp, bottom = 14.dp)
        ) {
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
        if (notifGranted) {
            Toast.makeText(context, "Пуш-уведомления включены", Toast.LENGTH_SHORT).show()
        }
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
                modifier = Modifier
                    .fillMaxSize()
                    .padding(12.dp),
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
                Text(
                    text = "Разрешите пуш-уведомления для напоминаний",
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
            listOf("Список", "Шрифт", "Стиль").forEachIndexed { index, title ->
                val selected = activeTab == index
                val bgColor by animateColorAsState(
                    targetValue = if (selected) Color.White else Color.Transparent,
                    label = "remTabBg"
                )
                val txtColor by animateColorAsState(
                    targetValue = if (selected) Color.Black else TextSecondary,
                    label = "remTabTxt"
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
                0 -> ReminderListTab(
                    config = reminderConfig,
                    nowMs = nowMs,
                    onPersist = { persistAndSync(it) }
                )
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

        Box(
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = 10.dp, bottom = 14.dp)
        ) {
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
        if (placedIds.isEmpty()) {
            activeWidgetId = ChecklistWidgetRenderer.DEFAULT_WIDGET_ID
        } else if (activeWidgetId !in placedIds) {
            activeWidgetId = placedIds.first()
        }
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
        if (activeWidgetId <= 0) {
            ChecklistWidgetProvider.updateAll(context)
        } else {
            ChecklistWidgetProvider.updateWidgetById(context, activeWidgetId)
        }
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
                modifier = Modifier
                    .fillMaxSize()
                    .padding(10.dp),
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
                val bgColor by animateColorAsState(
                    targetValue = if (selected) Color.White else Color.Transparent,
                    label = "chkTabBg"
                )
                val txtColor by animateColorAsState(
                    targetValue = if (selected) Color.Black else TextSecondary,
                    label = "chkTabTxt"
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
                0 -> ChecklistTasksTab(
                    config = config,
                    onUpdate = { config = it },
                    onPersist = { persistAndSync(it) }
                )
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

        Box(
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = 10.dp, bottom = 14.dp)
        ) {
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
private fun CalendarWidgetSection(
    modifier: Modifier = Modifier,
    reloadVersion: Int,
    onGlobalReload: () -> Unit
) {
    val context = LocalContext.current

    var config by remember { mutableStateOf(CalendarWidgetRenderer.loadConfig(context)) }
    var activeTab by remember { mutableIntStateOf(0) }

    LaunchedEffect(reloadVersion) {
        if (reloadVersion > 0) {
            config = CalendarWidgetRenderer.loadConfig(context)
        }
    }

    val targetCal = remember(config.monthOffset) {
        CalendarWidgetRenderer.getTargetMonthCalendar(config.monthOffset)
    }
    val monthTitle = remember(targetCal) {
        CalendarWidgetRenderer.formatMonthTitle(targetCal)
    }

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
                modifier = Modifier
                    .fillMaxSize()
                    .padding(10.dp),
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
                    .clickable {
                        config = config.copy(monthOffset = (config.monthOffset - 1).coerceIn(-120, 120))
                    },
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
                    .clickable {
                        if (config.monthOffset != 0) {
                            config = config.copy(monthOffset = 0)
                        }
                    },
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
                    .clickable {
                        config = config.copy(monthOffset = (config.monthOffset + 1).coerceIn(-120, 120))
                    },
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
                val bgColor by animateColorAsState(
                    targetValue = if (selected) Color.White else Color.Transparent,
                    label = "calTabBg"
                )
                val txtColor by animateColorAsState(
                    targetValue = if (selected) Color.Black else TextSecondary,
                    label = "calTabTxt"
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

        Box(
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = 10.dp, bottom = 14.dp)
        ) {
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
private fun CalendarOptionsTab(
    config: CalendarWidgetConfig,
    onUpdate: (CalendarWidgetConfig) -> Unit
) {
    MinimalSection {
        MinimalSwitchRow(
            title = "Точки на датах с напоминаниями",
            checked = config.showReminderDots,
            onCheckedChange = { onUpdate(config.copy(showReminderDots = it)) }
        )
        HorizontalDivider(color = Hairline, thickness = 1.dp)
        MinimalSwitchRow(
            title = "Дни соседних месяцев",
            checked = config.showOtherMonthDays,
            onCheckedChange = { onUpdate(config.copy(showOtherMonthDays = it)) }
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
        ColorSwatchRow(
            label = "Цвет окна (стекла)",
            palette = glassPalette,
            selectedColor = config.rectColor,
            onSelect = { onUpdate(config.copy(rectColor = it)) }
        )

        MinimalSlider(
            label = "Плотность стекла",
            valueText = "${(config.glassAlpha * 100).roundToInt()}%",
            value = config.glassAlpha,
            range = 0.06f..0.80f,
            onValueChange = { onUpdate(config.copy(glassAlpha = it)) }
        )

        MinimalSlider(
            label = "Скругление углов",
            valueText = "${config.cornerRadiusDp.roundToInt()} dp",
            value = config.cornerRadiusDp,
            range = 4f..36f,
            onValueChange = { onUpdate(config.copy(cornerRadiusDp = it)) }
        )
    }

    MinimalSection {
        ColorSwatchRow(
            label = "Цвет чисел и заголовка",
            palette = textPalette,
            selectedColor = config.textColor,
            onSelect = { onUpdate(config.copy(textColor = it)) }
        )

        HorizontalDivider(color = Hairline, thickness = 1.dp)

        ColorSwatchRow(
            label = "Цвет выходных (Сб, Вс)",
            palette = listOf(
                AndroidColor.parseColor("#FF4554"),
                AndroidColor.parseColor("#FB7185"),
                AndroidColor.parseColor("#F59E0B"),
                AndroidColor.parseColor("#A78BFA"),
                AndroidColor.parseColor("#38BDF8"),
                AndroidColor.WHITE
            ),
            selectedColor = config.weekendColor,
            onSelect = { onUpdate(config.copy(weekendColor = it)) }
        )

        HorizontalDivider(color = Hairline, thickness = 1.dp)

        ColorSwatchRow(
            label = "Цвет акцента (сегодня и точки)",
            palette = listOf(
                AndroidColor.parseColor("#38BDF8"),
                AndroidColor.parseColor("#34D399"),
                AndroidColor.parseColor("#A78BFA"),
                AndroidColor.parseColor("#FB7185"),
                AndroidColor.parseColor("#FBBF24"),
                AndroidColor.WHITE
            ),
            selectedColor = config.accentColor,
            onSelect = { onUpdate(config.copy(accentColor = it)) }
        )
    }

    MinimalSection {
        Text("Единый стиль стекла", color = TextPrimary, fontSize = 14.sp, fontWeight = FontWeight.Medium)
        Text(
            text = "Скопировать цвет стекла, плотность, углы, цвет текста и шрифт сразу на все стеклянные виджеты.",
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
            Text(
                text = "Применить стиль ко всем стеклянным",
                color = TextPrimary,
                fontSize = 12.sp,
                fontWeight = FontWeight.SemiBold
            )
        }
    }
}

@Composable
private fun BatteryWidgetSection(
    modifier: Modifier = Modifier,
    reloadVersion: Int,
    onGlobalReload: () -> Unit
) {
    val context = LocalContext.current

    var config by remember { mutableStateOf(BatteryWidgetRenderer.loadConfig(context)) }
    var activeTab by remember { mutableIntStateOf(0) }
    var refreshTrigger by remember { mutableIntStateOf(0) }
    var btGranted by remember { mutableStateOf(BatteryWidgetRenderer.hasBluetoothPermission(context)) }

    val btPermLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        btGranted = granted || BatteryWidgetRenderer.hasBluetoothPermission(context)
        refreshTrigger++
        if (btGranted) {
            BatteryWidgetProvider.updateAll(context)
            Toast.makeText(context, "Доступ к Bluetooth-устройствам включён", Toast.LENGTH_SHORT).show()
        }
    }

    LaunchedEffect(reloadVersion) {
        if (reloadVersion > 0) {
            config = BatteryWidgetRenderer.loadConfig(context)
            refreshTrigger++
        }
    }

    LaunchedEffect(Unit) {
        while (true) {
            delay(15_000L)
            refreshTrigger++
        }
    }

    val detectedDevices = remember(config.showBluetooth, config.phoneName, btGranted, refreshTrigger) {
        BatteryWidgetRenderer.collectDevices(context, config)
    }

    val previewBitmap = remember(config, detectedDevices) {
        BatteryWidgetRenderer.render(
            context = context,
            width = 900,
            height = 420,
            cfg = config,
            radiusScale = 1f,
            devicesOverride = detectedDevices
        )
    }

    Column(modifier = modifier.fillMaxWidth()) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(184.dp)
                .clip(RoundedCornerShape(26.dp))
                .border(1.dp, Color.White.copy(alpha = 0.1f), RoundedCornerShape(26.dp)),
            contentAlignment = Alignment.Center
        ) {
            if (config.showGlassBg) {
                GlassPreviewBackdrop(modifier = Modifier.fillMaxSize())
            } else {
                TransparencyGrid(modifier = Modifier.fillMaxSize())
            }

            Image(
                bitmap = previewBitmap.asImageBitmap(),
                contentDescription = "Предпросмотр виджета заряда",
                modifier = Modifier
                    .fillMaxSize()
                    .padding(10.dp),
                contentScale = ContentScale.Fit
            )
        }

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S && config.showBluetooth && !btGranted) {
            Spacer(Modifier.height(10.dp))
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(14.dp))
                    .background(StatusAmber.copy(alpha = 0.12f))
                    .border(1.dp, StatusAmber.copy(alpha = 0.35f), RoundedCornerShape(14.dp))
                    .clickable { btPermLauncher.launch(Manifest.permission.BLUETOOTH_CONNECT) }
                    .padding(horizontal = 14.dp, vertical = 10.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "Разрешите доступ к Bluetooth для наушников и часов",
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
            listOf("Устройства", "Шрифт", "Стиль").forEachIndexed { index, title ->
                val selected = activeTab == index
                val bgColor by animateColorAsState(
                    targetValue = if (selected) Color.White else Color.Transparent,
                    label = "batTabBg"
                )
                val txtColor by animateColorAsState(
                    targetValue = if (selected) Color.Black else TextSecondary,
                    label = "batTabTxt"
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
                0 -> BatteryDevicesTab(
                    config = config,
                    devices = detectedDevices,
                    onUpdate = { config = it },
                    onRefresh = { refreshTrigger++ }
                )
                1 -> SingleCyrillicFontTab(
                    fontId = config.fontId,
                    weight = config.fontWeight,
                    italic = config.fontItalic,
                    sampleText = "85%",
                    onSelectFont = { config = config.copy(fontId = it) },
                    onSelectWeight = { config = config.copy(fontWeight = it) },
                    onToggleItalic = { config = config.copy(fontItalic = it) }
                )
                2 -> BatteryStyleTab(
                    config = config,
                    onUpdate = { config = it },
                    onSyncGlassStyle = {
                        BatteryWidgetRenderer.saveConfig(context, config)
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
                    BatteryWidgetRenderer.saveConfig(context, config)
                    BatteryWidgetProvider.updateAll(context)
                    val msg = if (BatteryWidgetProvider.hasActiveWidgets(context)) {
                        "Виджет заряда обновлён"
                    } else {
                        "Сохранено! Добавь виджет «Basic Widget — Заряд» на рабочий стол"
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
private fun MusicWidgetSection(
    modifier: Modifier = Modifier,
    reloadVersion: Int,
    onGlobalReload: () -> Unit
) {
    val context = LocalContext.current

    var config by remember { mutableStateOf(MusicWidgetRenderer.loadConfig(context)) }
    var activeTab by remember { mutableIntStateOf(0) }
    var hasAccess by remember { mutableStateOf(MusicNotificationListener.hasNotificationListenerAccess(context)) }
    var trackState by remember { mutableStateOf(MusicNotificationListener.loadState(context)) }
    var refreshTrigger by remember { mutableIntStateOf(0) }

    LaunchedEffect(reloadVersion) {
        if (reloadVersion > 0) {
            config = MusicWidgetRenderer.loadConfig(context)
            refreshTrigger++
        }
    }

    LaunchedEffect(Unit) {
        while (true) {
            hasAccess = MusicNotificationListener.hasNotificationListenerAccess(context)
            trackState = withContext(Dispatchers.IO) {
                MusicNotificationListener.refreshFromSystem(context)
            }
            delay(3_000L)
        }
    }

    val previewBitmap = remember(config, trackState, refreshTrigger) {
        MusicWidgetRenderer.render(
            context = context,
            width = 900,
            height = 380,
            cfg = config,
            radiusScale = 1f,
            stateOverride = trackState,
            isPreviewMode = true
        )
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
                contentDescription = "Предпросмотр музыкального мини-плеера",
                modifier = Modifier
                    .fillMaxSize()
                    .padding(10.dp),
                contentScale = ContentScale.Fit
            )
        }

        if (!hasAccess) {
            Spacer(Modifier.height(10.dp))
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(14.dp))
                    .background(StatusAmber.copy(alpha = 0.12f))
                    .border(1.dp, StatusAmber.copy(alpha = 0.35f), RoundedCornerShape(14.dp))
                    .clickable {
                        try {
                            context.startActivity(Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS))
                        } catch (_: Throwable) {
                        }
                    }
                    .padding(horizontal = 14.dp, vertical = 10.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "Включите «Доступ к уведомлениям» для Basic Widget",
                    color = TextPrimary,
                    fontSize = 12.sp,
                    modifier = Modifier.weight(1f)
                )
                Text(
                    text = "Открыть",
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
            listOf("Плеер", "Шрифт", "Стиль").forEachIndexed { index, title ->
                val selected = activeTab == index
                val bgColor by animateColorAsState(
                    targetValue = if (selected) Color.White else Color.Transparent,
                    label = "musTabBg"
                )
                val txtColor by animateColorAsState(
                    targetValue = if (selected) Color.Black else TextSecondary,
                    label = "musTabTxt"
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
                0 -> MusicOptionsTab(
                    config = config,
                    trackState = trackState,
                    onUpdate = { config = it },
                    onCommand = { cmd ->
                        MusicNotificationListener.sendMediaCommand(context, cmd)
                        refreshTrigger++
                    }
                )
                1 -> SingleCyrillicFontTab(
                    fontId = config.fontId,
                    weight = config.fontWeight,
                    italic = config.fontItalic,
                    sampleText = "Трек",
                    onSelectFont = { config = config.copy(fontId = it) },
                    onSelectWeight = { config = config.copy(fontWeight = it) },
                    onToggleItalic = { config = config.copy(fontItalic = it) }
                )
                2 -> MusicStyleTab(
                    config = config,
                    onUpdate = { config = it },
                    onSyncGlassStyle = {
                        MusicWidgetRenderer.saveConfig(context, config)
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
                    MusicWidgetRenderer.saveConfig(context, config)
                    MusicWidgetProvider.updateAll(context)
                    val msg = if (MusicWidgetProvider.hasActiveWidgets(context)) {
                        "Музыкальный виджет обновлён"
                    } else {
                        "Сохранено! Добавь виджет «Basic Widget — Музыка» на рабочий стол"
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
private fun MusicOptionsTab(
    config: MusicWidgetConfig,
    trackState: MusicTrackState,
    onUpdate: (MusicWidgetConfig) -> Unit,
    onCommand: (String) -> Unit
) {
    MinimalSection {
        Text("Управление прямо сейчас", color = TextSecondary, fontSize = 12.sp)
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            listOf(
                "prev" to "‹ Назад",
                "play_pause" to if (trackState.isPlaying) "Пауза" else "Играть",
                "next" to "Вперёд ›"
            ).forEach { (cmd, label) ->
                val isPrimary = cmd == "play_pause"
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .clip(RoundedCornerShape(12.dp))
                        .background(if (isPrimary) Color.White else SurfaceElevated)
                        .border(1.dp, if (isPrimary) Color.White else Hairline, RoundedCornerShape(12.dp))
                        .clickable { onCommand(cmd) }
                        .padding(vertical = 10.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = label,
                        color = if (isPrimary) Color.Black else TextPrimary,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                }
            }
        }

        HorizontalDivider(color = Hairline, thickness = 1.dp)

        MinimalSwitchRow(
            title = "Показывать обложку трека",
            checked = config.showCover,
            onCheckedChange = { onUpdate(config.copy(showCover = it)) }
        )

        if (config.showCover) {
            MinimalSlider(
                label = "Скругление обложки",
                valueText = "${config.coverRadiusDp.roundToInt()} dp",
                value = config.coverRadiusDp,
                range = 4f..32f,
                onValueChange = { onUpdate(config.copy(coverRadiusDp = it)) }
            )
        }

        HorizontalDivider(color = Hairline, thickness = 1.dp)

        MinimalSwitchRow(
            title = "Адаптивный цвет стекла под обложку",
            checked = config.adaptiveColor,
            onCheckedChange = { onUpdate(config.copy(adaptiveColor = it)) }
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
            text = "На рабочем столе: кнопки переключают треки, нажатие по обложке открывает текущий плеер (Яндекс Музыка, Spotify, VK и др.), а по названию — настройки виджета.",
            color = TextMuted,
            fontSize = 12.sp,
            lineHeight = 17.sp
        )
    }
}

@Composable
private fun MusicStyleTab(
    config: MusicWidgetConfig,
    onUpdate: (MusicWidgetConfig) -> Unit,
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
        if (!config.adaptiveColor) {
            ColorSwatchRow(
                label = "Цвет стекла",
                palette = glassPalette,
                selectedColor = config.rectColor,
                onSelect = { onUpdate(config.copy(rectColor = it)) }
            )
        } else {
            Text(
                text = "Цвет стекла подстраивается под обложку автоматически (отключается на вкладке «Плеер»).",
                color = TextMuted,
                fontSize = 11.sp,
                lineHeight = 16.sp
            )
        }

        MinimalSlider(
            label = "Плотность стекла",
            valueText = "${(config.glassAlpha * 100).roundToInt()}%",
            value = config.glassAlpha,
            range = 0.06f..0.80f,
            onValueChange = { onUpdate(config.copy(glassAlpha = it)) }
        )

        MinimalSlider(
            label = "Скругление углов",
            valueText = "${config.cornerRadiusDp.roundToInt()} dp",
            value = config.cornerRadiusDp,
            range = 4f..36f,
            onValueChange = { onUpdate(config.copy(cornerRadiusDp = it)) }
        )
    }

    MinimalSection {
        ColorSwatchRow(
            label = "Цвет названия трека",
            palette = textPalette,
            selectedColor = config.textColor,
            onSelect = { onUpdate(config.copy(textColor = it)) }
        )
        HorizontalDivider(color = Hairline, thickness = 1.dp)
        ColorSwatchRow(
            label = "Цвет исполнителя",
            palette = textPalette,
            selectedColor = config.subColor,
            onSelect = { onUpdate(config.copy(subColor = it)) }
        )
        HorizontalDivider(color = Hairline, thickness = 1.dp)
        ColorSwatchRow(
            label = "Цвет кнопок управления",
            palette = textPalette,
            selectedColor = config.buttonColor,
            onSelect = { onUpdate(config.copy(buttonColor = it)) }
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
            Text(
                text = "Применить стиль ко всем стеклянным",
                color = TextPrimary,
                fontSize = 12.sp,
                fontWeight = FontWeight.SemiBold
            )
        }
    }
}

@Composable
private fun BatteryDevicesTab(
    config: BatteryWidgetConfig,
    devices: List<BatteryDeviceInfo>,
    onUpdate: (BatteryWidgetConfig) -> Unit,
    onRefresh: () -> Unit
) {
    MinimalSection {
        Text("Вид индикаторов", color = TextSecondary, fontSize = 12.sp)
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            listOf("rings" to "Кольца", "bars" to "Полосы").forEach { (styleId, label) ->
                val active = config.style == styleId
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .clip(RoundedCornerShape(12.dp))
                        .background(if (active) Color.White else SurfaceElevated)
                        .border(1.dp, if (active) Color.White else Hairline, RoundedCornerShape(12.dp))
                        .clickable { onUpdate(config.copy(style = styleId)) }
                        .padding(vertical = 9.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = label,
                        color = if (active) Color.Black else TextSecondary,
                        fontSize = 12.sp,
                        fontWeight = if (active) FontWeight.SemiBold else FontWeight.Medium
                    )
                }
            }
        }

        HorizontalDivider(color = Hairline, thickness = 1.dp)

        Text("Подпись телефона", color = TextSecondary, fontSize = 12.sp)
        MinimalTextInput(
            value = config.phoneName,
            placeholder = "Телефон",
            modifier = Modifier.fillMaxWidth(),
            onValueChange = { onUpdate(config.copy(phoneName = it)) }
        )

        MinimalSwitchRow(
            title = "Показывать Bluetooth-устройства",
            checked = config.showBluetooth,
            onCheckedChange = { onUpdate(config.copy(showBluetooth = it)) }
        )

        if (config.style == "rings") {
            MinimalSwitchRow(
                title = "Названия под кольцами",
                checked = config.showDeviceNames,
                onCheckedChange = { onUpdate(config.copy(showDeviceNames = it)) }
            )
        }
    }

    MinimalSection {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = "Найденные устройства (${devices.size})",
                color = TextPrimary,
                fontSize = 14.sp,
                fontWeight = FontWeight.SemiBold
            )
            Text(
                text = "Обновить",
                color = TextSecondary,
                fontSize = 12.sp,
                modifier = Modifier
                    .clip(RoundedCornerShape(8.dp))
                    .background(SurfaceElevated)
                    .clickable(onClick = onRefresh)
                    .padding(horizontal = 10.dp, vertical = 5.dp)
            )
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
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(12.dp))
                        .background(SurfaceElevated)
                        .border(1.dp, Hairline, RoundedCornerShape(12.dp))
                        .padding(horizontal = 12.dp, vertical = 10.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = dev.name,
                            color = TextPrimary,
                            fontSize = 13.sp,
                            fontWeight = FontWeight.Medium,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = badge,
                            color = TextMuted,
                            fontSize = 11.sp
                        )
                    }
                    Text(
                        text = if (dev.level >= 0) "${dev.level}%" else "Подкл.",
                        color = when {
                            dev.isCharging -> StatusGreen
                            dev.level in 0..20 -> DangerTint
                            dev.level in 21..45 -> StatusAmber
                            else -> StatusGreen
                        },
                        fontSize = 13.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                }
            }
        }
    }
}

@Composable
private fun BatteryStyleTab(
    config: BatteryWidgetConfig,
    onUpdate: (BatteryWidgetConfig) -> Unit,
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
        MinimalSwitchRow(
            title = "Подложка из стекла",
            checked = config.showGlassBg,
            onCheckedChange = { onUpdate(config.copy(showGlassBg = it)) }
        )
        if (config.showGlassBg) {
            HorizontalDivider(color = Hairline, thickness = 1.dp)
            ColorSwatchRow(
                label = "Цвет стекла",
                palette = glassPalette,
                selectedColor = config.rectColor,
                onSelect = { onUpdate(config.copy(rectColor = it)) }
            )
            MinimalSlider(
                label = "Плотность стекла",
                valueText = "${(config.glassAlpha * 100).roundToInt()}%",
                value = config.glassAlpha,
                range = 0.06f..0.80f,
                onValueChange = { onUpdate(config.copy(glassAlpha = it)) }
            )
            MinimalSlider(
                label = "Скругление углов",
                valueText = "${config.cornerRadiusDp.roundToInt()} dp",
                value = config.cornerRadiusDp,
                range = 4f..36f,
                onValueChange = { onUpdate(config.copy(cornerRadiusDp = it)) }
            )
        }
    }

    MinimalSection {
        MinimalSwitchRow(
            title = "Автоцвет по уровню заряда",
            checked = config.autoBatteryColor,
            onCheckedChange = { onUpdate(config.copy(autoBatteryColor = it)) }
        )
        if (!config.autoBatteryColor) {
            ColorSwatchRow(
                label = "Цвет индикатора",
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
        }
        HorizontalDivider(color = Hairline, thickness = 1.dp)
        ColorSwatchRow(
            label = "Цвет процентов и иконок",
            palette = textPalette,
            selectedColor = config.textColor,
            onSelect = { onUpdate(config.copy(textColor = it)) }
        )
        HorizontalDivider(color = Hairline, thickness = 1.dp)
        ColorSwatchRow(
            label = "Цвет подписей",
            palette = textPalette,
            selectedColor = config.subColor,
            onSelect = { onUpdate(config.copy(subColor = it)) }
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
                Text(
                    text = "Применить стиль ко всем стеклянным",
                    color = TextPrimary,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.SemiBold
                )
            }
        }
    }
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
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            listOf("thin" to "Тонкий", "regular" to "Обычный", "bold" to "Жирный").forEach { (wId, label) ->
                val active = weight == wId
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .clip(RoundedCornerShape(11.dp))
                        .background(if (active) Color.White else SurfaceElevated)
                        .border(1.dp, if (active) Color.White else Hairline, RoundedCornerShape(11.dp))
                        .clickable { onSelectWeight(wId) }
                        .padding(vertical = 8.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = label,
                        color = if (active) Color.Black else TextSecondary,
                        fontSize = 12.sp,
                        fontWeight = if (active) FontWeight.SemiBold else FontWeight.Medium
                    )
                }
            }
        }
        MinimalSwitchRow(
            title = "Курсив",
            checked = italic,
            onCheckedChange = onToggleItalic
        )
    }

    Column(verticalArrangement = Arrangement.spacedBy(9.dp)) {
        rows.forEach { rowPresets ->
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(9.dp)
            ) {
                rowPresets.forEach { preset ->
                    val selected = fontId == preset.id
                    val resolved = remember(preset.id, weight) {
                        ScheduleWidgetRenderer.resolveFont(context, preset.id, weight)
                    }
                    val fontFamily = remember(resolved.typeface) { FontFamily(resolved.typeface) }

                    Column(
                        modifier = Modifier
                            .weight(1f)
                            .height(78.dp)
                            .clip(RoundedCornerShape(18.dp))
                            .background(if (selected) Color.White else SurfaceCard)
                            .border(
                                width = 1.dp,
                                color = if (selected) Color.White else Hairline,
                                shape = RoundedCornerShape(18.dp)
                            )
                            .clickable { onSelectFont(preset.id) }
                            .padding(horizontal = 6.dp, vertical = 10.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.SpaceBetween
                    ) {
                        Box(
                            modifier = Modifier.weight(1f),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = sampleText,
                                fontFamily = fontFamily,
                                fontStyle = if (italic) FontStyle.Italic else FontStyle.Normal,
                                fontWeight = if (resolved.needsFakeBold) FontWeight.Bold else FontWeight.Normal,
                                color = if (selected) Color.Black else TextPrimary,
                                fontSize = if (preset.id in listOf("unbounded", "jetbrains", "ibmplex", "firacode", "russo")) 14.sp else 17.sp,
                                maxLines = 1,
                                softWrap = false,
                                overflow = TextOverflow.Clip
                            )
                        }
                        Text(
                            text = preset.title,
                            color = if (selected) Color.Black.copy(alpha = 0.65f) else TextMuted,
                            fontSize = 10.sp,
                            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
                repeat(3 - rowPresets.size) { Spacer(Modifier.weight(1f)) }
            }
        }
    }
}

@Composable
private fun ChecklistTasksTab(
    config: ChecklistWidgetConfig,
    onUpdate: (ChecklistWidgetConfig) -> Unit,
    onPersist: (ChecklistWidgetConfig) -> Unit
) {
    val context = LocalContext.current
    var draftTask by rememberSaveable { mutableStateOf("") }

    MinimalSection {
        Text("Заголовок списка", color = TextSecondary, fontSize = 12.sp)
        MinimalTextInput(
            value = config.title,
            placeholder = "Задачи",
            modifier = Modifier.fillMaxWidth(),
            onValueChange = { onUpdate(config.copy(title = it)) }
        )

        HorizontalDivider(color = Hairline, thickness = 1.dp)

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            MinimalTextInput(
                value = draftTask,
                placeholder = "Новая задача…",
                modifier = Modifier.weight(1f),
                onValueChange = { draftTask = it }
            )
            Box(
                modifier = Modifier
                    .size(42.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .background(Color.White)
                    .clickable {
                        val clean = draftTask.trim()
                        if (clean.isEmpty()) {
                            Toast.makeText(context, "Введите текст задачи", Toast.LENGTH_SHORT).show()
                            return@clickable
                        }
                        val nextId = maxOf(
                            System.currentTimeMillis(),
                            (config.items.maxOfOrNull { it.id } ?: 0L) + 1L
                        )
                        val updated = config.copy(
                            items = config.items + ChecklistItem(id = nextId, text = clean, done = false)
                        )
                        onPersist(updated)
                        draftTask = ""
                    },
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = "+",
                    color = Color.Black,
                    fontSize = 20.sp,
                    fontWeight = FontWeight.SemiBold
                )
            }
        }

        val doneCount = config.items.count { it.done }
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = "Пункты (${config.items.size} / ${ChecklistWidgetRenderer.MAX_VISIBLE_ITEMS})",
                color = TextSecondary,
                fontSize = 12.sp
            )
            if (doneCount > 0) {
                Text(
                    text = "Выполнено: $doneCount",
                    color = StatusGreen,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Medium
                )
            }
        }

        if (config.items.isEmpty()) {
            Text(
                text = "Добавьте первую задачу сверху — на рабочем столе её можно будет отмечать галочкой в одно касание.",
                color = TextMuted,
                fontSize = 12.sp,
                lineHeight = 17.sp
            )
        } else {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                config.items.forEach { item ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(13.dp))
                            .background(SurfaceElevated)
                            .border(1.dp, Hairline, RoundedCornerShape(13.dp))
                            .clickable {
                                val updated = config.copy(
                                    items = config.items.map {
                                        if (it.id == item.id) it.copy(done = !it.done) else it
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
                                .background(
                                    if (item.done) Color(config.accentColor) else Color.Transparent
                                )
                                .border(
                                    width = 1.6.dp,
                                    color = if (item.done) Color(config.accentColor) else TextSecondary,
                                    shape = CircleShape
                                ),
                            contentAlignment = Alignment.Center
                        ) {
                            if (item.done) {
                                Text(
                                    text = "✓",
                                    color = Color.Black,
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                        }

                        Text(
                            text = item.text,
                            color = if (item.done) TextMuted else TextPrimary,
                            fontSize = 13.sp,
                            textDecoration = if (item.done) TextDecoration.LineThrough else TextDecoration.None,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f)
                        )

                        Box(
                            modifier = Modifier
                                .size(30.dp)
                                .clip(RoundedCornerShape(9.dp))
                                .background(SurfaceCard)
                                .border(1.dp, Hairline, RoundedCornerShape(9.dp))
                                .clickable {
                                    val updated = config.copy(
                                        items = config.items.filterNot { it.id == item.id }
                                    )
                                    onPersist(updated)
                                },
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = "×",
                                color = TextSecondary,
                                fontSize = 15.sp,
                                fontWeight = FontWeight.Medium
                            )
                        }
                    }
                }
            }
        }

        if (doneCount > 0) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .clip(RoundedCornerShape(11.dp))
                        .background(SurfaceElevated)
                        .border(1.dp, Hairline, RoundedCornerShape(11.dp))
                        .clickable {
                            onPersist(config.copy(items = config.items.map { it.copy(done = false) }))
                        }
                        .padding(vertical = 8.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text("Снять галочки", color = TextSecondary, fontSize = 11.sp, fontWeight = FontWeight.Medium)
                }
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .clip(RoundedCornerShape(11.dp))
                        .background(DangerTint.copy(alpha = 0.1f))
                        .border(1.dp, DangerTint.copy(alpha = 0.25f), RoundedCornerShape(11.dp))
                        .clickable {
                            onPersist(config.copy(items = config.items.filterNot { it.done }))
                        }
                        .padding(vertical = 8.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text("Удалить готовые", color = DangerTint, fontSize = 11.sp, fontWeight = FontWeight.Medium)
                }
            }
        }

        HorizontalDivider(color = Hairline, thickness = 1.dp)

        MinimalSwitchRow(
            title = "Убирать выполненные вниз",
            checked = config.sortDoneToBottom,
            onCheckedChange = { onPersist(config.copy(sortDoneToBottom = it)) }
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
            text = "Можно добавить сразу несколько разных чек-листов на рабочий стол — у каждого будет свой список и стиль.",
            color = TextMuted,
            fontSize = 12.sp,
            lineHeight = 17.sp
        )
    }
}

@Composable
private fun ChecklistFontTab(
    config: ChecklistWidgetConfig,
    onUpdate: (ChecklistWidgetConfig) -> Unit
) {
    SingleCyrillicFontTab(
        fontId = config.fontId,
        weight = config.fontWeight,
        italic = config.fontItalic,
        sampleText = "Задача",
        onSelectFont = { onUpdate(config.copy(fontId = it)) },
        onSelectWeight = { onUpdate(config.copy(fontWeight = it)) },
        onToggleItalic = { onUpdate(config.copy(fontItalic = it)) }
    )
}

@Composable
private fun ChecklistStyleTab(
    config: ChecklistWidgetConfig,
    onUpdate: (ChecklistWidgetConfig) -> Unit,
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
        ColorSwatchRow(
            label = "Цвет окна (стекла)",
            palette = glassPalette,
            selectedColor = config.rectColor,
            onSelect = { onUpdate(config.copy(rectColor = it)) }
        )

        MinimalSlider(
            label = "Плотность стекла",
            valueText = "${(config.glassAlpha * 100).roundToInt()}%",
            value = config.glassAlpha,
            range = 0.06f..0.80f,
            onValueChange = { onUpdate(config.copy(glassAlpha = it)) }
        )

        MinimalSlider(
            label = "Скругление углов",
            valueText = "${config.cornerRadiusDp.roundToInt()} dp",
            value = config.cornerRadiusDp,
            range = 4f..36f,
            onValueChange = { onUpdate(config.copy(cornerRadiusDp = it)) }
        )

        HorizontalDivider(color = Hairline, thickness = 1.dp)

        MinimalSwitchRow(
            title = "Тонкие разделители строк",
            checked = config.showDividers,
            onCheckedChange = { onUpdate(config.copy(showDividers = it)) }
        )
    }

    MinimalSection {
        ColorSwatchRow(
            label = "Цвет текста задач",
            palette = textPalette,
            selectedColor = config.textColor,
            onSelect = { onUpdate(config.copy(textColor = it)) }
        )

        HorizontalDivider(color = Hairline, thickness = 1.dp)

        ColorSwatchRow(
            label = "Цвет галочек",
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
    }

    MinimalSection {
        Text("Единый стиль стекла", color = TextPrimary, fontSize = 14.sp, fontWeight = FontWeight.Medium)
        Text(
            text = "Скопировать цвет стекла, плотность, углы, цвет текста и шрифт сразу на все стеклянные виджеты.",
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
            Text(
                text = "Применить стиль ко всем стеклянным",
                color = TextPrimary,
                fontSize = 12.sp,
                fontWeight = FontWeight.SemiBold
            )
        }
    }
}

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
        if (placedIds.isEmpty()) {
            activeWidgetId = CountdownWidgetRenderer.DEFAULT_WIDGET_ID
        } else if (activeWidgetId !in placedIds) {
            activeWidgetId = placedIds.first()
        }
    }

    var config by remember(activeWidgetId, reloadVersion) {
        mutableStateOf(CountdownWidgetRenderer.loadConfig(context, activeWidgetId))
    }
    var activeTab by remember { mutableIntStateOf(0) }

    val previewBitmap = remember(config) {
        CountdownWidgetRenderer.render(
            context = context,
            width = 900,
            height = 520,
            cfg = config,
            radiusScale = 1f
        )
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
            if (config.showGlassBg) {
                GlassPreviewBackdrop(modifier = Modifier.fillMaxSize())
            } else {
                TransparencyGrid(modifier = Modifier.fillMaxSize())
            }

            Image(
                bitmap = previewBitmap.asImageBitmap(),
                contentDescription = "Предпросмотр виджета обратного отсчёта",
                modifier = Modifier
                    .fillMaxSize()
                    .padding(10.dp),
                contentScale = ContentScale.Fit
            )
        }

        if (placedIds.size > 1) {
            Spacer(Modifier.height(8.dp))
            MultiWidgetInstanceBar(
                placedIds = placedIds,
                selectedId = activeWidgetId,
                labelForId = { idx, id ->
                    val title = CountdownWidgetRenderer.loadConfig(context, id).title.trim()
                    if (title.isNotEmpty()) "${idx + 1}. $title" else "Отсчёт ${idx + 1}"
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
            listOf("Событие", "Шрифт", "Стиль").forEachIndexed { index, title ->
                val selected = activeTab == index
                val bgColor by animateColorAsState(
                    targetValue = if (selected) Color.White else Color.Transparent,
                    label = "cntTabBg"
                )
                val txtColor by animateColorAsState(
                    targetValue = if (selected) Color.Black else TextSecondary,
                    label = "cntTabTxt"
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
                0 -> CountdownEventTab(config) { config = it }
                1 -> CountdownFontTab(config) { config = it }
                2 -> CountdownStyleTab(
                    config = config,
                    onUpdate = { config = it },
                    onSyncGlassStyle = {
                        CountdownWidgetRenderer.saveConfig(context, config, activeWidgetId)
                        applyUnifiedGlassStyle(
                            context = context,
                            rectColor = config.rectColor,
                            glassAlpha = config.glassAlpha,
                            cornerRadiusDp = config.cornerRadiusDp,
                            textColor = config.textColor,
                            timeColor = config.subColor,
                            textFontId = config.labelFontId,
                            timeFontId = config.labelFontId,
                            textWeight = config.labelWeight,
                            timeWeight = "bold",
                            textItalic = config.labelItalic,
                            timeItalic = config.labelItalic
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
                    CountdownWidgetRenderer.saveConfig(context, config, activeWidgetId)
                    if (activeWidgetId <= 0) {
                        CountdownWidgetProvider.updateAll(context)
                    } else {
                        CountdownWidgetProvider.updateWidgetById(context, activeWidgetId)
                    }
                    val msg = if (CountdownWidgetProvider.hasActiveWidgets(context)) {
                        "Виджет отсчёта обновлён"
                    } else {
                        "Сохранено! Добавь виджет «Basic Widget — Отсчёт» на рабочий стол"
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
private fun CountdownEventTab(
    config: CountdownWidgetConfig,
    onUpdate: (CountdownWidgetConfig) -> Unit
) {
    val context = LocalContext.current
    val info = remember(config.targetDateMs, config.mode) {
        CountdownWidgetRenderer.computeDisplayInfo(config)
    }

    MinimalSection {
        Text("Название события", color = TextSecondary, fontSize = 12.sp)
        MinimalTextInput(
            value = config.title,
            placeholder = "Например: Отпуск, Экзамен, Вместе",
            modifier = Modifier.fillMaxWidth(),
            onValueChange = { onUpdate(config.copy(title = it)) }
        )

        Text("Режим счёта", color = TextSecondary, fontSize = 12.sp)
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            listOf("until" to "До события", "since" to "С события").forEach { (modeId, label) ->
                val active = config.mode == modeId
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .clip(RoundedCornerShape(12.dp))
                        .background(if (active) Color.White else SurfaceElevated)
                        .border(1.dp, if (active) Color.White else Hairline, RoundedCornerShape(12.dp))
                        .clickable { onUpdate(config.copy(mode = modeId)) }
                        .padding(vertical = 9.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = label,
                        color = if (active) Color.Black else TextSecondary,
                        fontSize = 12.sp,
                        fontWeight = if (active) FontWeight.SemiBold else FontWeight.Medium
                    )
                }
            }
        }

        HorizontalDivider(color = Hairline, thickness = 1.dp)

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column {
                Text("Целевая дата", color = TextSecondary, fontSize = 12.sp)
                Text(
                    text = "${CountdownWidgetRenderer.formatDateShort(config.targetDateMs)} · ${info.numberText} (${info.subtitleText})",
                    color = TextPrimary,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.Medium
                )
            }
            Box(
                modifier = Modifier
                    .clip(RoundedCornerShape(11.dp))
                    .background(Color.White)
                    .clickable {
                        val cal = Calendar.getInstance().apply { timeInMillis = config.targetDateMs }
                        DatePickerDialog(
                            context,
                            { _, y, m, d ->
                                val picked = Calendar.getInstance().apply {
                                    set(Calendar.YEAR, y)
                                    set(Calendar.MONTH, m)
                                    set(Calendar.DAY_OF_MONTH, d)
                                    set(Calendar.HOUR_OF_DAY, 12)
                                    set(Calendar.MINUTE, 0)
                                    set(Calendar.SECOND, 0)
                                    set(Calendar.MILLISECOND, 0)
                                }.timeInMillis
                                onUpdate(config.copy(targetDateMs = picked))
                            },
                            cal.get(Calendar.YEAR),
                            cal.get(Calendar.MONTH),
                            cal.get(Calendar.DAY_OF_MONTH)
                        ).show()
                    }
                    .padding(horizontal = 12.dp, vertical = 8.dp)
            ) {
                Text("Выбрать", color = Color.Black, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
            }
        }

        MinimalSwitchRow(
            title = "Показывать дату в подписи",
            checked = config.showTargetDate,
            onCheckedChange = { onUpdate(config.copy(showTargetDate = it)) }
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
            text = "Можно поставить сразу несколько разных отсчётов на рабочий стол — у каждого своя дата, название и стиль.",
            color = TextMuted,
            fontSize = 12.sp,
            lineHeight = 17.sp
        )
    }
}

@Composable
private fun CountdownFontTab(
    config: CountdownWidgetConfig,
    onUpdate: (CountdownWidgetConfig) -> Unit
) {
    val context = LocalContext.current
    var editingLabel by remember { mutableStateOf(false) }
    var selectedCategory by remember { mutableStateOf("Все") }

    MinimalSection {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            listOf(false to "Цифра (48)", true to "Подпись (24)").forEach { (isLbl, title) ->
                val active = editingLabel == isLbl
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .clip(RoundedCornerShape(12.dp))
                        .background(if (active) Color.White else SurfaceElevated)
                        .border(1.dp, if (active) Color.White else Hairline, RoundedCornerShape(12.dp))
                        .clickable { editingLabel = isLbl }
                        .padding(vertical = 8.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = title,
                        color = if (active) Color.Black else TextSecondary,
                        fontSize = 12.sp,
                        fontWeight = if (active) FontWeight.SemiBold else FontWeight.Medium
                    )
                }
            }
        }

        if (editingLabel) {
            HorizontalDivider(color = Hairline, thickness = 1.dp)
            Text("Начертание подписи", color = TextSecondary, fontSize = 12.sp)
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                listOf("thin" to "Тонкий", "regular" to "Обычный", "bold" to "Жирный").forEach { (wId, label) ->
                    val active = config.labelWeight == wId
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .clip(RoundedCornerShape(11.dp))
                            .background(if (active) Color.White else SurfaceElevated)
                            .border(1.dp, if (active) Color.White else Hairline, RoundedCornerShape(11.dp))
                            .clickable { onUpdate(config.copy(labelWeight = wId)) }
                            .padding(vertical = 8.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = label,
                            color = if (active) Color.Black else TextSecondary,
                            fontSize = 12.sp,
                            fontWeight = if (active) FontWeight.SemiBold else FontWeight.Medium
                        )
                    }
                }
            }
            MinimalSwitchRow(
                title = "Курсив",
                checked = config.labelItalic,
                onCheckedChange = { onUpdate(config.copy(labelItalic = it)) }
            )
        }
    }

    if (!editingLabel) {
        val filtered = remember(selectedCategory) {
            if (selectedCategory == "Все") WidgetRenderer.FONT_PRESETS
            else WidgetRenderer.FONT_PRESETS.filter { it.category == selectedCategory }
        }
        val rows = remember(filtered) { filtered.chunked(3) }

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            WidgetRenderer.FONT_CATEGORIES.forEach { category ->
                val active = selectedCategory == category
                Box(
                    modifier = Modifier
                        .clip(CircleShape)
                        .background(if (active) Color.White else SurfaceCard)
                        .border(1.dp, if (active) Color.White else Hairline, CircleShape)
                        .clickable { selectedCategory = category }
                        .padding(horizontal = 12.dp, vertical = 6.dp)
                ) {
                    Text(
                        text = category,
                        color = if (active) Color.Black else TextSecondary,
                        fontSize = 11.sp,
                        fontWeight = if (active) FontWeight.SemiBold else FontWeight.Medium
                    )
                }
            }
        }

        Column(verticalArrangement = Arrangement.spacedBy(9.dp)) {
            rows.forEach { rowPresets ->
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(9.dp)
                ) {
                    rowPresets.forEach { preset ->
                        val selected = config.numberFontId == preset.id
                        val fontFamily = remember(preset.id) {
                            FontFamily(WidgetRenderer.loadTypeface(context, preset.id))
                        }
                        Column(
                            modifier = Modifier
                                .weight(1f)
                                .height(78.dp)
                                .clip(RoundedCornerShape(18.dp))
                                .background(if (selected) Color.White else SurfaceCard)
                                .border(1.dp, if (selected) Color.White else Hairline, RoundedCornerShape(18.dp))
                                .clickable { onUpdate(config.copy(numberFontId = preset.id)) }
                                .padding(horizontal = 6.dp, vertical = 10.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.SpaceBetween
                        ) {
                            Box(modifier = Modifier.weight(1f), contentAlignment = Alignment.Center) {
                                Text(
                                    text = "24",
                                    fontFamily = fontFamily,
                                    color = if (selected) Color.Black else TextPrimary,
                                    fontSize = if (preset.compactPreview) 18.sp else 25.sp,
                                    maxLines = 1
                                )
                            }
                            Text(
                                text = preset.title,
                                color = if (selected) Color.Black.copy(alpha = 0.65f) else TextMuted,
                                fontSize = 10.sp,
                                fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                    repeat(3 - rowPresets.size) { Spacer(Modifier.weight(1f)) }
                }
            }
        }
    } else {
        val rows = remember { ScheduleWidgetRenderer.FONT_PRESETS.chunked(3) }
        Column(verticalArrangement = Arrangement.spacedBy(9.dp)) {
            rows.forEach { rowPresets ->
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(9.dp)
                ) {
                    rowPresets.forEach { preset ->
                        val selected = config.labelFontId == preset.id
                        val resolved = remember(preset.id, config.labelWeight) {
                            ScheduleWidgetRenderer.resolveFont(context, preset.id, config.labelWeight)
                        }
                        val fontFamily = remember(resolved.typeface) { FontFamily(resolved.typeface) }
                        Column(
                            modifier = Modifier
                                .weight(1f)
                                .height(78.dp)
                                .clip(RoundedCornerShape(18.dp))
                                .background(if (selected) Color.White else SurfaceCard)
                                .border(1.dp, if (selected) Color.White else Hairline, RoundedCornerShape(18.dp))
                                .clickable { onUpdate(config.copy(labelFontId = preset.id)) }
                                .padding(horizontal = 6.dp, vertical = 10.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.SpaceBetween
                        ) {
                            Box(modifier = Modifier.weight(1f), contentAlignment = Alignment.Center) {
                                Text(
                                    text = "Дней",
                                    fontFamily = fontFamily,
                                    fontStyle = if (config.labelItalic) FontStyle.Italic else FontStyle.Normal,
                                    fontWeight = if (resolved.needsFakeBold) FontWeight.Bold else FontWeight.Normal,
                                    color = if (selected) Color.Black else TextPrimary,
                                    fontSize = if (preset.id in listOf("unbounded", "jetbrains", "ibmplex", "firacode", "russo")) 15.sp else 18.sp,
                                    maxLines = 1
                                )
                            }
                            Text(
                                text = preset.title,
                                color = if (selected) Color.Black.copy(alpha = 0.65f) else TextMuted,
                                fontSize = 10.sp,
                                fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                    repeat(3 - rowPresets.size) { Spacer(Modifier.weight(1f)) }
                }
            }
        }
    }
}

@Composable
private fun CountdownStyleTab(
    config: CountdownWidgetConfig,
    onUpdate: (CountdownWidgetConfig) -> Unit,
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
        MinimalSwitchRow(
            title = "Подложка из стекла",
            checked = config.showGlassBg,
            onCheckedChange = { onUpdate(config.copy(showGlassBg = it)) }
        )
        if (config.showGlassBg) {
            HorizontalDivider(color = Hairline, thickness = 1.dp)
            ColorSwatchRow(
                label = "Цвет стекла",
                palette = glassPalette,
                selectedColor = config.rectColor,
                onSelect = { onUpdate(config.copy(rectColor = it)) }
            )
            MinimalSlider(
                label = "Плотность стекла",
                valueText = "${(config.glassAlpha * 100).roundToInt()}%",
                value = config.glassAlpha,
                range = 0.06f..0.80f,
                onValueChange = { onUpdate(config.copy(glassAlpha = it)) }
            )
            MinimalSlider(
                label = "Скругление углов",
                valueText = "${config.cornerRadiusDp.roundToInt()} dp",
                value = config.cornerRadiusDp,
                range = 4f..36f,
                onValueChange = { onUpdate(config.copy(cornerRadiusDp = it)) }
            )
        }
    }

    MinimalSection {
        MinimalSwitchRow(
            title = "Стекло и неон для цифры",
            checked = config.numberGlassEffect,
            onCheckedChange = { onUpdate(config.copy(numberGlassEffect = it)) }
        )
        if (config.numberGlassEffect) {
            MinimalSlider(
                label = "Обводка цифры",
                valueText = "${config.numberStrokeWidth.roundToInt()} px",
                value = config.numberStrokeWidth,
                range = 0f..10f,
                onValueChange = { onUpdate(config.copy(numberStrokeWidth = it)) }
            )
            MinimalSlider(
                label = "Свечение (неон)",
                valueText = "${(config.numberGlowIntensity * 100).roundToInt()}%",
                value = config.numberGlowIntensity,
                range = 0f..0.9f,
                onValueChange = { onUpdate(config.copy(numberGlowIntensity = it)) }
            )
        }
        HorizontalDivider(color = Hairline, thickness = 1.dp)
        MinimalSwitchRow(
            title = "Градиент цифры",
            checked = config.useGradient,
            onCheckedChange = { onUpdate(config.copy(useGradient = it)) }
        )
        ColorSwatchRow(
            label = if (config.useGradient) "Верхний цвет цифры" else "Цвет цифры",
            palette = textPalette,
            selectedColor = config.numberColorStart,
            onSelect = { onUpdate(config.copy(numberColorStart = it)) }
        )
        if (config.useGradient) {
            ColorSwatchRow(
                label = "Нижний цвет цифры",
                palette = textPalette,
                selectedColor = config.numberColorEnd,
                onSelect = { onUpdate(config.copy(numberColorEnd = it)) }
            )
        }
    }

    MinimalSection {
        ColorSwatchRow(
            label = "Цвет названия",
            palette = textPalette,
            selectedColor = config.textColor,
            onSelect = { onUpdate(config.copy(textColor = it)) }
        )
        HorizontalDivider(color = Hairline, thickness = 1.dp)
        ColorSwatchRow(
            label = "Цвет подписи и даты",
            palette = textPalette,
            selectedColor = config.subColor,
            onSelect = { onUpdate(config.copy(subColor = it)) }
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
                Text(
                    text = "Применить стиль ко всем стеклянным",
                    color = TextPrimary,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.SemiBold
                )
            }
        }
    }
}

@Composable
private fun ReminderListTab(
    config: ReminderWidgetConfig,
    nowMs: Long,
    onPersist: (ReminderWidgetConfig) -> Unit
) {
    val context = LocalContext.current

    var draftTitle by rememberSaveable { mutableStateOf("") }
    var draftNotifyText by rememberSaveable { mutableStateOf("") }
    var draftRepeatMode by rememberSaveable { mutableStateOf("none") }
    var draftIntervalHours by rememberSaveable { mutableIntStateOf(2) }
    var draftQuietNight by rememberSaveable { mutableStateOf(true) }

    val defaultCal = remember {
        Calendar.getInstance().apply {
            add(Calendar.HOUR_OF_DAY, 1)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }
    }
    var selYear by rememberSaveable { mutableIntStateOf(defaultCal.get(Calendar.YEAR)) }
    var selMonth by rememberSaveable { mutableIntStateOf(defaultCal.get(Calendar.MONTH)) }
    var selDay by rememberSaveable { mutableIntStateOf(defaultCal.get(Calendar.DAY_OF_MONTH)) }
    var selHour by rememberSaveable { mutableIntStateOf(defaultCal.get(Calendar.HOUR_OF_DAY)) }
    var selMinute by rememberSaveable { mutableIntStateOf(defaultCal.get(Calendar.MINUTE)) }

    val selectedTriggerMs = remember(selYear, selMonth, selDay, selHour, selMinute) {
        Calendar.getInstance().apply {
            set(Calendar.YEAR, selYear)
            set(Calendar.MONTH, selMonth)
            set(Calendar.DAY_OF_MONTH, selDay)
            set(Calendar.HOUR_OF_DAY, selHour)
            set(Calendar.MINUTE, selMinute)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }.timeInMillis
    }

    val dateDisplay = remember(selectedTriggerMs, nowMs) {
        val label = ReminderWidgetRenderer.formatEventDateLabel(selectedTriggerMs, nowMs)
        val numeric = SimpleDateFormat("dd.MM", Locale.getDefault()).format(Date(selectedTriggerMs))
        if (label == numeric) numeric else "$label · $numeric"
    }
    val timeDisplay = remember(selHour, selMinute) {
        String.format(Locale.US, "%02d:%02d", selHour, selMinute)
    }

    MinimalSection {
        Text(
            text = "Новое напоминание",
            color = TextPrimary,
            fontSize = 14.sp,
            fontWeight = FontWeight.SemiBold
        )

        MinimalTextInput(
            value = draftTitle,
            placeholder = "Событие",
            modifier = Modifier.fillMaxWidth(),
            onValueChange = { draftTitle = it }
        )

        MinimalTextInput(
            value = draftNotifyText,
            placeholder = "Текст пуш-уведомления (напр. Пей воду)",
            modifier = Modifier.fillMaxWidth(),
            onValueChange = { draftNotifyText = it }
        )

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Box(
                modifier = Modifier
                    .weight(1.25f)
                    .height(42.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .background(SurfaceElevated)
                    .border(1.dp, Hairline, RoundedCornerShape(12.dp))
                    .clickable {
                        DatePickerDialog(
                            context,
                            { _, y, m, d ->
                                selYear = y
                                selMonth = m
                                selDay = d
                            },
                            selYear,
                            selMonth,
                            selDay
                        ).show()
                    }
                    .padding(horizontal = 12.dp),
                contentAlignment = Alignment.CenterStart
            ) {
                Text(
                    text = "Дата: $dateDisplay",
                    color = TextPrimary,
                    fontSize = 12.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }

            Box(
                modifier = Modifier
                    .weight(0.85f)
                    .height(42.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .background(SurfaceElevated)
                    .border(1.dp, Hairline, RoundedCornerShape(12.dp))
                    .clickable {
                        TimePickerDialog(
                            context,
                            { _, h, min ->
                                selHour = h
                                selMinute = min
                            },
                            selHour,
                            selMinute,
                            true
                        ).show()
                    }
                    .padding(horizontal = 12.dp),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = "Время: $timeDisplay",
                    color = TextPrimary,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Medium,
                    maxLines = 1
                )
            }
        }

        Text("Повтор", color = TextSecondary, fontSize = 12.sp)
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            ReminderWidgetRenderer.REPEAT_MODES.forEach { (modeId, label) ->
                val active = draftRepeatMode == modeId
                Box(
                    modifier = Modifier
                        .clip(CircleShape)
                        .background(if (active) Color.White else SurfaceElevated)
                        .border(1.dp, if (active) Color.White else Hairline, CircleShape)
                        .clickable { draftRepeatMode = modeId }
                        .padding(horizontal = 12.dp, vertical = 6.dp)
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

        if (draftRepeatMode == "interval") {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("Интервал:", color = TextSecondary, fontSize = 12.sp)
                listOf(1, 2, 3, 4, 6, 8, 12).forEach { hrs ->
                    val active = draftIntervalHours == hrs
                    Box(
                        modifier = Modifier
                            .clip(CircleShape)
                            .background(if (active) Color.White else SurfaceElevated)
                            .border(1.dp, if (active) Color.White else Hairline, CircleShape)
                            .clickable { draftIntervalHours = hrs }
                            .padding(horizontal = 10.dp, vertical = 5.dp)
                    ) {
                        Text(
                            text = "$hrs ч",
                            color = if (active) Color.Black else TextSecondary,
                            fontSize = 11.sp,
                            fontWeight = if (active) FontWeight.SemiBold else FontWeight.Medium
                        )
                    }
                }
            }
            MinimalSwitchRow(
                title = "Тихая ночь (23:00–08:00)",
                checked = draftQuietNight,
                onCheckedChange = { draftQuietNight = it }
            )
        }

        Box(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(14.dp))
                .background(Color.White)
                .clickable {
                    val cleanTitle = draftTitle.trim()
                    if (cleanTitle.isEmpty()) {
                        Toast.makeText(context, "Введите название события", Toast.LENGTH_SHORT).show()
                        return@clickable
                    }
                    val nowCheck = System.currentTimeMillis()
                    val candidateItem = ReminderItem(
                        id = nowCheck,
                        title = cleanTitle,
                        notifyText = draftNotifyText.trim(),
                        triggerAtMs = selectedTriggerMs,
                        notified = false,
                        repeatMode = draftRepeatMode,
                        intervalHours = draftIntervalHours,
                        quietNight = draftQuietNight
                    )
                    val finalTriggerMs = if (selectedTriggerMs <= nowCheck) {
                        if (draftRepeatMode != "none") {
                            ReminderWidgetRenderer.computeNextOccurrence(candidateItem, nowCheck)
                                ?: run {
                                    Toast.makeText(context, "Выберите будущее время", Toast.LENGTH_SHORT).show()
                                    return@clickable
                                }
                        } else {
                            Toast.makeText(context, "Выберите будущее время", Toast.LENGTH_SHORT).show()
                            return@clickable
                        }
                    } else {
                        selectedTriggerMs
                    }
                    val newItem = candidateItem.copy(triggerAtMs = finalTriggerMs)
                    val updated = config.copy(
                        items = (config.items + newItem).sortedBy { it.triggerAtMs }
                    )
                    onPersist(updated)
                    draftTitle = ""
                    draftNotifyText = ""
                    Toast.makeText(context, "Напоминание добавлено", Toast.LENGTH_SHORT).show()
                }
                .padding(vertical = 11.dp),
            contentAlignment = Alignment.Center
        ) {
            Text(
                text = "+  Добавить напоминание",
                color = Color.Black,
                fontSize = 13.sp,
                fontWeight = FontWeight.SemiBold
            )
        }
    }

    val upcoming = config.items.filter { !it.notified && it.triggerAtMs > nowMs }
    val past = config.items.filter { it.notified || it.triggerAtMs <= nowMs }

    MinimalSection {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = "Очередь напоминаний",
                color = TextPrimary,
                fontSize = 14.sp,
                fontWeight = FontWeight.SemiBold
            )
            Text(
                text = "${upcoming.size}",
                color = TextMuted,
                fontSize = 12.sp,
                fontWeight = FontWeight.Medium
            )
        }

        if (upcoming.isEmpty()) {
            Text(
                text = "Активных напоминаний нет — виджет покажет «Напоминаний не найдено».",
                color = TextMuted,
                fontSize = 12.sp,
                lineHeight = 17.sp
            )
        } else {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                upcoming.forEachIndexed { idx, item ->
                    val isNext = idx == 0
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(14.dp))
                            .background(SurfaceElevated)
                            .border(
                                1.dp,
                                if (isNext) Color.White.copy(alpha = 0.28f) else Hairline,
                                RoundedCornerShape(14.dp)
                            )
                            .padding(horizontal = 12.dp, vertical = 10.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(
                            modifier = Modifier.weight(1f),
                            verticalArrangement = Arrangement.spacedBy(2.dp)
                        ) {
                            Text(
                                text = item.title,
                                color = TextPrimary,
                                fontSize = 13.sp,
                                fontWeight = FontWeight.SemiBold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            if (item.notifyText.isNotBlank()) {
                                Text(
                                    text = "Пуш: ${item.notifyText}",
                                    color = TextSecondary,
                                    fontSize = 11.sp,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            Text(
                                text = "${ReminderWidgetRenderer.formatEventDateLabel(item.triggerAtMs, nowMs)} · ${ReminderWidgetRenderer.formatEventTime(item.triggerAtMs)} (${ReminderWidgetRenderer.formatTimeRemaining(item.triggerAtMs, nowMs)})",
                                color = if (isNext) StatusGreen else TextMuted,
                                fontSize = 11.sp
                            )
                            if (item.repeatMode != "none") {
                                Text(
                                    text = "↻ ${ReminderWidgetRenderer.formatRepeatLabel(item)}",
                                    color = TextSecondary,
                                    fontSize = 10.sp
                                )
                            }
                        }

                        Spacer(Modifier.width(8.dp))

                        Box(
                            modifier = Modifier
                                .size(32.dp)
                                .clip(RoundedCornerShape(10.dp))
                                .background(SurfaceCard)
                                .border(1.dp, Hairline, RoundedCornerShape(10.dp))
                                .clickable {
                                    val updated = config.copy(
                                        items = config.items.filterNot { it.id == item.id }
                                    )
                                    onPersist(updated)
                                },
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = "×",
                                color = TextSecondary,
                                fontSize = 16.sp,
                                fontWeight = FontWeight.Medium
                            )
                        }
                    }
                }
            }
        }

        if (past.isNotEmpty()) {
            HorizontalDivider(color = Hairline, thickness = 1.dp)
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "Завершённые (${past.size})",
                    color = TextMuted,
                    fontSize = 12.sp
                )
                Text(
                    text = "Очистить",
                    color = DangerTint,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Medium,
                    modifier = Modifier
                        .clip(RoundedCornerShape(8.dp))
                        .background(DangerTint.copy(alpha = 0.1f))
                        .clickable {
                            val updated = config.copy(items = upcoming)
                            onPersist(updated)
                        }
                        .padding(horizontal = 10.dp, vertical = 5.dp)
                )
            }
        }
    }
}

@Composable
private fun ReminderFontTab(
    config: ReminderWidgetConfig,
    onUpdate: (ReminderWidgetConfig) -> Unit
) {
    val context = LocalContext.current
    var editingTime by remember { mutableStateOf(false) }

    val selectedFontId = if (editingTime) config.timeFontId else config.textFontId
    val selectedWeight = if (editingTime) config.timeWeight else config.textWeight
    val selectedItalic = if (editingTime) config.timeItalic else config.textItalic
    val sampleText = if (editingTime) "18:30" else "Текст"
    val rows = remember { ReminderWidgetRenderer.FONT_PRESETS.chunked(3) }

    MinimalSection {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            listOf(false to "Текст события", true to "Время и таймер").forEach { (isTime, label) ->
                val active = editingTime == isTime
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .clip(RoundedCornerShape(12.dp))
                        .background(if (active) Color.White else SurfaceElevated)
                        .border(1.dp, if (active) Color.White else Hairline, RoundedCornerShape(12.dp))
                        .clickable { editingTime = isTime }
                        .padding(vertical = 8.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = label,
                        color = if (active) Color.Black else TextSecondary,
                        fontSize = 12.sp,
                        fontWeight = if (active) FontWeight.SemiBold else FontWeight.Medium
                    )
                }
            }
        }

        HorizontalDivider(color = Hairline, thickness = 1.dp)

        Text("Начертание", color = TextSecondary, fontSize = 12.sp)
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            listOf(
                "thin" to "Тонкий",
                "regular" to "Обычный",
                "bold" to "Жирный"
            ).forEach { (weightId, label) ->
                val active = selectedWeight == weightId
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .clip(RoundedCornerShape(11.dp))
                        .background(if (active) Color.White else SurfaceElevated)
                        .border(1.dp, if (active) Color.White else Hairline, RoundedCornerShape(11.dp))
                        .clickable {
                            onUpdate(
                                if (editingTime) config.copy(timeWeight = weightId)
                                else config.copy(textWeight = weightId)
                            )
                        }
                        .padding(vertical = 8.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = label,
                        color = if (active) Color.Black else TextSecondary,
                        fontSize = 12.sp,
                        fontWeight = if (active) FontWeight.SemiBold else FontWeight.Medium
                    )
                }
            }
        }

        MinimalSwitchRow(
            title = if (editingTime) "Курсив для времени" else "Курсив для текста",
            checked = selectedItalic,
            onCheckedChange = { checked ->
                onUpdate(
                    if (editingTime) config.copy(timeItalic = checked)
                    else config.copy(textItalic = checked)
                )
            }
        )
    }

    Column(verticalArrangement = Arrangement.spacedBy(9.dp)) {
        rows.forEach { rowPresets ->
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(9.dp)
            ) {
                rowPresets.forEach { preset ->
                    val selected = selectedFontId == preset.id
                    val resolved = remember(preset.id, selectedWeight) {
                        ReminderWidgetRenderer.resolveFont(context, preset.id, selectedWeight)
                    }
                    val fontFamily = remember(resolved.typeface) {
                        FontFamily(resolved.typeface)
                    }

                    Column(
                        modifier = Modifier
                            .weight(1f)
                            .height(78.dp)
                            .clip(RoundedCornerShape(18.dp))
                            .background(if (selected) Color.White else SurfaceCard)
                            .border(
                                width = 1.dp,
                                color = if (selected) Color.White else Hairline,
                                shape = RoundedCornerShape(18.dp)
                            )
                            .clickable {
                                onUpdate(
                                    if (editingTime) config.copy(timeFontId = preset.id)
                                    else config.copy(textFontId = preset.id)
                                )
                            }
                            .padding(horizontal = 6.dp, vertical = 10.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.SpaceBetween
                    ) {
                        Box(
                            modifier = Modifier.weight(1f),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = sampleText,
                                fontFamily = fontFamily,
                                fontStyle = if (selectedItalic) FontStyle.Italic else FontStyle.Normal,
                                fontWeight = if (resolved.needsFakeBold) FontWeight.Bold else FontWeight.Normal,
                                color = if (selected) Color.Black else TextPrimary,
                                fontSize = if (preset.id in listOf("unbounded", "jetbrains", "ibmplex", "firacode", "russo")) 15.sp else 18.sp,
                                maxLines = 1,
                                softWrap = false,
                                overflow = TextOverflow.Clip
                            )
                        }
                        Text(
                            text = preset.title,
                            color = if (selected) Color.Black.copy(alpha = 0.65f) else TextMuted,
                            fontSize = 10.sp,
                            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }

                repeat(3 - rowPresets.size) {
                    Spacer(modifier = Modifier.weight(1f))
                }
            }
        }
    }
}

@Composable
private fun ReminderStyleTab(
    config: ReminderWidgetConfig,
    onUpdate: (ReminderWidgetConfig) -> Unit,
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
        ColorSwatchRow(
            label = "Цвет окна (стекла)",
            palette = glassPalette,
            selectedColor = config.rectColor,
            onSelect = { onUpdate(config.copy(rectColor = it)) }
        )

        MinimalSlider(
            label = "Плотность стекла",
            valueText = "${(config.glassAlpha * 100).roundToInt()}%",
            value = config.glassAlpha,
            range = 0.06f..0.80f,
            onValueChange = { onUpdate(config.copy(glassAlpha = it)) }
        )

        MinimalSlider(
            label = "Скругление углов",
            valueText = "${config.cornerRadiusDp.roundToInt()} dp",
            value = config.cornerRadiusDp,
            range = 4f..36f,
            onValueChange = { onUpdate(config.copy(cornerRadiusDp = it)) }
        )
    }

    MinimalSection {
        ColorSwatchRow(
            label = "Цвет текста события",
            palette = textPalette,
            selectedColor = config.textColor,
            onSelect = { onUpdate(config.copy(textColor = it)) }
        )

        HorizontalDivider(color = Hairline, thickness = 1.dp)

        ColorSwatchRow(
            label = "Цвет времени",
            palette = textPalette,
            selectedColor = config.timeColor,
            onSelect = { onUpdate(config.copy(timeColor = it)) }
        )

        HorizontalDivider(color = Hairline, thickness = 1.dp)

        ColorSwatchRow(
            label = "Цвет таймера (сколько осталось)",
            palette = textPalette,
            selectedColor = config.countdownColor,
            onSelect = { onUpdate(config.copy(countdownColor = it)) }
        )
    }

    MinimalSection {
        Text(
            text = "Единый стиль стекла",
            color = TextPrimary,
            fontSize = 14.sp,
            fontWeight = FontWeight.Medium
        )
        Text(
            text = "Скопировать цвет стекла, плотность, углы, цвета и шрифты сразу на все стеклянные виджеты.",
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
            Text(
                text = "Применить стиль ко всем стеклянным",
                color = TextPrimary,
                fontSize = 12.sp,
                fontWeight = FontWeight.SemiBold
            )
        }
    }
}

@Composable
private fun GlassPreviewBackdrop(modifier: Modifier = Modifier) {
    Canvas(modifier = modifier) {
        drawRect(
            brush = Brush.linearGradient(
                colors = listOf(Color(0xFF0E1320), Color(0xFF191528), Color(0xFF0C1720)),
                start = Offset.Zero,
                end = Offset(size.width, size.height)
            )
        )
        drawCircle(
            brush = Brush.radialGradient(
                colors = listOf(Color(0x5538BDF8), Color.Transparent),
                center = Offset(size.width * 0.22f, size.height * 0.28f),
                radius = size.width * 0.36f
            ),
            radius = size.width * 0.36f,
            center = Offset(size.width * 0.22f, size.height * 0.28f)
        )
        drawCircle(
            brush = Brush.radialGradient(
                colors = listOf(Color(0x55A78BFA), Color.Transparent),
                center = Offset(size.width * 0.78f, size.height * 0.74f),
                radius = size.width * 0.40f
            ),
            radius = size.width * 0.40f,
            center = Offset(size.width * 0.78f, size.height * 0.74f)
        )
    }
}

@Composable
private fun ScheduleEventsTab(
    config: ScheduleWidgetConfig,
    selectedDay: Int,
    onUpdate: (ScheduleWidgetConfig) -> Unit
) {
    val dayItems = config.itemsForDay(selectedDay)
    val canAddMore = dayItems.size < ScheduleWidgetRenderer.MAX_ITEMS
    val isWeekend = selectedDay >= 5
    val dayTitle = ScheduleWidgetRenderer.DAYS_FULL[selectedDay.coerceIn(0, 6)]

    MinimalSection {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = dayTitle,
                color = if (isWeekend) WeekendRed else TextPrimary,
                fontSize = 14.sp,
                fontWeight = FontWeight.SemiBold
            )
            Text(
                text = "${dayItems.size} / ${ScheduleWidgetRenderer.MAX_ITEMS}",
                color = TextMuted,
                fontSize = 11.sp,
                fontWeight = FontWeight.Medium
            )
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Text(
                text = "Событие",
                color = TextSecondary,
                fontSize = 12.sp,
                fontWeight = FontWeight.Medium,
                modifier = Modifier.weight(1.55f)
            )
            Text(
                text = "Время",
                color = TextSecondary,
                fontSize = 12.sp,
                fontWeight = FontWeight.Medium,
                modifier = Modifier.weight(0.85f)
            )
            Spacer(Modifier.width(34.dp))
        }

        key(selectedDay) {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                dayItems.forEachIndexed { index, item ->
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        MinimalTextInput(
                            value = item.title,
                            placeholder = "Событие",
                            modifier = Modifier.weight(1.55f),
                            onValueChange = { newTitle ->
                                val updated = dayItems.toMutableList()
                                updated[index] = item.copy(title = newTitle)
                                onUpdate(config.withDayItems(selectedDay, updated))
                            }
                        )

                        MinimalTextInput(
                            value = item.time,
                            placeholder = "08:30",
                            modifier = Modifier.weight(0.85f),
                            onValueChange = { newTime ->
                                val updated = dayItems.toMutableList()
                                updated[index] = item.copy(time = newTime)
                                onUpdate(config.withDayItems(selectedDay, updated))
                            }
                        )

                        Box(
                            modifier = Modifier
                                .size(34.dp)
                                .clip(RoundedCornerShape(10.dp))
                                .background(SurfaceElevated)
                                .border(1.dp, Hairline, RoundedCornerShape(10.dp))
                                .clickable {
                                    if (dayItems.size > 1) {
                                        val updated = dayItems.toMutableList()
                                        updated.removeAt(index)
                                        onUpdate(config.withDayItems(selectedDay, updated))
                                    } else {
                                        onUpdate(config.withDayItems(selectedDay, listOf(ScheduleItem("", ""))))
                                    }
                                },
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = "×",
                                color = TextSecondary,
                                fontSize = 16.sp,
                                fontWeight = FontWeight.Medium
                            )
                        }
                    }
                }
            }
        }

        Box(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(14.dp))
                .background(if (canAddMore) SurfaceElevated else SurfaceElevated.copy(alpha = 0.45f))
                .border(
                    width = 1.dp,
                    color = if (canAddMore) Color.White.copy(alpha = 0.16f) else Hairline,
                    shape = RoundedCornerShape(14.dp)
                )
                .clickable(enabled = canAddMore) {
                    val updated = dayItems.toMutableList()
                    updated.add(ScheduleItem("", ""))
                    onUpdate(config.withDayItems(selectedDay, updated))
                }
                .padding(vertical = 11.dp),
            contentAlignment = Alignment.Center
        ) {
            Text(
                text = if (canAddMore) "+  Добавить строку" else "Достигнут предел (15 строк)",
                color = if (canAddMore) TextPrimary else TextMuted,
                fontSize = 13.sp,
                fontWeight = FontWeight.SemiBold
            )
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
            text = "Указывайте время как 08:30 или 08:30–10:00 — виджет сам подсветит текущее событие и затемнит прошедшие.",
            color = TextMuted,
            fontSize = 12.sp,
            lineHeight = 17.sp
        )
    }
}

@Composable
private fun MinimalTextInput(
    value: String,
    placeholder: String,
    modifier: Modifier = Modifier,
    onValueChange: (String) -> Unit
) {
    Box(
        modifier = modifier
            .height(42.dp)
            .clip(RoundedCornerShape(12.dp))
            .background(SurfaceElevated)
            .border(1.dp, Hairline, RoundedCornerShape(12.dp))
            .padding(horizontal = 11.dp),
        contentAlignment = Alignment.CenterStart
    ) {
        if (value.isEmpty()) {
            Text(
                text = placeholder,
                color = TextMuted,
                fontSize = 13.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
        BasicTextField(
            value = value,
            onValueChange = onValueChange,
            singleLine = true,
            cursorBrush = SolidColor(Color.White),
            textStyle = TextStyle(
                color = TextPrimary,
                fontSize = 13.sp,
                fontWeight = FontWeight.Normal
            ),
            modifier = Modifier.fillMaxWidth()
        )
    }
}

@Composable
private fun ScheduleFontTab(
    config: ScheduleWidgetConfig,
    onUpdate: (ScheduleWidgetConfig) -> Unit
) {
    val context = LocalContext.current
    var editingTime by remember { mutableStateOf(false) }

    val selectedFontId = if (editingTime) config.timeFontId else config.textFontId
    val selectedWeight = if (editingTime) config.timeWeight else config.textWeight
    val selectedItalic = if (editingTime) config.timeItalic else config.textItalic
    val sampleText = if (editingTime) "08:30" else "Текст"
    val rows = remember { ScheduleWidgetRenderer.FONT_PRESETS.chunked(3) }

    MinimalSection {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            listOf(false to "Текст событий", true to "Время").forEach { (isTime, label) ->
                val active = editingTime == isTime
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .clip(RoundedCornerShape(12.dp))
                        .background(if (active) Color.White else SurfaceElevated)
                        .border(1.dp, if (active) Color.White else Hairline, RoundedCornerShape(12.dp))
                        .clickable { editingTime = isTime }
                        .padding(vertical = 8.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = label,
                        color = if (active) Color.Black else TextSecondary,
                        fontSize = 12.sp,
                        fontWeight = if (active) FontWeight.SemiBold else FontWeight.Medium
                    )
                }
            }
        }

        HorizontalDivider(color = Hairline, thickness = 1.dp)

        Text("Начертание", color = TextSecondary, fontSize = 12.sp)
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            listOf(
                "thin" to "Тонкий",
                "regular" to "Обычный",
                "bold" to "Жирный"
            ).forEach { (weightId, label) ->
                val active = selectedWeight == weightId
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .clip(RoundedCornerShape(11.dp))
                        .background(if (active) Color.White else SurfaceElevated)
                        .border(1.dp, if (active) Color.White else Hairline, RoundedCornerShape(11.dp))
                        .clickable {
                            onUpdate(
                                if (editingTime) config.copy(timeWeight = weightId)
                                else config.copy(textWeight = weightId)
                            )
                        }
                        .padding(vertical = 8.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = label,
                        color = if (active) Color.Black else TextSecondary,
                        fontSize = 12.sp,
                        fontWeight = if (active) FontWeight.SemiBold else FontWeight.Medium
                    )
                }
            }
        }

        MinimalSwitchRow(
            title = if (editingTime) "Курсив для времени" else "Курсив для текста",
            checked = selectedItalic,
            onCheckedChange = { checked ->
                onUpdate(
                    if (editingTime) config.copy(timeItalic = checked)
                    else config.copy(textItalic = checked)
                )
            }
        )
    }

    Column(verticalArrangement = Arrangement.spacedBy(9.dp)) {
        rows.forEach { rowPresets ->
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(9.dp)
            ) {
                rowPresets.forEach { preset ->
                    val selected = selectedFontId == preset.id
                    val resolved = remember(preset.id, selectedWeight) {
                        ScheduleWidgetRenderer.resolveFont(context, preset.id, selectedWeight)
                    }
                    val fontFamily = remember(resolved.typeface) {
                        FontFamily(resolved.typeface)
                    }

                    Column(
                        modifier = Modifier
                            .weight(1f)
                            .height(78.dp)
                            .clip(RoundedCornerShape(18.dp))
                            .background(if (selected) Color.White else SurfaceCard)
                            .border(
                                width = 1.dp,
                                color = if (selected) Color.White else Hairline,
                                shape = RoundedCornerShape(18.dp)
                            )
                            .clickable {
                                onUpdate(
                                    if (editingTime) config.copy(timeFontId = preset.id)
                                    else config.copy(textFontId = preset.id)
                                )
                            }
                            .padding(horizontal = 6.dp, vertical = 10.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.SpaceBetween
                    ) {
                        Box(
                            modifier = Modifier.weight(1f),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = sampleText,
                                fontFamily = fontFamily,
                                fontStyle = if (selectedItalic) FontStyle.Italic else FontStyle.Normal,
                                fontWeight = if (resolved.needsFakeBold) FontWeight.Bold else FontWeight.Normal,
                                color = if (selected) Color.Black else TextPrimary,
                                fontSize = if (preset.id in listOf("unbounded", "jetbrains", "ibmplex", "firacode", "russo")) 15.sp else 18.sp,
                                maxLines = 1,
                                softWrap = false,
                                overflow = TextOverflow.Clip
                            )
                        }
                        Text(
                            text = preset.title,
                            color = if (selected) Color.Black.copy(alpha = 0.65f) else TextMuted,
                            fontSize = 10.sp,
                            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }

                repeat(3 - rowPresets.size) {
                    Spacer(modifier = Modifier.weight(1f))
                }
            }
        }
    }
}

@Composable
private fun ScheduleStyleTab(
    config: ScheduleWidgetConfig,
    onUpdate: (ScheduleWidgetConfig) -> Unit,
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
        ColorSwatchRow(
            label = "Цвет прямоугольника (стекла)",
            palette = glassPalette,
            selectedColor = config.rectColor,
            onSelect = { onUpdate(config.copy(rectColor = it)) }
        )

        MinimalSlider(
            label = "Плотность стекла",
            valueText = "${(config.glassAlpha * 100).roundToInt()}%",
            value = config.glassAlpha,
            range = 0.08f..0.75f,
            onValueChange = { onUpdate(config.copy(glassAlpha = it)) }
        )

        MinimalSlider(
            label = "Скругление углов",
            valueText = "${config.cornerRadiusDp.roundToInt()} dp",
            value = config.cornerRadiusDp,
            range = 4f..36f,
            onValueChange = { onUpdate(config.copy(cornerRadiusDp = it)) }
        )

        HorizontalDivider(color = Hairline, thickness = 1.dp)

        MinimalSwitchRow(
            title = "Тонкие разделители строк",
            checked = config.showDividers,
            onCheckedChange = { onUpdate(config.copy(showDividers = it)) }
        )

        HorizontalDivider(color = Hairline, thickness = 1.dp)

        MinimalSwitchRow(
            title = "Подсветка текущего события",
            checked = config.highlightActive,
            onCheckedChange = { onUpdate(config.copy(highlightActive = it)) }
        )

        if (config.highlightActive) {
            ColorSwatchRow(
                label = "Цвет акцента",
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
        }
    }

    MinimalSection {
        ColorSwatchRow(
            label = "Цвет текста событий",
            palette = textPalette,
            selectedColor = config.textColor,
            onSelect = { onUpdate(config.copy(textColor = it)) }
        )

        HorizontalDivider(color = Hairline, thickness = 1.dp)

        ColorSwatchRow(
            label = "Цвет времени",
            palette = textPalette,
            selectedColor = config.timeColor,
            onSelect = { onUpdate(config.copy(timeColor = it)) }
        )
    }

    MinimalSection {
        Text(
            text = "Единый стиль стекла",
            color = TextPrimary,
            fontSize = 14.sp,
            fontWeight = FontWeight.Medium
        )
        Text(
            text = "Скопировать цвет стекла, плотность, углы, цвета и шрифты сразу на все стеклянные виджеты.",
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
            Text(
                text = "Применить стиль ко всем стеклянным",
                color = TextPrimary,
                fontSize = 12.sp,
                fontWeight = FontWeight.SemiBold
            )
        }
    }
}

@Composable
private fun OverlayPill(
    text: String,
    active: Boolean,
    onClick: () -> Unit
) {
    Row(
        modifier = Modifier
            .clip(CircleShape)
            .background(Color(0xB80A0A0E))
            .border(
                width = 1.dp,
                color = if (active) Color.White.copy(alpha = 0.45f) else Color.White.copy(alpha = 0.14f),
                shape = CircleShape
            )
            .clickable(onClick = onClick)
            .padding(horizontal = 13.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        if (active) {
            Box(
                modifier = Modifier
                    .size(6.dp)
                    .clip(CircleShape)
                    .background(Color.White)
            )
        }
        Text(
            text = text,
            color = TextPrimary,
            fontSize = 12.sp,
            fontWeight = FontWeight.Medium
        )
    }
}

@Composable
private fun InfoBadge(text: String) {
    Box(
        modifier = Modifier
            .clip(CircleShape)
            .background(SurfaceCard)
            .border(1.dp, Hairline, CircleShape)
            .padding(horizontal = 10.dp, vertical = 5.dp)
    ) {
        Text(
            text = text,
            color = TextSecondary,
            fontSize = 11.sp,
            fontWeight = FontWeight.Medium
        )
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

        for (r in 0..rows) {
            for (c in 0..cols) {
                drawRect(
                    color = if ((r + c) % 2 == 0) darkA else darkB,
                    topLeft = Offset(c * cellPx, r * cellPx),
                    size = Size(cellPx, cellPx)
                )
            }
        }
    }
}

@Composable
private fun ActionPill(
    text: String,
    active: Boolean,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    Box(
        modifier = modifier
            .clip(RoundedCornerShape(14.dp))
            .background(if (active) Color.White else SurfaceCard)
            .border(
                width = 1.dp,
                color = if (active) Color.White else Hairline,
                shape = RoundedCornerShape(14.dp)
            )
            .clickable(onClick = onClick)
            .padding(horizontal = 6.dp, vertical = 10.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = text,
            color = if (active) Color.Black else TextPrimary,
            fontSize = 11.sp,
            fontWeight = if (active) FontWeight.SemiBold else FontWeight.Medium,
            maxLines = 1,
            softWrap = false,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
private fun FontTab(config: WidgetConfig, onUpdate: (WidgetConfig) -> Unit) {
    val context = LocalContext.current
    var selectedCategory by remember { mutableStateOf("Все") }
    val sampleText = if (config.hideColon) "2145" else "21:45"

    val filteredPresets = remember(selectedCategory) {
        if (selectedCategory == "Все") {
            WidgetRenderer.FONT_PRESETS
        } else {
            WidgetRenderer.FONT_PRESETS.filter { it.category == selectedCategory }
        }
    }
    val rows = remember(filteredPresets) { filteredPresets.chunked(3) }

    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            WidgetRenderer.FONT_CATEGORIES.forEach { category ->
                val active = selectedCategory == category
                val label = if (category == "Все") {
                    "Все · ${WidgetRenderer.FONT_PRESETS.size}"
                } else {
                    category
                }
                Box(
                    modifier = Modifier
                        .clip(CircleShape)
                        .background(if (active) Color.White else SurfaceCard)
                        .border(
                            1.dp,
                            if (active) Color.White else Hairline,
                            CircleShape
                        )
                        .clickable { selectedCategory = category }
                        .padding(horizontal = 12.dp, vertical = 6.dp)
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

        Column(verticalArrangement = Arrangement.spacedBy(9.dp)) {
            rows.forEach { rowPresets ->
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(9.dp)
                ) {
                    rowPresets.forEach { preset ->
                        val selected = config.presetNumber == preset.id
                        val fontFamily = remember(preset.id) {
                            FontFamily(WidgetRenderer.loadTypeface(context, preset.id))
                        }

                        Column(
                            modifier = Modifier
                                .weight(1f)
                                .height(78.dp)
                                .clip(RoundedCornerShape(18.dp))
                                .background(if (selected) Color.White else SurfaceCard)
                                .border(
                                    width = 1.dp,
                                    color = if (selected) Color.White else Hairline,
                                    shape = RoundedCornerShape(18.dp)
                                )
                                .clickable {
                                    onUpdate(config.copy(presetNumber = preset.id))
                                }
                                .padding(horizontal = 6.dp, vertical = 10.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.SpaceBetween
                        ) {
                            Box(
                                modifier = Modifier.weight(1f),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    text = sampleText,
                                    fontFamily = fontFamily,
                                    color = if (selected) Color.Black else TextPrimary,
                                    fontSize = if (preset.compactPreview) 15.sp else 23.sp,
                                    maxLines = 1,
                                    softWrap = false,
                                    overflow = TextOverflow.Clip
                                )
                            }
                            Text(
                                text = preset.title,
                                color = if (selected) Color.Black.copy(alpha = 0.65f) else TextMuted,
                                fontSize = 10.sp,
                                fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }

                    repeat(3 - rowPresets.size) {
                        Spacer(modifier = Modifier.weight(1f))
                    }
                }
            }
        }
    }
}

@Composable
private fun StatusRow(label: String, ok: Boolean) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .background(SurfaceElevated)
            .padding(horizontal = 12.dp, vertical = 10.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(label, color = TextPrimary, fontSize = 13.sp)
        Text(
            text = if (ok) "Активно" else "Требуется",
            color = if (ok) StatusGreen else StatusAmber,
            fontSize = 12.sp,
            fontWeight = FontWeight.Medium
        )
    }
}

@Composable
private fun MinimalSection(content: @Composable ColumnScope.() -> Unit) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(22.dp))
            .background(SurfaceCard)
            .border(1.dp, Hairline, RoundedCornerShape(22.dp))
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
        content = content
    )
}

@Composable
private fun MinimalSwitchRow(
    title: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(title, color = TextPrimary, fontSize = 14.sp, fontWeight = FontWeight.Normal)
        Switch(
            checked = checked,
            onCheckedChange = onCheckedChange,
            colors = SwitchDefaults.colors(
                checkedThumbColor = Color.Black,
                checkedTrackColor = Color.White,
                uncheckedThumbColor = TextSecondary,
                uncheckedTrackColor = SurfaceElevated,
                uncheckedBorderColor = Hairline
            )
        )
    }
}

@Composable
private fun MinimalSlider(
    label: String,
    valueText: String,
    value: Float,
    range: ClosedFloatingPointRange<Float>,
    onValueChange: (Float) -> Unit
) {
    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(label, color = TextSecondary, fontSize = 13.sp)
            Text(
                text = valueText,
                color = TextPrimary,
                fontSize = 13.sp,
                fontWeight = FontWeight.Medium
            )
        }
        Slider(
            value = value,
            onValueChange = onValueChange,
            valueRange = range,
            colors = SliderDefaults.colors(
                thumbColor = Color.White,
                activeTrackColor = Color.White,
                inactiveTrackColor = Color.White.copy(alpha = 0.14f)
            )
        )
    }
}

@Composable
private fun StyleTab(
    config: WidgetConfig,
    hasClockPhoto: Boolean,
    onUpdate: (WidgetConfig) -> Unit,
    onClearPhoto: () -> Unit
) {
    MinimalSection {
        MinimalSwitchRow(
            title = "Без двоеточия (2145)",
            checked = config.hideColon,
            onCheckedChange = { onUpdate(config.copy(hideColon = it)) }
        )
        HorizontalDivider(color = Hairline, thickness = 1.dp)
        MinimalSwitchRow(
            title = "Эффект стекла и контура",
            checked = config.glassEffect,
            onCheckedChange = { onUpdate(config.copy(glassEffect = it)) }
        )
    }

    if (config.glassEffect) {
        MinimalSection {
            MinimalSlider(
                label = "Заливка стекла",
                valueText = "${(config.fillAlpha * 100).roundToInt()}%",
                value = config.fillAlpha,
                range = 0f..0.7f,
                onValueChange = { onUpdate(config.copy(fillAlpha = it)) }
            )
            MinimalSlider(
                label = "Обводка по периметру",
                valueText = "${config.strokeWidth.roundToInt()} px",
                value = config.strokeWidth,
                range = 0f..14f,
                onValueChange = { onUpdate(config.copy(strokeWidth = it)) }
            )
            MinimalSlider(
                label = "Внешний неон",
                valueText = "${(config.glowIntensity * 100).roundToInt()}%",
                value = config.glowIntensity,
                range = 0f..0.9f,
                onValueChange = { onUpdate(config.copy(glowIntensity = it)) }
            )
        }
    }

    MinimalSection {
        MinimalSwitchRow(
            title = "Дата и день недели",
            checked = config.showDate,
            onCheckedChange = { onUpdate(config.copy(showDate = it)) }
        )

        if (config.showDate) {
            HorizontalDivider(color = Hairline, thickness = 1.dp)
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                listOf("top" to "Сверху", "bottom" to "Снизу").forEach { (pos, label) ->
                    val active = config.datePosition == pos
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .clip(RoundedCornerShape(11.dp))
                            .background(if (active) Color.White else SurfaceElevated)
                            .border(1.dp, if (active) Color.White else Hairline, RoundedCornerShape(11.dp))
                            .clickable { onUpdate(config.copy(datePosition = pos)) }
                            .padding(vertical = 8.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = label,
                            color = if (active) Color.Black else TextSecondary,
                            fontSize = 12.sp,
                            fontWeight = if (active) FontWeight.SemiBold else FontWeight.Medium
                        )
                    }
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                listOf(
                    "short" to "Кратко",
                    "full" to "Полная",
                    "numeric" to "Цифрами"
                ).forEach { (fmt, label) ->
                    val active = config.dateFormat == fmt
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .clip(RoundedCornerShape(11.dp))
                            .background(if (active) Color.White else SurfaceElevated)
                            .border(1.dp, if (active) Color.White else Hairline, RoundedCornerShape(11.dp))
                            .clickable { onUpdate(config.copy(dateFormat = fmt)) }
                            .padding(vertical = 8.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = label,
                            color = if (active) Color.Black else TextSecondary,
                            fontSize = 11.sp,
                            fontWeight = if (active) FontWeight.SemiBold else FontWeight.Medium
                        )
                    }
                }
            }

            MinimalSlider(
                label = "Размер даты",
                valueText = "${(config.dateScale * 100).roundToInt()}%",
                value = config.dateScale,
                range = 0.65f..1.5f,
                onValueChange = { onUpdate(config.copy(dateScale = it)) }
            )
        }
    }

    if (hasClockPhoto) {
        MinimalSection {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(12.dp))
                    .background(DangerTint.copy(alpha = 0.1f))
                    .border(1.dp, DangerTint.copy(alpha = 0.25f), RoundedCornerShape(12.dp))
                    .clickable(onClick = onClearPhoto)
                    .padding(vertical = 10.dp),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = "Убрать фон (прозрачные часы)",
                    color = DangerTint,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.Medium
                )
            }
        }
    }
}

@Composable
private fun ShapeTab(config: WidgetConfig, onUpdate: (WidgetConfig) -> Unit) {
    MinimalSection {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = "Пропорции и интервал",
                color = TextPrimary,
                fontSize = 14.sp,
                fontWeight = FontWeight.Medium
            )
            Text(
                text = "Сбросить",
                color = TextSecondary,
                fontSize = 12.sp,
                modifier = Modifier
                    .clip(RoundedCornerShape(8.dp))
                    .background(SurfaceElevated)
                    .clickable {
                        val defaultX = if (config.presetNumber == "glass") 0.85f else 1.0f
                        val defaultY = if (config.presetNumber == "glass") 1.35f else 1.0f
                        onUpdate(
                            config.copy(
                                scaleX = defaultX,
                                scaleY = defaultY,
                                letterSpacing = 0f
                            )
                        )
                    }
                    .padding(horizontal = 10.dp, vertical = 5.dp)
            )
        }

        MinimalSlider(
            label = "Ширина",
            valueText = "${"%.2f".format(config.scaleX)}×",
            value = config.scaleX,
            range = 0.45f..2.2f,
            onValueChange = { onUpdate(config.copy(scaleX = it)) }
        )

        MinimalSlider(
            label = "Высота",
            valueText = "${"%.2f".format(config.scaleY)}×",
            value = config.scaleY,
            range = 0.5f..2.5f,
            onValueChange = { onUpdate(config.copy(scaleY = it)) }
        )

        MinimalSlider(
            label = "Интервал между цифрами",
            valueText = "${(config.letterSpacing * 100).roundToInt()}%",
            value = config.letterSpacing,
            range = -0.08f..0.22f,
            onValueChange = { onUpdate(config.copy(letterSpacing = it)) }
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
            text = "Размер самого виджета можно свободно растягивать прямо на рабочем столе долгим нажатием.",
            color = TextMuted,
            fontSize = 12.sp,
            lineHeight = 17.sp
        )
    }
}

@Composable
private fun ColorTab(config: WidgetConfig, onUpdate: (WidgetConfig) -> Unit) {
    val palette = listOf(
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
        MinimalSwitchRow(
            title = "Градиент для часов",
            checked = config.useGradient,
            onCheckedChange = { onUpdate(config.copy(useGradient = it)) }
        )

        HorizontalDivider(color = Hairline, thickness = 1.dp)

        ColorSwatchRow(
            label = if (config.useGradient) "Верхний цвет" else "Основной цвет",
            palette = palette,
            selectedColor = config.colorStart,
            onSelect = { onUpdate(config.copy(colorStart = it)) }
        )

        if (config.useGradient) {
            ColorSwatchRow(
                label = "Нижний цвет",
                palette = palette,
                selectedColor = config.colorEnd,
                onSelect = { onUpdate(config.copy(colorEnd = it)) }
            )
        }
    }
}

@Composable
private fun ColorSwatchRow(
    label: String,
    palette: List<Int>,
    selectedColor: Int,
    onSelect: (Int) -> Unit
) {
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Text(label, color = TextSecondary, fontSize = 13.sp)
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            palette.forEach { colorInt ->
                val isSelected = selectedColor == colorInt
                Box(
                    modifier = Modifier
                        .size(34.dp)
                        .clip(CircleShape)
                        .then(
                            if (isSelected) {
                                Modifier.border(2.dp, Color.White, CircleShape)
                            } else {
                                Modifier.border(1.dp, Hairline, CircleShape)
                            }
                        )
                        .padding(3.dp)
                        .clip(CircleShape)
                        .background(Color(colorInt))
                        .clickable { onSelect(colorInt) }
                )
            }
        }
    }
}
