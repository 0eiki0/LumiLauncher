package com.minimal.launcher.apps

import android.content.ComponentName
import android.content.Context
import android.content.Intent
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
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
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
     */
    private val iconCache = java.util.concurrent.ConcurrentHashMap<String, ImageBitmap>()
    @Volatile private var iconCacheMono: Boolean? = null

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
        reload()
    }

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
            iconCache.keys.removeIf { k -> k.substringBefore('/') == packageName && (serial == null || k.endsWith("#$serial")) }
        } else {
            iconCache.clear()
        }
        reload(debounce = true)
    }

    /**
     * Lädt die App-Liste neu. [debounce]: kurz warten, damit z. B. viele App-Updates hintereinander
     * (nachts im Play Store) nur einmal neu laden.
     */
    fun reload(debounce: Boolean = false) {
        loadJob?.cancel()
        loadJob = scope.launch {
            if (debounce) kotlinx.coroutines.delay(800)
            val list = withLabels(load())
            _apps.value = list
            if (!Prefs.homeInitialized && list.isNotEmpty()) {
                withContext(Dispatchers.Main) { HomeStore.applyDefaults(list) }
            }
        }
    }

    private fun load(): List<AppEntry> {
        val mono = Prefs.monochromeIcons
        if (iconCacheMono != mono) { iconCache.clear(); iconCacheMono = mono }
        val me = Process.myUserHandle()
        return launcherApps.profiles.flatMap { user ->
            if (user != me && runCatching { userManager.isQuietModeEnabled(user) }.getOrDefault(false)) {
                return@flatMap emptyList()
            }
            val serial = userManager.getSerialNumberForUser(user)
            launcherApps.getActivityList(null, user).mapNotNull { info ->
                runCatching {
                    val key = "${info.componentName.flattenToShortString()}#$serial"
                    AppEntry(
                        key = key,
                        label = info.label.toString(),
                        packageName = info.componentName.packageName,
                        component = info.componentName,
                        user = user,
                        icon = iconCache.getOrPut(key) { renderIcon(info, ICON_PX, mono) },
                        isWork = user != me,
                    )
                }.getOrNull()
            }
        }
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

    private fun renderIcon(info: LauncherActivityInfo, size: Int, mono: Boolean): ImageBitmap {
        val bmp = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bmp)
        if (!mono) {
            val d = info.getBadgedIcon(0).mutate()
            d.setBounds(0, 0, size, size)
            d.draw(canvas)
            return bmp.asImageBitmap()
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
        return bmp.asImageBitmap()
    }
}
