package com.syedmsidsm.prayerreminder.ui.importing

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.syedmsidsm.prayerreminder.R
import com.syedmsidsm.prayerreminder.core.Day
import com.syedmsidsm.prayerreminder.core.Flag
import com.syedmsidsm.prayerreminder.core.FlagReason
import com.syedmsidsm.prayerreminder.core.Prayer
import com.syedmsidsm.prayerreminder.core.Role
import com.syedmsidsm.prayerreminder.scan.ColumnRole
import com.syedmsidsm.prayerreminder.scan.parseTime
import com.syedmsidsm.prayerreminder.ui.home.prayerName
import com.syedmsidsm.prayerreminder.ui.home.shortTime
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import java.time.ZoneOffset
import java.time.format.DateTimeFormatter

/** The whole way in: reading, which column is which, whose timetable it is, checking, saving. */
@Composable
fun ImportFlow(model: ImportViewModel) {
    var leaving by remember { mutableStateOf(false) }
    // Typed or corrected work is not thrown away by one stray back press.
    BackHandler {
        when (model.step) {
            Step.REVIEW -> leaving = true
            else -> model.close()
        }
    }
    if (leaving) Confirm(R.string.discard_question, R.string.discard, { leaving = false }) {
        leaving = false
        model.close()
    }

    Column(Modifier.fillMaxSize().padding(horizontal = 20.dp).imePadding()) {
        TextButton(onClick = { if (model.step == Step.REVIEW) leaving = true else model.close() }) {
            Text(stringResource(R.string.cancel))
        }
        when (model.step) {
            Step.READING -> Column(Modifier.fillMaxSize(), Arrangement.Center, Alignment.CenterHorizontally) {
                CircularProgressIndicator()
                Spacer(Modifier.height(16.dp))
                Text(stringResource(R.string.reading_pictures))
            }
            Step.UNREADABLE -> {
                Title(R.string.unreadable_title)
                Text(stringResource(R.string.unreadable_body, "${model.unreadable}"))
                Spacer(Modifier.height(20.dp))
                Button(onClick = model::typeIn, Modifier.fillMaxWidth()) { Text(stringResource(R.string.type_it_in)) }
            }
            Step.COLUMNS -> Columns(model)
            Step.DETAILS -> Details(model)
            Step.REVIEW -> Review(model)
            Step.FILE -> Received(model)
            Step.CLOSED -> {}
        }
    }
}

