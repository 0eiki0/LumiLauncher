package com.minimal.launcher.home

import com.minimal.launcher.Prefs
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import java.io.File

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class HomeStoreTest {
    private val context get() = RuntimeEnvironment.getApplication()
    private val a = Placed(AppItem("a/.A#0"), Loc.Page(0, 1, 2))
    private val b = Placed(AppItem("b/.B#0"), Loc.Dock(1))

    @Before fun setUp() { clear(); HomeStore.init(context) }
    @After fun clear() {
        File(context.filesDir, "home_layout.json").delete()
        Prefs.store.edit().clear().commit(); Prefs.reloadAll()
        HomeStore.init(context)
    }

    private fun restart(json: String) {
        Prefs.homeLayoutJson = json
        HomeStore.init(context)
    }

    @Test
    fun oneBrokenEntryDoesNotEmptyTheHomescreen() {
        HomeStore.replace(HomeLayout(listOf(a, b)))
        restart(Prefs.homeLayoutJson.replace("\"items\":[", "\"items\":[{\"t\":\"folder\",\"id\":\"f\"},7,"))
        assertEquals(setOf(a, b), HomeStore.layout.items.toSet())
    }

    @Test
    fun unreadableLayoutComesBackFromTheCopy() {
        HomeStore.replace(HomeLayout(listOf(a, b)))
        HomeStore.saveCopy()
        restart("{kaputt")
        assertEquals(setOf(a, b), HomeStore.layout.items.toSet())
        // … und ist wieder richtig gespeichert
        assertEquals(2, HomeLayoutJson.decode(Prefs.homeLayoutJson).items.size)
    }

    @Test
    fun lostSettingsBringBackTheLayout() {
        HomeStore.replace(HomeLayout(listOf(a)))
        HomeStore.saveCopy()
        Prefs.store.edit().clear().commit(); Prefs.reloadAll()
        HomeStore.init(context)
        assertEquals(listOf(a), HomeStore.layout.items)
        assertTrue(Prefs.homeInitialized)
    }

    @Test
    fun damagedLayoutDoesNotReplaceTheGoodCopy() {
        HomeStore.replace(HomeLayout(listOf(a, b)))
        HomeStore.saveCopy()
        restart("""{"pages":1,"items":[{"t":"app"}]}""")
        HomeStore.saveCopy()
        restart("{kaputt")
        assertEquals(2, HomeStore.layout.items.size)
    }
}
