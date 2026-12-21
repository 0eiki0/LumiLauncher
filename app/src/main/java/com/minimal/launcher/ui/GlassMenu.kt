package com.minimal.launcher.ui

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
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.compose.ui.window.DialogWindowProvider
import kotlin.math.roundToInt

/** Merkt sich, wo ein Element auf dem Bildschirm liegt, damit das Menü daneben erscheint. */
class MenuAnchor {
    var bounds by mutableStateOf(Rect.Zero)
    fun update(coords: LayoutCoordinates) { bounds = coords.boundsInWindow() }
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
    content: @Composable BoxScope.(transition: Transition<Boolean>, blur: Boolean) -> Unit,
) {
    val state = remember { MutableTransitionState(false) }
    state.targetState = visible
    if (!state.currentState && !state.targetState && state.isIdle) return

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false),
    ) {
        val view = LocalView.current
        val window = (view.parent as? DialogWindowProvider)?.window
        val blur = remember(window) {
            Build.VERSION.SDK_INT >= Build.VERSION_CODES.S &&
                (window?.windowManager?.isCrossWindowBlurEnabled == true)
        }
        DisposableEffect(window) {
            window?.apply {
                // Ganzer Bildschirm, auch unter Status- und Navigationsleiste
                setLayout(WindowManager.LayoutParams.MATCH_PARENT, WindowManager.LayoutParams.MATCH_PARENT)
                setBackgroundDrawable(ColorDrawable(android.graphics.Color.TRANSPARENT))
                setWindowAnimations(0)
                setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE)
                addFlags(WindowManager.LayoutParams.FLAG_DIM_BEHIND or WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS)
                if (blur) addFlags(WindowManager.LayoutParams.FLAG_BLUR_BEHIND)
                attributes = attributes.apply {
                    fitInsetsTypes = 0
                    fitInsetsSides = 0
                    layoutInDisplayCutoutMode = WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_ALWAYS
                    dimAmount = 0f
                    if (blur) blurBehindRadius = 0
                }
                statusBarColor = android.graphics.Color.TRANSPARENT
                navigationBarColor = android.graphics.Color.TRANSPARENT
            }
            onDispose { }
        }

        val transition = rememberTransition(state, label = "glass")
        val progress by transition.animateFloat(
            transitionSpec = { tween(if (targetState) ENTER_MS else EXIT_MS, easing = EnterEasing) },
            label = "progress",
        ) { if (it) 1f else 0f }

        // Unschärfe und Abdunklung mitlaufen lassen, in kleinen Schritten, damit das Fenster nicht bei jedem Frame neu aufgebaut wird.
        LaunchedEffect(window) {
            val w = window ?: return@LaunchedEffect
            var last = -1
            snapshotFlow { (progress * 10).roundToInt() }.collect { step ->
                if (step == last) return@collect
                last = step
                val p = step / 10f
                w.attributes = w.attributes.apply {
                    dimAmount = (if (blur) dim else dim + 0.2f) * p
                    if (blur) blurBehindRadius = (blurRadius * p).roundToInt()
                }
            }
        }

        Box(Modifier.fillMaxSize().consumeTouches(onTap = onDismiss)) {
            content(transition, blur)
        }
    }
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
