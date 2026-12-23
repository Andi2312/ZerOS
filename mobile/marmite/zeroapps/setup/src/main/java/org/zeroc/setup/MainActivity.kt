package org.zeroc.setup

import android.Manifest
import android.app.Activity
import android.content.BroadcastReceiver
import android.content.ComponentName
import android.content.Context
import android.content.ContextWrapper
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.PackageManager
import android.content.res.Configuration
import android.location.LocationManager
import android.net.Uri
import android.net.wifi.ScanResult
import android.net.wifi.WifiConfiguration
import android.net.wifi.WifiManager
import android.net.wifi.WifiNetworkSuggestion
import android.os.Build
import android.os.Bundle
import android.os.PowerManager
import android.provider.Settings
import android.util.TypedValue
import android.view.ContextThemeWrapper
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.EmojiFoodBeverage
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.Language
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Palette
import androidx.compose.material.icons.filled.Wifi
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import com.google.android.material.color.utilities.DynamicColor
import com.google.android.material.color.utilities.DynamicScheme
import com.google.android.material.color.utilities.Hct
import com.google.android.material.color.utilities.MaterialDynamicColors
import com.google.android.material.color.utilities.SchemeTonalSpot
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.Locale

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        // Мастер — это временный «дом» (HOME) до конца первой настройки.
        // Если настройка уже пройдена, а система всё равно запустила нас как
        // HOME (например, приложение поставили поверх готовой системы), сразу
        // отдаём «дом» лаунчеру, чтобы не перехватывать кнопку Home.
        val alreadyDone = runCatching {
            Settings.Secure.getInt(contentResolver, "user_setup_complete", 0)
        }.getOrDefault(0) == 1
        if (alreadyDone && intent?.hasCategory(Intent.CATEGORY_HOME) == true) {
            disableSelf(this)
            finish()
            return
        }

        enableEdgeToEdge()
        setContent { ZeroSetupApp() }
    }
}

// ─────────────────────────────────────────────────────────────────────────────
// Данные мастера
// ─────────────────────────────────────────────────────────────────────────────

private const val POLISH_PROP = "persist.zeroc.polish"
private const val PAGE_COUNT = 6
private const val PAGE_WELCOME = 0
private const val PAGE_DONE = 5

private val POLISH_OVERLAYS = listOf(
    "org.zeroc.theme.polish",
    "org.zeroc.theme.polish.systemui",
    "org.zeroc.theme.polish.settings",
)

private data class LangOption(val tag: String, val title: String, val subtitle: String)

private val LANGS = listOf(
    LangOption("ru", "Русский", "Russian (RU)"),
    LangOption("en", "English", "English (US)"),
)

private data class ThemeOption(
    val id: String,
    val polish: Boolean,
    val palette: List<Color>,
)

private val THEMES = listOf(
    ThemeOption(
        "default", false,
        listOf(Color(0xFF2B2930), Color(0xFF49454F), Color(0xFFCAC4D0)),
    ),
    ThemeOption(
        "polish", true,
        listOf(Color(0xFFDC143C), Color(0xFF2B0F14), Color(0xFFFFCCCC)),
    ),
)

private enum class ApplyResult { OK, NO_ROOT, MISSING, FAILED }

// ─────────────────────────────────────────────────────────────────────────────
// Строки (ru/en) — мастер переключается на лету
// ─────────────────────────────────────────────────────────────────────────────

private class Str(
    val next: String,
    val back: String,
    val finish: String,
    val welcomeTitle: String,
    val welcomeSub: String,
    val langTitle: String,
    val langSub: String,
    val themeTitle: String,
    val themeSub: String,
    val themeDefaultTitle: String,
    val themeDefaultSummary: String,
    val themePolishTitle: String,
    val themePolishSummary: String,
    val wifiTitle: String,
    val wifiSub: String,
    val connected: String,
    val needPermTitle: String,
    val needPermText: String,
    val allow: String,
    val locOffTitle: String,
    val locOffText: String,
    val enable: String,
    val searching: String,
    val searchHint: String,
    val noNetworks: String,
    val noNetworksHint: String,
    val rescan: String,
    val rescanList: String,
    val searchingShort: String,
    val pwdTitle: String,
    val pwdLabel: String,
    val connect: String,
    val cancel: String,
    val helpTitle: String,
    val helpSub: String,
    val helped: String,
    val coffee: String,
    val coffeeText: String,
    val support: String,
    val creditMain: String,
    val creditPorts: String,
    val creditFurry: String,
    val creditPolish: String,
    val creditMainPeople: List<String>,
    val creditPortsPeople: List<String>,
    val creditFurryPeople: List<String>,
    val creditPolishPeople: List<String>,
    val doneTitle: String,
    val doneSub: String,
    val labelLang: String,
    val labelTheme: String,
    val applying: String,
    val applyingSub: String,
    val errTitle: String,
    val errNoRoot: String,
    val errMissing: String,
    val errFailed: String,
    val ok: String,
)

