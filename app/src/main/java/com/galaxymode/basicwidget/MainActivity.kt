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
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlin.math.max
import kotlin.math.roundToInt

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            MaterialTheme(colorScheme = darkColorScheme()) {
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

@Composable
fun BasicWidgetApp() {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    var config by remember { mutableStateOf(WidgetRenderer.loadConfig(context)) }
    var isProcessingBg by remember { mutableStateOf(false) }
    var previewTrigger by remember { mutableIntStateOf(0) }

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
            .background(Color(0xFF0D0D10))
            .verticalScroll(rememberScrollState())
            .padding(20.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        Row(
            verticalAlignment = Alignment.Bottom,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier.padding(top = 12.dp)
        ) {
            Text(
                text = "Basic Widget",
                color = Color.White,
                fontSize = 26.sp,
                fontWeight = FontWeight.SemiBold
            )
            Text(
                text = "By Galaxy Mode",
                color = Color(0xFF8E9EAB),
                fontSize = 13.sp,
                modifier = Modifier.padding(bottom = 3.dp)
            )
        }

        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(230.dp)
                .clip(RoundedCornerShape(24.dp))
                .background(Color(0xFF1A1A22)),
            contentAlignment = Alignment.Center
        ) {
            Image(
                bitmap = previewBitmap.asImageBitmap(),
                contentDescription = "Предпросмотр виджета",
                modifier = Modifier.fillMaxSize(),
                contentScale = ContentScale.Crop
            )
            if (isProcessingBg) {
                Box(
                    Modifier
                        .fillMaxSize()
                        .background(Color.Black.copy(alpha = 0.6f)),
                    contentAlignment = Alignment.Center
                ) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        CircularProgressIndicator(color = Color.White)
                        Spacer(Modifier.height(8.dp))
                        Text("ИИ убирает фон...", color = Color.White, fontSize = 13.sp)
                    }
                }
            }
        }

        Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
            Button(
                onClick = { imagePicker.launch("image/*") },
                modifier = Modifier.weight(1f),
                shape = RoundedCornerShape(16.dp),
                colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF252530))
            ) {
                Text("Выбрать фото (ИИ)", color = Color.White, fontSize = 13.sp)
            }
            Button(
                onClick = { config = config.copy(subjectInFront = !config.subjectInFront) },
                modifier = Modifier.weight(1f),
                shape = RoundedCornerShape(16.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = if (config.subjectInFront) Color(0xFF3A4F7A) else Color(0xFF252530)
                )
            ) {
                Text(
                    if (config.subjectInFront) "Объект: Поверх" else "Объект: За часами",
                    color = Color.White,
                    fontSize = 13.sp
                )
            }
        }

        Card(
            shape = RoundedCornerShape(20.dp),
            colors = CardDefaults.cardColors(containerColor = Color(0xFF16161C))
        ) {
            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text("Часы и пресеты", color = Color.White, fontWeight = FontWeight.Medium)
                Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.horizontalScroll(rememberScrollState())
                ) {
                    val presets = listOf(
                        "glass" to "Стекло 2145",
                        "1" to "Oppo (1)",
                        "2" to "Стиль 2",
                        "3" to "Стиль 3"
                    )
                    presets.forEach { (id, label) ->
                        val selected = config.presetNumber == id
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(12.dp))
                                .background(if (selected) Color.White else Color(0xFF252530))
                                .clickable {
                                    config = if (id == "glass") {
                                        config.copy(
                                            presetNumber = id,
                                            glassEffect = true,
                                            hideColon = true,
                                            scaleX = 0.85f,
                                            scaleY = 1.35f
                                        )
                                    } else {
                                        config.copy(presetNumber = id)
                                    }
                                }
                                .padding(horizontal = 14.dp, vertical = 10.dp)
                        ) {
                            Text(label, color = if (selected) Color.Black else Color.White, fontSize = 13.sp)
                        }
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("Без двоеточия (2145)", color = Color(0xFFD0D5DD), fontSize = 14.sp)
                    Switch(
                        checked = config.hideColon,
                        onCheckedChange = { config = config.copy(hideColon = it) }
                    )
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("Эффект стекла и контура", color = Color(0xFFD0D5DD), fontSize = 14.sp)
                    Switch(
                        checked = config.glassEffect,
                        onCheckedChange = { config = config.copy(glassEffect = it) }
                    )
                }

                if (config.glassEffect) {
                    Text(
                        "Прозрачность заливки: ${(config.fillAlpha * 100).toInt()}%",
                        color = Color(0xFF8E9EAB),
                        fontSize = 12.sp
                    )
                    Slider(
                        value = config.fillAlpha,
                        onValueChange = { config = config.copy(fillAlpha = it) },
                        valueRange = 0f..0.7f
                    )
                    Text(
                        "Толщина контура: ${config.strokeWidth.toInt()} px",
                        color = Color(0xFF8E9EAB),
                        fontSize = 12.sp
                    )
                    Slider(
                        value = config.strokeWidth,
                        onValueChange = { config = config.copy(strokeWidth = it) },
                        valueRange = 1f..14f
                    )
                }
            }
        }

        Card(
            shape = RoundedCornerShape(20.dp),
            colors = CardDefaults.cardColors(containerColor = Color(0xFF16161C))
        ) {
            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text("Растянуть часы (Ширина / Высота)", color = Color.White, fontWeight = FontWeight.Medium)
                Text("Ширина: ${"%.2f".format(config.scaleX)}x", color = Color(0xFF8E9EAB), fontSize = 12.sp)
                Slider(
                    value = config.scaleX,
                    onValueChange = { config = config.copy(scaleX = it) },
                    valueRange = 0.45f..2.2f
                )
                Text("Высота: ${"%.2f".format(config.scaleY)}x", color = Color(0xFF8E9EAB), fontSize = 12.sp)
                Slider(
                    value = config.scaleY,
                    onValueChange = { config = config.copy(scaleY = it) },
                    valueRange = 0.5f..2.5f
                )
            }
        }

        Card(
            shape = RoundedCornerShape(20.dp),
            colors = CardDefaults.cardColors(containerColor = Color(0xFF16161C))
        ) {
            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("Градиент для часов", color = Color.White, fontWeight = FontWeight.Medium)
                    Switch(
                        checked = config.useGradient,
                        onCheckedChange = { config = config.copy(useGradient = it) }
                    )
                }
                val palette = listOf(
                    AndroidColor.WHITE,
                    AndroidColor.parseColor("#B8C6DB"),
                    AndroidColor.parseColor("#FF6B6B"),
                    AndroidColor.parseColor("#4ECDC4"),
                    AndroidColor.parseColor("#A78BFA"),
                    AndroidColor.parseColor("#FBBF24"),
                    AndroidColor.parseColor("#38BDF8")
                )
                Text("Основной цвет", color = Color(0xFF8E9EAB), fontSize = 12.sp)
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    palette.forEach { c ->
                        Box(
                            Modifier
                                .size(30.dp)
                                .clip(CircleShape)
                                .background(Color(c))
                                .clickable { config = config.copy(colorStart = c) }
                        )
                    }
                }
                if (config.useGradient) {
                    Text("Второй цвет градиента", color = Color(0xFF8E9EAB), fontSize = 12.sp)
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        palette.forEach { c ->
                            Box(
                                Modifier
                                    .size(30.dp)
                                    .clip(CircleShape)
                                    .background(Color(c))
                                    .clickable { config = config.copy(colorEnd = c) }
                            )
                        }
                    }
                }
            }
        }

        OutlinedButton(
            onClick = {
                val pm = context.getSystemService(Context.POWER_SERVICE) as PowerManager
                val am = context.getSystemService(Context.ALARM_SERVICE) as AlarmManager

                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S && !am.canScheduleExactAlarms()) {
                    context.startActivity(
                        Intent(Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM).apply {
                            data = Uri.parse("package:${context.packageName}")
                        }
                    )
                } else if (!pm.isIgnoringBatteryOptimizations(context.packageName)) {
                    context.startActivity(
                        Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS).apply {
                            data = Uri.parse("package:${context.packageName}")
                        }
                    )
                } else {
                    Toast.makeText(context, "Автообновление часов уже активно", Toast.LENGTH_SHORT).show()
                }
            },
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(16.dp)
        ) {
            Text("Разрешить точный ход часов в фоне", color = Color(0xFFD0D5DD), fontSize = 13.sp)
        }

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
            colors = ButtonDefaults.buttonColors(containerColor = Color.White)
        ) {
            Text("Применить к виджету", color = Color.Black, fontWeight = FontWeight.SemiBold, fontSize = 15.sp)
        }
    }
}
