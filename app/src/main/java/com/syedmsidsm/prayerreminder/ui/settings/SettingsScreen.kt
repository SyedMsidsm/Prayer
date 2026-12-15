package com.syedmsidsm.prayerreminder.ui.settings

import android.media.MediaPlayer
import androidx.activity.compose.BackHandler
import androidx.appcompat.app.AppCompatDelegate
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Card
import androidx.compose.material3.Checkbox
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.os.LocaleListCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.syedmsidsm.prayerreminder.R
import com.syedmsidsm.prayerreminder.core.JamaatRule
import com.syedmsidsm.prayerreminder.core.Kind
import com.syedmsidsm.prayerreminder.core.Place
import com.syedmsidsm.prayerreminder.core.defaultRule
import com.syedmsidsm.prayerreminder.core.Prayer
import com.syedmsidsm.prayerreminder.core.ReminderSettings
import com.syedmsidsm.prayerreminder.core.Role
import com.syedmsidsm.prayerreminder.data.Store
import com.syedmsidsm.prayerreminder.remind.VoiceSettings
import com.syedmsidsm.prayerreminder.scan.ColumnRole
import com.syedmsidsm.prayerreminder.scan.parseTime
import com.syedmsidsm.prayerreminder.ui.home.prayerName
import com.syedmsidsm.prayerreminder.ui.home.prayerNameRes

enum class SettingsPage { MENU, REMINDERS, VOICE, JAMAAT, RELIABILITY }

/** Each language is written in itself, so it can be found from any other. */
val LANGUAGES = listOf("en" to "English", "ar" to "العربية", "ur" to "اردو")

private val JAMAAT_KEYS = listOf("FAJR", "DHUHR", "ASR", "MAGHRIB", "ISHA", "JUMUAH")

fun setLanguage(store: Store, code: String) {
    store.saveSettings { it.copy(voice = it.voice.copy(language = code)) }
    AppCompatDelegate.setApplicationLocales(LocaleListCompat.forLanguageTags(code))
}

@Composable
fun SettingsScreen(store: Store, page: SettingsPage, go: (SettingsPage) -> Unit) {
    val stored by store.state.collectAsStateWithLifecycle()
    BackHandler(page != SettingsPage.MENU) { go(SettingsPage.MENU) }

    Column(
        Modifier.fillMaxSize().imePadding().verticalScroll(rememberScrollState()).padding(20.dp),
        Arrangement.spacedBy(14.dp)
    ) {
        if (page != SettingsPage.MENU) TextButton(onClick = { go(SettingsPage.MENU) }) { Text(stringResource(R.string.back)) }
        when (page) {
            SettingsPage.MENU -> {
                Group {
                    Heading(R.string.language)
                    Chips {
                        val current = LocalConfiguration.current.locales[0].language
                        LANGUAGES.forEach { (code, name) ->
                            FilterChip(current == code, onClick = { setLanguage(store, code) }, label = { Text(name, fontSize = 16.sp) })
                        }
                    }
                }
                Entry(R.string.settings_reminders) { go(SettingsPage.REMINDERS) }
                Entry(R.string.settings_voice) { go(SettingsPage.VOICE) }
                Entry(R.string.settings_jamaat) { go(SettingsPage.JAMAAT) }
                Entry(R.string.settings_reliability) { go(SettingsPage.RELIABILITY) }
            }
            SettingsPage.REMINDERS -> Reminders(stored.settings.reminders) { change ->
                store.saveSettings { it.copy(reminders = change(it.reminders)) }
            }
            SettingsPage.VOICE -> Voice(stored.settings.voice) { change ->
                store.saveSettings { it.copy(voice = change(it.voice)) }
            }
            SettingsPage.JAMAAT -> Jamaat(store, stored.places)
            SettingsPage.RELIABILITY -> {
                Text(stringResource(R.string.settings_reliability), fontSize = 22.sp, fontWeight = FontWeight.Bold)
                ReliabilityList(store)
            }
        }
    }
}

@Composable
private fun Heading(id: Int) = Text(stringResource(id), fontSize = 18.sp, fontWeight = FontWeight.Bold)

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun Chips(content: @Composable () -> Unit) = FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) { content() }

