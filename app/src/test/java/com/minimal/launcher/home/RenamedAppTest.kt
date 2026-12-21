package com.minimal.launcher.home

import com.minimal.launcher.Prefs
import com.minimal.launcher.apps.AppRepository
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.CoroutineScope
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class RenamedAppTest {
    /** Duolingo wechselt nach einer Lektion das Icon: Platz, eigener Name und Ausblendung ziehen mit und sind gespeichert. */
    @Test
    fun placeNameAndHiddenStateFollowTheNewEntry() {
        val spot = Loc.Page(0, 1, 4)
        HomeStore.replace(HomeLayout(listOf(Placed(AppItem("com.duolingo/.Happy#0"), spot))))
        Prefs.customLabels = mapOf("com.duolingo/.Happy#0" to "Eule")
        Prefs.hiddenApps = listOf("x/.Old#0")

        CoroutineScope(Dispatchers.Main).launch { AppRepository.followRenamed(listOf("com.duolingo/.Sad#0", "x/.New#0")) }
        shadowOf(android.os.Looper.getMainLooper()).idle()

        HomeStore.init() // aus dem Speicher neu laden
        assertEquals(listOf(Placed(AppItem("com.duolingo/.Sad#0"), spot)), HomeStore.layout.items)
        assertEquals(mapOf("com.duolingo/.Sad#0" to "Eule"), Prefs.customLabels)
        assertEquals(listOf("x/.New#0"), Prefs.hiddenApps)
    }
}
