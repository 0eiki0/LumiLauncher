package com.minimal.launcher.ui

import android.content.Intent
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.minimal.launcher.Prefs
import com.minimal.launcher.settings.SettingsActivity
import com.minimal.launcher.update.UpdateState
import com.minimal.launcher.update.Updater

/** Kleiner Hinweis oben auf dem Homescreen, wenn ein Update deine Mithilfe braucht. */
@Composable
fun UpdateChip() {
    val context = LocalContext.current
    val state = Updater.state
    val text = when {
        state is UpdateState.NeedsConfirmation -> "Update auf ${state.release.version} – tippen zum Bestätigen"
        state is UpdateState.Available && !Prefs.autoUpdate -> "LumiLauncher ${state.release.version} ist verfügbar"
        else -> return
    }
    Box(Modifier.fillMaxWidth().windowInsetsPadding(WindowInsets.statusBars).padding(top = 4.dp), contentAlignment = Alignment.TopCenter) {
        Text(
            text,
            color = Color.White,
            fontSize = 13.sp,
            modifier = Modifier
                .clip(RoundedCornerShape(50))
                .background(Color(0xCC202124))
                .clickable {
                    if (state is UpdateState.NeedsConfirmation) {
                        runCatching { context.startActivity(state.intent) }
                    } else {
                        context.startActivity(
                            Intent(context, SettingsActivity::class.java).putExtra(SettingsActivity.EXTRA_SECTION, "update"),
                        )
                    }
                }
                .padding(horizontal = 14.dp, vertical = 8.dp),
        )
    }
}