private fun str(lang: String): Str = if (lang == "en") Str(
    next = "NEXT", back = "BACK", finish = "FINISH",
    welcomeTitle = "Welcome", welcomeSub = "A few steps and your phone is ready.",
    langTitle = "System language", langSub = "Choose the interface language",
    themeTitle = "Appearance", themeSub = "How the system will look",
    themeDefaultTitle = "Default", themeDefaultSummary = "Stock look — no system repaint",
    themePolishTitle = "Polish", themePolishSummary = "Red and white: accent, background, shade",
    wifiTitle = "Wi-Fi", wifiSub = "Pick a network — you can skip",
    connected = "Connected",
    needPermTitle = "Permission needed",
    needPermText = "Location permission is required to scan for networks.",
    allow = "ALLOW",
    locOffTitle = "Location is off",
    locOffText = "Android scans Wi-Fi only when location is on.",
    enable = "ENABLE",
    searching = "Searching for networks…", searchHint = "This will take a couple of seconds",
    noNetworks = "No networks found", noNetworksHint = "Make sure Wi-Fi is on and try again.",
    rescan = "RESCAN", rescanList = "RESCAN LIST", searchingShort = "SEARCHING…",
    pwdTitle = "Enter the network password", pwdLabel = "Password",
    connect = "Connect", cancel = "Cancel",
    helpTitle = "Help", helpSub = "The people behind ZerOS", helped = "People who helped",
    coffee = "Buy me a coffee",
    coffeeText = "ZerOS is made with love. Thanks for your support!", support = "SUPPORT",
    creditMain = "Most important", creditPorts = "Ports",
    creditFurry = "Furry mode", creditPolish = "Polish theme",
    creditMainPeople = listOf("@SillyTech69 (me) — TG/…", "DeepSeek v4.1 flash"),
    creditPortsPeople = listOf("Redmi 5 Plus — @masterswordpls, @Fere_228"),
    creditFurryPeople = listOf("@chern1shik"),
    creditPolishPeople = listOf("@polskanuti"),
    doneTitle = "All set", doneSub = "Tap “Finish” to apply the settings",
    labelLang = "Language", labelTheme = "Appearance",
    applying = "Setting up the system…", applyingSub = "This will take a few seconds",
    errTitle = "Error", errNoRoot = "No root — changes were not applied.",
    errMissing = "Theme overlays not found in the system.",
    errFailed = "Could not apply the appearance.", ok = "OK",
) else Str(
    next = "ДАЛЕЕ", back = "НАЗАД", finish = "ЗАВЕРШИТЬ",
    welcomeTitle = "Добро пожаловать", welcomeSub = "Пара шагов — и телефон готов к работе.",
    langTitle = "Язык системы", langSub = "Выбери язык интерфейса",
    themeTitle = "Оформление", themeSub = "Как будет выглядеть система",
    themeDefaultTitle = "Стандартная", themeDefaultSummary = "Как в стоке — без перекраски системы",
    themePolishTitle = "Польская", themePolishSummary = "Красно-белое оформление: акцент, фон, шторка",
    wifiTitle = "Wi-Fi", wifiSub = "Выбери сеть — можно пропустить",
    connected = "Подключено",
    needPermTitle = "Нужно разрешение",
    needPermText = "Для поиска сетей нужно разрешение на геолокацию.",
    allow = "РАЗРЕШИТЬ",
    locOffTitle = "Геолокация выключена",
    locOffText = "Android ищет сети Wi-Fi только при включённой геолокации.",
    enable = "ВКЛЮЧИТЬ",
    searching = "Поиск сетей…", searchHint = "Это займёт пару секунд",
    noNetworks = "Сети не найдены", noNetworksHint = "Проверь, что включён Wi-Fi, и попробуй снова.",
    rescan = "ОБНОВИТЬ", rescanList = "ОБНОВИТЬ СПИСОК", searchingShort = "ПОИСК…",
    pwdTitle = "Введи пароль сети", pwdLabel = "Пароль",
    connect = "Подключить", cancel = "Отмена",
    helpTitle = "Помощь", helpSub = "Кто сделал ZerOS возможным", helped = "Люди, кто помог",
    coffee = "Купить кофе",
    coffeeText = "ZerOS делается на энтузиазме. Спасибо за поддержку!", support = "ПОДДЕРЖАТЬ",
    creditMain = "Самые главные", creditPorts = "Порты",
    creditFurry = "Фурри-режим", creditPolish = "Польская тема",
    creditMainPeople = listOf("@SillyTech69 (я) — тт/тгк", "DeepSeek v4.1 flash"),
    creditPortsPeople = listOf("Redmi 5 Plus — @masterswordpls (тт), @Fere_228 (тг)"),
    creditFurryPeople = listOf("@chern1shik (тт)"),
    creditPolishPeople = listOf("@polskanuti (тт)"),
    doneTitle = "Всё готово", doneSub = "Нажми «Завершить» — применим настройки",
    labelLang = "Язык", labelTheme = "Оформление",
    applying = "Настраиваем систему…", applyingSub = "Это займёт несколько секунд",
    errTitle = "Ошибка", errNoRoot = "Нет root — изменения не применены.",
    errMissing = "Оверлеи темы не найдены в системе.",
    errFailed = "Не удалось применить оформление.", ok = "Ок",
)

