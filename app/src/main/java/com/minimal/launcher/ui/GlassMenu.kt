package com.minimal.launcher.ui

import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.animation.core.animateFloatAsState
import kotlinx.coroutines.flow.drop
import com.minimal.launcher.Prefs
import com.minimal.launcher.apps.LaunchOrigin
import android.graphics.drawable.ColorDrawable
import android.os.Build
import android.view.WindowManager
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.MutableTransitionState
import androidx.compose.animation.core.Transition
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.rememberTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.snapshotFlow
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import android.app.Dialog
import android.content.Context
import android.content.ContextWrapper
import android.view.View
import android.view.ViewGroup
import android.view.Window
import androidx.activity.ComponentActivity
import androidx.compose.runtime.rememberCompositionContext
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.platform.ComposeView
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.lifecycle.setViewTreeLifecycleOwner
import androidx.lifecycle.setViewTreeViewModelStoreOwner
import androidx.savedstate.setViewTreeSavedStateRegistryOwner
import kotlin.math.roundToInt

/** Merkt sich, wo ein Element auf dem Bildschirm liegt, damit das Menü daneben erscheint. */
/**
 * Wo das Element sitzt, zu dem ein Menü gehört. Merkt sich nur die Layout-Koordinaten und rechnet
 * die Position erst aus, wenn das Menü aufgeht – sonst würde beim Wischen jedes Icon in jedem Bild
 * seine Position neu speichern.
 */
class MenuAnchor {
    private var coords: LayoutCoordinates? = null
    fun update(c: LayoutCoordinates) { coords = c }
    val bounds: Rect get() = coords?.takeIf { it.isAttached }?.boundsInWindow() ?: Rect.Zero

    /** Das Symbol selbst: [iconPx] breit, waagerecht mittig, [topPx] unter dem oberen Rand des Elements. */
    fun launchOrigin(view: View, iconPx: Float, topPx: Float): LaunchOrigin? {
        val b = bounds
        if (b.width <= 0f) return null
        val left = b.center.x - iconPx / 2
        val top = b.top + topPx
        return LaunchOrigin(view, android.graphics.Rect(left.toInt(), top.toInt(), (left + iconPx).toInt(), (top + iconPx).toInt()))
    }
}

val GlassShape = RoundedCornerShape(24.dp)

/** Gemeinsamer Hintergrund für Glas-Flächen (Menü, Ordner). */
fun Modifier.glass(shape: androidx.compose.ui.graphics.Shape, blur: Boolean): Modifier = this
    .clip(shape)
    .background(Color(0xFF1E1F24).copy(alpha = if (blur) 0.5f else 0.86f))
    .background(Color.White.copy(alpha = 0.06f))
    .border(1.dp, Color.White.copy(alpha = 0.16f), shape)

private val EnterEasing = CubicBezierEasing(0.2f, 0f, 0f, 1f)
private const val ENTER_MS = 220
private const val EXIT_MS = 160

/**
 * Eigenes Vollbild-Fenster über dem Homescreen, das alles dahinter (auch das Hintergrundbild)
 * weichzeichnet. Ein- und Ausblenden animiert der Launcher selbst: Unschärfe, Abdunklung und Inhalt.
 * Der Inhalt bekommt den Zustand der Animation und die Info, ob Unschärfe verfügbar ist.
 */
