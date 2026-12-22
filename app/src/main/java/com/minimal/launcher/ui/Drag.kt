package com.minimal.launcher.ui

import com.minimal.launcher.home.AppItem
import com.minimal.launcher.apps.AppRepository
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.boundsInRoot
import com.minimal.launcher.home.HomeItem
import com.minimal.launcher.home.HomeStore
import com.minimal.launcher.home.Loc
import com.minimal.launcher.home.Placed

/** Was gerade gezogen wird und wohin. */
class DragState {
    var item by mutableStateOf<HomeItem?>(null)
    var from by mutableStateOf<Loc?>(null)
    var position by mutableStateOf(Offset.Zero)
    var target by mutableStateOf<Loc?>(null)
    var overRemove by mutableStateOf(false)
    var iconPx by mutableFloatStateOf(0f)
    /** true, wenn das Element von außen kommt (App-Drawer) und noch nicht auf dem Homescreen liegt. */
    var external by mutableStateOf(false)
    /** Ordner, aus dem die App gerade herausgezogen wird. */
    var fromFolder by mutableStateOf<String?>(null)
    val active: Boolean get() = item != null
}

/**
 * Wo Raster, Dock und Entfernen-Zone liegen. Gemerkt werden nur die Layout-Koordinaten; gerechnet wird
 * erst beim Ziehen. So kostet das Wischen zwischen den Seiten nichts (vorher: neue Position in jedem Bild).
 */
class HomeGeometry {
    val pageGrids = HashMap<Int, LayoutCoordinates>()
    var dock: LayoutCoordinates? = null
    var removeZone: LayoutCoordinates? = null
}

private fun LayoutCoordinates?.rect(): Rect? = this?.takeIf { it.isAttached }?.boundsInRoot()

class DragController(
    val state: DragState,
    private val geometry: HomeGeometry,
    private val currentHomePage: () -> Int,
) {
    /** Wird aufgerufen, wenn das Ziehen aus dem App-Drawer oder einem Ordner endet (beide schließen). */
    var onOverlayDragFinished: () -> Unit = {}

    fun startNew(item: HomeItem, position: Offset, iconPx: Float) {
        state.item = item
        state.from = null
        state.external = true
        state.iconPx = iconPx
        move(position)
    }

    fun startFromFolder(folderId: String, item: AppItem, position: Offset, iconPx: Float) {
        state.item = item
        state.from = null
        state.fromFolder = folderId
        state.iconPx = iconPx
        move(position)
    }

    fun start(placed: Placed, position: Offset, iconPx: Float) {
        state.item = placed.item
        state.from = placed.loc
        state.iconPx = iconPx
        move(position)
    }

    fun move(position: Offset) {
        if (!state.active) return
        state.position = position
        state.overRemove = geometry.removeZone.rect()?.contains(position) == true
        state.target = if (state.overRemove) null else hitTest(position)
    }

    fun drop() {
        val item = state.item
        val from = state.from
        val target = state.target
        val remove = state.overRemove
        val external = state.external
        val folder = state.fromFolder
        clear()
        if (folder != null) {
            val key = (item as? AppItem)?.key
            HomeStore.update {
                when {
                    key == null -> it
                    remove -> it.updateFolder(folder) { f -> f.copy(apps = f.apps - key) }
                    target != null -> it.dragOutOfFolder(folder, key, target, HomeStore.grid, ::isVisible, HomeStore::newFolderId)
                    else -> it
                }
            }
            onOverlayDragFinished()
            return
        }
        if (external) {
            if (item != null && target != null && !remove) HomeStore.update {
                it.clearInvisible(target, null, HomeStore.grid, ::isVisible).dropNew(item, target, HomeStore::newFolderId)
            } else HomeStore.update { it } // nur leere Seiten aufräumen
            onOverlayDragFinished()
            return
        }
        if (from == null) return
        when {
            remove -> HomeStore.update { it.removeAt(from) }
            target != null -> HomeStore.update {
                val cleared = it.clearInvisible(target, from, HomeStore.grid, ::isVisible)
                if (cleared !== it) cleared else it.move(from, target, HomeStore::newFolderId)
            }
            else -> HomeStore.update { it } // nur leere Seiten aufräumen
        }
    }

    fun cancel() {
        if (!state.active) return
        val overlay = state.external || state.fromFolder != null
        clear()
        HomeStore.update { it }
        if (overlay) onOverlayDragFinished()
    }

    private fun isVisible(key: String) = AppRepository.apps.value.any { it.key == key } || AppRepository.pinned.value.any { it.key == key }

    private fun clear() {
        state.item = null
        state.from = null
        state.target = null
        state.overRemove = false
        state.external = false
        state.fromFolder = null
    }

    private fun hitTest(pos: Offset): Loc? {
        val g = HomeStore.grid
        geometry.dock.rect()?.let { r ->
            if (g.dockSize > 0 && r.contains(pos)) {
                return Loc.Dock(((pos.x - r.left) / (r.width / g.dockSize)).toInt().coerceIn(0, g.dockSize - 1))
            }
        }
        val page = currentHomePage()
        val r = geometry.pageGrids[page].rect() ?: return null
        if (page < 0 || !r.contains(pos)) return null
        val x = ((pos.x - r.left) / (r.width / g.columns)).toInt().coerceIn(0, g.columns - 1)
        val y = ((pos.y - r.top) / (r.height / g.rows)).toInt().coerceIn(0, g.rows - 1)
        val loc = Loc.Page(page, x, y)
        return if (g.isBlocked(loc)) null else loc
    }
}
