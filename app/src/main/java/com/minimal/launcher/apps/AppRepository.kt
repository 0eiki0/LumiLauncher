package com.minimal.launcher.apps

import com.minimal.launcher.ui.BADGE_COLOR_ICON
import com.minimal.launcher.ui.IconColors
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.async
import android.content.ComponentName
import android.content.Context
import android.content.BroadcastReceiver
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.LauncherActivityInfo
import android.content.pm.LauncherApps
import android.content.pm.ShortcutInfo
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.ColorMatrix
import android.graphics.ColorMatrixColorFilter
import android.graphics.Paint
import android.graphics.drawable.AdaptiveIconDrawable
import android.net.Uri
import android.os.Handler
import android.os.Looper
import android.os.Process
import android.os.UserHandle
import android.os.UserManager
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import com.minimal.launcher.Prefs
import com.minimal.launcher.home.HomeStore
import com.minimal.launcher.home.findRenamedApps
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.text.Collator

data class AppEntry(
    val key: String,
    val label: String,
    val packageName: String,
    val component: ComponentName,
    val user: UserHandle,
    val icon: ImageBitmap,
    val isWork: Boolean,
    /** Name laut App, auch wenn der Nutzer ihn umbenannt hat. */
    val originalLabel: String = label,
)

object AppRepository {
    private lateinit var context: Context
    private lateinit var launcherApps: LauncherApps
    private lateinit var userManager: UserManager
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private var loadJob: Job? = null

    /**
     * Fertig gezeichnete Icons, damit bei einem App-Update nicht alle Icons neu gezeichnet werden.
     * Schlüssel: App-Schlüssel; ungültig, sobald sich ihr Paket ändert oder der Icon-Stil wechselt.
     * Wird nur innerhalb von [loadMutex] geändert.
     */
    private val iconCache = java.util.concurrent.ConcurrentHashMap<String, ImageBitmap>()
    private var iconCacheMono: Boolean? = null

    /** Immer nur ein Ladevorgang, sonst könnte ein älterer eine neuere Liste oder neue Icons überschreiben. */
    private val loadMutex = Mutex()
    /** Geänderte Pakete (mit Benutzer), deren Icons vor dem nächsten Laden zu verwerfen sind. */
    private val dirty = java.util.concurrent.ConcurrentLinkedQueue<(String) -> Boolean>()

    private val _apps = MutableStateFlow<List<AppEntry>>(emptyList())
    val apps: StateFlow<List<AppEntry>> = _apps

    fun init(ctx: Context) {
        context = ctx.applicationContext
        launcherApps = context.getSystemService(LauncherApps::class.java)
        userManager = context.getSystemService(UserManager::class.java)
        launcherApps.registerCallback(object : LauncherApps.Callback() {
            override fun onPackageRemoved(packageName: String?, user: UserHandle?) {
                if (packageName != null && user != null) {
                    HomeStore.removePackage(packageName, userManager.getSerialNumberForUser(user))
                }
                changed(packageName, user)
            }
            override fun onPackageAdded(packageName: String?, user: UserHandle?) = changed(packageName, user)
            override fun onPackageChanged(packageName: String?, user: UserHandle?) = changed(packageName, user)
            override fun onPackagesAvailable(p: Array<out String>?, u: UserHandle?, r: Boolean) { p?.forEach { changed(it, u) } }
            override fun onPackagesUnavailable(p: Array<out String>?, u: UserHandle?, r: Boolean) { p?.forEach { changed(it, u) } }
        }, Handler(Looper.getMainLooper()))
        // Arbeitsprofil pausiert/fortgesetzt oder Sprache geändert: das meldet LauncherApps nicht
        val profiles = IntentFilter().apply {
            addAction(Intent.ACTION_MANAGED_PROFILE_AVAILABLE)
            addAction(Intent.ACTION_MANAGED_PROFILE_UNAVAILABLE)
            addAction(Intent.ACTION_MANAGED_PROFILE_UNLOCKED)
            addAction(Intent.ACTION_MANAGED_PROFILE_ADDED)
            addAction(Intent.ACTION_MANAGED_PROFILE_REMOVED)
            addAction(Intent.ACTION_LOCALE_CHANGED)
        }
        context.registerReceiver(object : BroadcastReceiver() {
            override fun onReceive(c: Context?, i: Intent?) = reload(debounce = true)
        }, profiles, Context.RECEIVER_NOT_EXPORTED)
        reload()
    }

    /** Homescreen zu sehen? Sonst wird nach App-Updates erst später neu geladen, siehe [reload]. */
    private val homeVisible = MutableStateFlow(false)
    fun setHomeVisible(visible: Boolean) { homeVisible.value = visible }