@Composable
fun GlassLayer(
    visible: Boolean,
    onDismiss: () -> Unit,
    blurRadius: Int = 40,
    dim: Float = 0.12f,
    /** Blendet die Ebene aus, ohne sie zu schließen: so läuft die Zieh-Geste darin weiter. */
    hidden: () -> Boolean = { false },
    content: @Composable BoxScope.(transition: Transition<Boolean>, blur: Boolean) -> Unit,
) {
    val state = remember { MutableTransitionState(false) }
    state.targetState = visible
    if (!state.currentState && !state.targetState && state.isIdle) return

    val parentView = LocalView.current
    val composition = rememberCompositionContext()
    val currentContent by rememberUpdatedState(content)
    val currentDismiss by rememberUpdatedState(onDismiss)
    LaunchedEffect(Unit) { snapshotFlow { Dialogs.closeMenus }.drop(1).collect { currentDismiss() } }

    DisposableEffect(Unit) {
        val activity = parentView.context.findActivity()
        val dialog = GlassDialog(activity) { currentDismiss() }
        val window = dialog.window!!
        val blur = Build.VERSION.SDK_INT >= Build.VERSION_CODES.S && window.windowManager.isCrossWindowBlurEnabled && Prefs.glassBlur > 0
        val radius = blurRadius * Prefs.glassBlur / 50
        window.setupFullScreenGlass(blur)
        // Compose im Dialog-Fenster an Lebenszyklus und Theme des Launchers hängen
        window.decorView.setViewTreeLifecycleOwner(activity)
        window.decorView.setViewTreeViewModelStoreOwner(activity)
        window.decorView.setViewTreeSavedStateRegistryOwner(activity)
        val composeView = ComposeView(activity).apply {
            setParentCompositionContext(composition)
            setContent {
                val transition = rememberTransition(state, label = "glass")
                val progress by transition.animateFloat(
                    transitionSpec = { tween(if (targetState) ENTER_MS else EXIT_MS, easing = EnterEasing) },
                    label = "progress",
                ) { if (it) 1f else 0f }
                val shown by animateFloatAsState(if (hidden()) 0f else 1f, tween(EXIT_MS), label = "hidden")
                // Unschärfe und Abdunklung mitlaufen lassen, in kleinen Schritten
                LaunchedEffect(Unit) {
                    var last = -1
                    snapshotFlow { (progress * shown * 10).roundToInt() }.collect { step ->
                        if (step == last) return@collect
                        last = step
                        val p = step / 10f
                        window.attributes = window.attributes.apply {
                            dimAmount = (if (blur) dim else dim + 0.2f) * p
                            if (blur) blurBehindRadius = (radius * p).roundToInt()
                        }
                    }
                }
                Box(Modifier.fillMaxSize().graphicsLayer { alpha = shown }.consumeTouches(onTap = { currentDismiss() })) {
                    currentContent(transition, blur)
                }
            }
        }
        dialog.setContentView(
            composeView,
            ViewGroup.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT),
        )
        dialog.show()
        onDispose {
            dialog.dismiss()
            composeView.disposeComposition()
        }
    }
}

/** Vollbild-Dialog ohne "schwebendes" Fenster, damit er auch Status- und Navigationsleiste abdeckt. */
private class GlassDialog(context: Context, private val onBack: () -> Unit) :
    Dialog(context, android.R.style.Theme_Translucent_NoTitleBar) {
    @Deprecated("Wird von Dialog für die Zurück-Geste aufgerufen")
    override fun onBackPressed() = onBack()
}

private fun Window.setupFullScreenGlass(blur: Boolean) {
    setBackgroundDrawable(ColorDrawable(android.graphics.Color.TRANSPARENT))
    setLayout(WindowManager.LayoutParams.MATCH_PARENT, WindowManager.LayoutParams.MATCH_PARENT)
    setWindowAnimations(0)
    setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE)
    WindowCompat.setDecorFitsSystemWindows(this, false)
    addFlags(
        WindowManager.LayoutParams.FLAG_DIM_BEHIND or
            WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN or
            WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS or
            WindowManager.LayoutParams.FLAG_DRAWS_SYSTEM_BAR_BACKGROUNDS,
    )
    if (blur) addFlags(WindowManager.LayoutParams.FLAG_BLUR_BEHIND)
    attributes = attributes.apply {
        fitInsetsTypes = 0
        fitInsetsSides = 0
        layoutInDisplayCutoutMode = WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_ALWAYS
        dimAmount = 0f
        if (blur) blurBehindRadius = 0
    }
    @Suppress("DEPRECATION")
    statusBarColor = android.graphics.Color.TRANSPARENT
    @Suppress("DEPRECATION")
    navigationBarColor = android.graphics.Color.TRANSPARENT
    isNavigationBarContrastEnforced = false
    isStatusBarContrastEnforced = false
    WindowInsetsControllerCompat(this, decorView).apply {
        isAppearanceLightStatusBars = false
        isAppearanceLightNavigationBars = false
    }
}