@Composable
private fun Entry(label: Int, open: () -> Unit) = Card(Modifier.fillMaxWidth().clickable(onClick = open)) {
    Text(stringResource(label), Modifier.padding(horizontal = 20.dp, vertical = 22.dp), fontSize = 18.sp, fontWeight = FontWeight.Medium)
}

/** One topic in one white card, so each page reads as a few clear blocks. */
@Composable
private fun Group(content: @Composable ColumnScope.() -> Unit) =
    Card(Modifier.fillMaxWidth()) { Column(Modifier.padding(16.dp), Arrangement.spacedBy(10.dp), content = content) }

@Composable
private fun Toggle(label: Int, on: Boolean, change: (Boolean) -> Unit) = Row(verticalAlignment = Alignment.CenterVertically) {
    Text(stringResource(label), Modifier.weight(1f), fontSize = 16.sp)
    Switch(on, change)
}

@Composable
private fun Minutes(label: Int, choices: List<Int>, chosen: Set<Int>, change: (Set<Int>) -> Unit) {
    Group {
        Heading(label)
        Chips {
            choices.forEach { m ->
                FilterChip(
                    m in chosen, onClick = { change(if (m in chosen) chosen - m else chosen + m) },
                    label = { Text(stringResource(R.string.minutes, "$m"), fontSize = 16.sp) }
                )
            }
        }
    }
}

@Composable
private fun Reminders(now: ReminderSettings, change: ((ReminderSettings) -> ReminderSettings) -> Unit) {
    Group {
        Toggle(R.string.remind_at_azan, now.atAzan) { on -> change { it.copy(atAzan = on) } }
        Toggle(R.string.remind_sunrise, now.sunriseAt) { on -> change { it.copy(sunriseAt = on) } }
    }
    Minutes(R.string.remind_before_azan, listOf(5, 10, 15, 20, 30), now.beforeAzan) { set ->
        change { it.copy(beforeAzan = set) }
    }
    Minutes(R.string.remind_before_jumuah, listOf(15, 20, 30), now.jumuahBeforeAzan) { set ->
        change { it.copy(jumuahBeforeAzan = set) }
    }
    Minutes(R.string.remind_before_jamaat, listOf(2, 5, 10, 15), now.beforeJamaat) { set ->
        change { it.copy(beforeJamaat = set) }
    }

    Group {
        Heading(R.string.remind_each)
        val kinds = listOf(
            Kind.BEFORE_AZAN to R.string.col_before_azan, Kind.AT_AZAN to R.string.col_azan,
            Kind.BEFORE_JAMAAT to R.string.col_before_jamaat
        )
        Row {
            Spacer(Modifier.weight(1.2f))
            kinds.forEach { Text(stringResource(it.second), Modifier.weight(1f), fontSize = 13.sp, textAlign = TextAlign.Center) }
        }
        JAMAAT_KEYS.forEach { key ->
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    if (key == "JUMUAH") stringResource(R.string.prayer_jumuah) else prayerName(Prayer.valueOf(key), false),
                    Modifier.weight(1.2f), fontSize = 16.sp
                )
                kinds.forEach { (kind, _) ->
                    val id = "$key|${kind.name}"
                    Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
                        Checkbox(id !in now.off, onCheckedChange = { on -> change { it.copy(off = if (on) it.off - id else it.off + id) } })
                    }
                }
            }
        }
    }
}

