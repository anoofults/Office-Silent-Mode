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

        // If user didn't give DND permission, do nothing
        if (!notificationManager.isNotificationPolicyAccessGranted) {
            return
        }

        when (action) {
            "START_SILENT" -> {
                if (isWeekday()) {
                    // No interruptions (full DND / silent)
                    notificationManager.setInterruptionFilter(
                        NotificationManager.INTERRUPTION_FILTER_NONE
                    )
                }
            }
            "END_SILENT" -> {
                // Back to normal
                notificationManager.setInterruptionFilter(
                    NotificationManager.INTERRUPTION_FILTER_ALL
                )
            }
        }
    }

    private fun isWeekday(): Boolean {
        val cal = Calendar.getInstance()
        val day = cal.get(Calendar.DAY_OF_WEEK)
        return day != Calendar.SATURDAY && day != Calendar.SUNDAY
    }
}