// ─────────────────────────────────────────────────────────────────────────────
// Тема приложения
// ─────────────────────────────────────────────────────────────────────────────

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun ZeroSetupApp() {
    val ctx = LocalContext.current
    val dark = isSystemInDarkTheme()
    // Тема мастера следует за выбором на шаге «Оформление» (живое превью):
    // польская — её палитра, стандартная — Material You от акцента системы.
    var polish by remember { mutableStateOf(true) }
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
        Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
            SetupScreen(polish = polish, onPolishChange = { polish = it })
        }
    }
}

// ─────────────────────────────────────────────────────────────────────────────
// Мастер в стиле Lineage: шапка (заголовок + подзаголовок), список, нижняя панель
// ─────────────────────────────────────────────────────────────────────────────

@OptIn(ExperimentalFoundationApi::class, ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun SetupScreen(polish: Boolean, onPolishChange: (Boolean) -> Unit) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    val pager = rememberPagerState(pageCount = { PAGE_COUNT })

    var language by remember { mutableStateOf(Locale.getDefault().language) }
    var applying by remember { mutableStateOf(false) }
    var errorMsg by remember { mutableStateOf<String?>(null) }
    val s = str(language)

    fun go(page: Int) = scope.launch { pager.animateScrollToPage(page) }

    fun finish() {
        applying = true
        scope.launch {
            val res = withContext(Dispatchers.IO) { applySetup(ctx, language, polish) }
            applying = false
            when (res) {
                ApplyResult.OK -> {
                    completeSetup(ctx)
                    ctx.findActivity()?.finish()
                }
                ApplyResult.NO_ROOT -> errorMsg = s.errNoRoot
                ApplyResult.MISSING -> errorMsg = s.errMissing
                ApplyResult.FAILED -> errorMsg = s.errFailed
            }
        }
    }

    Box(Modifier.fillMaxSize()) {
        Column(Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.safeDrawing)) {
            HorizontalPager(
                state = pager,
                userScrollEnabled = false,
                modifier = Modifier.weight(1f),
            ) { page ->
                when (page) {
                    PAGE_WELCOME -> WelcomePage(s)
                    1 -> LanguagePage(s, language) { language = it }
                    2 -> ThemePage(s, polish, onPolishChange)
                    3 -> WifiPage(ctx, s)
                    4 -> HelpPage(ctx, s)
                    PAGE_DONE -> DonePage(s, language, polish)
                }
            }

            WizardButtons(
                s = s,
                page = pager.currentPage,
                enabled = !applying,
                onBack = { go((pager.currentPage - 1).coerceAtLeast(0)) },
                onNext = { go(pager.currentPage + 1) },
                onFinish = { finish() },
            )
        }

        errorMsg?.let { msg ->
            AlertDialog(
                onDismissRequest = { errorMsg = null },
                title = { Text(s.errTitle) },
                text = { Text(msg) },
                confirmButton = { TextButton(onClick = { errorMsg = null }) { Text(s.ok) } },
            )
        }

        if (applying) {
            Box(
                Modifier.fillMaxSize().background(MaterialTheme.colorScheme.scrim.copy(alpha = 0.6f)),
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
                        Text(s.applying, style = MaterialTheme.typography.titleMedium)
                        Spacer(Modifier.height(6.dp))
                        Text(
                            s.applyingSub,
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }
        }
    }
}