@Composable
private fun RoleChoice(model: ImportViewModel) = Column {
    listOf(Role.MAIN to R.string.role_main, Role.SECOND to R.string.role_second, Role.HIDDEN to R.string.role_hidden)
        .forEach { (role, label) ->
            Row(
                Modifier.fillMaxWidth().clickable { model.role = role }.heightIn(min = 48.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                RadioButton(model.role == role, onClick = null)
                Spacer(Modifier.width(10.dp))
                Text(stringResource(label))
            }
        }
}

/** A file someone sent: say whose and which dates, then ask. */
@Composable
private fun ColumnScope.Received(model: ImportViewModel) {
    val table = model.incoming
    if (table == null) {
        Title(R.string.file_bad_title)
        Text(stringResource(R.string.file_bad_body))
        return
    }
    val locale = LocalConfiguration.current.locales[0]
    val format = DateTimeFormatter.ofPattern("d MMMM yyyy", locale)
    val dates = table.days.map { LocalDate.parse(it.date) }
    Title(R.string.file_title)
    Text(table.placeName, fontSize = 20.sp, fontWeight = FontWeight.Bold)
    Text("${dates.min().format(format)} – ${dates.max().format(format)}")
    Text(table.timeZone, fontSize = 12.sp)
    Spacer(Modifier.height(16.dp))
    if (!model.wouldAdd(table)) {
        Text(stringResource(R.string.file_have_it))
        return
    }
    if (model.placeFor(table) == null) RoleChoice(model)
    Spacer(Modifier.weight(1f))
    Button(onClick = model::saveFile, Modifier.fillMaxWidth().padding(vertical = 10.dp)) {
        Text(stringResource(R.string.save_timetable))
    }
}

@Composable
private fun Title(id: Int) =
    Text(stringResource(id), Modifier.padding(bottom = 10.dp), fontSize = 22.sp, fontWeight = FontWeight.Bold)

@Composable
private fun Confirm(question: Int, action: Int, dismiss: () -> Unit, confirm: () -> Unit) = AlertDialog(
    onDismissRequest = dismiss,
    text = { Text(stringResource(question)) },
    confirmButton = { TextButton(confirm) { Text(stringResource(action)) } },
    dismissButton = { TextButton(dismiss) { Text(stringResource(R.string.cancel)) } }
)

private fun roleName(role: ColumnRole): Int = when (role) {
    ColumnRole.DATE -> R.string.col_date
    ColumnRole.DAY -> R.string.col_day
    ColumnRole.HIJRI -> R.string.col_hijri
    ColumnRole.SEHRI -> R.string.col_sehri
    ColumnRole.IFTAR -> R.string.col_iftar
    ColumnRole.ZAWAL -> R.string.col_zawal
    ColumnRole.ISHRAQ -> R.string.col_ishraq
    ColumnRole.JUMUAH -> R.string.prayer_jumuah
    ColumnRole.IGNORE -> R.string.col_ignore
    else -> R.string.col_ignore
}

@Composable
private fun roleLabel(role: ColumnRole): String {
    role.prayer?.let { return prayerName(it, false) }
    if (role.name.startsWith("JAMAAT_")) {
        return stringResource(R.string.col_jamaat, prayerName(Prayer.valueOf(role.name.removePrefix("JAMAAT_")), false))
    }
    return stringResource(roleName(role))
}

@Composable
private fun ColumnScope.Columns(model: ImportViewModel) {
    val table = model.table ?: return
    Title(R.string.columns_title)
    LazyColumn(Modifier.weight(1f)) {
        itemsIndexed(table.columns) { i, column ->
            var open by remember { mutableStateOf(false) }
            Row(Modifier.fillMaxWidth().padding(vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text(column.header.ifBlank { stringResource(R.string.col_number, "${i + 1}") }, fontWeight = FontWeight.SemiBold)
                    Text(
                        table.rows.take(3).joinToString("  ·  ") { it[i].ifBlank { "—" } },
                        fontSize = 12.sp, maxLines = 1
                    )
                }
                Column {
                    OutlinedButton(onClick = { open = true }) { Text(roleLabel(model.roles[i])) }
                    DropdownMenu(open, onDismissRequest = { open = false }) {
                        ColumnRole.entries.forEach { role ->
                            DropdownMenuItem(
                                text = { Text(roleLabel(role)) },
                                onClick = {
                                    // A role belongs to one column only.
                                    model.roles = model.roles.mapIndexed { c, old ->
                                        if (c == i) role else if (old == role) ColumnRole.IGNORE else old
                                    }
                                    open = false
                                }
                            )
                        }
                    }
                }
            }
            HorizontalDivider()
        }
    }
    val needed = listOf(ColumnRole.FAJR, ColumnRole.DHUHR, ColumnRole.ASR, ColumnRole.MAGHRIB, ColumnRole.ISHA)
    val ready = model.roles.containsAll(needed)
    if (!ready) Text(stringResource(R.string.columns_needed), fontSize = 12.sp, color = MaterialTheme.colorScheme.error)
    Button(onClick = { model.step = Step.DETAILS }, Modifier.fillMaxWidth().padding(vertical = 10.dp), enabled = ready) {
        Text(stringResource(R.string.next))
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ColumnScope.Details(model: ImportViewModel) {
    var pickingZone by rememberSaveable { mutableStateOf(false) }
    var pickingDate by rememberSaveable { mutableStateOf(false) }
    val locale = LocalConfiguration.current.locales[0]

    Column(Modifier.weight(1f).verticalScroll(rememberScrollState()), Arrangement.spacedBy(14.dp)) {
        Title(R.string.details_title)
        OutlinedTextField(
            model.name, { model.name = it }, Modifier.fillMaxWidth(),
            label = { Text(stringResource(R.string.place_name)) }, singleLine = true
        )
        Picker(R.string.time_zone, model.zone) { pickingZone = true }
        Picker(R.string.first_date, model.firstDate.format(DateTimeFormatter.ofPattern("d MMMM yyyy", locale))) {
            pickingDate = true
        }
        if (model.table == null) {
            OutlinedTextField(
                if (model.dayCount == 0) "" else "${model.dayCount}",
                { model.dayCount = it.filter(Char::isDigit).take(2).toIntOrNull()?.coerceAtMost(31) ?: 0 },
                Modifier.fillMaxWidth(), label = { Text(stringResource(R.string.number_of_days)) }, singleLine = true,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number)
            )
        }
        RoleChoice(model)
    }
    Button(
        onClick = model::review, Modifier.fillMaxWidth().padding(vertical = 10.dp),
        enabled = model.name.isNotBlank() && model.dayCount > 0
    ) { Text(stringResource(R.string.next)) }

    if (pickingDate) {
        val state = rememberDatePickerState(model.firstDate.atStartOfDay().toInstant(ZoneOffset.UTC).toEpochMilli())
        DatePickerDialog(
            onDismissRequest = { pickingDate = false },
            confirmButton = {
                TextButton(onClick = {
                    state.selectedDateMillis?.let {
                        model.firstDate = LocalDate.ofInstant(Instant.ofEpochMilli(it), ZoneOffset.UTC)
                    }
                    pickingDate = false
                }) { Text(stringResource(R.string.ok)) }
            }
        ) { DatePicker(state) }
    }
    if (pickingZone) ZonePicker({ pickingZone = false }) {
        model.zone = it
        pickingZone = false
    }
}

@Composable
private fun Picker(label: Int, value: String, onClick: () -> Unit) {
    Column {
        Text(stringResource(label), fontSize = 12.sp)
        OutlinedButton(onClick, Modifier.fillMaxWidth()) { Text(value) }
    }
}

@Composable
private fun ZonePicker(dismiss: () -> Unit, pick: (String) -> Unit) {
    var search by remember { mutableStateOf("") }
    val zones = remember { ZoneId.getAvailableZoneIds().filter { '/' in it }.sorted() }
    AlertDialog(
        onDismissRequest = dismiss,
        confirmButton = { TextButton(dismiss) { Text(stringResource(R.string.cancel)) } },
        text = {
            Column {
                OutlinedTextField(search, { search = it }, Modifier.fillMaxWidth(), singleLine = true,
                    label = { Text(stringResource(R.string.search_zone)) })
                LazyColumn(Modifier.heightIn(max = 320.dp)) {
                    items(zones.filter { it.replace('_', ' ').contains(search.trim(), ignoreCase = true) }) { zone ->
                        Text(zone, Modifier.fillMaxWidth().clickable { pick(zone) }.padding(vertical = 12.dp))
                    }
                }
            }
        }
    )
}

private val SHORT = DateTimeFormatter.ofPattern("d MMM")
private fun printed(time: String?) = time?.let { shortTime(LocalTime.parse(it)) } ?: "—"

private fun reasonText(reason: FlagReason) = when (reason) {
    FlagReason.MISSING -> R.string.flag_missing
    FlagReason.ORDER -> R.string.flag_order
    FlagReason.RANGE -> R.string.flag_range
    FlagReason.JUMP -> R.string.flag_jump
    FlagReason.GAP -> R.string.flag_gap
    FlagReason.SAME_DATE -> R.string.flag_same_date
    FlagReason.LENGTH -> R.string.flag_length
    FlagReason.PICTURES_DISAGREE -> R.string.flag_disagree
    FlagReason.PICTURE_MISMATCH -> R.string.flag_mismatch
}

@Composable
private fun ColumnScope.Review(model: ImportViewModel) {
    var editing by rememberSaveable { mutableStateOf(-1) }
    var confirming by remember { mutableStateOf(false) }
    val days = model.days
    val flags = remember(days) { model.flags() }
    val locale = LocalConfiguration.current.locales[0]
    val date = remember(locale) { SHORT.withLocale(locale) }
    val bad = MaterialTheme.colorScheme.errorContainer

    val typing = model.table == null
    fun untyped(flag: Flag) = typing && days.any { it.date == flag.date && it.times.isEmpty() }
    val shown = flags.filterNot(::untyped)

    Title(R.string.review_title)
    Text(
        when {
            typing && days.any { it.times.isEmpty() } ->
                stringResource(R.string.review_typing, "${days.count { it.times.isNotEmpty() }}", "${days.size}")
            flags.isEmpty() -> stringResource(R.string.review_ok)
            else -> stringResource(R.string.review_flags, "${flags.size}")
        },
        fontSize = 13.sp
    )
    // What is about the sheet as a whole, not one cell.
    shown.filter { it.prayer == null }.take(4).forEach { flag ->
        val where = flag.date.takeIf { it.isNotEmpty() }?.let { "$it: " }.orEmpty()
        Text(where + stringResource(reasonText(flag.reason)), fontSize = 12.sp, color = MaterialTheme.colorScheme.error)
    }
    Row(Modifier.fillMaxWidth().padding(top = 10.dp, bottom = 4.dp)) {
        Spacer(Modifier.weight(1.3f))
        Prayer.entries.forEach {
            Text(prayerName(it, false), Modifier.weight(1f), fontSize = 10.sp, maxLines = 1, textAlign = TextAlign.Center)
        }
    }
    LazyColumn(Modifier.weight(1f)) {
        itemsIndexed(days) { i, day ->
            Row(Modifier.fillMaxWidth().clickable { editing = i }.heightIn(min = 40.dp), verticalAlignment = Alignment.CenterVertically) {
                Text(LocalDate.parse(day.date).format(date), Modifier.weight(1.3f), fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                Prayer.entries.forEach { prayer ->
                    val flagged = shown.any { it.date == day.date && it.prayer == prayer }
                    Text(
                        printed(day.times[prayer]),
                        Modifier.weight(1f).background(if (flagged) bad else MaterialTheme.colorScheme.background).padding(vertical = 4.dp),
                        fontSize = 12.sp, textAlign = TextAlign.Center
                    )
                }
            }
            HorizontalDivider()
        }
    }
    Button(
        onClick = { if (flags.isEmpty()) model.save() else confirming = true },
        Modifier.fillMaxWidth().padding(vertical = 10.dp)
    ) { Text(stringResource(R.string.save_timetable)) }

    if (confirming) Confirm(R.string.save_with_flags, R.string.save_anyway, { confirming = false }) { model.save() }
    if (editing in days.indices) {
        DayEditor(days[editing], shown.filter { it.date == days[editing].date }, last = editing == days.lastIndex,
            dismiss = { editing = -1 },
            save = { day, next ->
                model.change(editing, day)
                editing = if (next) editing + 1 else -1
            })
    }
}

/** One day's six times, as printed on the sheet. The same editor fixes a cell and types a month. */
@Composable
private fun DayEditor(day: Day, flags: List<Flag>, last: Boolean, dismiss: () -> Unit, save: (Day, Boolean) -> Unit) {
    var text by remember(day.date) { mutableStateOf(Prayer.entries.associateWith { p -> day.times[p]?.let { printed(it) }.orEmpty() }) }
    // "530" counts as 5:30: a colon is awkward to reach on a phone.
    fun parsed(p: Prayer) = parseTime(
        text.getValue(p).trim().replace('.', ':').replace(Regex("""^(\d{1,2})(\d\d)$"""), "$1:$2"),
        ColumnRole.valueOf(p.name)
    )
    val valid = Prayer.entries.all { text.getValue(it).isBlank() || parsed(it) != null }
    fun result() = day.copy(times = Prayer.entries.mapNotNull { p -> parsed(p)?.let { p to it.toString() } }.toMap())

    AlertDialog(
        onDismissRequest = dismiss,
        title = { Text(day.date) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState())) {
                Prayer.entries.forEach { prayer ->
                    val flag = flags.firstOrNull { it.prayer == prayer }
                    OutlinedTextField(
                        text.getValue(prayer), { text = text + (prayer to it) }, Modifier.fillMaxWidth(),
                        label = { Text(prayerName(prayer, false)) }, singleLine = true,
                        isError = flag != null || (text.getValue(prayer).isNotBlank() && parsed(prayer) == null),
                        // Show which half of the day the app understood.
                        suffix = { parsed(prayer)?.let { Text(stringResource(if (it.hour < 12) R.string.am else R.string.pm)) } },
                        supportingText = flag?.let { { Text(stringResource(reasonText(it.reason))) } },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal)
                    )
                    flag?.suggestion?.let { suggestion ->
                        TextButton(onClick = { text = text + (prayer to printed(suggestion)) }) {
                            Text(stringResource(R.string.use_value, printed(suggestion)))
                        }
                    }
                }
            }
        },
        confirmButton = {
            Row {
                if (!last) TextButton(onClick = { save(result(), true) }, enabled = valid) {
                    Text(stringResource(R.string.save_next))
                }
                TextButton(onClick = { save(result(), false) }, enabled = valid) { Text(stringResource(R.string.ok)) }
            }
        },
        dismissButton = { TextButton(dismiss) { Text(stringResource(R.string.cancel)) } }
    )
}
