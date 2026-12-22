package com.minimal.launcher.apps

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
}