private fun Context.findActivity(): ComponentActivity {
    var c = this
    while (c is ContextWrapper) {
        if (c is ComponentActivity) return c
        c = c.baseContext
    }
    error("Keine Activity gefunden")
}

/**
 * Kontextmenü im Glas-Look: abgerundet, halb durchsichtig, und der Homescreen dahinter
 * wird weichgezeichnet (ab Android 12, wenn das System Unschärfe erlaubt).
 */
@Composable
fun GlassMenu(
    expanded: Boolean,
    anchor: MenuAnchor,
    onDismiss: () -> Unit,
    content: @Composable ColumnScope.() -> Unit,
) {
    val density = LocalDensity.current
    val margin = with(density) { 12.dp.roundToPx() }
    val gap = with(density) { 8.dp.roundToPx() }
    var openBelow by remember { mutableStateOf(true) }

    GlassLayer(visible = expanded, onDismiss = onDismiss, blurRadius = 32) { transition, blur ->
        Layout(
            content = {
                transition.AnimatedVisibility(
                    visible = { it },
                    enter = fadeIn(tween(ENTER_MS, easing = EnterEasing)) + scaleIn(
                        tween(ENTER_MS, easing = EnterEasing),
                        initialScale = 0.9f,
                        transformOrigin = TransformOrigin(0.5f, if (openBelow) 0f else 1f),
                    ),
                    exit = fadeOut(tween(EXIT_MS)) + scaleOut(
                        tween(EXIT_MS),
                        targetScale = 0.94f,
                        transformOrigin = TransformOrigin(0.5f, if (openBelow) 0f else 1f),
                    ),
                ) {
                    CompositionLocalProvider(LocalContentColor provides Color.White) {
                        Column(
                            Modifier
                                .width(IntrinsicSize.Max)
                                .widthIn(min = 210.dp, max = 290.dp)
                                .glass(GlassShape, blur)
                                .consumeTouches()
                                .padding(vertical = 6.dp),
                            content = content,
                        )
                    }
                }
            },
        ) { measurables, constraints ->
            val p = measurables.firstOrNull()?.measure(Constraints(maxWidth = constraints.maxWidth, maxHeight = constraints.maxHeight))
            layout(constraints.maxWidth, constraints.maxHeight) {
                if (p == null) return@layout
                val a = anchor.bounds
                val x = (a.center.x - p.width / 2f).roundToInt()
                    .coerceIn(margin, (constraints.maxWidth - p.width - margin).coerceAtLeast(margin))
                val below = a.bottom.roundToInt() + gap
                val above = a.top.roundToInt() - gap - p.height
                openBelow = below + p.height <= constraints.maxHeight - margin * 4 || above < margin * 4
                val y = (if (openBelow) below else above)
                    .coerceIn(margin, (constraints.maxHeight - p.height - margin).coerceAtLeast(margin))
                p.place(x, y)
            }
        }
    }
}

/** Ein Eintrag im Glas-Menü. */
@Composable
fun GlassItem(text: String, onClick: () -> Unit) {
    Text(
        text,
        fontSize = 15.sp,
        color = Color.White,
        maxLines = 2,
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(horizontal = 20.dp, vertical = 13.dp),
    )
}

/** Feine Trennlinie im Glas-Menü. */
@Composable
fun GlassDivider() {
    Box(
        Modifier
            .fillMaxWidth()
            .padding(vertical = 4.dp)
            .height(1.dp)
            .background(Color.White.copy(alpha = 0.12f)),
    )
}

/** Kleiner Hinweistext am Ende des Menüs. */
@Composable
fun GlassHint(text: String) {
    Text(
        text,
        fontSize = 12.sp,
        color = Color.White.copy(alpha = 0.6f),
        modifier = Modifier.padding(horizontal = 20.dp, vertical = 8.dp),
    )
}
