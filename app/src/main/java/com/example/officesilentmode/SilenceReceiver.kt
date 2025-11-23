package com.example.officesilentmode

import android.app.NotificationManager
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import java.util.Calendar

class SilenceReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent) {
        val action = intent.getStringExtra("action") ?: return

        val notificationManager =
            context.getSystemService(NotificationManager::class.java)

        if (!notificationManager.isNotificationPolicyAccessGranted) {
            return
        }

        when (action) {
            "START_SILENT" -> {
                if (isSelectedDay(context)) {
                    notificationManager.setInterruptionFilter(
                        NotificationManager.INTERRUPTION_FILTER_NONE
                    )
                }
            }
            "END_SILENT" -> {
                // Always restore sound at end time
                notificationManager.setInterruptionFilter(
                    NotificationManager.INTERRUPTION_FILTER_ALL
                )
            }
        }
    }

    private fun isSelectedDay(context: Context): Boolean {
        val prefs = context.getSharedPreferences("settings", Context.MODE_PRIVATE)
        val cal = Calendar.getInstance()
        val day = cal.get(Calendar.DAY_OF_WEEK)

        return when (day) {
            Calendar.MONDAY -> prefs.getBoolean("day_mon", true)
            Calendar.TUESDAY -> prefs.getBoolean("day_tue", true)
            Calendar.WEDNESDAY -> prefs.getBoolean("day_wed", true)
            Calendar.THURSDAY -> prefs.getBoolean("day_thu", true)
            Calendar.FRIDAY -> prefs.getBoolean("day_fri", true)
            Calendar.SATURDAY -> prefs.getBoolean("day_sat", false)
            Calendar.SUNDAY -> prefs.getBoolean("day_sun", false)
            else -> false
        }
    }
}
