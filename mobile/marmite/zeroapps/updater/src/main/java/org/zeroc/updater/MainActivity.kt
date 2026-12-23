package org.zeroc.updater

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.PowerManager
import android.os.RecoverySystem
import android.util.TypedValue
import android.view.ContextThemeWrapper
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.google.android.material.color.utilities.DynamicColor
import com.google.android.material.color.utilities.DynamicScheme
import com.google.android.material.color.utilities.Hct
import com.google.android.material.color.utilities.MaterialDynamicColors
import com.google.android.material.color.utilities.SchemeTonalSpot
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.io.FileOutputStream
import java.net.HttpURLConnection
import java.net.URL
import java.text.DateFormat
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone
import java.util.zip.ZipInputStream

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent { ZeroUpdaterApp() }
    }
}

// ─────────────────────────────────────────────────────────────────────────────
// Данные
// ─────────────────────────────────────────────────────────────────────────────

private const val RELEASES_URL = "https://andi2312.github.io/ZerOS/releases.js"
private const val POLISH_PROP = "persist.zeroc.polish"

private enum class PkgType { DELTA, FULL }

private data class Release(
    val label: String,
    val file: String,
    val size: Long,
    val url: String,
    val timestamp: Long,
    val type: PkgType,
)

// ─────────────────────────────────────────────────────────────────────────────
// Тема
// ─────────────────────────────────────────────────────────────────────────────

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun ZeroUpdaterApp() {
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
        Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
            UpdaterScreen()
        }
    }
}

