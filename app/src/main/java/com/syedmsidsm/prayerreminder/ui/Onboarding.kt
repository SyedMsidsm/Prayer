package com.syedmsidsm.prayerreminder.ui

import android.Manifest
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.syedmsidsm.prayerreminder.R
import com.syedmsidsm.prayerreminder.core.OFFICIAL_ID
import com.syedmsidsm.prayerreminder.data.Store
import com.syedmsidsm.prayerreminder.ui.settings.LANGUAGES
import com.syedmsidsm.prayerreminder.ui.settings.ReliabilityList
import com.syedmsidsm.prayerreminder.ui.settings.setLanguage

/** First run: language, which timetable, then what the phone needs to ring on time. */
@Composable
fun Onboarding(store: Store, done: (ownTimetable: Boolean) -> Unit) {
    var step by rememberSaveable { mutableIntStateOf(0) }
    var own by rememberSaveable { mutableStateOf(false) }
    val notifications = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) {}

    Surface(Modifier.fillMaxSize()) {
        Column(
            Modifier.safeDrawingPadding().verticalScroll(rememberScrollState()).padding(24.dp),
            Arrangement.spacedBy(12.dp)
        ) {
            @Composable
            fun Title(id: Int) = Text(stringResource(id), fontSize = 24.sp, fontWeight = FontWeight.Bold)
            when (step) {
                0 -> {
                    Text("Language · اللغة · زبان", fontSize = 22.sp, fontWeight = FontWeight.Bold)
                    LANGUAGES.forEach { (code, name) ->
                        OutlinedButton(onClick = { step = 1; setLanguage(store, code) }, Modifier.fillMaxWidth()) {
                            Text(name, fontSize = 18.sp)
                        }
                    }
                }
                1 -> {
                    Title(R.string.choose_title)
                    Text(stringResource(R.string.choose_body), color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Button(onClick = { own = false; step = 2 }, Modifier.fillMaxWidth()) {
                        Text(stringResource(R.string.add_official))
                    }
                    OutlinedButton(onClick = { own = true; step = 3 }, Modifier.fillMaxWidth()) {
                        Text(stringResource(R.string.choose_own))
                    }
                }
                2 -> {
                    fun answer(on: Boolean) {
                        store.places().firstOrNull { it.id == OFFICIAL_ID }?.let { store.savePlace(it.copy(autoUpdate = on)) }
                        step = 3
                    }
                    Title(R.string.auto_title)
                    Text(stringResource(R.string.auto_body))
                    Button(onClick = { answer(true) }, Modifier.fillMaxWidth()) { Text(stringResource(R.string.auto_yes)) }
                    OutlinedButton(onClick = { answer(false) }, Modifier.fillMaxWidth()) { Text(stringResource(R.string.auto_no)) }
                }
                else -> {
                    Title(R.string.ring_title)
                    Text(stringResource(R.string.ring_body))
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                        OutlinedButton(
                            onClick = { notifications.launch(Manifest.permission.POST_NOTIFICATIONS) },
                            Modifier.fillMaxWidth()
                        ) { Text(stringResource(R.string.allow_notifications)) }
                    }
                    ReliabilityList(store)
                    Button(onClick = {
                        store.saveSettings { it.copy(onboarded = true) }
                        done(own)
                    }, Modifier.fillMaxWidth()) { Text(stringResource(R.string.finish)) }
                }
            }
        }
    }
}
