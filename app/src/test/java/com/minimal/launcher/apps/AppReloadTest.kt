package com.minimal.launcher.apps

import android.content.Intent
import android.content.pm.PackageInstaller
import android.content.pm.PackageManager
import com.minimal.launcher.home.HomeLayout
import com.minimal.launcher.home.HomeStore
import android.content.ComponentName
import android.content.Context
import android.content.pm.ActivityInfo
import android.content.pm.ApplicationInfo
import android.content.pm.LauncherActivityInfo
import android.content.pm.LauncherApps
import android.os.Looper
import android.os.Process
import android.os.UserHandle
import com.minimal.launcher.Prefs
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotSame
import org.junit.Assert.assertSame
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** Nach der Änderung einer App wird nur diese neu eingelesen, alle anderen bleiben unverändert. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [36])
class AppReloadTest {
    private val context: Context get() = RuntimeEnvironment.getApplication()
    private val launcherApps = shadowOf(context.getSystemService(LauncherApps::class.java))

    @Test
    fun onlyTheChangedAppIsReadAgain() {
        Prefs.homeInitialized = true
        add("de.eins", "Main")
        add("de.zwei", "Main")
        AppRepository.setHomeVisible(true)
        AppRepository.init(context)
        await { AppRepository.apps.value.size == 2 }
        val before = AppRepository.apps.value.associateBy { it.packageName }

        add("de.zwei", "Zweite")
        add("de.drei", "Main") // ohne Meldung: darf jetzt noch nicht auftauchen
        launcherApps.notifyPackageAdded("de.zwei")
        await { AppRepository.apps.value.size == 3 }
        val after = AppRepository.apps.value
        assertEquals(listOf("de.eins", "de.zwei", "de.zwei"), after.map { it.packageName }.sorted())
        assertSame(before.getValue("de.eins").icon, after.first { it.packageName == "de.eins" }.icon)
        assertNotSame(before.getValue("de.zwei").icon, after.first { it.key == before.getValue("de.zwei").key }.icon)

        AppRepository.reload()
        await { AppRepository.apps.value.size == 4 }
    }

    private fun await(condition: () -> Boolean) {
        val end = System.currentTimeMillis() + 10_000
        while (!condition()) {
            check(System.currentTimeMillis() < end) { AppRepository.apps.value.map { it.key } }
            shadowOf(Looper.getMainLooper()).idle()
            Thread.sleep(20)
        }
    }

    private fun add(pkg: String, cls: String) {
        val info = ActivityInfo().apply {
            packageName = pkg; name = "$pkg.$cls"; nonLocalizedLabel = "$pkg $cls"
            applicationInfo = ApplicationInfo().apply { packageName = pkg; sourceDir = "/data/app/$pkg" }
        }
        val user = Process.myUserHandle()
        val internal = Class.forName("android.content.pm.LauncherActivityInfoInternal").constructors
            .first { it.parameterCount == 4 }.newInstance(info, incremental(), user, false)
        val app = LauncherActivityInfo::class.java.declaredConstructors
            .first { it.parameterTypes.contentEquals(arrayOf(Context::class.java, internal.javaClass)) }
            .apply { isAccessible = true }.newInstance(context, internal) as LauncherActivityInfo
        assertEquals(ComponentName(pkg, "$pkg.$cls"), app.componentName)
        launcherApps.addActivity(user, app)
    }

    private fun incremental(): Any = Class.forName("android.content.pm.IncrementalStatesInfo").constructors
        .first { it.parameterCount == 3 }.newInstance(false, 1f, 0L)

    /** Android lehnt die Abfrage ab (bei Arbeits- und vertraulichen Profilen bekannt): Liste behalten, nicht abstürzen. */
    @Test
    fun unreadableProfileKeepsItsApps() {
        Prefs.homeInitialized = true
        add("de.eins", "Main")
        AppRepository.setHomeVisible(true)
        AppRepository.init(context)
        await { AppRepository.apps.value.any { it.packageName == "de.eins" } }
        val real = AppRepository.activityList
        try {
            var asked = 0
            AppRepository.activityList = { _, _ -> asked++; throw SecurityException("abgelehnt") }
            AppRepository.reload()
            await { asked >= 1 }
            Thread.sleep(300)
            assertEquals(1, AppRepository.apps.value.count { it.packageName == "de.eins" })
        } finally { AppRepository.activityList = real }
        add("de.zwei", "Main")
        AppRepository.reload()
        await { AppRepository.apps.value.any { it.packageName == "de.zwei" } }
    }

