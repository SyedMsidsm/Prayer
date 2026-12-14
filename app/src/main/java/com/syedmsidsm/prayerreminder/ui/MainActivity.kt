package com.syedmsidsm.prayerreminder.ui

import android.graphics.Color.TRANSPARENT
import android.Manifest
import android.os.Build
import android.os.Bundle
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.appcompat.app.AppCompatActivity
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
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
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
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
    override fun onCreate(savedInstanceState: Bundle?) {
        installSplashScreen()
        super.onCreate(savedInstanceState)
        val store = (application as SaffApp).store
        // Onboarding (phase 5) will explain this first; without it no reminder can show.
        if (savedInstanceState == null && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            requestPermissions(arrayOf(Manifest.permission.POST_NOTIFICATIONS), 0)
        }
        // Light status icons while the Night opening shows.
        enableEdgeToEdge(statusBarStyle = SystemBarStyle.dark(TRANSPARENT))
        setContent {
            SaffTheme {
                var opened by rememberSaveable { mutableStateOf(false) }
                if (opened) App(store) else Opening(onDone = { opened = true })
            }
        }
    }

    @Composable
    private fun App(store: Store) {
        var tab by rememberSaveable { mutableStateOf(Tab.TODAY) }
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
        val phase = if (tab == Tab.TODAY) home?.phase ?: SkyPhase.NIGHT else SkyPhase.NIGHT

        // The status bar icons follow the sky behind them.
        LaunchedEffect(phase.lightText) {
            enableEdgeToEdge(
                statusBarStyle = if (phase.lightText) SystemBarStyle.dark(TRANSPARENT)
                else SystemBarStyle.light(TRANSPARENT, TRANSPARENT)
            )
        }

        Scaffold(
            modifier = Modifier.background(skyBrush(phase)),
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
                HomeScreen(home, now, onPlace = { tab = Tab.TIMETABLES }, modifier = Modifier.padding(padding))
            } else {
                Box(Modifier.fillMaxSize().padding(padding), contentAlignment = Alignment.Center) {
                    Text(stringResource(R.string.coming_later), color = Color.White)
                }
            }
        }
    }
}
