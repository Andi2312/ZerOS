package org.zeroc.about

import android.app.Activity
import android.app.ActivityManager
import android.content.Context
import android.content.ContextWrapper
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.Environment
import android.os.Handler
import android.os.Looper
import android.os.StatFs
import android.provider.Settings
import android.util.TypedValue
import android.view.ContextThemeWrapper
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.Android
import androidx.compose.material.icons.filled.Build
import androidx.compose.material.icons.filled.EmojiFoodBeverage
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material.icons.filled.Memory
import androidx.compose.material.icons.filled.Security
import androidx.compose.material.icons.filled.Smartphone
import androidx.compose.material.icons.filled.Storage
import androidx.compose.material.icons.filled.SystemUpdate
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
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
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.material3.rememberTopAppBarState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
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
        setContent { ZeroAboutApp() }
    }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun ZeroAboutApp(content: @Composable () -> Unit = { AboutScreen() }) {
    val ctx = LocalContext.current
    val dark = isSystemInDarkTheme()
    // Польская тема включена -> её фиксированная палитра.
    // Иначе -> Material You, построенный из ТЕКУЩЕГО акцента системы.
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
        content()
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
        secondary = c(mdc.secondary()),
        onSecondary = c(mdc.onSecondary()),
        secondaryContainer = c(mdc.secondaryContainer()),
        onSecondaryContainer = c(mdc.onSecondaryContainer()),
        tertiary = c(mdc.tertiary()),
        onTertiary = c(mdc.onTertiary()),
        tertiaryContainer = c(mdc.tertiaryContainer()),
        onTertiaryContainer = c(mdc.onTertiaryContainer()),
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
        secondary = c(mdc.secondary()),
        onSecondary = c(mdc.onSecondary()),
        secondaryContainer = c(mdc.secondaryContainer()),
        onSecondaryContainer = c(mdc.onSecondaryContainer()),
        tertiary = c(mdc.tertiary()),
        onTertiary = c(mdc.onTertiary()),
        tertiaryContainer = c(mdc.tertiaryContainer()),
        onTertiaryContainer = c(mdc.onTertiaryContainer()),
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

// ─────────────────────────────────────────────────────────────────────────────
// Данные об устройстве
// ─────────────────────────────────────────────────────────────────────────────

private data class PhoneInfo(
    val model: String,
    val device: String,
    val android: String,
    val sdk: Int,
    val zerocVersion: String,
    val kernel: String,
    val build: String,
    val patch: String,
    val ramUsedGb: Double,
    val ramTotalGb: Double,
    val storageUsedGb: Double,
    val storageTotalGb: Double,
)

private fun sysProp(key: String, def: String = ""): String = try {
    val cls = Class.forName("android.os.SystemProperties")
    val get = cls.getMethod("get", String::class.java, String::class.java)
    (get.invoke(null, key, def) as? String ?: def).ifBlank { def }
} catch (_: Throwable) {
    def
}

private fun readInfo(ctx: Context): PhoneInfo {
    val am = ctx.getSystemService(Context.ACTIVITY_SERVICE) as ActivityManager
    val mi = ActivityManager.MemoryInfo().also { am.getMemoryInfo(it) }
    val st = StatFs(Environment.getDataDirectory().path)
    val gb = 1024.0 * 1024.0 * 1024.0
    val total = st.blockCountLong * st.blockSizeLong
    val free = st.availableBlocksLong * st.blockSizeLong
    return PhoneInfo(
        model = "${Build.MANUFACTURER} ${Build.MODEL}".trim(),
        device = sysProp("ro.zeroc.device", Build.DEVICE),
        android = Build.VERSION.RELEASE,
        sdk = Build.VERSION.SDK_INT,
        zerocVersion = sysProp("ro.zeroc.version", "1.1"),
        kernel = System.getProperty("os.version") ?: "—",
        build = Build.DISPLAY ?: Build.ID,
        patch = Build.VERSION.SECURITY_PATCH ?: "—",
        ramUsedGb = (mi.totalMem - mi.availMem) / gb,
        ramTotalGb = mi.totalMem / gb,
        storageUsedGb = (total - free) / gb,
        storageTotalGb = total / gb,
    )
}

private fun one(v: Double): String = String.format(Locale.US, "%.1f", v)

// ─────────────────────────────────────────────────────────────────────────────
// Экран
// ─────────────────────────────────────────────────────────────────────────────

@OptIn(ExperimentalMaterial3Api::class, ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun AboutScreen() {
    val ctx = LocalContext.current
    val info = remember { readInfo(ctx) }

    var buildTaps by remember { mutableIntStateOf(0) }
    var androidTaps by remember { mutableIntStateOf(0) }
    var zerocTaps by remember { mutableIntStateOf(0) }

    // Плашки живут ~0.8с и не наслаиваются друг на друга.
    val toastHolder = remember { arrayOfNulls<Toast>(1) }
    fun toast(msg: String) {
        toastHolder[0]?.cancel()
        val t = Toast.makeText(ctx, msg, Toast.LENGTH_SHORT)
        toastHolder[0] = t
        t.show()
        Handler(Looper.getMainLooper()).postDelayed({ t.cancel() }, 800)
    }

    val topAppBarState = rememberTopAppBarState()
    val scrollBehavior = TopAppBarDefaults.exitUntilCollapsedScrollBehavior(topAppBarState)

    Scaffold(
        modifier = Modifier.nestedScroll(scrollBehavior.nestedScrollConnection),
        topBar = {
            LargeFlexibleTopAppBar(
                title = { Text("О телефоне") },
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
        }
    ) { pad ->
        LazyColumn(
            Modifier.fillMaxSize().padding(pad),
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 32.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            item {
                ElevatedCard(
                    Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(28.dp),
                    colors = CardDefaults.elevatedCardColors(
                        containerColor = MaterialTheme.colorScheme.primaryContainer
                    ),
                ) {
                    Row(Modifier.padding(20.dp), verticalAlignment = Alignment.CenterVertically) {
                        Box(
                            Modifier.size(64.dp).clip(CircleShape)
                                .background(MaterialTheme.colorScheme.primary),
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(
                                Icons.Filled.Smartphone, null,
                                tint = MaterialTheme.colorScheme.onPrimary,
                                modifier = Modifier.size(34.dp),
                            )
                        }
                        Spacer(Modifier.width(16.dp))
                        Column(Modifier.weight(1f)) {
                            Text(
                                info.model,
                                style = MaterialTheme.typography.headlineSmall,
                                color = MaterialTheme.colorScheme.onPrimaryContainer,
                            )
                            Spacer(Modifier.height(4.dp))
                            Text(
                                "ZerOS I ${info.zerocVersion}",
                                style = MaterialTheme.typography.titleMedium,
                                color = MaterialTheme.colorScheme.onPrimaryContainer,
                            )
                        }
                    }
                }
            }

            item {
                ElevatedCard(
                    Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(24.dp),
                    colors = CardDefaults.elevatedCardColors(
                        containerColor = MaterialTheme.colorScheme.surfaceContainerHigh
                    ),
                ) {
                    Column(Modifier.padding(20.dp)) {
                        Text(
                            "СИСТЕМА",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.primary,
                        )
                        Spacer(Modifier.height(8.dp))
                        Text(
                            "ZerOS I ${info.zerocVersion}",
                            style = MaterialTheme.typography.displaySmall,
                        )
                        Spacer(Modifier.height(4.dp))
                        Text(
                            "Android ${info.android}",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        Spacer(Modifier.height(16.dp))
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Pill(Build.SUPPORTED_ABIS.firstOrNull() ?: "arm64")
                            Pill("SDK ${info.sdk}")
                            Pill(info.device)
                        }
                    }
                }
            }

            item { SectionTitle("Помощь") }
            item { HelpCreditsCard() }

            item { SectionTitle("Устройство") }
            item {
                InfoCard {
                    InfoRow(Icons.Filled.Info, "Версия ZerOS", "I ${info.zerocVersion}") {
                        zerocTaps++
                        if (zerocTaps >= 5) {
                            zerocTaps = 0
                            try {
                                ctx.startActivity(
                                    Intent(Intent.ACTION_MAIN).setClassName(
                                        "org.lineageos.lineageparts",
                                        "org.lineageos.lineageparts.logo.PlatLogoActivity",
                                    )
                                )
                            } catch (_: Exception) {
                                toast("Пасхалка недоступна")
                            }
                        }
                    }
                    RowDivider()
                    InfoRow(Icons.Filled.Android, "Android", "${info.android} (API ${info.sdk})") {
                        androidTaps++
                        if (androidTaps >= 3) {
                            androidTaps = 0
                            // Оригинальная пасхалка Android (пакет android, не экспортирована —
                            // доступна нам как платформенно подписанному приложению).
                            val ok = try {
                                ctx.startActivity(
                                    Intent(Intent.ACTION_MAIN)
                                        .setClassName(
                                            "android",
                                            "com.android.internal.app.PlatLogoActivity",
                                        )
                                        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                                )
                                true
                            } catch (_: Exception) {
                                false
                            }
                            if (!ok) {
                                try {
                                    ctx.startActivity(
                                        Intent(Intent.ACTION_MAIN)
                                            .setClassName(
                                                "com.android.egg",
                                                "com.android.egg.quares.QuaresActivity",
                                            )
                                            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                                    )
                                } catch (_: Exception) {
                                    toast("Пасхалка Android недоступна")
                                }
                            }
                        }
                    }
                    RowDivider()
                    InfoRow(Icons.Filled.Memory, "Ядро", info.kernel)
                    RowDivider()
                    InfoRow(Icons.Filled.Build, "Номер сборки", info.build) {
                        val already = Settings.Global.getInt(
                            ctx.contentResolver, Settings.Global.DEVELOPMENT_SETTINGS_ENABLED, 0
                        ) == 1
                        when {
                            already -> toast("Вы уже разработчик")
                            else -> {
                                buildTaps++
                                if (buildTaps >= 7) {
                                    buildTaps = 0
                                    val ok = try {
                                        Settings.Global.putInt(
                                            ctx.contentResolver,
                                            Settings.Global.DEVELOPMENT_SETTINGS_ENABLED, 1,
                                        )
                                        true
                                    } catch (_: Exception) {
                                        false
                                    }
                                    toast(if (ok) "Теперь вы разработчик" else "Не удалось включить")
                                } else {
                                    toast("Ещё ${7 - buildTaps} до «Для разработчиков»")
                                }
                            }
                        }
                    }
                    RowDivider()
                    InfoRow(Icons.Filled.Security, "Патч безопасности", info.patch)
                    RowDivider()
                    InfoRow(Icons.Filled.Smartphone, "Кодовое имя", info.device)
                }
            }

            item { SectionTitle("Память") }
            item {
                InfoCard {
                    Meter(Icons.Filled.Memory, "Оперативная память", info.ramUsedGb, info.ramTotalGb)
                    RowDivider()
                    Meter(Icons.Filled.Storage, "Хранилище", info.storageUsedGb, info.storageTotalGb)
                }
            }

            item { SectionTitle("Обновление системы") }
            item {
                ElevatedCard(
                    Modifier.fillMaxWidth().clickable {
                        try {
                            ctx.startActivity(
                                Intent().setClassName(
                                    "org.zeroc.updater",
                                    "org.zeroc.updater.MainActivity"
                                ).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                            )
                        } catch (_: Exception) {
                            toast("Приложение обновлений не найдено")
                        }
                    },
                    shape = RoundedCornerShape(24.dp),
                    colors = CardDefaults.elevatedCardColors(
                        containerColor = MaterialTheme.colorScheme.surfaceContainerHigh
                    ),
                ) {
                    Row(
                        Modifier.fillMaxWidth().padding(20.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Icon(
                            Icons.Filled.SystemUpdate, null,
                            tint = MaterialTheme.colorScheme.primary,
                        )
                        Spacer(Modifier.width(12.dp))
                        Column(Modifier.weight(1f)) {
                            Text("OTA-обновления", style = MaterialTheme.typography.titleMedium)
                            Spacer(Modifier.height(2.dp))
                            Text(
                                "Проверка и установка обновлений ZerOS",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        Icon(
                            Icons.AutoMirrored.Filled.KeyboardArrowRight, null,
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }

            item { SectionTitle("Поддержка") }
            item {
                ElevatedCard(
                    Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(24.dp),
                    colors = CardDefaults.elevatedCardColors(
                        containerColor = MaterialTheme.colorScheme.surfaceContainerHigh
                    ),
                ) {
                    Column(Modifier.padding(20.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(
                                Icons.Filled.EmojiFoodBeverage, null,
                                tint = MaterialTheme.colorScheme.primary,
                            )
                            Spacer(Modifier.width(12.dp))
                            Text("Купите кофе", style = MaterialTheme.typography.titleMedium)
                        }
                        Spacer(Modifier.height(8.dp))
                        Text(
                            "ZerOS делается на энтузиазме. Спасибо за поддержку!",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        Spacer(Modifier.height(16.dp))
                        Button(
                            onClick = {
                                try {
                                    ctx.startActivity(
                                        Intent(Intent.ACTION_VIEW, Uri.parse("https://boosty.to/sillytech/donate"))
                                            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                                    )
                                } catch (_: Exception) {
                                    toast("Нет приложения для ссылки")
                                }
                            },
                            shapes = ButtonDefaults.shapes(),
                        ) {
                            Icon(Icons.Filled.EmojiFoodBeverage, null)
                            Spacer(Modifier.width(8.dp))
                            Text("Поддержать")
                        }
                    }
                }
            }
        }
    }
}

// ─────────────────────────────────────────────────────────────────────────────
// Мелкие компоненты
// ─────────────────────────────────────────────────────────────────────────────

@Composable
private fun SectionTitle(t: String) {
    Text(
        t,
        style = MaterialTheme.typography.titleSmall,
        color = MaterialTheme.colorScheme.primary,
        modifier = Modifier.padding(start = 4.dp),
    )
}

@Composable
private fun Pill(text: String) {
    Surface(
        shape = CircleShape,
        color = MaterialTheme.colorScheme.secondaryContainer,
        contentColor = MaterialTheme.colorScheme.onSecondaryContainer,
    ) {
        Text(
            text,
            style = MaterialTheme.typography.labelMedium,
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 6.dp),
        )
    }
}

// ─────────────────────────────────────────────────────────────────────────────
// Помощь: благодарности
// ─────────────────────────────────────────────────────────────────────────────

@Composable
private fun HelpCreditsCard() {
    var expanded by remember { mutableStateOf(false) }
    val glow = MaterialTheme.colorScheme.primary
    val transition = rememberInfiniteTransition(label = "glow")
    val pulse by transition.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 1700, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse,
        ),
        label = "pulse",
    )
    // «Сияние»: пульсирующий цветной отблеск + градиентная неоновая окантовка.
    val glowAlpha = 0.30f + 0.55f * pulse
    val shape = RoundedCornerShape(24.dp)

    Box(
        Modifier
            .fillMaxWidth()
            .shadow(
                elevation = (8 + 12 * pulse).dp,
                shape = shape,
                clip = false,
                ambientColor = glow.copy(alpha = glowAlpha * 0.7f),
                spotColor = glow.copy(alpha = glowAlpha),
            )
            .clip(shape)
            .background(MaterialTheme.colorScheme.surfaceContainerHigh)
            .border(
                width = 1.5.dp,
                brush = Brush.linearGradient(
                    colors = listOf(
                        glow.copy(alpha = glowAlpha),
                        glow.copy(alpha = 0.15f),
                        glow.copy(alpha = glowAlpha),
                    ),
                ),
                shape = shape,
            )
            .clickable { expanded = !expanded }
            .padding(20.dp),
    ) {
        Column {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    Icons.Filled.Favorite, null,
                    tint = MaterialTheme.colorScheme.primary,
                )
                Spacer(Modifier.width(12.dp))
                Text(
                    "Люди, кто помог",
                    style = MaterialTheme.typography.titleMedium,
                    modifier = Modifier.weight(1f),
                )
                Icon(
                    if (expanded) Icons.Filled.KeyboardArrowUp else Icons.Filled.KeyboardArrowDown,
                    null,
                    tint = MaterialTheme.colorScheme.primary,
                )
            }
            Spacer(Modifier.height(4.dp))
            Text(
                "Все, кто участвовал в ZerOS",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )

            AnimatedVisibility(visible = expanded) {
                Column(
                    Modifier.padding(top = 16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    CreditGroup("Самые главные", listOf("@SillyTech69 (я) — тт/тгк", "DeepSeek v4.1 flash"))
                    CreditGroup("Порты", listOf("Redmi 5 Plus — @masterswordpls (тт), @Fere_228 (тг)"))
                    CreditGroup("Фурри-режим", listOf("@chern1shik (тт)"))
                    CreditGroup("Польская тема", listOf("@polskanuti (тт)"))
                }
            }
        }
    }
}

@Composable
private fun CreditGroup(title: String, people: List<String>) {
    Column {
        Text(
            title,
            style = MaterialTheme.typography.titleSmall,
            color = MaterialTheme.colorScheme.primary,
        )
        people.forEach {
            Text(it, style = MaterialTheme.typography.bodyMedium)
        }
    }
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
private fun InfoRow(icon: ImageVector, label: String, value: String, onClick: (() -> Unit)? = null) {
    ListItem(
        modifier = if (onClick != null) Modifier.clickable { onClick() } else Modifier,
        headlineContent = { Text(label) },
        supportingContent = { Text(value, maxLines = 2, overflow = TextOverflow.Ellipsis) },
        leadingContent = { Icon(icon, null, tint = MaterialTheme.colorScheme.primary) },
        colors = ListItemDefaults.colors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
    )
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun Meter(icon: ImageVector, label: String, used: Double, total: Double) {
    Column(Modifier.padding(horizontal = 16.dp, vertical = 14.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(icon, null, tint = MaterialTheme.colorScheme.primary)
            Spacer(Modifier.width(16.dp))
            Text(label, style = MaterialTheme.typography.bodyLarge, modifier = Modifier.weight(1f))
            Text(
                "${one(used)} / ${one(total)} ГБ",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        Spacer(Modifier.height(10.dp))
        LinearWavyProgressIndicator(
            progress = { if (total > 0) (used / total).toFloat().coerceIn(0f, 1f) else 0f },
            modifier = Modifier.fillMaxWidth().height(10.dp),
        )
    }
}

// ─────────────────────────────────────────────────────────────────────────────

