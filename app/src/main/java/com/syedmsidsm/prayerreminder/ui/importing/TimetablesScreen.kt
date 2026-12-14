package com.syedmsidsm.prayerreminder.ui.importing

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.syedmsidsm.prayerreminder.R
import com.syedmsidsm.prayerreminder.core.Place
import com.syedmsidsm.prayerreminder.core.Role
import com.syedmsidsm.prayerreminder.core.Source
import com.syedmsidsm.prayerreminder.data.Store

/** shortcut: a plain list with add, use and nothing else; phase 4 brings the designed screen. */
@Composable
fun TimetablesScreen(store: Store, model: ImportViewModel) {
    val stored by store.state.collectAsStateWithLifecycle()
    val pick = rememberLauncherForActivityResult(ActivityResultContracts.PickMultipleVisualMedia(8)) { uris: List<Uri> ->
        model.read(uris)
    }

    var deleting by remember { mutableStateOf<Place?>(null) }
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

    Column(Modifier.fillMaxSize().padding(20.dp)) {
        Button(
            onClick = { pick.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) },
            Modifier.fillMaxWidth()
        ) { Text(stringResource(R.string.add_photo)) }
        OutlinedButton(onClick = model::typeIn, Modifier.fillMaxWidth()) { Text(stringResource(R.string.type_it_in)) }

        LazyColumn(Modifier.padding(top = 12.dp)) {
            items(stored.places.sortedBy { it.role }, key = { it.id }) { place ->
                val dates = stored.tables(place.id).flatMap { it.days }.map { it.date }
                Card(Modifier.fillMaxWidth().padding(vertical = 4.dp)) {
                    Column(Modifier.padding(14.dp)) {
                        Text(
                            if (place.source == Source.OFFICIAL) stringResource(R.string.pill_official, place.name) else place.name,
                            fontSize = 17.sp, fontWeight = FontWeight.Bold
                        )
                        if (dates.isNotEmpty()) Text("${dates.min()} – ${dates.max()}", fontSize = 12.sp)
                        if (place.role == Role.MAIN) {
                            Text(stringResource(R.string.in_use), color = MaterialTheme.colorScheme.primary, fontSize = 13.sp)
                        } else {
                            TextButton(onClick = { store.savePlace(place.copy(role = Role.MAIN)) }) {
                                Text(stringResource(R.string.role_main))
                            }
                        }
                        if (place.source != Source.OFFICIAL) {
                            TextButton(onClick = { deleting = place }) { Text(stringResource(R.string.delete)) }
                        }
                    }
                }
            }
        }
    }
}
