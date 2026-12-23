package org.zeroc.battery

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.content.Intent
import android.content.IntentFilter
import android.os.BatteryManager
import android.os.Build
import android.os.Bundle
import android.util.TypedValue
import android.view.ContextThemeWrapper
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.BatteryChargingFull
import androidx.compose.material.icons.filled.BatteryFull
import androidx.compose.material.icons.filled.BatteryStd
import androidx.compose.material.icons.filled.Bolt
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material.icons.filled.Speed
import androidx.compose.material.icons.filled.Storage
import androidx.compose.material.icons.filled.Thermostat
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularWavyProgressIndicator
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.ElevatedCard
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.LargeFlexibleTopAppBar
import androidx.compose.material3.LinearWavyProgressIndicator
import androidx.compose.material3.ListItem
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialExpressiveTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.MotionScheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.material3.rememberTopAppBarState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.google.android.material.color.utilities.DynamicColor
import com.google.android.material.color.utilities.DynamicScheme
import com.google.android.material.color.utilities.Hct
import com.google.android.material.color.utilities.MaterialDynamicColors
import com.google.android.material.color.utilities.SchemeTonalSpot
import kotlinx.coroutines.delay
import java.util.Locale

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent { ZeroBatteryApp() }
    }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun ZeroBatteryApp() {
    val ctx = LocalContext.current
    val dark = isSystemInDarkTheme()
    val polish = sysProp("persist.zeroc.polish", "0") == "1"
    val scheme = when {
        polish && dark -> polishDarkScheme()
        polish -> polishLightScheme()
        else -> materialSchemeFromAccent(ctx, dark)
    }
    MaterialExpressiveTheme(
        colorScheme = scheme,
        typography = appTypography(FontFamily(Font(R.font.google_sans_rounded))),
        motionScheme = MotionScheme.expressive(),
    ) {
        BatteryScreen()
    }
}

// ─────────────────────────────────────────────────────────────────────────────
// Тема: Material You от акцента + польская палитра
// ─────────────────────────────────────────────────────────────────────────────

private fun currentAccent(ctx: Context, dark: Boolean): Int {
    val style = if (dark) android.R.style.Theme_DeviceDefault
                else android.R.style.Theme_DeviceDefault_Light
    val tv = TypedValue()
    val themed = ContextThemeWrapper(ctx, style)
    val ok = themed.theme.resolveAttribute(android.R.attr.colorAccent, tv, true)
    val argb = when {
        !ok -> 0
        tv.resourceId != 0 -> themed.getColor(tv.resourceId)
        else -> tv.data
    }
    return if (argb == 0) 0xFFE6125E.toInt() else argb
}

private fun materialSchemeFromAccent(ctx: Context, dark: Boolean): ColorScheme {
    val seed = currentAccent(ctx, dark)
    val mdc = MaterialDynamicColors()
    val s: DynamicScheme = SchemeTonalSpot(Hct.fromInt(seed), dark, 0.0)
    fun c(dc: DynamicColor) = Color(dc.getArgb(s))
    return if (dark) darkColorScheme(
        primary = c(mdc.primary()),
        onPrimary = c(mdc.onPrimary()),
        primaryContainer = c(mdc.primaryContainer()),
        onPrimaryContainer = c(mdc.onPrimaryContainer()),
        inversePrimary = c(mdc.inversePrimary()),
        background = c(mdc.background()),
        onBackground = c(mdc.onBackground()),
        surface = c(mdc.surface()),
        onSurface = c(mdc.onSurface()),
        surfaceVariant = c(mdc.surfaceVariant()),
        onSurfaceVariant = c(mdc.onSurfaceVariant()),
        surfaceDim = c(mdc.surfaceDim()),
        surfaceBright = c(mdc.surfaceBright()),
        surfaceContainerLowest = c(mdc.surfaceContainerLowest()),
        surfaceContainerLow = c(mdc.surfaceContainerLow()),
        surfaceContainer = c(mdc.surfaceContainer()),
        surfaceContainerHigh = c(mdc.surfaceContainerHigh()),
        surfaceContainerHighest = c(mdc.surfaceContainerHighest()),
        outline = c(mdc.outline()),
        outlineVariant = c(mdc.outlineVariant()),
        inverseSurface = c(mdc.inverseSurface()),
        inverseOnSurface = c(mdc.inverseOnSurface()),
        error = c(mdc.error()),
        onError = c(mdc.onError()),
        errorContainer = c(mdc.errorContainer()),
        onErrorContainer = c(mdc.onErrorContainer()),
        scrim = c(mdc.scrim()),
    ) else lightColorScheme(
        primary = c(mdc.primary()),
        onPrimary = c(mdc.onPrimary()),
        primaryContainer = c(mdc.primaryContainer()),
        onPrimaryContainer = c(mdc.onPrimaryContainer()),
        inversePrimary = c(mdc.inversePrimary()),
        background = c(mdc.background()),
        onBackground = c(mdc.onBackground()),
        surface = c(mdc.surface()),
        onSurface = c(mdc.onSurface()),
        surfaceVariant = c(mdc.surfaceVariant()),
        onSurfaceVariant = c(mdc.onSurfaceVariant()),
        surfaceDim = c(mdc.surfaceDim()),
        surfaceBright = c(mdc.surfaceBright()),
        surfaceContainerLowest = c(mdc.surfaceContainerLowest()),
        surfaceContainerLow = c(mdc.surfaceContainerLow()),
        surfaceContainer = c(mdc.surfaceContainer()),
        surfaceContainerHigh = c(mdc.surfaceContainerHigh()),
        surfaceContainerHighest = c(mdc.surfaceContainerHighest()),
        outline = c(mdc.outline()),
        outlineVariant = c(mdc.outlineVariant()),
        inverseSurface = c(mdc.inverseSurface()),
        inverseOnSurface = c(mdc.inverseOnSurface()),
        error = c(mdc.error()),
        onError = c(mdc.onError()),
        errorContainer = c(mdc.errorContainer()),
        onErrorContainer = c(mdc.onErrorContainer()),
        scrim = c(mdc.scrim()),
    )
}