    /** Nur für Tests: feste App-Liste setzen. */
    internal fun setAppsForTest(list: List<AppEntry>) {
        loadJob?.cancel()
        _apps.value = withLabels(list)
    }

    /** Eigenen Namen setzen; leer oder null stellt den Originalnamen wieder her. */
    fun rename(key: String, name: String?) {
        val labels = Prefs.customLabels.toMutableMap()
        val original = _apps.value.firstOrNull { it.key == key }?.originalLabel
        if (name.isNullOrBlank() || name.trim() == original) labels.remove(key) else labels[key] = name.trim()
        Prefs.customLabels = labels
        _apps.value = withLabels(_apps.value)
    }

    fun refreshLabels() {
        _apps.value = withLabels(_apps.value)
    }

    private fun withLabels(list: List<AppEntry>): List<AppEntry> {
        val labels = Prefs.customLabels
        val collator = Collator.getInstance()
        return list.map { it.copy(label = labels[it.key] ?: it.originalLabel) }
            .sortedWith(compareBy(collator) { it.label })
    }

    /** Ein Paket hat sich geändert: nur dessen Icons neu zeichnen. */
    private fun changed(packageName: String?, user: UserHandle?) {
        if (packageName != null) {
            val serial = user?.let { runCatching { userManager.getSerialNumberForUser(it) }.getOrNull() }
            dirty += { k -> k.substringBefore('/') == packageName && (serial == null || k.endsWith("#$serial")) }
        } else {
            dirty += { true }
        }
        reload(debounce = true)
    }

    /**
     * Lädt die App-Liste neu. [debounce]: kurz warten, damit z. B. viele App-Updates hintereinander
     * (nachts im Play Store) nur einmal neu laden. Ist der Homescreen nicht zu sehen, wartet es bis dahin,
     * höchstens aber [HIDDEN_WAIT_MS].
     */
    fun reload(debounce: Boolean = false) {
        loadJob?.cancel()
        loadJob = scope.launch {
            if (debounce) {
                kotlinx.coroutines.delay(800)
                withTimeoutOrNull(HIDDEN_WAIT_MS) { homeVisible.first { it } }
            }
            val list = loadMutex.withLock {
                // Beim Start zuerst die Apps auf dem Homescreen zeigen, der Rest folgt gleich danach
                val firstRun = _apps.value.isEmpty()
                // Vor dem Abfragen leeren: was sich danach ändert, löst ein neues Laden aus
                while (true) { val outdated = dirty.poll() ?: break; iconCache.keys.removeIf(outdated) }
                val found = findActivities()
                val keys = found.map { it.first }
                if (firstRun) followRenamed(keys)
                val loaded = load(found, onHomeReady = { if (firstRun) _apps.value = withLabels(it) })
                ensureActive()
                // Erst jetzt, damit das alte Icon stehen bleibt, bis das neue fertig ist
                if (!firstRun) followRenamed(keys)
                val list = withLabels(loaded)
                _apps.value = list
                list
            }
            if (!Prefs.homeInitialized && list.isNotEmpty()) {
                withContext(Dispatchers.Main) { HomeStore.applyDefaults(list) }
            }
        }
    }

    /** Hat eine App ihren Starteintrag gewechselt, behält sie Platz, eigenen Namen und Ausblendung. */
    internal suspend fun followRenamed(available: List<String>) {
        val stored = HomeStore.layout.appKeys() + Prefs.hiddenApps + Prefs.customLabels.keys
        if (findRenamedApps(stored, available).isEmpty()) return
        withContext(Dispatchers.Main) {
            // Neu bestimmen: der Nutzer kann inzwischen etwas verschoben haben
            val renamed = findRenamedApps(HomeStore.layout.appKeys() + Prefs.hiddenApps + Prefs.customLabels.keys, available)
            if (HomeStore.layout.appKeys().any { it in renamed }) HomeStore.update { it.replaceKeys(renamed) }
            if (Prefs.hiddenApps.any { it in renamed }) Prefs.hiddenApps = Prefs.hiddenApps.map { renamed[it] ?: it }.distinct()
            val labels = Prefs.customLabels
            if (labels.keys.any { it in renamed }) {
                Prefs.customLabels = labels.filterKeys { it in renamed }.mapKeys { renamed.getValue(it.key) } +
                    labels.filterKeys { it !in renamed }
            }
        }
    }

    private fun findActivities(): List<Pair<String, LauncherActivityInfo>> {
        val me = Process.myUserHandle()
        return launcherApps.profiles.flatMap { user ->
            if (user != me && runCatching { userManager.isQuietModeEnabled(user) }.getOrDefault(false)) {
                return@flatMap emptyList()
            }
            val serial = userManager.getSerialNumberForUser(user)
            launcherApps.getActivityList(null, user).map { "${it.componentName.flattenToShortString()}#$serial" to it }
        }
    }

