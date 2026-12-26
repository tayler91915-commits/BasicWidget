package com.galaxymode.basicwidget

import android.app.AlarmManager
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Color as AndroidColor
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.PowerManager
import android.provider.Settings
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsControllerCompat
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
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
                BasicWidgetApp()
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

private fun isBackgroundReady(context: Context): Boolean {
    val pm = context.getSystemService(Context.POWER_SERVICE) as PowerManager
    val am = context.getSystemService(Context.ALARM_SERVICE) as AlarmManager
    val alarmOk = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) am.canScheduleExactAlarms() else true
    val batteryOk = pm.isIgnoringBatteryOptimizations(context.packageName)
    return alarmOk && batteryOk
}

@Composable
fun BasicWidgetApp() {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    var config by remember { mutableStateOf(WidgetRenderer.loadConfig(context)) }
    var isProcessingBg by remember { mutableStateOf(false) }
    var previewTrigger by remember { mutableIntStateOf(0) }
    var activeTab by remember { mutableIntStateOf(0) }
    var showSystemDialog by remember { mutableStateOf(false) }
    var bgReady by remember { mutableStateOf(isBackgroundReady(context)) }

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
                    if (subject != null) {
                        withContext(Dispatchers.IO) {
                            WidgetRenderer.saveBitmap(context, "subject_photo.png", subject)
                        }
                    }
                }
                isProcessingBg = false
                previewTrigger++
            }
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
                .padding(top = 12.dp, bottom = 12.dp),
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

        // Закреплённый предпросмотр виджета
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(220.dp)
                .clip(RoundedCornerShape(28.dp))
                .background(
                    Brush.verticalGradient(
                        listOf(Color(0xFF171A24), Color(0xFF0C0D12))
                    )
                )
                .border(1.dp, Color.White.copy(alpha = 0.1f), RoundedCornerShape(28.dp))
        ) {
            Image(
                bitmap = previewBitmap.asImageBitmap(),
                contentDescription = "Предпросмотр виджета",
                modifier = Modifier.fillMaxSize(),
                contentScale = ContentScale.Crop
            )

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
                OverlayPill(
                    text = if (config.subjectInFront) "Слой: Поверх" else "Слой: За часами",
                    active = config.subjectInFront,
                    onClick = { config = config.copy(subjectInFront = !config.subjectInFront) }
                )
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

        Spacer(Modifier.height(14.dp))

        // Сегментированный переключатель из 4 вкладок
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

        // Прокручиваемая область настроек
        Column(
            modifier = Modifier
                .weight(1f)
                .verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            when (activeTab) {
                0 -> FontTab(config) { config = it }
                1 -> StyleTab(config) { config = it }
                2 -> ShapeTab(config) { config = it }
                3 -> ColorTab(config) { config = it }
            }
            Spacer(Modifier.height(8.dp))
        }

        // Закреплённая кнопка применения
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = 10.dp, bottom = 14.dp)
        ) {
            Button(
                onClick = {
                    WidgetRenderer.saveConfig(context, config)
                    ClockWidgetProvider.updateAll(context)
                    Toast.makeText(context, "Виджет обновлён", Toast.LENGTH_SHORT).show()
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

    if (showSystemDialog) {
        val pm = context.getSystemService(Context.POWER_SERVICE) as PowerManager
        val am = context.getSystemService(Context.ALARM_SERVICE) as AlarmManager
        val alarmOk = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) am.canScheduleExactAlarms() else true
        val batteryOk = pm.isIgnoringBatteryOptimizations(context.packageName)

        AlertDialog(
            onDismissRequest = {
                bgReady = isBackgroundReady(context)
                showSystemDialog = false
            },
            containerColor = SurfaceCard,
            shape = RoundedCornerShape(24.dp),
            title = {
                Text(
                    text = "Точный ход часов",
                    color = TextPrimary,
                    fontSize = 18.sp,
                    fontWeight = FontWeight.SemiBold
                )
            },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(
                        text = "Для обновления времени ровно каждую минуту системе нужны два разрешения:",
                        color = TextSecondary,
                        fontSize = 13.sp,
                        lineHeight = 18.sp
                    )
                    StatusRow("Точные будильники", alarmOk)
                    StatusRow("Без ограничений батареи", batteryOk)
                }
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        when {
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
                        text = if (alarmOk && batteryOk) "Готово" else "Настроить",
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
private fun FontTab(config: WidgetConfig, onUpdate: (WidgetConfig) -> Unit) {
    val context = LocalContext.current
    val sampleText = if (config.hideColon) "2145" else "21:45"
    val rows = remember { WidgetRenderer.FONT_PRESETS.chunked(3) }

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
                                fontSize = if (preset.compactPreview) 16.sp else 23.sp,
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
            }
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
private fun StyleTab(config: WidgetConfig, onUpdate: (WidgetConfig) -> Unit) {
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