@Composable
private fun Voice(now: VoiceSettings, change: ((VoiceSettings) -> VoiceSettings) -> Unit) {
    val context = LocalContext.current
    val player = remember { MediaPlayer() }
    DisposableEffect(Unit) { onDispose { player.release() } }
    fun play(path: String) {
        runCatching {
            player.reset()
            context.assets.openFd(path).use { player.setDataSource(it.fileDescriptor, it.startOffset, it.length) }
            player.prepare()
            player.start()
        }
    }

    Group { Toggle(R.string.voice_on, now.enabled) { on -> change { it.copy(enabled = on) } } }
    if (!now.enabled) return

    Group {
        Heading(R.string.voice_language)
        Chips {
            LANGUAGES.forEach { (code, name) ->
                FilterChip(now.language == code, onClick = { change { it.copy(language = code) } }, label = { Text(name, fontSize = 16.sp) })
            }
        }
        TextButton(onClick = {
            val word = mapOf("en" to "english", "ar" to "arabic", "ur" to "urdu")[now.language]
            play("audio/samples/how-it-sounds-$word-asr.mp3")
        }) { Text(stringResource(R.string.hear_it), fontSize = 16.sp) }
    }

    Group {
        Heading(R.string.voice_at_azan)
        Chips {
            listOf("speech_only" to R.string.azan_speech, "azan_only" to R.string.azan_only, "both" to R.string.azan_both)
                .forEach { (value, label) ->
                    FilterChip(
                        now.atAzan == value, onClick = { change { it.copy(atAzan = value) } },
                        label = { Text(stringResource(label), fontSize = 16.sp) }
                    )
                }
        }
    }
    if (now.atAzan != "speech_only") Group {
        Heading(R.string.voice_reciter)
        // Proper names; tapping one plays a few seconds of it.
        Chips {
            listOf("ali_mala" to "Ali Mala", "najee_qazaz" to "Najee Qazaz", "nurdin_hamza" to "Nurdin Hamza")
                .forEach { (id, name) ->
                    FilterChip(now.reciter == id, onClick = {
                        change { it.copy(reciter = id) }
                        play("audio/azan/${id}_sample.mp3")
                    }, label = { Text(name, fontSize = 16.sp) })
                }
        }
        Toggle(R.string.voice_short_azan, now.shortAzan) { on -> change { it.copy(shortAzan = on) } }
    }
    Group {
        Toggle(R.string.voice_dua, now.dua) { on -> change { it.copy(dua = on) } }
        Toggle(R.string.voice_chime, now.chime) { on -> change { it.copy(chime = on) } }
        Toggle(R.string.voice_on_silent, now.onSilent) { on -> change { it.copy(onSilent = on) } }
    }
}

/** Each masjid has its own congregation times. Printed times on a sheet still win. */
@Composable
private fun Jamaat(store: Store, places: List<Place>) {
    var chosen by remember { mutableStateOf<String?>(null) }
    val place = places.firstOrNull { it.id == chosen } ?: places.firstOrNull { it.role == Role.MAIN } ?: return
    if (places.size > 1) Chips {
        places.forEach { FilterChip(it.id == place.id, onClick = { chosen = it.id }, label = { Text(it.name) }) }
    }
    Text(stringResource(R.string.jamaat_note), fontSize = 14.sp)
    JAMAAT_KEYS.forEach { key ->
        val rule = place.jamaatRules[key] ?: defaultRule(key)
        fun save(new: JamaatRule) = store.savePlace(place.copy(jamaatRules = place.jamaatRules + (key to new)))
        val fixed = rule is JamaatRule.Fixed
        var text by remember(place.id, key, fixed) {
            mutableStateOf(if (rule is JamaatRule.Fixed) rule.time else "${(rule as JamaatRule.AfterAzan).minutes}")
        }
        val role = ColumnRole.valueOf(if (key == "JUMUAH") "DHUHR" else key)
        // "130" counts as 1:30, read as the prayer's usual half of the day.
        fun time(t: String) =
            parseTime(t.trim().replace('.', ':').replace(Regex("""^(\d{1,2})(\d\d)$"""), "$1:$2"), role)

        Group {
            Heading(if (key == "JUMUAH") R.string.prayer_jumuah else prayerNameRes(Prayer.valueOf(key), false))
            Chips {
                FilterChip(!fixed, onClick = { save(defaultRule(key)) }, label = { Text(stringResource(R.string.after_azan), fontSize = 16.sp) })
                FilterChip(
                    fixed, onClick = { if (!fixed) save(JamaatRule.Fixed(if (key == "FAJR") "05:45" else "13:30")) },
                    label = { Text(stringResource(R.string.fixed_time), fontSize = 16.sp) }
                )
            }
            OutlinedTextField(
                text,
                { typed ->
                    text = typed
                    if (fixed) time(typed)?.takeIf { typed.trim().length >= 3 }?.let { save(JamaatRule.Fixed(it.toString())) }
                    else typed.toIntOrNull()?.takeIf { it in 1..60 }?.let { save(JamaatRule.AfterAzan(it)) }
                },
                Modifier.fillMaxWidth(), singleLine = true,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                suffix = { Text(if (fixed) time(text)?.toString().orEmpty() else stringResource(R.string.minutes_unit)) }
            )
        }
    }
}
