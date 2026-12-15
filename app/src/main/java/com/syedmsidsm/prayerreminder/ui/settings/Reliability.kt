package com.syedmsidsm.prayerreminder.ui.settings

import android.app.AlarmManager
import android.app.NotificationManager
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.PowerManager
import android.provider.Settings
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.Checkbox
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableStateOf
import kotlinx.coroutines.delay
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.app.NotificationManagerCompat
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.syedmsidsm.prayerreminder.R
import com.syedmsidsm.prayerreminder.data.Store
import com.syedmsidsm.prayerreminder.remind.Scheduler

/** The phone makers that stop background apps, each with its own switch. */
enum class Maker(val steps: Int, private val names: List<String>, private val screens: List<Pair<String, String>>) {
    XIAOMI(R.string.oem_xiaomi, listOf("xiaomi", "redmi", "poco"), listOf(
        "com.miui.securitycenter" to "com.miui.permcenter.autostart.AutoStartManagementActivity")),
    SAMSUNG(R.string.oem_samsung, listOf("samsung"), listOf(
        "com.samsung.android.lool" to "com.samsung.android.sm.battery.ui.BatteryActivity")),
    OPPO(R.string.oem_oppo, listOf("oppo", "realme", "oneplus"), listOf(
        "com.coloros.safecenter" to "com.coloros.safecenter.permission.startup.StartupAppListActivity",
        "com.oplus.battery" to "com.oplus.powermanager.fuelgaue.PowerUsageModelActivity")),
    VIVO(R.string.oem_vivo, listOf("vivo", "iqoo"), listOf(
        "com.vivo.permissionmanager" to "com.vivo.permissionmanager.activity.BgStartUpManagerActivity",
        "com.iqoo.secure" to "com.iqoo.secure.ui.phoneoptimize.BgStartUpManager")),
    HUAWEI(R.string.oem_huawei, listOf("huawei", "honor"), listOf(
        "com.huawei.systemmanager" to "com.huawei.systemmanager.startupmgr.ui.StartupNavigateActivity")),
    OTHER(R.string.oem_other, emptyList(), emptyList());

    fun open(context: Context) {
        val intents = screens.map { Intent().setComponent(ComponentName(it.first, it.second)) } + appDetails(context)
        // Makers rename these screens; take the first that opens.
        intents.firstOrNull { runCatching { context.startActivity(it) }.isSuccess }
    }

    companion object {
        fun of(manufacturer: String) =
            entries.firstOrNull { maker -> maker.names.any { manufacturer.lowercase().contains(it) } } ?: OTHER
    }
}

private fun appDetails(context: Context) =
    Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:${context.packageName}"))

private fun notificationsAllowed(context: Context): Boolean {
    if (!NotificationManagerCompat.from(context).areNotificationsEnabled()) return false
    val manager = context.getSystemService(NotificationManager::class.java)
    return manager.notificationChannels.none {
        it.id.startsWith("reminders") && it.importance == NotificationManager.IMPORTANCE_NONE
    }
}

private fun exactAlarms(context: Context) = Build.VERSION.SDK_INT < Build.VERSION_CODES.S ||
    context.getSystemService(AlarmManager::class.java).canScheduleExactAlarms()

private fun batteryFree(context: Context) =
    context.getSystemService(PowerManager::class.java).isIgnoringBatteryOptimizations(context.packageName)

/** What stops reminders on this phone, each with the screen that fixes it, and a test at the end. */
@Composable
fun ReliabilityList(store: Store) {
    val context = LocalContext.current
    val stored by store.state.collectAsStateWithLifecycle()
    // Re-read the phone's answers each time we come back from its settings.
    var seen by remember { mutableIntStateOf(0) }
    var sent by remember { mutableIntStateOf(0) }
    LifecycleResumeEffect(Unit) {
        seen++
        onPauseOrDispose {}
    }
    fun go(intent: Intent) {
        if (runCatching { context.startActivity(intent) }.isFailure) context.startActivity(appDetails(context))
    }
    val maker = Maker.of(Build.MANUFACTURER)

    @Composable
    fun Check(title: Int, ok: Boolean, fix: () -> Unit) = Card(Modifier.fillMaxWidth()) {
        Row(Modifier.padding(14.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(
                if (ok) "✓" else "✗", fontSize = 20.sp, fontWeight = FontWeight.Bold,
                color = if (ok) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.error
            )
            Text(stringResource(title), Modifier.weight(1f).padding(horizontal = 12.dp))
            if (!ok) TextButton(onClick = fix) { Text(stringResource(R.string.fix)) }
        }
    }

    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        val answers = remember(seen) { Triple(notificationsAllowed(context), exactAlarms(context), batteryFree(context)) }
        Check(R.string.check_notifications, answers.first) {
            go(Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName))
        }
        Check(R.string.check_exact, answers.second) {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                go(Intent(Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM, Uri.parse("package:${context.packageName}")))
            }
        }
        Check(R.string.check_battery, answers.third) {
            go(Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS))
        }
        Card(Modifier.fillMaxWidth()) {
            Column(Modifier.padding(14.dp)) {
                Text(
                    stringResource(R.string.oem_title, Build.MANUFACTURER.replaceFirstChar(Char::uppercase)),
                    fontWeight = FontWeight.Bold
                )
                Text(stringResource(maker.steps), fontSize = 13.sp)
                OutlinedButton(onClick = { maker.open(context) }) { Text(stringResource(R.string.open_settings)) }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Checkbox(stored.settings.oemDone, onCheckedChange = { done -> store.saveSettings { it.copy(oemDone = done) } })
                    Text(stringResource(R.string.oem_done))
                }
            }
        }
        Button(onClick = { Scheduler.test(context); sent++ }, Modifier.fillMaxWidth()) {
            Text(stringResource(R.string.send_test))
        }
        var arrived by remember { mutableStateOf(false) }
        // Nothing tells the screen when the alarm lands, so look once a second for a while.
        LaunchedEffect(seen, sent) {
            repeat(180) {
                arrived = Scheduler.testArrived(context)
                if (arrived || sent == 0) return@LaunchedEffect
                delay(1_000)
            }
        }
        if (arrived) Text(stringResource(R.string.test_arrived), color = MaterialTheme.colorScheme.primary)
        else if (sent > 0) Text(stringResource(R.string.test_waiting), fontSize = 13.sp)
    }
}