    private suspend fun load(
        found: List<Pair<String, LauncherActivityInfo>>,
        onHomeReady: (List<AppEntry>) -> Unit,
    ): List<AppEntry> = coroutineScope {
        val mono = Prefs.monochromeIcons
        if (iconCacheMono != mono) { iconCache.clear(); iconCacheMono = mono }
        val me = Process.myUserHandle()
        // Icons auf mehreren Kernen zeichnen
        suspend fun entries(infos: List<Pair<String, LauncherActivityInfo>>) = infos.map { (key, info) ->
            async {
                runCatching {
                    AppEntry(
                        key = key,
                        label = info.label.toString(),
                        packageName = info.componentName.packageName,
                        component = info.componentName,
                        user = info.user,
                        icon = iconCache.getOrPut(key) { renderIcon(info, ICON_PX, mono) },
                        isWork = info.user != me,
                    ).also { if (Prefs.badgeColor == BADGE_COLOR_ICON) IconColors.of(it) } // Badge-Farbe gleich mit berechnen
                }.getOrNull()
            }
        }.awaitAll().filterNotNull()

        val (home, rest) = found.partition { HomeStore.contains(it.first) }
        val homeEntries = entries(home)
        if (homeEntries.isNotEmpty()) onHomeReady(homeEntries)
        homeEntries + entries(rest)
    }

    fun launch(app: AppEntry) {
        runCatching { launcherApps.startMainActivity(app.component, app.user, null, null) }
    }

    fun openAppInfo(app: AppEntry) {
        runCatching { launcherApps.startAppDetailsActivity(app.component, app.user, null, null) }
    }

    fun uninstall(app: AppEntry) {
        runCatching {
            context.startActivity(
                Intent(Intent.ACTION_DELETE, Uri.parse("package:${app.packageName}"))
                    .putExtra(Intent.EXTRA_USER, app.user)
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            )
        }
    }

    /** App-Shortcuts (lange drücken). Funktioniert nur, wenn dies der Standard-Launcher ist. */
    fun shortcuts(app: AppEntry): List<ShortcutInfo> = runCatching {
        if (!launcherApps.hasShortcutHostPermission()) return emptyList()
        val query = LauncherApps.ShortcutQuery()
            .setPackage(app.packageName)
            .setActivity(app.component)
            .setQueryFlags(LauncherApps.ShortcutQuery.FLAG_MATCH_DYNAMIC or LauncherApps.ShortcutQuery.FLAG_MATCH_MANIFEST)
        launcherApps.getShortcuts(query, app.user).orEmpty().sortedBy { it.rank }.take(5)
    }.getOrDefault(emptyList())

    fun startShortcut(shortcut: ShortcutInfo) {
        runCatching { launcherApps.startShortcut(shortcut, null, null) }
    }

    private const val ICON_PX = 192
    private const val HIDDEN_WAIT_MS = 60_000L

    /** Als HARDWARE-Bild liegt das Icon gleich im Grafikspeicher und muss beim ersten Anzeigen nicht hochgeladen werden. */
    private fun renderIcon(info: LauncherActivityInfo, size: Int, mono: Boolean): ImageBitmap {
        val drawn = drawIcon(info, size, mono)
        val gpu = runCatching { drawn.copy(Bitmap.Config.HARDWARE, false) }.getOrNull() ?: return drawn.asImageBitmap()
        drawn.recycle()
        return gpu.asImageBitmap()
    }

    private fun drawIcon(info: LauncherActivityInfo, size: Int, mono: Boolean): Bitmap {
        val bmp = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bmp)
        if (!mono) {
            val d = info.getBadgedIcon(0).mutate()
            d.setBounds(0, 0, size, size)
            d.draw(canvas)
            return bmp
        }
        // Einfarbige Darstellung: dezenter Kreis + monochrome Ebene des Icons
        val bg = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0x2EFFFFFF }
        canvas.drawCircle(size / 2f, size / 2f, size / 2f, bg)
        val raw = info.getIcon(0)
        val monoLayer = (raw as? AdaptiveIconDrawable)?.monochrome?.mutate()
        if (monoLayer != null) {
            // Adaptive Ebenen sind 108dp groß, sichtbar sind die mittleren 72dp.
            val ext = (size * 0.25f).toInt()
            monoLayer.setBounds(-ext, -ext, size + ext, size + ext)
            monoLayer.setTint(android.graphics.Color.WHITE)
            monoLayer.draw(canvas)
        } else {
            val d = raw.mutate()
            val inset = size / 5
            d.setBounds(inset, inset, size - inset, size - inset)
            d.colorFilter = ColorMatrixColorFilter(ColorMatrix().apply { setSaturation(0f) })
            d.draw(canvas)
        }
        return bmp
    }
}
