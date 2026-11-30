package app.trackching

import android.content.Intent
import android.content.pm.ApplicationInfo
import android.os.Bundle
import androidx.activity.compose.setContent
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.fragment.app.FragmentActivity

/** A FragmentActivity so the app lock (P5-1) can show the fingerprint or screen lock prompt. */
class MainActivity : FragmentActivity() {
    /** Where a tapped reminder asks to open (P3-11). Cleared once the app has gone there. */
    private var opening by mutableStateOf<ReminderTarget?>(null)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val database = createDatabase(applicationContext)
        val version = packageManager.getPackageInfo(packageName, 0).versionName ?: ""
        // P5-3: true only for the debug build ("Trackching Dev"), so the sample data button never ships.
        val devTools = (applicationInfo.flags and ApplicationInfo.FLAG_DEBUGGABLE) != 0
        // A rotation doesn't open it again.
        if (savedInstanceState == null) opening = targetOf(intent)
        // Keeps the daily check going, e.g. after a restore brought the switches back on.
        if (Ledger(database).anyReminderOn()) scheduleReminders(applicationContext, true)
        setContent {
            AppShell(database, version, opening = opening, onOpened = {
                opening = null
                intent.removeExtra(OpenExtra)
            }, devTools = devTools, onLockedBack = { moveTaskToBack(true) })
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        opening = targetOf(intent)
    }

    private fun targetOf(intent: Intent?): ReminderTarget? =
        intent?.getStringExtra(OpenExtra)?.let { name -> ReminderTarget.entries.firstOrNull { it.name == name } }
}