private fun polishDarkScheme() = darkColorScheme(
    primary = Color(0xFFDC143C),
    onPrimary = Color(0xFFFFFFFF),
    primaryContainer = Color(0xFF7A1224),
    onPrimaryContainer = Color(0xFFFFD9DC),
    inversePrimary = Color(0xFFC2185B),
    background = Color(0xFF2B0F14),
    onBackground = Color(0xFFF5DDE0),
    surface = Color(0xFF2B0F14),
    onSurface = Color(0xFFF5DDE0),
    surfaceVariant = Color(0xFF5A2A32),
    onSurfaceVariant = Color(0xFFD8A9B0),
    surfaceDim = Color(0xFF1E0A0E),
    surfaceBright = Color(0xFF501B23),
    surfaceContainerLowest = Color(0xFF1A080B),
    surfaceContainerLow = Color(0xFF33131A),
    surfaceContainer = Color(0xFF3A161D),
    surfaceContainerHigh = Color(0xFF45181F),
    surfaceContainerHighest = Color(0xFF501B23),
    outline = Color(0xFFA67A80),
    outlineVariant = Color(0xFF5A3A40),
    inverseSurface = Color(0xFFF5DDE0),
    inverseOnSurface = Color(0xFF3A161D),
)

private fun polishLightScheme() = lightColorScheme(
    primary = Color(0xFFC2185B),
    onPrimary = Color(0xFFFFFFFF),
    primaryContainer = Color(0xFFFFD9DC),
    onPrimaryContainer = Color(0xFF3F001F),
    inversePrimary = Color(0xFFDC143C),
    background = Color(0xFFFFCCCC),
    onBackground = Color(0xFF241518),
    surface = Color(0xFFFFCCCC),
    onSurface = Color(0xFF241518),
    surfaceVariant = Color(0xFFFFD9DD),
    onSurfaceVariant = Color(0xFF5A3A40),
    surfaceDim = Color(0xFFE8BFC2),
    surfaceBright = Color(0xFFFFF5F5),
    surfaceContainerLowest = Color(0xFFFFFFFF),
    surfaceContainerLow = Color(0xFFFFF5F5),
    surfaceContainer = Color(0xFFFFE6E6),
    surfaceContainerHigh = Color(0xFFFFD9D9),
    surfaceContainerHighest = Color(0xFFFFCCCC),
    outline = Color(0xFF8A6A70),
    outlineVariant = Color(0xFFE0BCC0),
    inverseSurface = Color(0xFF3A161D),
    inverseOnSurface = Color(0xFFFFD9DC),
)

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
private fun appTypography(family: FontFamily): Typography {
    val d = Typography()
    return Typography(
        displayLarge = d.displayLarge.copy(fontFamily = family),
        displayMedium = d.displayMedium.copy(fontFamily = family),
        displaySmall = d.displaySmall.copy(fontFamily = family),
        headlineLarge = d.headlineLarge.copy(fontFamily = family),
        headlineMedium = d.headlineMedium.copy(fontFamily = family),
        headlineSmall = d.headlineSmall.copy(fontFamily = family),
        titleLarge = d.titleLarge.copy(fontFamily = family),
        titleMedium = d.titleMedium.copy(fontFamily = family),
        titleSmall = d.titleSmall.copy(fontFamily = family),
        bodyLarge = d.bodyLarge.copy(fontFamily = family),
        bodyMedium = d.bodyMedium.copy(fontFamily = family),
        bodySmall = d.bodySmall.copy(fontFamily = family),
        labelLarge = d.labelLarge.copy(fontFamily = family),
        labelMedium = d.labelMedium.copy(fontFamily = family),
        labelSmall = d.labelSmall.copy(fontFamily = family),
    )
}

