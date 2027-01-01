package com.rkbapps.gdealz.ui.tab.settings.notification

import android.annotation.SuppressLint
import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.os.PowerManager
import android.provider.Settings
import android.widget.Toast
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.core.net.toUri
import androidx.lifecycle.compose.LifecycleResumeEffect
import com.rkbapps.gdealz.R

/** Whether Android's battery saving leaves the app alone. Read again when the user comes back from the system's page. */
@Composable
fun isExemptFromBatterySaving(): Boolean {
    val context = LocalContext.current
    var isExempt by remember { mutableStateOf(context.isExemptFromBatterySaving()) }
    LifecycleResumeEffect(context) {
        isExempt = context.isExemptFromBatterySaving()
        onPauseOrDispose { }
    }
    return isExempt
}

private fun Context.isExemptFromBatterySaving(): Boolean =
    getSystemService(PowerManager::class.java)?.isIgnoringBatteryOptimizations(packageName) == true

/** Asks for the exemption, or opens the system's list, where it can be taken back. */
@SuppressLint("BatteryLife")
fun openBatterySaving(context: Context, isExempt: Boolean) {
    val list = Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS)
    val request = Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS, "package:${context.packageName}".toUri())
    // Some phones lack one of the two pages.
    for (page in if (isExempt) listOf(list) else listOf(request, list)) {
        try {
            context.startActivity(page)
            return
        } catch (_: ActivityNotFoundException) {
        }
    }
    Toast.makeText(context, R.string.battery_page_missing, Toast.LENGTH_LONG).show()
}