/** Нижняя панель: разделитель и текстовые кнопки «НАЗАД»/«ДАЛЕЕ» (как в Lineage). */
@Composable
private fun WizardButtons(
    s: Str,
    page: Int,
    enabled: Boolean,
    onBack: () -> Unit,
    onNext: () -> Unit,
    onFinish: () -> Unit,
) {
    Column(Modifier.fillMaxWidth()) {
        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
        Row(
            Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 10.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (page > PAGE_WELCOME) {
                TextButton(onClick = onBack, enabled = enabled) {
                    Text(s.back, letterSpacing = 1.sp)
                }
            } else {
                Spacer(Modifier.width(48.dp))
            }

            if (page < PAGE_DONE) {
                TextButton(onClick = onNext, enabled = enabled) {
                    Text(s.next, letterSpacing = 1.sp)
                }
            } else {
                TextButton(onClick = onFinish, enabled = enabled) {
                    Text(s.finish, letterSpacing = 1.sp)
                }
            }
        }
    }
}

// ─────────────────────────────────────────────────────────────────────────────
// Страницы
// ─────────────────────────────────────────────────────────────────────────────

@Composable
private fun WelcomePage(s: Str) {
    Column(
        Modifier.fillMaxSize().padding(28.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        ZerOSLogo()
        Spacer(Modifier.height(36.dp))
        Text(
            s.welcomeTitle,
            style = MaterialTheme.typography.headlineMedium,
            textAlign = TextAlign.Center,
        )
        Spacer(Modifier.height(10.dp))
        Text(
            s.welcomeSub,
            style = MaterialTheme.typography.bodyLarge,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center,
        )
    }
}

@Composable
private fun LanguagePage(s: Str, selected: String, onSelect: (String) -> Unit) {
    WizardPage(
        title = s.langTitle,
        subtitle = s.langSub,
    ) {
        LANGS.forEachIndexed { i, lang ->
            if (i > 0) Divider()
            SelectItem(
                title = lang.title,
                subtitle = lang.subtitle,
                selected = selected == lang.tag,
                onClick = { onSelect(lang.tag) },
                icon = Icons.Filled.Language,
            )
        }
    }
}

@Composable
private fun ThemePage(s: Str, selectedPolish: Boolean, onSelect: (Boolean) -> Unit) {
    WizardPage(
        title = s.themeTitle,
        subtitle = s.themeSub,
    ) {
        THEMES.forEachIndexed { i, theme ->
            if (i > 0) Divider()
            SelectItem(
                title = if (theme.polish) s.themePolishTitle else s.themeDefaultTitle,
                subtitle = if (theme.polish) s.themePolishSummary else s.themeDefaultSummary,
                selected = selectedPolish == theme.polish,
                onClick = { onSelect(theme.polish) },
                icon = Icons.Filled.Palette,
                palette = theme.palette,
            )
        }
    }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun WifiPage(ctx: Context, s: Str) {
    val appCtx = ctx.applicationContext
    val wifi = remember { appCtx.getSystemService(Context.WIFI_SERVICE) as WifiManager }
    val locationManager = remember {
        appCtx.getSystemService(Context.LOCATION_SERVICE) as LocationManager
    }

    var networks by remember { mutableStateOf<List<ScanResult>>(emptyList()) }
    var scanning by remember { mutableStateOf(false) }
    var connected by remember { mutableStateOf<String?>(null) }
    var pending by remember { mutableStateOf<ScanResult?>(null) }
    var password by remember { mutableStateOf("") }
    var status by remember { mutableStateOf<String?>(null) }
    var permGranted by remember { mutableStateOf(false) }
    var locationOn by remember { mutableStateOf(true) }

    fun locationEnabled(): Boolean = try {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            locationManager.isLocationEnabled
        } else {
            locationManager.isProviderEnabled(LocationManager.GPS_PROVIDER) ||
                locationManager.isProviderEnabled(LocationManager.NETWORK_PROVIDER)
        }
    } catch (_: Exception) {
        true
    }

    fun readResults() {
        networks = try {
            wifi.scanResults
                .filter { it.SSID.isNotBlank() }
                .distinctBy { it.SSID }
                .sortedByDescending { it.level }
        } catch (_: Exception) {
            emptyList()
        }
    }

    fun refreshConnected() {
        connected = try {
            wifi.connectionInfo?.getSSID()?.trim('"')
                ?.takeIf { it.isNotBlank() && it != "<unknown ssid>" }
        } catch (_: Exception) {
            null
        }
    }

    fun scan() {
        locationOn = locationEnabled()
        readResults()
        scanning = true
        try {
            wifi.startScan()
        } catch (_: Exception) {
        }
    }

    val permLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        permGranted = granted
        if (granted) scan() else scanning = false
    }

    LaunchedEffect(Unit) {
        permGranted = ContextCompat.checkSelfPermission(
            appCtx, Manifest.permission.ACCESS_FINE_LOCATION
        ) == PackageManager.PERMISSION_GRANTED
        if (permGranted) scan() else permLauncher.launch(Manifest.permission.ACCESS_FINE_LOCATION)
        refreshConnected()
    }

    DisposableEffect(Unit) {
        val receiver = object : BroadcastReceiver() {
            override fun onReceive(c: Context?, i: Intent?) {
                readResults()
                scanning = false
                refreshConnected()
            }
        }
        appCtx.registerReceiver(receiver, IntentFilter(WifiManager.SCAN_RESULTS_AVAILABLE_ACTION))
        onDispose {
            try {
                appCtx.unregisterReceiver(receiver)
            } catch (_: Exception) {
            }
        }
    }

    // Подстраховка: если широковещательный ответ не пришёл — читаем список сами.
    LaunchedEffect(scanning) {
        if (scanning) {
            delay(2000)
            if (scanning) {
                readResults()
                scanning = false
            }
        }
    }

    fun connect(net: ScanResult, pass: String) {
        status = s.connected
        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                val b = WifiNetworkSuggestion.Builder().setSsid(net.SSID)
                if (pass.isNotEmpty()) {
                    if (net.capabilities.contains("SAE")) b.setWpa3Passphrase(pass)
                    else b.setWpa2Passphrase(pass)
                }
                val code = wifi.addNetworkSuggestions(listOf(b.build()))
                status = if (code == 0) "${s.connected}: ${net.SSID}" else "${s.connected} (${code})"
            } else {
                @Suppress("DEPRECATION")
                val conf = WifiConfiguration().apply {
                    SSID = "\"${net.SSID}\""
                    val caps = net.capabilities
                    when {
                        pass.isEmpty() -> allowedKeyManagement.set(WifiConfiguration.KeyMgmt.NONE)
                        caps.contains("SAE") || caps.contains("WPA") || caps.contains("PSK") -> {
                            preSharedKey = "\"$pass\""
                            allowedKeyManagement.set(WifiConfiguration.KeyMgmt.WPA_PSK)
                        }
                        else -> {
                            wepKeys[0] = "\"$pass\""
                            wepTxKeyIndex = 0
                            allowedKeyManagement.set(WifiConfiguration.KeyMgmt.NONE)
                        }
                    }
                }
                @Suppress("DEPRECATION")
                val id = wifi.addNetwork(conf)
                if (id == -1) {
                    status = "${s.connected} (err)"
                    return
                }
                wifi.disconnect()
                wifi.enableNetwork(id, true)
                wifi.reconnect()
            }
        } catch (e: Exception) {
            status = "${s.connected} (${e.message})"
        }
    }

    WizardPage(
        title = s.wifiTitle,
        subtitle = s.wifiSub,
    ) {
        connected?.let { ssid ->
            NoticeCard(
                title = s.connected,
                text = ssid,
                accent = true,
            )
            Spacer(Modifier.height(8.dp))
        }

        when {
            !permGranted -> NoticeCard(
                title = s.needPermTitle,
                text = s.needPermText,
            ) {
                TextButton(onClick = {
                    permLauncher.launch(Manifest.permission.ACCESS_FINE_LOCATION)
                }) { Text(s.allow, letterSpacing = 1.sp) }
            }

            !locationOn -> NoticeCard(
                title = s.locOffTitle,
                text = s.locOffText,
            ) {
                TextButton(onClick = {
                    try {
                        appCtx.startActivity(
                            Intent(Settings.ACTION_LOCATION_SOURCE_SETTINGS)
                                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                        )
                    } catch (_: Exception) {
                    }
                }) { Text(s.enable, letterSpacing = 1.sp) }
                TextButton(onClick = { scan() }) { Text(s.rescan, letterSpacing = 1.sp) }
            }

            networks.isEmpty() -> {
                Text(
                    if (scanning) s.searching else s.noNetworks,
                    style = MaterialTheme.typography.titleMedium,
                )
                Spacer(Modifier.height(4.dp))
                Text(
                    if (scanning) s.searchHint else s.noNetworksHint,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                if (!scanning) {
                    Spacer(Modifier.height(8.dp))
                    TextButton(onClick = { scan() }) { Text(s.rescan, letterSpacing = 1.sp) }
                }
            }

            else -> {
                networks.forEachIndexed { i, net ->
                    if (i > 0) Divider()
                    WifiItem(net, connected == net.SSID) {
                        if (isOpenNetwork(net)) connect(net, "") else {
                            pending = net
                            password = ""
                        }
                    }
                }
                Spacer(Modifier.height(8.dp))
                TextButton(onClick = { scan() }, enabled = !scanning) {
                    Text(if (scanning) s.searchingShort else s.rescanList, letterSpacing = 1.sp)
                }
            }
        }

        status?.let {
            Spacer(Modifier.height(4.dp))
            Text(
                it,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }

    pending?.let { net ->
        AlertDialog(
            onDismissRequest = { pending = null },
            title = { Text(net.SSID) },
            text = {
                Column {
                    Text(s.pwdTitle, style = MaterialTheme.typography.bodyMedium)
                    Spacer(Modifier.height(12.dp))
                    OutlinedTextField(
                        value = password,
                        onValueChange = { password = it },
                        singleLine = true,
                        label = { Text(s.pwdLabel) },
                    )
                }
            },
            confirmButton = {
                TextButton(onClick = { pending = null; connect(net, password) }) { Text(s.connect) }
            },
            dismissButton = {
                TextButton(onClick = { pending = null }) { Text(s.cancel) }
            },
        )
    }
}

@Composable
private fun HelpPage(ctx: Context, s: Str) {
    WizardPage(
        title = s.helpTitle,
        subtitle = s.helpSub,
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(Icons.Filled.Favorite, null, tint = MaterialTheme.colorScheme.primary)
            Spacer(Modifier.width(12.dp))
            Text(s.helped, style = MaterialTheme.typography.titleMedium)
        }
        Spacer(Modifier.height(12.dp))
        CreditGroup(s.creditMain, s.creditMainPeople)
        CreditGroup(s.creditPorts, s.creditPortsPeople)
        CreditGroup(s.creditFurry, s.creditFurryPeople)
        CreditGroup(s.creditPolish, s.creditPolishPeople)

        Spacer(Modifier.height(16.dp))
        Divider()
        Spacer(Modifier.height(16.dp))

        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(Icons.Filled.EmojiFoodBeverage, null, tint = MaterialTheme.colorScheme.primary)
            Spacer(Modifier.width(12.dp))
            Text(s.coffee, style = MaterialTheme.typography.titleMedium)
        }
        Spacer(Modifier.height(4.dp))
        Text(
            s.coffeeText,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Spacer(Modifier.height(8.dp))
        TextButton(onClick = {
            try {
                ctx.startActivity(
                    Intent(Intent.ACTION_VIEW, Uri.parse("https://boosty.to/sillytech/donate"))
                        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                )
            } catch (_: Exception) {
            }
        }) {
            Text(s.support, letterSpacing = 1.sp)
        }
    }
}

@Composable
private fun CreditGroup(title: String, people: List<String>) {
    Column(Modifier.fillMaxWidth().padding(bottom = 12.dp)) {
        Text(
            title,
            style = MaterialTheme.typography.titleSmall,
            color = MaterialTheme.colorScheme.primary,
        )
        Spacer(Modifier.height(2.dp))
        people.forEach {
            Text(it, style = MaterialTheme.typography.bodyMedium)
        }
    }
}

@Composable
private fun DonePage(s: Str, language: String, polish: Boolean) {
    val langTitle = LANGS.firstOrNull { it.tag == language }?.title ?: language
    val themeTitle = if (polish) s.themePolishTitle else s.themeDefaultTitle

    WizardPage(
        title = s.doneTitle,
        subtitle = s.doneSub,
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(Icons.Filled.Check, null, tint = MaterialTheme.colorScheme.primary)
            Spacer(Modifier.width(16.dp))
            Column {
                Text(
                    s.labelLang,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Text(langTitle, style = MaterialTheme.typography.titleMedium)
            }
        }
        Spacer(Modifier.height(12.dp))
        Divider()
        Spacer(Modifier.height(12.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(Icons.Filled.Palette, null, tint = MaterialTheme.colorScheme.primary)
            Spacer(Modifier.width(16.dp))
            Column {
                Text(
                    s.labelTheme,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Text(themeTitle, style = MaterialTheme.typography.titleMedium)
            }
        }
    }
}

// ─────────────────────────────────────────────────────────────────────────────
// Компоненты
// ─────────────────────────────────────────────────────────────────────────────

/** Оригинальный логотип ZerOS (белый вордмарк, как в заставке) на чёрной
 *  подложке: появление (масштаб + прозрачность). */
@Composable
private fun ZerOSLogo() {
    var shown by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) { shown = true }

    val scale by animateFloatAsState(
        targetValue = if (shown) 1f else 0.8f,
        animationSpec = spring(
            dampingRatio = Spring.DampingRatioLowBouncy,
            stiffness = Spring.StiffnessLow,
        ),
        label = "logoScale",
    )
    val alpha by animateFloatAsState(
        targetValue = if (shown) 1f else 0f,
        animationSpec = tween(durationMillis = 800, easing = FastOutSlowInEasing),
        label = "logoAlpha",
    )

    Box(
        Modifier
            .width(300.dp)
            .height(150.dp)
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
                this.alpha = alpha
            }
            .clip(RoundedCornerShape(28.dp))
            .background(Color.Black),
        contentAlignment = Alignment.Center,
    ) {
        Image(
            painter = painterResource(R.drawable.zeroc_wordmark),
            contentDescription = "ZerOS",
            contentScale = ContentScale.Fit,
            modifier = Modifier.fillMaxSize().padding(horizontal = 18.dp, vertical = 22.dp),
        )
    }
}

/** Страница мастера: шапка (заголовок + подзаголовок) и прокручиваемое содержимое. */
@Composable
private fun WizardPage(
    title: String,
    subtitle: String,
    content: @Composable ColumnScope.() -> Unit,
) {
    Column(Modifier.fillMaxSize().padding(horizontal = 24.dp)) {
        Spacer(Modifier.height(24.dp))
        Text(title, style = MaterialTheme.typography.headlineSmall)
        Spacer(Modifier.height(8.dp))
        Text(
            subtitle,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Spacer(Modifier.height(16.dp))
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState())) {
            content()
            Spacer(Modifier.height(16.dp))
        }
    }
}