private fun sysProp(key: String, def: String = ""): String = try {
    val cls = Class.forName("android.os.SystemProperties")
    val get = cls.getMethod("get", String::class.java, String::class.java)
    (get.invoke(null, key, def) as? String ?: def).ifBlank { def }
} catch (_: Throwable) {
    def
}

// ─────────────────────────────────────────────────────────────────────────────
// Данные о батарее
// ─────────────────────────────────────────────────────────────────────────────

private data class BatteryInfo(
    val level: Int,
    val charging: Boolean,
    val statusText: String,
    val sourceText: String,
    val tempC: Double,
    val voltageV: Double,
    val currentMa: Double,
    val healthText: String,
    val technology: String,
)

private fun readBattery(ctx: Context): BatteryInfo {
    val bm = ctx.getSystemService(Context.BATTERY_SERVICE) as BatteryManager
    val i = ctx.registerReceiver(null, IntentFilter(Intent.ACTION_BATTERY_CHANGED))
    val level = i?.getIntExtra(BatteryManager.EXTRA_LEVEL, -1) ?: -1
    val scale = i?.getIntExtra(BatteryManager.EXTRA_SCALE, 100) ?: 100
    val pct = if (level >= 0 && scale > 0) level * 100 / scale
              else bm.getIntProperty(BatteryManager.BATTERY_PROPERTY_CAPACITY)
    val status = i?.getIntExtra(BatteryManager.EXTRA_STATUS, BatteryManager.BATTERY_STATUS_UNKNOWN)
        ?: BatteryManager.BATTERY_STATUS_UNKNOWN
    val plugged = i?.getIntExtra(BatteryManager.EXTRA_PLUGGED, 0) ?: 0
    val temp = (i?.getIntExtra(BatteryManager.EXTRA_TEMPERATURE, 0) ?: 0) / 10.0
    val volt = (i?.getIntExtra(BatteryManager.EXTRA_VOLTAGE, 0) ?: 0) / 1000.0
    val health = i?.getIntExtra(BatteryManager.EXTRA_HEALTH, BatteryManager.BATTERY_HEALTH_UNKNOWN)
        ?: BatteryManager.BATTERY_HEALTH_UNKNOWN
    val tech = i?.getStringExtra(BatteryManager.EXTRA_TECHNOLOGY) ?: "—"
    val curUa = bm.getIntProperty(BatteryManager.BATTERY_PROPERTY_CURRENT_NOW)
    return BatteryInfo(
        level = pct,
        charging = status == BatteryManager.BATTERY_STATUS_CHARGING
            || status == BatteryManager.BATTERY_STATUS_FULL,
        statusText = when (status) {
            BatteryManager.BATTERY_STATUS_FULL -> "Заряжена"
            BatteryManager.BATTERY_STATUS_CHARGING -> "Заряжается"
            BatteryManager.BATTERY_STATUS_DISCHARGING -> "Разряжается"
            else -> "Не заряжается"
        },
        sourceText = when (plugged) {
            BatteryManager.BATTERY_PLUGGED_AC -> "Источник: сеть (AC)"
            BatteryManager.BATTERY_PLUGGED_USB -> "Источник: USB"
            BatteryManager.BATTERY_PLUGGED_WIRELESS -> "Источник: беспроводная"
            else -> "Питание не подключено"
        },
        tempC = temp,
        voltageV = volt,
        currentMa = curUa / 1000.0,
        healthText = when (health) {
            BatteryManager.BATTERY_HEALTH_GOOD -> "Хорошее"
            BatteryManager.BATTERY_HEALTH_OVERHEAT -> "Перегрев"
            BatteryManager.BATTERY_HEALTH_DEAD -> "Неисправна"
            BatteryManager.BATTERY_HEALTH_OVER_VOLTAGE -> "Перенапряжение"
            BatteryManager.BATTERY_HEALTH_COLD -> "Переохлаждение"
            else -> "Неизвестно"
        },
        technology = tech,
    )
}

// ─────────────────────────────────────────────────────────────────────────────
// Экран
// ─────────────────────────────────────────────────────────────────────────────

