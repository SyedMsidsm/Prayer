package com.syedmsidsm.prayerreminder.ui.importing

import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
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
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.FileProvider
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.syedmsidsm.prayerreminder.R
import com.syedmsidsm.prayerreminder.core.OFFICIAL_ID
import com.syedmsidsm.prayerreminder.core.Place
import com.syedmsidsm.prayerreminder.core.Role
import com.syedmsidsm.prayerreminder.core.Source
import com.syedmsidsm.prayerreminder.core.Timetable
import com.syedmsidsm.prayerreminder.core.encode
import com.syedmsidsm.prayerreminder.data.Store
import java.io.File
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter

private fun roleLabel(role: Role) = when (role) {
    Role.MAIN -> R.string.label_main
    Role.SECOND -> R.string.label_second
    Role.HIDDEN -> R.string.label_hidden
}

/** Hands the month to WhatsApp or any other app as a `.prtt` file. */
private fun send(context: Context, table: Timetable) {
    val folder = File(context.cacheDir, "shared").apply { mkdirs() }
    val place = table.placeName.filter { it.isLetterOrDigit() }.ifEmpty { "timetable" }
    val file = File(folder, "Saff-$place-${table.days.minOf { it.date }}.prtt")
    file.writeText(encode(table))
    val uri = FileProvider.getUriForFile(context, "${context.packageName}.files", file)
    val share = Intent(Intent.ACTION_SEND).setType("application/json")
        .putExtra(Intent.EXTRA_STREAM, uri).addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
    context.startActivity(Intent.createChooser(share, context.getString(R.string.send)))
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TimetablesScreen(store: Store, model: ImportViewModel) {
    val stored by store.state.collectAsStateWithLifecycle()
    var adding by remember { mutableStateOf(false) }
    var deleting by remember { mutableStateOf<Place?>(null) }
    val pickPictures = rememberLauncherForActivityResult(ActivityResultContracts.PickMultipleVisualMedia(8)) { uris: List<Uri> ->
        model.read(uris)
    }
    val pickFile = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri: Uri? ->
        uri?.let(model::openFile)
    }

    deleting?.let { place ->
        AlertDialog(
            onDismissRequest = { deleting = null },
            text = { Text(stringResource(R.string.delete_question, place.name)) },
            confirmButton = {
                TextButton(onClick = {
                    store.deletePlace(place.id)
                    deleting = null
                }) { Text(stringResource(R.string.delete)) }
            },
            dismissButton = { TextButton(onClick = { deleting = null }) { Text(stringResource(R.string.cancel)) } }
        )
    }

    if (adding) ModalBottomSheet(onDismissRequest = { adding = false }) {
        @Composable
        fun Option(label: Int, act: () -> Unit) = Text(
            stringResource(label),
            Modifier.fillMaxWidth().clickable { adding = false; act() }.padding(horizontal = 24.dp, vertical = 16.dp)
        )
        Option(R.string.add_photo) {
            pickPictures.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
        }
        // Any type: WhatsApp and file apps label .prtt differently. The content is checked.
        Option(R.string.add_file) { pickFile.launch(arrayOf("*/*")) }
        Option(R.string.type_it_in, model::typeIn)
        Option(R.string.add_official) {
            stored.places.firstOrNull { it.id == OFFICIAL_ID }?.let { store.savePlace(it.copy(role = Role.MAIN)) }
        }
    }

    val shown = stored.places.sortedWith(compareBy<Place> { it.role }.thenBy { it.name })
    LazyColumn(Modifier.fillMaxSize().padding(horizontal = 20.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        item {
            Button(onClick = { adding = true }, Modifier.fillMaxWidth().padding(top = 20.dp)) {
                Text(stringResource(R.string.add_timetable))
            }
        }
        items(shown.filter { it.role != Role.HIDDEN }, key = { it.id }) { PlaceCard(store, it, stored.tables(it.id)) { deleting = it } }
        val others = shown.filter { it.role == Role.HIDDEN }
        if (others.isNotEmpty()) {
            item { Text(stringResource(R.string.other_timetables), Modifier.padding(top = 8.dp), fontWeight = FontWeight.Bold) }
            items(others, key = { it.id }) { PlaceCard(store, it, stored.tables(it.id)) { deleting = it } }
        }
    }
}

@Composable
private fun PlaceCard(store: Store, place: Place, tables: List<Timetable>, delete: () -> Unit) {
    val context = LocalContext.current
    val locale = LocalConfiguration.current.locales[0]
    var menu by remember { mutableStateOf(false) }
    // The month that reaches furthest is the one to send and the date to show.
    val latest = tables.maxByOrNull { table -> table.days.maxOf { it.date } }
    val last = latest?.days?.maxOf { it.date }?.let(LocalDate::parse)

    Card(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(14.dp)) {
            Row(Modifier.fillMaxWidth(), Arrangement.SpaceBetween, Alignment.CenterVertically) {
                Text(
                    if (place.source == Source.OFFICIAL) stringResource(R.string.pill_official, place.name) else place.name,
                    Modifier.weight(1f), fontSize = 17.sp, fontWeight = FontWeight.Bold
                )
                Box {
                    AssistChip(onClick = { menu = true }, label = { Text(stringResource(roleLabel(place.role))) })
                    DropdownMenu(menu, onDismissRequest = { menu = false }) {
                        // There is always one main: it changes by choosing another.
                        val choices = if (place.role == Role.MAIN) listOf(Role.MAIN) else Role.entries
                        choices.forEach { role ->
                            DropdownMenuItem(text = { Text(stringResource(roleLabel(role))) }, onClick = {
                                menu = false
                                store.savePlace(place.copy(role = role))
                            })
                        }
                    }
                }
            }
            if (last != null) {
                val ended = last < LocalDate.now(ZoneId.of(place.zone))
                Text(
                    stringResource(
                        if (ended) R.string.ended_on else R.string.valid_until,
                        last.format(DateTimeFormatter.ofPattern("d MMMM yyyy", locale))
                    ),
                    fontSize = 12.sp,
                    color = if (ended) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            if (place.role == Role.SECOND) {
                Row(Modifier.fillMaxWidth(), Arrangement.SpaceBetween, Alignment.CenterVertically) {
                    Text(stringResource(R.string.second_azan, place.name), Modifier.weight(1f), fontSize = 13.sp)
                    Switch(place.secondAzan, onCheckedChange = { store.savePlace(place.copy(secondAzan = it)) })
                }
            }
            if (place.id == OFFICIAL_ID) {
                Row(Modifier.fillMaxWidth(), Arrangement.SpaceBetween, Alignment.CenterVertically) {
                    Text(stringResource(R.string.auto_switch), Modifier.weight(1f), fontSize = 13.sp)
                    Switch(place.autoUpdate, onCheckedChange = { store.savePlace(place.copy(autoUpdate = it)) })
                }
            }
            Row {
                if (latest != null) TextButton(onClick = { send(context, latest) }) { Text(stringResource(R.string.send)) }
                if (place.source != Source.OFFICIAL) TextButton(onClick = delete) { Text(stringResource(R.string.delete)) }
            }
        }
    }
}
