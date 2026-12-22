package com.minimal.launcher.apps

import android.graphics.Bitmap
import android.graphics.Color
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [36])
class IconStoreTest {
    private val dir = File(RuntimeEnvironment.getApplication().cacheDir, "icons-test")
    private val store = IconStore(dir)

    @Test
    fun iconSurvivesARestart() {
        val name = store.name("a/.A#0", "/data/app/1", "stil")
        assertNull(store.read(name, 8))
        store.write(name, Bitmap.createBitmap(8, 8, Bitmap.Config.ARGB_8888).apply { eraseColor(Color.RED) })
        val read = IconStore(dir).read(name, 8)!!.copy(Bitmap.Config.ARGB_8888, false)
        assertEquals(Color.RED, read.getPixel(3, 3))
    }

    @Test
    fun updateOrStyleChangeInvalidates() {
        val names = setOf(
            store.name("a", "/data/app/1", "x"), store.name("a", "/data/app/2", "x"), store.name("a", "/data/app/1", "y"),
        )
        assertEquals(3, names.size)
    }

    @Test
    fun brokenFileIsRedrawnAndOldOnesDisappear() {
        dir.mkdirs()
        File(dir, "kaputt.png").writeText("kein Bild")
        assertNull(store.read("kaputt.png", 8))
        val keep = Bitmap.createBitmap(8, 8, Bitmap.Config.ARGB_8888)
        store.write("a.png", keep); store.write("b.png", keep)
        store.retain(setOf("b.png"))
        assertEquals(listOf("b.png"), dir.list()!!.toList())
    }
}