@OptIn(ExperimentalMaterial3Api::class, ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun BatteryScreen() {
    val ctx = LocalContext.current
    var info by remember { mutableStateOf(readBattery(ctx)) }

    // Обновляем показатели раз в секунду — температура/ток/статус зарядки живут.
    LaunchedEffect(Unit) {
        while (true) {
            info = readBattery(ctx)
            delay(1000)
        }
    }

    val topAppBarState = rememberTopAppBarState()
    val scrollBehavior = TopAppBarDefaults.exitUntilCollapsedScrollBehavior(topAppBarState)

    Scaffold(
        modifier = Modifier.nestedScroll(scrollBehavior.nestedScrollConnection),
        topBar = {
            LargeFlexibleTopAppBar(
                title = { Text("Батарея") },
                navigationIcon = {
                    FilledIconButton(
                        onClick = { ctx.findActivity()?.finish() },
                        shapes = IconButtonDefaults.shapes(),
                    ) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, "Назад")
                    }
                },
                titleHorizontalAlignment = Alignment.CenterHorizontally,
                scrollBehavior = scrollBehavior,
            )
        },
    ) { pad ->
        LazyColumn(
            Modifier.fillMaxSize().padding(pad),
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 32.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            item { BatteryHero(info) }

            item { SectionTitle("Состояние") }
            item {
                InfoCard {
                    InfoRow(Icons.Filled.BatteryStd, "Заряд", "${info.level}%")
                    RowDivider()
                    InfoRow(Icons.Filled.Bolt, "Состояние", info.statusText)
                    RowDivider()
                    InfoRow(
                        Icons.Filled.Thermostat, "Температура",
                        String.format(Locale.US, "%.1f °C", info.tempC),
                    )
                    RowDivider()
                    InfoRow(
                        Icons.Filled.Speed, "Напряжение",
                        String.format(Locale.US, "%.2f В", info.voltageV),
                    )
                    RowDivider()
                    InfoRow(
                        Icons.Filled.BatteryChargingFull, "Ток",
                        String.format(Locale.US, "%+.0f мА", info.currentMa),
                    )
                    RowDivider()
                    InfoRow(Icons.Filled.Shield, "Здоровье", info.healthText)
                    RowDivider()
                    InfoRow(Icons.Filled.BatteryFull, "Технология", info.technology)
                    RowDivider()
                    InfoRow(Icons.Filled.Storage, "Питание", info.sourceText)
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun BatteryHero(info: BatteryInfo) {
    ElevatedCard(
        Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(28.dp),
        colors = CardDefaults.elevatedCardColors(
            containerColor = MaterialTheme.colorScheme.primaryContainer
        ),
    ) {
        Row(Modifier.padding(20.dp), verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(104.dp), contentAlignment = Alignment.Center) {
                CircularWavyProgressIndicator(
                    progress = { info.level / 100f },
                    modifier = Modifier.size(104.dp),
                    amplitude = { 5f },
                )
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(
                        "${info.level}%",
                        style = MaterialTheme.typography.headlineSmall,
                        color = MaterialTheme.colorScheme.onPrimaryContainer,
                    )
                    Icon(
                        if (info.charging) Icons.Filled.Bolt else Icons.Filled.BatteryStd,
                        null,
                        tint = MaterialTheme.colorScheme.onPrimaryContainer,
                        modifier = Modifier.size(20.dp),
                    )
                }
            }
            Spacer(Modifier.width(20.dp))
            Column(Modifier.weight(1f)) {
                Text(
                    info.statusText,
                    style = MaterialTheme.typography.headlineSmall,
                    color = MaterialTheme.colorScheme.onPrimaryContainer,
                )
                Spacer(Modifier.height(4.dp))
                Text(
                    info.sourceText,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onPrimaryContainer,
                )
                Spacer(Modifier.height(6.dp))
                Text(
                    String.format(Locale.US, "%.1f °C · %.2f В", info.tempC, info.voltageV),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onPrimaryContainer,
                )
            }
        }
    }
}

@Composable
private fun SectionTitle(t: String) {
    Text(
        t,
        style = MaterialTheme.typography.titleSmall,
        color = MaterialTheme.colorScheme.primary,
        modifier = Modifier.padding(start = 4.dp),
    )
}

// Достаём Activity из контекста (может быть обёрнут в ContextWrapper),
// чтобы кнопка «Назад» закрывала экран.
private tailrec fun Context.findActivity(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.findActivity()
    else -> null
}

@Composable
private fun InfoCard(content: @Composable () -> Unit) {
    ElevatedCard(
        Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(24.dp),
        colors = CardDefaults.elevatedCardColors(
            containerColor = MaterialTheme.colorScheme.surfaceContainerLow
        ),
    ) {
        Column { content() }
    }
}

@Composable
private fun RowDivider() {
    HorizontalDivider(
        modifier = Modifier.padding(start = 56.dp),
        color = MaterialTheme.colorScheme.outlineVariant,
    )
}

@Composable
private fun InfoRow(icon: ImageVector, label: String, value: String) {
    ListItem(
        headlineContent = { Text(label) },
        supportingContent = { Text(value, maxLines = 2, overflow = TextOverflow.Ellipsis) },
        leadingContent = { Icon(icon, null, tint = MaterialTheme.colorScheme.primary) },
        colors = ListItemDefaults.colors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
    )
}
