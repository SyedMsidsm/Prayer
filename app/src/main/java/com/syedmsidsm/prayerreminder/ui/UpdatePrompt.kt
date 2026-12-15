package com.syedmsidsm.prayerreminder.ui

import android.content.Intent
import android.net.Uri
import android.widget.Toast
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.syedmsidsm.prayerreminder.R
import com.syedmsidsm.prayerreminder.data.Store
import com.syedmsidsm.prayerreminder.sync.prompt
import com.syedmsidsm.prayerreminder.sync.sync
import com.syedmsidsm.prayerreminder.sync.versionCode
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.time.LocalDate

/**
 * Asks once per app open. An urgent one has no "Later", but its button always closes it,
 * so prayer times are never locked away behind a failed download.
 */
@Composable
fun UpdatePrompt(store: Store) {
    val context = LocalContext.current
    val stored by store.state.collectAsStateWithLifecycle()
    var answered by rememberSaveable { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    val today = LocalDate.now().toString()
    val waiting = prompt(stored, versionCode(context), today)
    if (answered || waiting == null) return

    fun update() {
        if (!waiting.month) {
            answered = true
            runCatching { context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(waiting.app!!.url))) }
                .onFailure { Toast.makeText(context, R.string.update_failed, Toast.LENGTH_LONG).show() }
            return
        }
        // Stays composed until the download ends; dismissing first would cancel it.
        scope.launch {
            val saved = withContext(Dispatchers.IO) { runCatching { sync(store, today, true) }.getOrDefault(0) }
            val done = if (saved > 0) R.string.update_month_ready else R.string.update_failed
            Toast.makeText(context, done, Toast.LENGTH_LONG).show()
            answered = true
        }
    }

    AlertDialog(
        onDismissRequest = { if (!waiting.urgent) answered = true },
        title = { Text(stringResource(R.string.update_title)) },
        text = { Text(stringResource(if (waiting.month) R.string.update_month_waiting else R.string.update_app_waiting)) },
        confirmButton = { TextButton(onClick = ::update) { Text(stringResource(R.string.update_now)) } },
        dismissButton = if (waiting.urgent) null else ({
            TextButton(onClick = { answered = true }) { Text(stringResource(R.string.later)) }
        })
    )
}
