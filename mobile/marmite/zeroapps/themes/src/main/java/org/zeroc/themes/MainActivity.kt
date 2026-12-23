package org.zeroc.themes

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.os.Bundle
import android.os.PowerManager
import android.util.TypedValue
import android.view.ContextThemeWrapper
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.RestartAlt
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import com.google.android.material.color.utilities.DynamicColor
import com.google.android.material.color.utilities.DynamicScheme
import com.google.android.material.color.utilities.Hct
import com.google.android.material.color.utilities.MaterialDynamicColors
import com.google.android.material.color.utilities.SchemeTonalSpot
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent { ZeroThemesApp() }
    }
}

// ─────────────────────────────────────────────────────────────────────────────
// Реестр тем
// ─────────────────────────────────────────────────────────────────────────────

/** Оверлеи польской темы: фреймворк, SystemUI (шторка) и «Настройки». */
private val POLISH_OVERLAYS = listOf(
    "org.zeroc.theme.polish",
    "org.zeroc.theme.polish.systemui",
    "org.zeroc.theme.polish.settings",
)

/** Свойство, по которому SystemUI рисует белые плитки (и маркер темы). */
private const val POLISH_PROP = "persist.zeroc.polish"

private data class ZeroTheme(
    val id: String,
    val title: String,
    val summary: String,
    val polish: Boolean,
    val palette: List<Color>,
)

private val THEMES = listOf(
    ZeroTheme(
        id = "default",
        title = "Стандартная",
        summary = "Как в стоке — без перекраски системы",
        polish = false,
        palette = listOf(Color(0xFF2B2930), Color(0xFF49454F), Color(0xFFCAC4D0)),
    ),
    ZeroTheme(
        id = "polish",
        title = "Польская",
        summary = "Красно-белое оформление: акцент, фон, шторка",
        polish = true,
        palette = listOf(Color(0xFFDC143C), Color(0xFF2B0F14), Color(0xFFFFCCCC)),
    ),
)

private enum class ApplyResult { OK, NO_ROOT, MISSING, FAILED }

// ─────────────────────────────────────────────────────────────────────────────
// Обёртка темы: Material You от акцента системы либо польская палитра
// ─────────────────────────────────────────────────────────────────────────────

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun ZeroThemesApp() {
    val ctx = LocalContext.current
    val dark = isSystemInDarkTheme()
    val polish = sysProp(POLISH_PROP, "0") == "1"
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
        ThemesScreen()
    }
}

// ─────────────────────────────────────────────────────────────────────────────
// Экран
// ─────────────────────────────────────────────────────────────────────────────

