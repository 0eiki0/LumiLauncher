package com.minimal.launcher.apps

import com.minimal.launcher.tr
import com.minimal.launcher.ui.BADGE_COLOR_ICON
import com.minimal.launcher.ui.IconColors
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.currentCoroutineContext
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
import android.graphics.drawable.Drawable
import android.net.Uri
import android.os.Handler
import android.os.Looper
import android.os.Process
import android.os.UserHandle
import android.os.UserManager
import android.widget.Toast
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.graphics.asImageBitmap
import com.minimal.launcher.Prefs
import com.minimal.launcher.home.HomeStore
import com.minimal.launcher.home.ShortcutKey
import com.minimal.launcher.home.findRenamedApps
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.delay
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
    /** Gesetzt bei einer angehefteten Verknüpfung; [component] nennt dann nur die App dazu. */
    val shortcutId: String? = null,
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
    private var iconCacheStyle: String? = null
    private lateinit var iconStore: IconStore

    /** Immer nur ein Ladevorgang, sonst könnte ein älterer eine neuere Liste oder neue Icons überschreiben. */
    private val loadMutex = Mutex()
    /** Was seit dem letzten Laden passiert ist. Wird erst entfernt, wenn die neue Liste steht. */
    private val changes = java.util.concurrent.ConcurrentLinkedQueue<Change>()

    /** [packageName] null: alles neu einlesen. */
    private class Change(val packageName: String?, val user: UserHandle?, val redraw: Boolean) {
        fun matches(e: AppEntry) = e.packageName == packageName && e.user == user
    }

    private val _apps = MutableStateFlow<List<AppEntry>>(emptyList())
    val apps: StateFlow<List<AppEntry>> = _apps

    private val _pinned = MutableStateFlow<List<AppEntry>>(emptyList())
    /** Angeheftete Verknüpfungen, die auf dem Homescreen liegen. */
    val pinned: StateFlow<List<AppEntry>> = _pinned

    fun init(ctx: Context) {
        context = ctx.applicationContext
        launcherApps = context.getSystemService(LauncherApps::class.java)
        userManager = context.getSystemService(UserManager::class.java)
        iconStore = IconStore(java.io.File(context.cacheDir, "icons"))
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
            override fun onShortcutsChanged(packageName: String, shortcuts: MutableList<ShortcutInfo>, user: UserHandle) {
                // Messenger melden das ständig. Nur wichtig, wenn etwas aus dieser App auf dem Homescreen liegt.
                if (shortcutKeys().none { it.packageName == packageName }) return
                pinnedStale = true
                if (homeVisible.value) loadPinnedSoon()
            }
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
    fun setHomeVisible(visible: Boolean) {
        homeVisible.value = visible
        // Fehlt noch etwas, war Lumi beim Laden vielleicht nicht der Standard-Launcher
        if (visible && (pinnedStale || _pinned.value.size < shortcutKeys().size)) loadPinnedSoon()
    }

    /** Nur für Tests: feste App-Liste setzen. */
    internal fun setAppsForTest(list: List<AppEntry>) {
        loadJob?.cancel()
        _apps.value = withLabels(list)
    }

    /** Eigenen Namen setzen; leer oder null stellt den Originalnamen wieder her. */
    fun rename(key: String, name: String?) {
        val labels = Prefs.customLabels.toMutableMap()
        val original = (_apps.value + _pinned.value).firstOrNull { it.key == key }?.originalLabel
        if (name.isNullOrBlank() || name.trim() == original) labels.remove(key) else labels[key] = name.trim()
        Prefs.customLabels = labels
        refreshLabels()
    }

    fun refreshLabels() {
        _apps.value = withLabels(_apps.value)
        _pinned.value = withLabels(_pinned.value)
    }

    private fun withLabels(list: List<AppEntry>): List<AppEntry> {
        val labels = Prefs.customLabels
        val collator = Collator.getInstance()
        return list.map { it.copy(label = labels[it.key] ?: it.originalLabel) }
            .sortedWith(compareBy(collator) { it.label })
    }

    /** Neue App: vormerken und ablegen, sobald sie eingelesen ist. Vorgemerkt bleibt sie auch, wenn Lumi vorher beendet wird. */
    internal fun installed(packageName: String, user: UserHandle) {
        Prefs.newApps = (Prefs.newApps + "$packageName#${userManager.getSerialNumberForUser(user)}").distinct()
        changed(packageName, user)
    }

    private fun placeNewApps(list: List<AppEntry>) {
        val waiting = Prefs.newApps.filter { new ->
            val name = new.substringBefore('#')
            val user = userManager.getUserForSerialNumber(new.substringAfter('#').toLongOrNull() ?: -1) ?: return@filter false
            // Leer: hat kein Icon (z. B. eine Tastatur) oder ist schon wieder weg. null: gerade nicht lesbar.
            val key = findActivities(name, user)?.let { it.firstOrNull()?.first ?: return@filter false }
            if (key == null || list.none { it.key == key }) return@filter true
            if (Prefs.addNewApps && key !in Prefs.hiddenApps) HomeStore.addApp(key)
            false
        }
        Prefs.newApps = waiting
    }

    /** Ein Paket hat sich geändert: nur dessen Icons neu zeichnen. */
    private fun changed(packageName: String?, user: UserHandle?) {
        changes += if (user != null) Change(packageName, user, redraw = true) else Change(null, null, redraw = true)
        schedule(debounce = true)
    }

    /**
     * Lädt die App-Liste neu. [debounce]: kurz warten, damit z. B. viele App-Updates hintereinander
     * (nachts im Play Store) nur einmal neu laden. Ist der Homescreen nicht zu sehen, wartet es bis dahin.
     */
    fun reload(debounce: Boolean = false) {
        changes += Change(null, null, redraw = false)
        schedule(debounce)
    }

    private fun schedule(debounce: Boolean) {
        loadJob?.cancel()
        loadJob = scope.launch {
            if (debounce) {
                delay(800)
                homeVisible.first { it }
            }
            val list = loadMutex.withLock {
                // Beim Start zuerst die Apps auf dem Homescreen zeigen, der Rest folgt gleich danach
                val firstRun = _apps.value.isEmpty()
                // Vor dem Abfragen festhalten: was sich danach ändert, löst ein neues Laden aus
                val pending = changes.toList()
                val style = iconStyle()
                if (iconCacheStyle != style || pending.any { it.redraw && it.packageName == null }) iconCache.clear()
                val sameStyle = iconCacheStyle == style
                iconCacheStyle = style
                // Nur einzelne Apps geändert: auch nur diese abfragen
                val only = pending.takeIf { p ->
                    !firstRun && sameStyle && p.isNotEmpty() && p.all { it.packageName != null && it.user == Process.myUserHandle() }
                }?.distinctBy { it.packageName }
                val loaded = if (only != null) {
                    val kept = _apps.value.filterNot { e -> only.any { it.matches(e) } }
                    val found = only.map { it to findActivities(it.packageName, it.user!!) }
                    // Nicht lesbar: die bisherigen Einträge behalten
                    val old = found.filter { it.second == null }.flatMap { (c, _) -> _apps.value.filter(c::matches) }
                    val new = found.flatMap { it.second.orEmpty() }
                    new.forEach { iconCache.remove(it.first) }
                    kept + old + load(new, onHomeReady = {})
                } else {
                    pending.forEach { c -> if (c.packageName != null) _apps.value.filter(c::matches).forEach { iconCache.remove(it.key) } }
                    val (found, unreadable) = findActivities()
                    if (firstRun) followRenamed(found.map { it.first })
                    if (unreadable.isNotEmpty()) retryLater() else retries = 0
                    val old = _apps.value.filter { it.user in unreadable }
                    old + load(found, onHomeReady = { if (firstRun) _apps.value = withLabels(it) })
                }
                ensureActive()
                // Erst jetzt, damit das alte Icon stehen bleibt, bis das neue fertig ist
                if (!firstRun) followRenamed(loaded.map { it.key })
                val list = withLabels(loaded)
                _apps.value = list
                repeat(pending.size) { changes.poll() }
                iconCache.keys.retainAll(list.mapTo(HashSet()) { it.key })
                list
            }
            if (!Prefs.homeInitialized && list.isNotEmpty()) {
                withContext(Dispatchers.Main) { HomeStore.applyDefaults(list) }
            }
            if (Prefs.newApps.isNotEmpty()) withContext(Dispatchers.Main) { placeNewApps(list) }
            loadPinned()
            storeIcons()
        }
    }

    private var retries = 0

    /** Ein Profil ließ sich nicht lesen (z. B. kurz nach dem Einschalten): ein paar Mal später noch einmal versuchen. */
    private fun retryLater() {
        if (retries >= MAX_RETRIES) return
        val wait = RETRY_MS shl retries++
        scope.launch { delay(wait); reload(debounce = true) }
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

    /** Zweiter Wert: Profile, die sich nicht lesen ließen. */
    private fun findActivities(): Pair<List<Pair<String, LauncherActivityInfo>>, Set<UserHandle>> {
        val me = Process.myUserHandle()
        val profiles = runCatching { launcherApps.profiles }.getOrNull().orEmpty().ifEmpty { listOf(me) }
        val unreadable = mutableSetOf<UserHandle>()
        val found = profiles.flatMap { user ->
            if (user != me && runCatching { userManager.isQuietModeEnabled(user) }.getOrDefault(false)) {
                return@flatMap emptyList()
            }
            findActivities(null, user) ?: emptyList<Pair<String, LauncherActivityInfo>>().also { unreadable += user }
        }
        return found to unreadable
    }

    /**
     * null, wenn Android die Abfrage ablehnt. Das kommt bei anderen Profilen vor (Arbeitsprofil, vertrauliches Profil)
     * und darf nicht den ganzen Launcher beenden.
     */
    private fun findActivities(packageName: String?, user: UserHandle): List<Pair<String, LauncherActivityInfo>>? = runCatching {
        val serial = userManager.getSerialNumberForUser(user)
        activityList(packageName, user).map { "${it.componentName.flattenToShortString()}#$serial" to it }
    }.onFailure { android.util.Log.w("AppRepository", "Apps von $user nicht lesbar", it) }.getOrNull()

    /** Nur für Tests austauschbar. */
    internal var activityList: (String?, UserHandle) -> List<LauncherActivityInfo> = { p, u -> launcherApps.getActivityList(p, u) }

    // ---------- Angeheftete Verknüpfungen ----------

    private fun shortcutKeys(): List<ShortcutKey> = HomeStore.layout.appKeys().mapNotNull(ShortcutKey::parse).distinct()

    private val pinnedMutex = Mutex()
    /** Stand der gezeichneten Verknüpfungen: nur geänderte neu zeichnen. */
    private var pinnedStamps = emptyMap<String, String>()

    /** Seit dem letzten Laden hat eine App ihre Verknüpfungen geändert. Unsichtbar wird das nur gemerkt. */
    @Volatile private var pinnedStale = false
    private var pinnedJob: Job? = null

    /** Mehrere Meldungen kurz hintereinander (z. B. neue Chatnachrichten) nur einmal auswerten. */
    private fun loadPinnedSoon() {
        if (pinnedJob?.isActive == true) return
        pinnedJob = scope.launch {
            do { delay(300); loadPinned() } while (pinnedStale && homeVisible.value)
        }
    }

    private suspend fun loadPinned() = pinnedMutex.withLock {
        pinnedStale = false
        val keys = shortcutKeys()
        if (keys.isEmpty()) { _pinned.value = emptyList(); return@withLock }
        val old = _pinned.value.associateBy { it.key }
        val stamps = HashMap<String, String>()
        val style = iconStyle()
        val entries = keys.groupBy { it.packageName to it.serial }.flatMap { (owner, wanted) ->
            val user = userManager.getUserForSerialNumber(owner.second)
            val infos = if (user == null) null else runCatching {
                launcherApps.getShortcuts(
                    LauncherApps.ShortcutQuery().setPackage(owner.first).setQueryFlags(LauncherApps.ShortcutQuery.FLAG_MATCH_PINNED), user,
                )
            }.getOrNull()
            wanted.mapNotNull { k ->
                val key = k.toString()
                // Gerade nicht abfragbar (z. B. Profil gesperrt): bisherigen Eintrag behalten
                if (infos == null) return@mapNotNull old[key]?.also { pinnedStamps[key]?.let { s -> stamps[key] = s } }
                val info = infos.firstOrNull { it.id == k.id } ?: return@mapNotNull null
                val stamp = "${info.lastChangedTimestamp}|$style"
                stamps[key] = stamp
                old[key]?.takeIf { pinnedStamps[key] == stamp } ?: runCatching { shortcutEntry(k, info) }.getOrNull()
            }
        }
        pinnedStamps = stamps
        _pinned.value = withLabels(entries)
    }

    private fun shortcutEntry(key: ShortcutKey, info: ShortcutInfo): AppEntry {
        val mono = Prefs.monochromeIcons
        return AppEntry(
            key = key.toString(),
            label = shortcutLabel(info),
            packageName = info.`package`,
            component = info.activity ?: ComponentName(info.`package`, ""),
            user = info.userHandle,
            icon = shortcutIcon(info, mono),
            isWork = info.userHandle != Process.myUserHandle(),
            shortcutId = info.id,
        )
    }

    fun shortcutLabel(info: ShortcutInfo): String = (info.shortLabel ?: info.longLabel ?: info.`package`).toString()

    fun shortcutIcon(info: ShortcutInfo, mono: Boolean = false): ImageBitmap {
        fun icon(badged: Boolean) =
            if (badged) launcherApps.getShortcutBadgedIconDrawable(info, 0) else launcherApps.getShortcutIconDrawable(info, 0)
        val fallback = { context.packageManager.getApplicationIcon(info.`package`) }
        return toGpu(drawIcon(ICON_PX, mono, badged = { icon(true) ?: fallback() }, plain = { icon(false) ?: fallback() }))
    }

    /** Nimmt eine vom Nutzer bestätigte Verknüpfung auf den Homescreen. false: lag schon dort. */
    fun addPinned(info: ShortcutInfo): Boolean {
        val key = ShortcutKey(info.`package`, info.id, userManager.getSerialNumberForUser(info.userHandle)).toString()
        val new = !HomeStore.contains(key)
        if (new) HomeStore.addApp(key)
        scope.launch { loadPinned() }
        return new
    }

    /** Vom Homescreen entfernt: Android sagen, welche Verknüpfungen dieser App noch angeheftet sind. */
    internal fun unpin(gone: List<ShortcutKey>) {
        if (!::launcherApps.isInitialized) return
        val rest = shortcutKeys()
        scope.launch {
            gone.map { it.packageName to it.serial }.distinct().forEach { (pkg, serial) ->
                val user = userManager.getUserForSerialNumber(serial) ?: return@forEach
                runCatching { launcherApps.pinShortcuts(pkg, rest.filter { it.packageName == pkg && it.serial == serial }.map { it.id }, user) }
            }
            loadPinned()
        }
    }

    /** Alles außer der App selbst, wovon das Aussehen der Icons abhängt: Stil, Icon-Form und Android-Version. */
    private fun iconStyle(): String {
        val res = context.resources
        val mask = runCatching {
            @android.annotation.SuppressLint("DiscouragedApi")
            val id = res.getIdentifier("config_icon_mask", "string", "android")
            if (id == 0) "" else res.getString(id)
        }.getOrDefault("")
        return listOf(Prefs.monochromeIcons, mask, android.os.Build.FINGERPRINT, res.displayMetrics.densityDpi, ICON_VERSION).joinToString("|")
    }

    /** Dateinamen der gezeichneten Icons je App-Schlüssel, siehe [IconStore]. */
    private val iconFiles = java.util.concurrent.ConcurrentHashMap<String, String>()

    private fun icon(key: String, info: LauncherActivityInfo, mono: Boolean): ImageBitmap {
        // Der Installationsordner bekommt bei jedem App-Update einen neuen Namen
        val name = iconStore.name(key, info.applicationInfo?.sourceDir, iconCacheStyle)
        iconFiles[key] = name
        return iconStore.read(name, ICON_PX)?.asImageBitmap() ?: renderIcon(info, ICON_PX, mono)
    }

    /** Neu gezeichnete Icons auf den Speicher schreiben. Läuft nach dem Anzeigen, damit nichts darauf wartet. */
    private suspend fun storeIcons() = loadMutex.withLock {
        iconFiles.keys.retainAll(iconCache.keys)
        iconFiles.forEach { (key, name) ->
            currentCoroutineContext().ensureActive()
            iconCache[key]?.let { iconStore.write(name, it.asAndroidBitmap()) }
        }
        // Kommt schon das nächste Laden, räumt das auf
        if (changes.isEmpty()) iconStore.retain(iconFiles.values.toSet())
    }

    private suspend fun load(
        found: List<Pair<String, LauncherActivityInfo>>,
        onHomeReady: (List<AppEntry>) -> Unit,
    ): List<AppEntry> = coroutineScope {
        val mono = Prefs.monochromeIcons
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
                        icon = iconCache.getOrPut(key) { icon(key, info, mono) },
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

    /** [origin]: das angetippte Symbol. Android lässt die App dann von dort aus aufgehen. */
    fun launch(app: AppEntry, origin: LaunchOrigin? = null) {
        if (app.shortcutId != null) {
            runCatching { launcherApps.startShortcut(app.packageName, app.shortcutId, origin?.bounds, origin?.options(), app.user) }
                .onFailure { Toast.makeText(context, tr("„${app.label}“ ist nicht mehr verfügbar", "“${app.label}” is no longer available"), Toast.LENGTH_SHORT).show() }
            return
        }
        runCatching { launcherApps.startMainActivity(app.component, app.user, origin?.bounds, origin?.options()) }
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
        if (app.shortcutId != null) return emptyList()
        if (!launcherApps.hasShortcutHostPermission()) return emptyList()
        val query = LauncherApps.ShortcutQuery()
            .setPackage(app.packageName)
            .setActivity(app.component)
            .setQueryFlags(LauncherApps.ShortcutQuery.FLAG_MATCH_DYNAMIC or LauncherApps.ShortcutQuery.FLAG_MATCH_MANIFEST)
        launcherApps.getShortcuts(query, app.user).orEmpty().sortedBy { it.rank }.take(5)
    }.getOrDefault(emptyList())

    fun startShortcut(shortcut: ShortcutInfo, origin: LaunchOrigin? = null) {
        runCatching { launcherApps.startShortcut(shortcut, origin?.bounds, origin?.options()) }
    }

    private const val ICON_PX = 192
    /** Erhöhen, wenn [drawIcon] anders zeichnet. */
    private const val ICON_VERSION = 1
    private const val RETRY_MS = 5_000L
    private const val MAX_RETRIES = 4

    /** Als HARDWARE-Bild liegt das Icon gleich im Grafikspeicher und muss beim ersten Anzeigen nicht hochgeladen werden. */
    private fun renderIcon(info: LauncherActivityInfo, size: Int, mono: Boolean): ImageBitmap {
        return toGpu(drawIcon(size, mono, badged = { info.getBadgedIcon(0) }, plain = { info.getIcon(0) }))
    }

    private fun toGpu(drawn: Bitmap): ImageBitmap {
        val gpu = runCatching { drawn.copy(Bitmap.Config.HARDWARE, false) }.getOrNull() ?: return drawn.asImageBitmap()
        drawn.recycle()
        return gpu.asImageBitmap()
    }

    private fun drawIcon(size: Int, mono: Boolean, badged: () -> Drawable, plain: () -> Drawable): Bitmap {
        val bmp = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bmp)
        if (!mono) {
            val d = badged().mutate()
            d.setBounds(0, 0, size, size)
            d.draw(canvas)
            return bmp
        }
        // Einfarbige Darstellung: dezenter Kreis + monochrome Ebene des Icons
        val bg = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0x2EFFFFFF }
        canvas.drawCircle(size / 2f, size / 2f, size / 2f, bg)
        val raw = plain()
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
