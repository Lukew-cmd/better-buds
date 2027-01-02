package com.betterbuds.app.ui

import android.appwidget.AppWidgetManager
import android.content.ActivityNotFoundException
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.Settings
import android.widget.Toast
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.betterbuds.app.R
import com.betterbuds.app.core.Buds
import com.betterbuds.app.core.Locator
import com.betterbuds.app.core.Spot
import com.betterbuds.app.system.BudsService
import com.betterbuds.app.system.BudsWidget

/** Things a screen can ask the phone to do. */
class Actions(
    val allow: () -> Unit,
    val connect: () -> Unit,
    val bluetooth: () -> Unit,
    val samsungApp: () -> Unit,
    val addWidget: () -> Unit,
    val allowLocation: () -> Unit,
    val locationSettings: () -> Unit,
    val openMap: (Spot) -> Unit,
)

@Composable
fun TabTitle(text: String) = Text(
    text, style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.Bold,
    modifier = Modifier.padding(horizontal = 4.dp, vertical = 8.dp).semantics { heading() },
)

@Composable
fun AppScreen(onAllow: () -> Unit, startTab: Int = 0, onAllowLocation: () -> Unit = {}) {
    val s by Buds.state.collectAsStateWithLifecycle()
    val history by Buds.history.collectAsStateWithLifecycle()
    val spot by Locator.state.collectAsStateWithLifecycle()
    var tab by rememberSaveable { mutableIntStateOf(startTab) }
    val context = LocalContext.current
    val actions = Actions(
        allow = onAllow,
        connect = { if (Buds.hasPermission(context)) BudsService.start(context) else onAllow() },
        bluetooth = { context.open(Intent(Settings.ACTION_BLUETOOTH_SETTINGS)) },
        samsungApp = { context.open(samsungAppIntent(context)) },
        addWidget = {
            AppWidgetManager.getInstance(context).requestPinAppWidget(ComponentName(context, BudsWidget::class.java), null, null)
        },
        allowLocation = onAllowLocation,
        locationSettings = { context.open(Intent(Settings.ACTION_LOCATION_SOURCE_SETTINGS)) },
        openMap = {
            try {
                context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(it.geoUri)))
            } catch (e: ActivityNotFoundException) {
                Toast.makeText(context, "No maps app is installed", Toast.LENGTH_LONG).show()
            }
        },
    )
    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        bottomBar = {
            NavigationBar(containerColor = MaterialTheme.colorScheme.surfaceContainer) {
                listOf("Buds" to R.drawable.ic_buds, "Sound" to R.drawable.ic_sound, "Controls" to R.drawable.ic_pinch, "More" to R.drawable.ic_more)
                    .forEachIndexed { i, (name, icon) ->
                        NavigationBarItem(tab == i, { tab = i }, { Icon(painterResource(icon), null, Modifier.size(24.dp)) }, label = { Text(name) })
                    }
            }
        },
    ) { pad ->
        key(tab) {
            Column(
                Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(pad).padding(horizontal = 16.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Column(Modifier.widthIn(max = 560.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    when (tab) {
                        0 -> BudsTab(s, history, spot, actions)
                        1 -> SoundTab(s)
                        2 -> ControlsTab(s)
                        else -> MoreTab(s, spot, actions)
                    }
                    Spacer(Modifier.height(12.dp))
                }
            }
        }
    }
}

private fun Context.open(intent: Intent) = try {
    startActivity(intent)
} catch (e: ActivityNotFoundException) {
    startActivity(Intent(Settings.ACTION_SETTINGS))
}

private fun samsungAppIntent(c: Context): Intent {
    val name = listOf("com.samsung.accessory.paranmgr", "com.samsung.accessory.jellymgr").firstOrNull {
        runCatching { c.packageManager.getPackageInfo(it, 0) }.isSuccess
    } ?: return Intent(Settings.ACTION_MANAGE_APPLICATIONS_SETTINGS)
    return Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.fromParts("package", name, null))
}
