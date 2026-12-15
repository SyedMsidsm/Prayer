package com.syedmsidsm.prayerreminder.ui

import android.graphics.Color.TRANSPARENT
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.core.content.IntentCompat
import com.syedmsidsm.prayerreminder.ui.importing.ImportFlow
import com.syedmsidsm.prayerreminder.ui.importing.ImportViewModel
import com.syedmsidsm.prayerreminder.ui.importing.Step
import com.syedmsidsm.prayerreminder.ui.importing.TimetablesScreen
import androidx.appcompat.app.AppCompatActivity
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.CalendarMonth
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.outlined.WbSunny
import androidx.compose.material3.Icon
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.core.content.ContextCompat
import com.syedmsidsm.prayerreminder.remind.Notifications
import com.syedmsidsm.prayerreminder.remind.Scheduler
import com.syedmsidsm.prayerreminder.ui.settings.SettingsPage
import com.syedmsidsm.prayerreminder.ui.settings.SettingsScreen
import com.syedmsidsm.prayerreminder.widget.updateWidgets
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.core.splashscreen.SplashScreen.Companion.installSplashScreen
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.repeatOnLifecycle
import com.syedmsidsm.prayerreminder.R
import com.syedmsidsm.prayerreminder.SaffApp
import com.syedmsidsm.prayerreminder.core.SkyPhase
import com.syedmsidsm.prayerreminder.data.Store
import com.syedmsidsm.prayerreminder.ui.home.HomeScreen
import com.syedmsidsm.prayerreminder.ui.home.homeState
import com.syedmsidsm.prayerreminder.ui.home.skyBrush
import com.syedmsidsm.prayerreminder.ui.theme.SaffTheme
import kotlinx.coroutines.delay
import java.time.Instant
import java.time.ZoneId

private enum class Tab { TODAY, TIMETABLES, SETTINGS }

class MainActivity : AppCompatActivity() {
    private val importing: ImportViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        installSplashScreen()
        super.onCreate(savedInstanceState)
        val store = (application as SaffApp).store
        if (savedInstanceState == null) takeShared(intent)
        // Light status icons while the Night opening shows.
        enableEdgeToEdge(statusBarStyle = SystemBarStyle.dark(TRANSPARENT))
        setContent {
            SaffTheme {
                var opened by rememberSaveable { mutableStateOf(false) }
                var ownTimetable by rememberSaveable { mutableStateOf(false) }
                val stored by store.state.collectAsStateWithLifecycle()
                when {
                    !opened -> Opening(onDone = { opened = true })
                    !stored.settings.onboarded -> {
                        LaunchedEffect(Unit) { enableEdgeToEdge() }
                        Onboarding(store) { ownTimetable = it }
                    }
                    else -> {
                        App(store, ownTimetable)
                        UpdatePrompt(store)
                    }
                }
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        takeShared(intent)
    }

    /** Pictures shared to Saff, or a timetable file opened with it. */
    private fun takeShared(intent: Intent) {
        val uris = when (intent.action) {
            Intent.ACTION_SEND -> listOfNotNull(IntentCompat.getParcelableExtra(intent, Intent.EXTRA_STREAM, Uri::class.java))
            Intent.ACTION_SEND_MULTIPLE ->
                IntentCompat.getParcelableArrayListExtra(intent, Intent.EXTRA_STREAM, Uri::class.java).orEmpty()
            Intent.ACTION_VIEW -> listOfNotNull(intent.data)
            else -> emptyList()
        }
        if (uris.isEmpty()) return
        if (intent.type?.startsWith("image/") == true) importing.read(uris) else importing.openFile(uris.first())
    }

    @Composable
    private fun App(store: Store, ownTimetable: Boolean) {
        var tab by rememberSaveable { mutableStateOf(if (ownTimetable) Tab.TIMETABLES else Tab.TODAY) }
        var page by rememberSaveable { mutableStateOf(SettingsPage.MENU) }
        var missed by remember { mutableStateOf(false) }
        LifecycleResumeEffect(Unit) {
            missed = Scheduler.missedRecently(this@MainActivity)
            // Picks up a language change, which recreates this screen.
            updateWidgets(this@MainActivity)
            Notifications.createChannels(ContextCompat.getContextForLanguage(this@MainActivity))
            onPauseOrDispose {}
        }
        val stored by store.state.collectAsStateWithLifecycle()
        val lifecycle = LocalLifecycleOwner.current.lifecycle
        // Ticks only while the screen is visible.
        val now by produceState(Instant.now(), lifecycle) {
            lifecycle.repeatOnLifecycle(Lifecycle.State.STARTED) {
                while (true) {
                    value = Instant.now()
                    delay(1000)
                }
            }
        }
        val home = homeState(now, stored, ZoneId.systemDefault())
        val adding = importing.step != Step.CLOSED
        // Tables and forms read best on the plain background; the sky is Home's.
        val plain = adding || tab != Tab.TODAY
        val dark = isSystemInDarkTheme()
        val phase = if (tab == Tab.TODAY) home?.phase ?: SkyPhase.NIGHT else SkyPhase.NIGHT

        // The status bar icons follow the sky behind them.
        val lightIcons = if (plain) dark else phase.lightText
        LaunchedEffect(lightIcons) {
            enableEdgeToEdge(
                statusBarStyle = if (lightIcons) SystemBarStyle.dark(TRANSPARENT)
                else SystemBarStyle.light(TRANSPARENT, TRANSPARENT)
            )
        }

        if (adding) {
            Scaffold { padding -> Box(Modifier.padding(padding)) { ImportFlow(importing) } }
            return
        }

        Scaffold(
            modifier = if (plain) Modifier.background(MaterialTheme.colorScheme.background) else Modifier.background(skyBrush(phase)),
            containerColor = Color.Transparent,
            bottomBar = {
                NavigationBar {
                    for ((item, label, icon) in listOf(
                        Triple(Tab.TODAY, R.string.nav_today, Icons.Outlined.WbSunny),
                        Triple(Tab.TIMETABLES, R.string.nav_timetables, Icons.Outlined.CalendarMonth),
                        Triple(Tab.SETTINGS, R.string.nav_settings, Icons.Outlined.Settings)
                    )) {
                        NavigationBarItem(
                            selected = tab == item,
                            onClick = { tab = item },
                            icon = { Icon(icon, contentDescription = null) },
                            label = { Text(stringResource(label)) }
                        )
                    }
                }
            }
        ) { padding ->
            if (tab == Tab.TODAY && home != null) {
                HomeScreen(
                    home, now, onPlace = { tab = Tab.TIMETABLES }, modifier = Modifier.padding(padding),
                    onMissed = if (!missed) null else ({
                        Scheduler.clearMissed(this@MainActivity)
                        missed = false
                        page = SettingsPage.RELIABILITY
                        tab = Tab.SETTINGS
                    })
                )
            } else if (tab == Tab.TIMETABLES) {
                Box(Modifier.padding(padding)) { TimetablesScreen(store, importing) }
            } else {
                Box(Modifier.padding(padding)) { SettingsScreen(store, page) { page = it } }
            }
        }
    }
}