@OptIn(ExperimentalMaterial3Api::class, ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun ThemesScreen() {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()

    var current by remember { mutableStateOf<String?>(null) }
    var pending by remember { mutableStateOf<ZeroTheme?>(null) }
    var applying by remember { mutableStateOf(false) }
    var errorMsg by remember { mutableStateOf<String?>(null) }

    // Текущая тема — из persist-свойства (читается без root).
    LaunchedEffect(Unit) {
        current = withContext(Dispatchers.IO) { readState() }
    }

    fun apply(theme: ZeroTheme) {
        applying = true
        scope.launch {
            val res = withContext(Dispatchers.IO) { runTheme(ctx, theme) }
            applying = false
            when (res) {
                ApplyResult.OK -> reboot(ctx)
                ApplyResult.NO_ROOT -> errorMsg = "Нет root — тема не применена."
                ApplyResult.MISSING -> errorMsg = "Оверлеи темы не найдены в системе."
                ApplyResult.FAILED -> errorMsg = "Не удалось переключить оверлеи темы."
            }
        }
    }

    val topAppBarState = rememberTopAppBarState()
    val scrollBehavior = TopAppBarDefaults.exitUntilCollapsedScrollBehavior(topAppBarState)

    Scaffold(
        modifier = Modifier.nestedScroll(scrollBehavior.nestedScrollConnection),
        topBar = {
            LargeFlexibleTopAppBar(
                title = { Text("Темы") },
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
            item {
                Text(
                    "Оформление системы. Тема применяется с перезагрузкой телефона.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(horizontal = 4.dp),
                )
            }

            items(THEMES) { theme ->
                ThemeCard(
                    theme = theme,
                    selected = current == theme.id,
                    enabled = !applying && current != null,
                    onClick = { if (current != theme.id) pending = theme },
                )
            }

            item {
                Row(
                    Modifier.padding(horizontal = 4.dp, vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(
                        Icons.Filled.RestartAlt, null,
                        tint = MaterialTheme.colorScheme.primary,
                    )
                    Spacer(Modifier.width(8.dp))
                    Text(
                        "Оформление фреймворка подхватывается только при загрузке.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }
    }

    pending?.let { theme ->
        AlertDialog(
            onDismissRequest = { pending = null },
            title = { Text("Включить «${theme.title}»?") },
            text = { Text("Система применит тему и перезагрузится. Продолжить?") },
            confirmButton = {
                TextButton(onClick = { pending = null; apply(theme) }) { Text("Применить") }
            },
            dismissButton = {
                TextButton(onClick = { pending = null }) { Text("Отмена") }
            },
        )
    }

    errorMsg?.let { msg ->
        AlertDialog(
            onDismissRequest = { errorMsg = null },
            title = { Text("Ошибка") },
            text = { Text(msg) },
            confirmButton = {
                TextButton(onClick = { errorMsg = null }) { Text("Ок") }
            },
        )
    }

    if (applying) {
        Box(
            Modifier.fillMaxSize()
                .background(MaterialTheme.colorScheme.scrim.copy(alpha = 0.6f)),
            contentAlignment = Alignment.Center,
        ) {
            Surface(
                shape = RoundedCornerShape(28.dp),
                color = MaterialTheme.colorScheme.surfaceContainerHigh,
            ) {
                Column(
                    Modifier.padding(28.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    CircularWavyProgressIndicator(modifier = Modifier.size(72.dp))
                    Spacer(Modifier.height(20.dp))
                    Text("Применяем тему…", style = MaterialTheme.typography.titleMedium)
                    Spacer(Modifier.height(6.dp))
                    Text(
                        "Телефон перезагрузится",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }
    }
}

@Composable
private fun ThemeCard(
    theme: ZeroTheme,
    selected: Boolean,
    enabled: Boolean,
    onClick: () -> Unit,
) {
    ElevatedCard(
        modifier = Modifier.fillMaxWidth().clickable(enabled = enabled, onClick = onClick),
        shape = RoundedCornerShape(24.dp),
        colors = CardDefaults.elevatedCardColors(
            containerColor = if (selected) MaterialTheme.colorScheme.primaryContainer
            else MaterialTheme.colorScheme.surfaceContainerLow,
        ),
    ) {
        Row(Modifier.padding(20.dp), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(
                    theme.title,
                    style = MaterialTheme.typography.titleMedium,
                    color = if (selected) MaterialTheme.colorScheme.onPrimaryContainer
                    else MaterialTheme.colorScheme.onSurface,
                )
                Spacer(Modifier.height(4.dp))
                Text(
                    theme.summary,
                    style = MaterialTheme.typography.bodyMedium,
                    color = if (selected) MaterialTheme.colorScheme.onPrimaryContainer
                    else MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Spacer(Modifier.height(12.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    theme.palette.forEach { c ->
                        Box(Modifier.size(22.dp).clip(CircleShape).background(c))
                    }
                }
            }
            Spacer(Modifier.width(12.dp))
            if (selected) {
                Icon(
                    Icons.Filled.Check, "Выбрано",
                    tint = MaterialTheme.colorScheme.onPrimaryContainer,
                )
            }
        }
    }
}

// ─────────────────────────────────────────────────────────────────────────────
// Root и применение темы
// ─────────────────────────────────────────────────────────────────────────────

private fun exec(cmd: List<String>): String = try {
    val p = ProcessBuilder(cmd).redirectErrorStream(true).start()
    val out = p.inputStream.bufferedReader().use { it.readText() }
    p.waitFor()
    out
} catch (_: Exception) {
    ""
}

private fun readState(): String = if (exec(listOf("getprop", POLISH_PROP)).trim() == "1") "polish" else "default"

/** Скрипт применения: оверлеи + свойство + проверка по `cmd overlay list`. */
private fun buildScript(polish: Boolean): String {
    val pkgs = POLISH_OVERLAYS.joinToString(" ")
    val action = if (polish) "enable" else "disable"
    val prop = if (polish) "1" else "0"
    return buildString {
        append("PKGS=\"$pkgs\"\n")
        append("for p in \$PKGS; do\n")
        append("  out=\$(cmd overlay $action --user 0 \"\$p\" 2>&1); rc=\$?\n")
        append("  echo \"@@ovl \$p rc=\$rc \$out\"\n")
        append("done\n")
        append("setprop $POLISH_PROP $prop\n")
        append("list=\$(cmd overlay list)\n")
        append("for p in \$PKGS; do\n")
        append("  if printf '%s\\n' \"\$list\" | grep -qxF \"[x] \$p\"; then echo \"@@check \$p 1\"\n")
        append("  elif printf '%s\\n' \"\$list\" | grep -qxF \"[ ] \$p\"; then echo \"@@check \$p 0\"\n")
        append("  else echo \"@@check \$p -1\"; fi\n")
        append("done\n")
    }
}

private fun verify(polish: Boolean, output: String): ApplyResult {
    val expected = if (polish) "1" else "0"
    var seen = 0
    for (line in output.split("\n")) {
        val s = line.trim()
        if (!s.startsWith("@@check ")) continue
        val parts = s.split(" ")
        if (parts.size < 3) continue
        seen++
        if (parts[2] == "-1") return ApplyResult.MISSING
        if (parts[2] != expected) return ApplyResult.FAILED
    }
    return if (seen == POLISH_OVERLAYS.size) ApplyResult.OK else ApplyResult.FAILED
}

/** Скрипт пишем в кэш и запускаем `su -M -c "sh <файл>"` (как ZerOS Lab). */
private fun runTheme(ctx: Context, theme: ZeroTheme): ApplyResult {
    return try {
        val f = java.io.File(ctx.cacheDir, "ztheme.sh")
        f.writeText(buildScript(theme.polish))
        val p = ProcessBuilder("su", "-M", "-c", "sh " + f.absolutePath)
            .redirectErrorStream(true).start()
        val out = p.inputStream.bufferedReader().use { it.readText() }
        val code = p.waitFor()
        f.delete()
        if (code != 0) ApplyResult.NO_ROOT else verify(theme.polish, out)
    } catch (_: Exception) {
        ApplyResult.NO_ROOT
    }
}

private fun reboot(ctx: Context) {
    try {
        val pm = ctx.getSystemService(Context.POWER_SERVICE) as PowerManager
        pm.reboot("theme")
    } catch (_: Throwable) {
        try {
            ProcessBuilder("su", "-c", "reboot").redirectErrorStream(true).start().waitFor()
        } catch (_: Exception) {
        }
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

private fun sysProp(key: String, def: String = ""): String = try {
    val cls = Class.forName("android.os.SystemProperties")
    val get = cls.getMethod("get", String::class.java, String::class.java)
    (get.invoke(null, key, def) as? String ?: def).ifBlank { def }
} catch (_: Throwable) {
    def
}

// Достаём Activity из контекста (может быть обёрнут в ContextWrapper),
// чтобы кнопка «Назад» закрывала экран.
private tailrec fun Context.findActivity(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.findActivity()
    else -> null
}