    /** Unsichtbar wird nichts eingelesen, auch nicht nach langer Zeit. Beim Zurückkommen dann schon. */
    @Test
    fun hiddenHomeWaitsWithReading() {
        Prefs.homeInitialized = true
        AppRepository.setHomeVisible(true)
        AppRepository.init(context)
        add("de.eins", "Main")
        AppRepository.reload()
        await { AppRepository.apps.value.any { it.packageName == "de.eins" } }
        AppRepository.setHomeVisible(false)
        Thread.sleep(200)
        add("de.spaet", "Main")
        launcherApps.notifyPackageAdded("de.spaet")
        Thread.sleep(1_500)
        assertEquals(0, AppRepository.apps.value.count { it.packageName == "de.spaet" })
        AppRepository.setHomeVisible(true)
        await { AppRepository.apps.value.any { it.packageName == "de.spaet" } }
    }

    private fun install(pkg: String, reason: Int = PackageManager.INSTALL_REASON_USER) {
        val session = PackageInstaller.SessionInfo::class.java.getDeclaredConstructor().apply { isAccessible = true }.newInstance()
        PackageInstaller.SessionInfo::class.java.getField("appPackageName").set(session, pkg)
        PackageInstaller.SessionInfo::class.java.getField("installReason").setInt(session, reason)
        NewAppReceiver().onReceive(context, Intent(PackageInstaller.ACTION_SESSION_COMMITTED)
            .putExtra(PackageInstaller.EXTRA_SESSION, session).putExtra(Intent.EXTRA_USER, Process.myUserHandle()))
    }

    @Test
    fun newAppsGoToTheHomeScreenIfWanted() {
        fun onHome(pkg: String) = HomeStore.layout.appKeys().count { it.startsWith("$pkg/") }
        Prefs.homeInitialized = true
        add("de.alt", "Main")
        AppRepository.setHomeVisible(true)
        AppRepository.init(context)
        await { AppRepository.apps.value.size == 1 }
        try {
            // Aus: nur in der App-Übersicht
            Prefs.addNewApps = false
            add("de.aus", "Main"); launcherApps.notifyPackageAdded("de.aus"); install("de.aus")
            await { AppRepository.apps.value.size == 2 }
            // Ein: genau einmal, auch bei mehreren Starteinträgen und doppelter Meldung
            Prefs.addNewApps = true
            add("de.neu", "Main"); add("de.neu", "Zweite")
            launcherApps.notifyPackageAdded("de.neu"); install("de.neu"); install("de.neu")
            await { onHome("de.neu") > 0 }
            // Wiederherstellung, App ohne Icon und bloßes Update: nichts
            add("de.restore", "Main"); launcherApps.notifyPackageAdded("de.restore"); install("de.restore", PackageManager.INSTALL_REASON_DEVICE_RESTORE)
            install("de.tastatur"); launcherApps.notifyPackageAdded("de.alt")
            await { AppRepository.apps.value.any { it.packageName == "de.restore" } && Prefs.newApps.isEmpty() }
            assertEquals(listOf(0, 0, 1, 0), listOf("de.alt", "de.aus", "de.neu", "de.restore").map(::onHome))
            // Unsichtbar installiert: vorgemerkt, beim Zurückkommen abgelegt
            AppRepository.setHomeVisible(false)
            add("de.spaeter", "Main"); install("de.spaeter")
            Thread.sleep(1_200)
            assertEquals(listOf("de.spaeter#0"), Prefs.newApps)
            AppRepository.setHomeVisible(true)
            await { onHome("de.spaeter") == 1 && Prefs.newApps.isEmpty() }
        } finally { Prefs.addNewApps = false; Prefs.newApps = emptyList(); HomeStore.replace(HomeLayout()) }
    }
}