@Composable
private fun Divider() {
    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
}

/** Строка выбора в стиле Lineage: иконка, текст, радиокнопка. */
@Composable
private fun SelectItem(
    title: String,
    subtitle: String,
    selected: Boolean,
    onClick: () -> Unit,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    palette: List<Color>? = null,
) {
    Row(
        Modifier.fillMaxWidth().clickable { onClick() }.padding(vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(
            icon, null,
            tint = if (selected) MaterialTheme.colorScheme.primary
            else MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Spacer(Modifier.width(20.dp))
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.titleMedium)
            Spacer(Modifier.height(2.dp))
            Text(
                subtitle,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            if (palette != null) {
                Spacer(Modifier.height(10.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    palette.forEach { c ->
                        Box(Modifier.size(22.dp).clip(CircleShape).background(c))
                    }
                }
            }
        }
        Spacer(Modifier.width(12.dp))
        RadioButton(selected = selected, onClick = null)
    }
}

@Composable
private fun WifiItem(net: ScanResult, active: Boolean, onClick: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().clickable { onClick() }.padding(vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(
            Icons.Filled.Wifi, null,
            tint = if (active) MaterialTheme.colorScheme.primary
            else MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Spacer(Modifier.width(20.dp))
        Column(Modifier.weight(1f)) {
            Text(net.SSID, style = MaterialTheme.typography.bodyLarge)
        }
        if (!isOpenNetwork(net)) {
            Icon(
                Icons.Filled.Lock, "Lock",
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(18.dp),
            )
        }
        Spacer(Modifier.width(12.dp))
        RadioButton(selected = active, onClick = null)
    }
}

/** Плоское уведомление (без карточек) с заголовком, текстом и кнопками. */
@Composable
private fun NoticeCard(
    title: String,
    text: String,
    accent: Boolean = false,
    actions: @Composable RowScope.() -> Unit = {},
) {
    Column(Modifier.fillMaxWidth().padding(vertical = 4.dp)) {
        Text(
            title,
            style = MaterialTheme.typography.titleMedium,
            color = if (accent) MaterialTheme.colorScheme.primary
            else MaterialTheme.colorScheme.onSurface,
        )
        Spacer(Modifier.height(2.dp))
        Text(
            text,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Row(verticalAlignment = Alignment.CenterVertically, content = actions)
    }
}

private fun isOpenNetwork(net: ScanResult): Boolean {
    val c = net.capabilities
    return !c.contains("WPA") && !c.contains("WEP") && !c.contains("SAE") && !c.contains("EAP")
}

// ─────────────────────────────────────────────────────────────────────────────
// Применение настроек
// ─────────────────────────────────────────────────────────────────────────────

private fun applySetup(ctx: Context, lang: String, polish: Boolean): ApplyResult {
    val tag = if (lang == "ru") "ru-RU" else "en-US"

    // Оверлеи темы + локаль (свойство и настройка — на случай перезагрузки).
    val script = buildString {
        append(overlayScript(polish))
        append("setprop persist.sys.locale ").append(tag).append('\n')
        append("settings put system system_locales ").append(tag).append('\n')
    }
    val res = runSu(ctx, script)
    // Оверлеи и persist-свойство требуют root. Если его нет (Magisk ещё не выдал
    // запрос на чистой /data), настройку всё равно завершаем: тему можно включить
    // позже в приложении «Оформление». Раньше это блокировало мастер.
    if (res.first != 0) {
        android.util.Log.w("ZerOCSetup", "root unavailable, overlays skipped: ${res.second}")
    }

    // Локаль «на лету» — без перезагрузки (CHANGE_CONFIGURATION, signature).
    applyLocaleLive(ctx, tag)

    // Отмечаем настройку завершённой (WRITE_SECURE_SETTINGS).
    try {
        Settings.Global.putInt(ctx.contentResolver, Settings.Global.DEVICE_PROVISIONED, 1)
        Settings.Secure.putInt(ctx.contentResolver, "user_setup_complete", 1)
    } catch (_: Exception) {
    }
    return ApplyResult.OK
}

/**
 * Завершение первой настройки: выключаем себя как «дом», чтобы HOME снова
 * достался лаунчеру (как делает Lineage Setup Wizard), и на всякий случай
 * глушим стоковый `org.lineageos.setupwizard`, чтобы он не всплыл.
 */
private fun completeSetup(ctx: Context) {
    disableSelf(ctx)
    runCatching { runSu(ctx, "pm disable-user --user 0 org.lineageos.setupwizard\n") }
    android.util.Log.i("ZerOCSetup", "setup complete: wizard disabled")
}

/** Выключаем свою activity: HOME снова достаётся лаунчеру. */
private fun disableSelf(ctx: Context) {
    runCatching {
        ctx.packageManager.setComponentEnabledSetting(
            ComponentName(ctx, MainActivity::class.java),
            PackageManager.COMPONENT_ENABLED_STATE_DISABLED,
            PackageManager.DONT_KILL_APP,
        )
    }
}

/** Меняем локаль через скрытый IActivityManager.updatePersistentConfiguration
 *  (на userdebug-сборке скрытые API открыты; право CHANGE_CONFIGURATION —
 *  signature, выдано по платформенной подписи). */
private fun applyLocaleLive(ctx: Context, tag: String): Boolean = try {
    // Пустой Configuration только с локалью (как LocalePicker): иначе
    // windowConfiguration из контекста ломает применение (activityType).
    val config = Configuration()
    config.setLocale(Locale.forLanguageTag(tag))
    val amClass = Class.forName("android.app.ActivityManager")
    val direct = amClass.methods.firstOrNull {
        it.name == "updatePersistentConfiguration" && it.parameterTypes.size == 1
    }
    if (direct != null) {
        direct.invoke(ctx.getSystemService(Context.ACTIVITY_SERVICE), config)
    } else {
        val svc = amClass.getMethod("getService").invoke(null)
        svc.javaClass.getMethod("updatePersistentConfiguration", Configuration::class.java)
            .invoke(svc, config)
    }
    android.util.Log.i("ZerOCSetup", "locale live OK -> $tag")
    true
} catch (t: Throwable) {
    android.util.Log.e("ZerOCSetup", "locale live FAILED -> $tag", t)
    false
}

private fun overlayScript(polish: Boolean): String {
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
private fun runSu(ctx: Context, script: String): Pair<Int, String> {
    return try {
        val f = java.io.File(ctx.cacheDir, "zsetup.sh")
        f.writeText(script)
        val p = ProcessBuilder("su", "-M", "-c", "sh " + f.absolutePath)
            .redirectErrorStream(true).start()
        val out = p.inputStream.bufferedReader().use { it.readText() }
        val code = p.waitFor()
        f.delete()
        code to out
    } catch (_: Exception) {
        -1 to ""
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

// Достаём Activity из контекста (может быть обёрнут в ContextWrapper).
private tailrec fun Context.findActivity(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.findActivity()
    else -> null
}