// ─────────────────────────────────────────────────────────────────────────────
// Экран (компоновка как в LineageOS Updater)
// ─────────────────────────────────────────────────────────────────────────────

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun UpdaterScreen() {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()

    val device = remember { sysProp("ro.product.device", sysProp("ro.lineage.device", "?")) }
    val currentVersion = remember {
        sysProp("ro.lineage.build.version", sysProp("ro.lineage.version", "?"))
    }
    val buildDate = remember { buildDateLong() }

    var checking by remember { mutableStateOf(false) }
    var latest by remember { mutableStateOf<Release?>(null) }
    var updateAvailable by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    var lastChecked by remember { mutableStateOf<Long?>(null) }

    var downloading by remember { mutableStateOf(false) }
    var progress by remember { mutableStateOf(0f) }
    var downloadedFile by remember { mutableStateOf<File?>(null) }
    var installTarget by remember { mutableStateOf<Release?>(null) }

    var applying by remember { mutableStateOf(false) }
    var applyStatus by remember { mutableStateOf<String?>(null) }
    var localZip by remember { mutableStateOf<File?>(null) }

    fun check() {
        if (checking || downloading || applying) return
        checking = true
        error = null
        scope.launch {
            val res = withContext(Dispatchers.IO) { runCatching { fetchLatest(device) } }
            checking = false
            lastChecked = System.currentTimeMillis()
            res.onSuccess { rel ->
                latest = rel
                updateAvailable = rel != null && compareVersions(rel.label, currentVersion) > 0
            }.onFailure { error = "Не удалось проверить обновления: ${it.message}" }
        }
    }

    fun download(rel: Release) {
        downloading = true
        progress = 0f
        error = null
        scope.launch {
            val dest = File(updatesDir(ctx), rel.file)
            val res = withContext(Dispatchers.IO) {
                runCatching {
                    downloadFile(rel.url, dest) { done, total ->
                        if (total > 0) {
                            val f = (done.toFloat() / total).coerceIn(0f, 1f)
                            scope.launch(Dispatchers.Main) { progress = f }
                        }
                    }
                    dest
                }
            }
            downloading = false
            res.onSuccess {
                downloadedFile = it
                progress = 1f
                installTarget = rel
            }.onFailure { error = "Не удалось скачать: ${it.message}" }
        }
    }

    fun apply(zip: File, rel: Release?, doReboot: Boolean = true) {
        applying = true
        error = null
        applyStatus = "Подготовка…"
        scope.launch {
            val res = withContext(Dispatchers.IO) {
                runCatching { applyPackage(ctx, zip, rel, doReboot) { s -> scope.launch(Dispatchers.Main) { applyStatus = s } } }
            }
            applying = false
            res.onFailure { error = "Не удалось установить: ${it.message}" }
        }
    }

    val filePicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) {
            scope.launch {
                val f = withContext(Dispatchers.IO) {
                    runCatching {
                        val out = File(ctx.cacheDir, "local_delta.zip")
                        ctx.contentResolver.openInputStream(uri)!!.use { i -> out.outputStream().use { o -> i.copyTo(o) } }
                        out
                    }.getOrNull()
                }
                if (f != null) apply(f, null) else error = "Не удалось прочитать файл"
            }
        }
    }

    LaunchedEffect(Unit) {
        // Тестовый/тихий запуск: am start ... -e apply_zip /path/pkg.zip [-e no_reboot true]
        val intent = ctx.findActivity()?.intent
        val autoZip = intent?.getStringExtra("apply_zip")
        if (!autoZip.isNullOrBlank()) {
            val f = File(autoZip)
            if (f.exists()) {
                val noReboot = intent.getBooleanExtra("no_reboot", false)
                scope.launch { apply(f, null, !noReboot) }
                return@LaunchedEffect
            } else {
                error = "Файл не найден: $autoZip"
            }
        }
        check()
    }

    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState())) {
        Row(
            Modifier.fillMaxWidth().windowInsetsPadding(WindowInsets.statusBars)
                .padding(horizontal = 8.dp, vertical = 4.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            FilledIconButton(
                onClick = { ctx.findActivity()?.finish() },
                shapes = IconButtonDefaults.shapes(),
            ) { Icon(Icons.AutoMirrored.Filled.ArrowBack, "Назад") }
            FilledIconButton(
                onClick = { check() },
                enabled = !checking && !downloading && !applying,
                shapes = IconButtonDefaults.shapes(),
            ) { Icon(Icons.Filled.Refresh, "Проверить обновления") }
        }

        Column(Modifier.fillMaxWidth().padding(horizontal = 20.dp)) {
            Text(
                "ZerOS\n$currentVersion",
                fontSize = 62.sp,
                lineHeight = 64.sp,
                fontWeight = FontWeight.Light,
                color = MaterialTheme.colorScheme.onBackground,
            )
            Spacer(Modifier.height(12.dp))
            Text("Android ${Build.VERSION.RELEASE}", fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
            if (buildDate > 0) {
                Text(formatDate(buildDate), fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            lastChecked?.let {
                Spacer(Modifier.height(8.dp))
                Text(
                    "Обновления проверены: ${formatDate(it)} (${timeOf(it)})",
                    fontSize = 12.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            Spacer(Modifier.height(16.dp))
        }

        error?.let {
            Text(
                it,
                fontSize = 14.sp,
                color = MaterialTheme.colorScheme.error,
                modifier = Modifier.padding(horizontal = 20.dp, vertical = 8.dp),
            )
        }

        if (applying) {
            Column(Modifier.fillMaxWidth().padding(20.dp)) {
                LinearWavyProgressIndicator(Modifier.fillMaxWidth().height(12.dp))
                Spacer(Modifier.height(12.dp))
                Text(
                    applyStatus ?: "Устанавливаем…",
                    fontSize = 14.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        } else when {
            checking -> LinearWavyProgressIndicator(
                Modifier.fillMaxWidth().padding(horizontal = 20.dp).height(12.dp),
            )

            updateAvailable && latest != null -> UpdateItem(
                rel = latest!!,
                downloading = downloading,
                progress = progress,
                downloaded = downloadedFile?.name == latest!!.file,
                onDownload = { download(latest!!) },
                onOpen = { openUrl(ctx, latest!!.url) },
                onDelete = { deleteDownload(ctx, latest!!) },
                onInstall = { download(latest!!) },
                onInstallFromFile = { filePicker.launch(arrayOf("*/*")) },
            )

            else -> Text(
                "Новых обновлений нет. Чтобы проверить вручную, нажми кнопку обновления.",
                fontSize = 14.sp,
                textAlign = TextAlign.Center,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.fillMaxWidth().padding(horizontal = 46.dp, vertical = 32.dp),
            )
        }

        Spacer(Modifier.height(24.dp))
    }

    installTarget?.let { rel ->
        val isDelta = rel.type == PkgType.DELTA
        AlertDialog(
            onDismissRequest = { installTarget = null },
            title = { Text("Установить обновление") },
            text = {
                Text(
                    if (isDelta) {
                        "Вы собираетесь установить ZerOS ${rel.label}.\n\n" +
                            "Обновим компоненты системы и перезагрузим телефон для завершения."
                    } else {
                        "Вы собираетесь установить ZerOS ${rel.label}.\n\n" +
                            "Если нажать «Ок», телефон перезагрузится в recovery и установит обновление."
                    },
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    val f = downloadedFile
                    installTarget = null
                    if (f != null) apply(f, rel)
                }) { Text("Ок") }
            },
            dismissButton = { TextButton(onClick = { installTarget = null }) { Text("Отмена") } },
        )
    }
}

/** Строка обновления: слева версия/дата/размер, справа overflow и кнопка. */
@Composable
private fun UpdateItem(
    rel: Release,
    downloading: Boolean,
    progress: Float,
    downloaded: Boolean,
    onDownload: () -> Unit,
    onOpen: () -> Unit,
    onDelete: () -> Unit,
    onInstall: () -> Unit,
    onInstallFromFile: () -> Unit,
) {
    var menu by remember { mutableStateOf(false) }

    Column(Modifier.fillMaxWidth()) {
        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
        Row(Modifier.fillMaxWidth().padding(16.dp), verticalAlignment = Alignment.Top) {
            Column(Modifier.weight(1f)) {
                Text("ZerOS ${rel.label}", fontSize = 16.sp, color = MaterialTheme.colorScheme.onSurface)
                Spacer(Modifier.height(4.dp))
                if (rel.timestamp > 0) {
                    Text(formatDate(rel.timestamp), fontSize = 14.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                Spacer(Modifier.height(8.dp))
                if (downloading) {
                    LinearProgressIndicator(
                        progress = { progress },
                        modifier = Modifier.fillMaxWidth().height(6.dp),
                    )
                    Spacer(Modifier.height(6.dp))
                    Text(
                        "${(progress * 100).toInt()}% · ${humanSize((rel.size * progress).toLong())} из ${humanSize(rel.size)}",
                        fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                } else {
                    Text(humanSize(rel.size), fontSize = 14.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
            Column(horizontalAlignment = Alignment.End) {
                Box {
                    IconButton(onClick = { menu = true }) { Icon(Icons.Filled.MoreVert, "Ещё") }
                    DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
                        DropdownMenuItem(
                            text = { Text("Открыть страницу загрузки") },
                            onClick = { menu = false; onOpen() },
                        )
                        DropdownMenuItem(
                            text = { Text("Установить из файла…") },
                            onClick = { menu = false; onInstallFromFile() },
                        )
                        if (downloaded) {
                            DropdownMenuItem(
                                text = { Text("Удалить файл") },
                                onClick = { menu = false; onDelete() },
                            )
                        }
                    }
                }
                if (!downloading) {
                    TextButton(onClick = onInstall) {
                        Text(if (downloaded) "Установить" else "Скачать")
                    }
                }
            }
        }
        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
    }
}

// ─────────────────────────────────────────────────────────────────────────────
// Сеть / файлы
// ─────────────────────────────────────────────────────────────────────────────

private fun fetchLatest(device: String): Release? {
    val txt = httpGet(RELEASES_URL)
    val json = txt.substringAfter("window.ZEROS_RELEASES =", "").trim().trimEnd(';')
    val root = JSONObject(json)
    val arr: JSONArray = root.getJSONArray("devices")
    for (i in 0 until arr.length()) {
        val d = arr.getJSONObject(i)
        if (d.optString("code") != device) continue
        val vs = d.getJSONArray("versions")
        val list = (0 until vs.length()).mapNotNull { j ->
            val v = vs.getJSONObject(j)
            if (v.optBoolean("disabled")) return@mapNotNull null
            val file = v.optString("file")
            Release(
                label = v.optString("label"),
                file = file,
                size = v.optLong("size"),
                url = v.optString("url"),
                timestamp = parseDate(v.optString("date")),
                type = if (file.contains("-delta")) PkgType.DELTA else PkgType.FULL,
            )
        }
        // Самое свежее; при равной версии предпочитаем delta.
        return list.maxWithOrNull { a, b ->
            val c = compareVersions(a.label, b.label)
            if (c != 0) c else if (a.type == PkgType.DELTA) 1 else -1
        }
    }
    return null
}

private fun httpGet(url: String): String {
    val conn = URL(url).openConnection() as HttpURLConnection
    conn.connectTimeout = 15000
    conn.readTimeout = 30000
    conn.instanceFollowRedirects = true
    try {
        return conn.inputStream.bufferedReader().use { it.readText() }
    } finally {
        conn.disconnect()
    }
}

private fun downloadFile(url: String, dest: File, onProgress: (Long, Long) -> Unit) {
    dest.parentFile?.mkdirs()
    val conn = URL(url).openConnection() as HttpURLConnection
    conn.connectTimeout = 15000
    conn.readTimeout = 30000
    conn.instanceFollowRedirects = true
    conn.connect()
    val total = conn.contentLengthLong
    try {
        conn.inputStream.use { input ->
            FileOutputStream(dest).use { out ->
                val buf = ByteArray(128 * 1024)
                var read = 0L
                var lastTick = 0L
                while (true) {
                    val n = input.read(buf)
                    if (n < 0) break
                    out.write(buf, 0, n)
                    read += n
                    if (read - lastTick > 256 * 1024) {
                        lastTick = read
                        onProgress(read, total)
                    }
                }
                onProgress(read, total)
            }
        }
    } finally {
        conn.disconnect()
    }
}

private fun updatesDir(ctx: Context): File {
    // Своя папка приложения: обычный UID не имеет доступа к /data/lineageos_updates.
    val dir = ctx.getExternalFilesDir("updates") ?: File(ctx.filesDir, "updates")
    if (!dir.exists()) dir.mkdirs()
    return dir
}

private fun deleteDownload(ctx: Context, rel: Release) {
    runCatching { File(updatesDir(ctx), rel.file).delete() }
}

private fun openUrl(ctx: Context, url: String) {
    runCatching {
        ctx.startActivity(
            android.content.Intent(android.content.Intent.ACTION_VIEW, Uri.parse(url))
                .addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK)
        )
    }
}

// ─────────────────────────────────────────────────────────────────────────────
// Установка
// ─────────────────────────────────────────────────────────────────────────────

/** delta → ставим в ОС + перезагрузка; full → recovery. */
private fun applyPackage(ctx: Context, zip: File, rel: Release?, doReboot: Boolean, status: (String) -> Unit) {
    val isFull = rel?.type == PkgType.FULL || !isDeltaZip(zip)
    if (isFull) {
        status("Перезагружаемся в recovery…")
        installFull(ctx, zip)
    } else {
        applyDelta(ctx, zip, doReboot, status)
    }
}

private fun isDeltaZip(zip: File): Boolean = runCatching {
    ZipInputStream(zip.inputStream()).use { z ->
        var e = z.nextEntry
        while (e != null) {
            if (e.name == "manifest.json") return@runCatching true
            e = z.nextEntry
        }
        false
    }
}.getOrDefault(true)

/** Распаковка delta-пакета, установка APK/оверлеев, копирование /system, ребут. */
private fun applyDelta(ctx: Context, zip: File, doReboot: Boolean, status: (String) -> Unit) {
    val dir = File(ctx.cacheDir, "delta").apply {
        deleteRecursively()
        mkdirs()
    }
    status("Распаковка…")
    val files = extractZip(zip, dir)

    val overlays = readOverlays(File(dir, "manifest.json"))
    val systemFiles = files.filter { it.startsWith("system/") }
    // Наш собственный APK — последним: его переустановка убивает приложение,
    // запустившее скрипт, поэтому всё остальное должно пройти раньше.
    val apks = files.filter { it.startsWith("apk/") && it.endsWith(".apk") }
        .sortedBy { if (it.contains("Updater", ignoreCase = true)) 1 else 0 }

    val script = buildString {
        append("exec >/data/local/tmp/zeroc_apply.log 2>&1\n")
        append("echo \"=== ZerOS delta apply, reboot=").append(doReboot).append(" ===\"\n")
        append("D=\"").append(dir.absolutePath).append("\"\n")
        append("mount -o rw,remount /system 2>/dev/null || mount -o rw,remount /\n")
        // 1. файлы в /system
        systemFiles.forEach { rel ->
            val dst = "/" + rel // system/... -> /system/...
            append("mkdir -p \"").append(dst.substringBeforeLast('/')).append("\"\n")
            append("cat \"\$D/").append(rel).append("\" > \"").append(dst).append("\" || true\n")
            append("chmod 644 \"").append(dst).append("\" || true\n")
            append("chown root:root \"").append(dst).append("\" || true\n")
            append("chcon u:object_r:system_file:s0 \"").append(dst).append("\" 2>/dev/null || true\n")
        }
        // 2. оверлеи темы
        append("for f in \$D/overlay/*.apk; do [ -f \"\$f\" ] && pm install -r \"\$f\" || true; done\n")
        overlays.forEach { append("cmd overlay enable --user 0 ").append(it).append(" || true\n") }
        // 3. наши приложения (обновлятор — последним)
        apks.forEach { append("pm install -r \"\$D/").append(it).append("\" || true\n") }
        append("sync\n")
        append("echo \"=== done ===\"\n")
        if (doReboot) append("reboot\n")
    }

    status(if (doReboot) "Устанавливаем и перезагружаемся…" else "Устанавливаем…")
    runRootAsync(ctx, script)

    if (!doReboot) {
        Thread.sleep(4000)
        status("Готово. Лог: /data/local/tmp/zeroc_apply.log")
    }
}

private fun readOverlays(manifest: File): List<String> = runCatching {
    if (!manifest.exists()) return emptyList()
    val o = JSONObject(manifest.readText()).optJSONArray("overlays") ?: return emptyList()
    (0 until o.length()).map { o.getString(it) }
}.getOrDefault(emptyList())

private fun extractZip(zip: File, outDir: File): List<String> {
    val list = ArrayList<String>()
    ZipInputStream(zip.inputStream()).use { z ->
        var e = z.nextEntry
        while (e != null) {
            val name = e.name
            if (!e.isDirectory) {
                val out = File(outDir, name)
                out.parentFile?.mkdirs()
                FileOutputStream(out).use { o -> z.copyTo(o) }
                list.add(name)
            }
            z.closeEntry()
            e = z.nextEntry
        }
    }
    return list
}

private fun runRoot(ctx: Context, script: String) {
    val f = File(ctx.cacheDir, "apply.sh")
    f.writeText(script)
    val p = ProcessBuilder("su", "-M", "-c", "sh " + f.absolutePath)
        .redirectErrorStream(true).start()
    val out = p.inputStream.bufferedReader().use { it.readText() }
    p.waitFor()
    android.util.Log.i("ZerOCUpdater", "apply.sh exit=" + p.exitValue() + "\n" + out)
    f.delete()
}

/**
 * Запускает скрипт от root, отвязав его от нашего процесса (setsid).
 * Нужно потому, что установка самого обновлятора убивает приложение, а скрипт
 * должен доработать до конца (в т.ч. перезагрузку).
 */
private fun runRootAsync(ctx: Context, script: String) {
    val f = File(ctx.cacheDir, "apply.sh")
    f.writeText(script)
    val cmd = "setsid sh " + f.absolutePath + " >/dev/null 2>&1 &"
    val p = ProcessBuilder("su", "-M", "-c", cmd).redirectErrorStream(true).start()
    p.inputStream.bufferedReader().use { it.readText() }
    p.waitFor()
}

/** Полный zip — как раньше: RecoverySystem → recovery. */
private fun installFull(ctx: Context, file: File) {
    try {
        @Suppress("DEPRECATION")
        RecoverySystem.installPackage(ctx, file)
        return
    } catch (_: Throwable) {
    }
    runCatching {
        runRoot(ctx, "mkdir -p /cache/recovery\necho '--update_package=${file.absolutePath}' > /cache/recovery/command\nreboot recovery\n")
    }
}

private fun reboot(ctx: Context) {
    try {
        val pm = ctx.getSystemService(Context.POWER_SERVICE) as PowerManager
        pm.reboot(null)
    } catch (_: Throwable) {
        runCatching { runRoot(ctx, "reboot\n") }
    }
}

// ─────────────────────────────────────────────────────────────────────────────
// Утилиты
// ─────────────────────────────────────────────────────────────────────────────

private fun compareVersions(a: String, b: String): Int {
    val x = Regex("\\d+").findAll(a).map { it.value.toInt() }.toList()
    val y = Regex("\\d+").findAll(b).map { it.value.toInt() }.toList()
    for (i in 0 until maxOf(x.size, y.size)) {
        val xi = x.getOrElse(i) { 0 }
        val yi = y.getOrElse(i) { 0 }
        if (xi != yi) return xi - yi
    }
    return 0
}

private fun buildDateLong(): Long {
    val sec = sysProp("ro.build.date.utc", "0").toLongOrNull() ?: 0L
    return if (sec > 0) sec * 1000 else 0L
}

private fun parseDate(iso: String): Long = try {
    if (iso.isBlank()) 0L
    else SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss'Z'", Locale.US)
        .apply { timeZone = TimeZone.getTimeZone("UTC") }
        .parse(iso)?.time ?: 0L
} catch (_: Exception) {
    0L
}

private fun formatDate(millis: Long): String =
    DateFormat.getDateInstance(DateFormat.LONG, Locale.getDefault()).format(Date(millis))

private fun timeOf(millis: Long): String =
    DateFormat.getTimeInstance(DateFormat.SHORT, Locale.getDefault()).format(Date(millis))

private fun humanSize(bytes: Long): String {
    if (bytes <= 0) return "—"
    val gb = bytes / 1073741824.0
    if (gb >= 1) return String.format(Locale.US, "%.2f ГБ", gb)
    val mb = bytes / 1048576.0
    return String.format(Locale.US, "%.0f МБ", mb)
}

private fun sysProp(key: String, def: String = ""): String = try {
    val cls = Class.forName("android.os.SystemProperties")
    val get = cls.getMethod("get", String::class.java, String::class.java)
    (get.invoke(null, key, def) as? String ?: def).ifBlank { def }
} catch (_: Throwable) {
    def
}

private tailrec fun Context.findActivity(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.findActivity()
    else -> null
}

// ─────────────────────────────────────────────────────────────────────────────
// Палитры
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
        primary = c(mdc.primary()), onPrimary = c(mdc.onPrimary()),
        primaryContainer = c(mdc.primaryContainer()), onPrimaryContainer = c(mdc.onPrimaryContainer()),
        inversePrimary = c(mdc.inversePrimary()),
        secondary = c(mdc.secondary()), onSecondary = c(mdc.onSecondary()),
        secondaryContainer = c(mdc.secondaryContainer()), onSecondaryContainer = c(mdc.onSecondaryContainer()),
        tertiary = c(mdc.tertiary()), onTertiary = c(mdc.onTertiary()),
        tertiaryContainer = c(mdc.tertiaryContainer()), onTertiaryContainer = c(mdc.onTertiaryContainer()),
        background = c(mdc.background()), onBackground = c(mdc.onBackground()),
        surface = c(mdc.surface()), onSurface = c(mdc.onSurface()),
        surfaceVariant = c(mdc.surfaceVariant()), onSurfaceVariant = c(mdc.onSurfaceVariant()),
        surfaceDim = c(mdc.surfaceDim()), surfaceBright = c(mdc.surfaceBright()),
        surfaceContainerLowest = c(mdc.surfaceContainerLowest()), surfaceContainerLow = c(mdc.surfaceContainerLow()),
        surfaceContainer = c(mdc.surfaceContainer()), surfaceContainerHigh = c(mdc.surfaceContainerHigh()),
        surfaceContainerHighest = c(mdc.surfaceContainerHighest()),
        outline = c(mdc.outline()), outlineVariant = c(mdc.outlineVariant()),
        inverseSurface = c(mdc.inverseSurface()), inverseOnSurface = c(mdc.inverseOnSurface()),
        error = c(mdc.error()), onError = c(mdc.onError()),
        errorContainer = c(mdc.errorContainer()), onErrorContainer = c(mdc.onErrorContainer()),
        scrim = c(mdc.scrim()),
    ) else lightColorScheme(
        primary = c(mdc.primary()), onPrimary = c(mdc.onPrimary()),
        primaryContainer = c(mdc.primaryContainer()), onPrimaryContainer = c(mdc.onPrimaryContainer()),
        inversePrimary = c(mdc.inversePrimary()),
        secondary = c(mdc.secondary()), onSecondary = c(mdc.onSecondary()),
        secondaryContainer = c(mdc.secondaryContainer()), onSecondaryContainer = c(mdc.onSecondaryContainer()),
        tertiary = c(mdc.tertiary()), onTertiary = c(mdc.onTertiary()),
        tertiaryContainer = c(mdc.tertiaryContainer()), onTertiaryContainer = c(mdc.onTertiaryContainer()),
        background = c(mdc.background()), onBackground = c(mdc.onBackground()),
        surface = c(mdc.surface()), onSurface = c(mdc.onSurface()),
        surfaceVariant = c(mdc.surfaceVariant()), onSurfaceVariant = c(mdc.onSurfaceVariant()),
        surfaceDim = c(mdc.surfaceDim()), surfaceBright = c(mdc.surfaceBright()),
        surfaceContainerLowest = c(mdc.surfaceContainerLowest()), surfaceContainerLow = c(mdc.surfaceContainerLow()),
        surfaceContainer = c(mdc.surfaceContainer()), surfaceContainerHigh = c(mdc.surfaceContainerHigh()),
        surfaceContainerHighest = c(mdc.surfaceContainerHighest()),
        outline = c(mdc.outline()), outlineVariant = c(mdc.outlineVariant()),
        inverseSurface = c(mdc.inverseSurface()), inverseOnSurface = c(mdc.inverseOnSurface()),
        error = c(mdc.error()), onError = c(mdc.onError()),
        errorContainer = c(mdc.errorContainer()), onErrorContainer = c(mdc.onErrorContainer()),
        scrim = c(mdc.scrim()),
    )
}

private fun polishDarkScheme() = darkColorScheme(
    primary = Color(0xFFDC143C), onPrimary = Color(0xFFFFFFFF),
    primaryContainer = Color(0xFF7A1224), onPrimaryContainer = Color(0xFFFFD9DC),
    inversePrimary = Color(0xFFC2185B),
    background = Color(0xFF2B0F14), onBackground = Color(0xFFF5DDE0),
    surface = Color(0xFF2B0F14), onSurface = Color(0xFFF5DDE0),
    surfaceVariant = Color(0xFF5A2A32), onSurfaceVariant = Color(0xFFD8A9B0),
    surfaceDim = Color(0xFF1E0A0E), surfaceBright = Color(0xFF501B23),
    surfaceContainerLowest = Color(0xFF1A080B), surfaceContainerLow = Color(0xFF33131A),
    surfaceContainer = Color(0xFF3A161D), surfaceContainerHigh = Color(0xFF45181F),
    surfaceContainerHighest = Color(0xFF501B23),
    outline = Color(0xFFA67A80), outlineVariant = Color(0xFF5A3A40),
    inverseSurface = Color(0xFFF5DDE0), inverseOnSurface = Color(0xFF3A161D),
)

private fun polishLightScheme() = lightColorScheme(
    primary = Color(0xFFC2185B), onPrimary = Color(0xFFFFFFFF),
    primaryContainer = Color(0xFFFFD9DC), onPrimaryContainer = Color(0xFF3F001F),
    inversePrimary = Color(0xFFDC143C),
    background = Color(0xFFFFCCCC), onBackground = Color(0xFF241518),
    surface = Color(0xFFFFCCCC), onSurface = Color(0xFF241518),
    surfaceVariant = Color(0xFFFFD9DD), onSurfaceVariant = Color(0xFF5A3A40),
    surfaceDim = Color(0xFFE8BFC2), surfaceBright = Color(0xFFFFF5F5),
    surfaceContainerLowest = Color(0xFFFFFFFF), surfaceContainerLow = Color(0xFFFFF5F5),
    surfaceContainer = Color(0xFFFFE6E6), surfaceContainerHigh = Color(0xFFFFD9D9),
    surfaceContainerHighest = Color(0xFFFFCCCC),
    outline = Color(0xFF8A6A70), outlineVariant = Color(0xFFE0BCC0),
    inverseSurface = Color(0xFF3A161D), inverseOnSurface = Color(0xFFFFD9DC),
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
