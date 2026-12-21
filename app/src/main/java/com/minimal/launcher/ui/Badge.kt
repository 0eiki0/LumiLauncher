package com.minimal.launcher.ui

import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import com.minimal.launcher.notifications.Badges
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.minimal.launcher.Prefs
import com.minimal.launcher.apps.AppEntry

private val BadgeRing = Color(0xFF1B1B1F)

const val BADGE_OFF = 0
const val BADGE_DOT = 1
const val BADGE_COUNT = 2

/** Anzahl für eine App; löst nur dann ein Neuzeichnen aus, wenn sich genau diese Zahl ändert. */
@Composable
fun rememberBadgeCount(app: AppEntry?): Int {
    val count by remember(app) { derivedStateOf { Badges.countFor(app) } }
    return count
}

/** Icon mit Benachrichtigungs-Punkt oder -Zahl oben rechts. */
@Composable
fun BadgedIcon(count: Int, iconSize: Dp, colorFrom: AppEntry? = null, content: @Composable BoxScope.() -> Unit) {
    Box(Modifier.size(iconSize)) {
        content()
        val style = Prefs.badgeStyle
        if (count > 0 && style != BADGE_OFF) {
            val color = badgeColor(colorFrom)
            if (style == BADGE_DOT) {
                val d = iconSize * 0.24f
                Box(
                    Modifier
                        .align(Alignment.TopEnd)
                        .offset(x = d * 0.15f, y = -d * 0.15f)
                        .size(d)
                        .border(1.5.dp, BadgeRing, CircleShape)
                        .padding(1.5.dp)
                        .background(color, CircleShape),
                )
            } else {
                val h = iconSize * 0.36f
                val fontSize = with(LocalDensity.current) { (h * 0.62f).toSp() }
                Box(
                    Modifier
                        .align(Alignment.TopEnd)
                        .offset(x = h * 0.3f, y = -h * 0.3f)
                        .height(h)
                        .widthIn(min = h)
                        .border(1.5.dp, BadgeRing, CircleShape)
                        .padding(1.5.dp)
                        .background(color, CircleShape)
                        .padding(horizontal = h * 0.18f),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        if (count > 99) "99+" else count.toString(),
                        color = badgeTextColor(color),
                        fontSize = fontSize,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        softWrap = false,
                        style = androidx.compose.ui.text.TextStyle(
                            platformStyle = androidx.compose.ui.text.PlatformTextStyle(includeFontPadding = false),
                            lineHeight = fontSize,
                        ),
                    )
                }
            }
        }
    }
}
