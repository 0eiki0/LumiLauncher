package com.minimal.launcher.ui

import android.graphics.drawable.ColorDrawable
import android.os.Build
import android.view.WindowManager
import androidx.compose.animation.core.MutableTransitionState
import androidx.compose.animation.core.tween
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.scaleIn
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

private val GlassShape = RoundedCornerShape(24.dp)

/**
 * Kontextmenü im Glas-Look: abgerundet, halb durchsichtig, und der Homescreen dahinter
 * wird leicht weichgezeichnet (ab Android 12, wenn das System Unschärfe erlaubt).
 */
@Composable
fun GlassMenu(
    expanded: Boolean,
    anchor: MenuAnchor,
    onDismiss: () -> Unit,
    content: @Composable ColumnScope.() -> Unit,
) {
    if (!expanded) return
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
                setLayout(WindowManager.LayoutParams.MATCH_PARENT, WindowManager.LayoutParams.MATCH_PARENT)
                setBackgroundDrawable(ColorDrawable(android.graphics.Color.TRANSPARENT))
                addFlags(WindowManager.LayoutParams.FLAG_DIM_BEHIND)
                setDimAmount(if (blur) 0.08f else 0.25f)
                if (blur) {
                    addFlags(WindowManager.LayoutParams.FLAG_BLUR_BEHIND)
                    attributes = attributes.apply { blurBehindRadius = 28 }
                }
                setWindowAnimations(android.R.style.Animation_Toast)
            }
            onDispose { }
        }

        val visible = remember { MutableTransitionState(false).apply { targetState = true } }
        val density = LocalDensity.current
        val margin = with(density) { 12.dp.roundToPx() }
        val gap = with(density) { 8.dp.roundToPx() }
        var openBelow by remember { mutableStateOf(true) }

        Box(Modifier.fillMaxSize().consumeTouches(onTap = onDismiss)) {
            Layout(
                content = {
                    AnimatedVisibility(
                        visibleState = visible,
                        enter = fadeIn(tween(140)) + scaleIn(
                            tween(160),
                            initialScale = 0.92f,
                            transformOrigin = TransformOrigin(0.5f, if (openBelow) 0f else 1f),
                        ),
                    ) {
                        CompositionLocalProvider(LocalContentColor provides Color.White) {
                            Column(
                                Modifier
                                    .width(IntrinsicSize.Max)
                                    .widthIn(min = 210.dp, max = 290.dp)
                                    .clip(GlassShape)
                                    .background(Color(0xFF1E1F24).copy(alpha = if (blur) 0.55f else 0.86f))
                                    .background(Color.White.copy(alpha = 0.06f))
                                    .border(1.dp, Color.White.copy(alpha = 0.16f), GlassShape)
                                    .consumeTouches()
                                    .padding(vertical = 6.dp),
                                content = content,
                            )
                        }
                    }
                },
            ) { measurables, constraints ->
                val p = measurables.first().measure(Constraints(maxWidth = constraints.maxWidth, maxHeight = constraints.maxHeight))
                val a = anchor.bounds
                val x = (a.center.x - p.width / 2f).roundToInt()
                    .coerceIn(margin, (constraints.maxWidth - p.width - margin).coerceAtLeast(margin))
                val below = a.bottom.roundToInt() + gap
                val above = a.top.roundToInt() - gap - p.height
                openBelow = below + p.height <= constraints.maxHeight - margin * 4 || above < margin * 4
                val y = (if (openBelow) below else above)
                    .coerceIn(margin, (constraints.maxHeight - p.height - margin).coerceAtLeast(margin))
                layout(constraints.maxWidth, constraints.maxHeight) { p.place(x, y) }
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
