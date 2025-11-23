package com.example.officesilentmode

import android.app.AlarmManager
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.provider.Settings
import android.widget.Switch
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import com.example.officesilentmode.R
import java.util.Calendar

class MainActivity : AppCompatActivity() {

    private lateinit var switchEnable: Switch

    private val prefs by lazy {
        getSharedPreferences("settings", Context.MODE_PRIVATE)
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_main)

        switchEnable = findViewById(R.id.switchEnable)

        // Load saved state
        val enabled = prefs.getBoolean("enabled", false)
        switchEnable.isChecked = enabled

        if (enabled) {
            scheduleAlarms()
        }

        switchEnable.setOnCheckedChangeListener { _, isChecked ->
            if (isChecked) {
                if (!hasDndPermission()) {
                    Toast.makeText(
                        this,
                        "Please allow Do Not Disturb access.",
                        Toast.LENGTH_LONG
                    ).show()
                    openDndSettings()
                    // Turn switch back off until permission is given
                    switchEnable.isChecked = false
                } else {
                    // Set alarms for future days
                    scheduleAlarms()

                    // ✅ NEW: if it's a weekday and time is between 10:00 and 17:00,
                    // make the phone silent immediately
                    enableSilentNowIfInWorkHours()

                    prefs.edit().putBoolean("enabled", true).apply()
                    Toast.makeText(
                        this,
                        "Schedule enabled (Mon–Fri, 10:00–17:00).",
                        Toast.LENGTH_LONG
                    ).show()
                }
            } else {
                cancelAlarms()
                prefs.edit().putBoolean("enabled", false).apply()

                // 🔥 NEW: If it's currently in scheduled silent time,
                // turn sound back ON immediately
                disableSilentNowIfInWorkHours()

                Toast.makeText(
                    this,
                    "Schedule disabled and sound restored.",
                    Toast.LENGTH_SHORT
                ).show()
            }
        }

    }

    private fun hasDndPermission(): Boolean {
        val notificationManager = getSystemService(NotificationManager::class.java)
        return notificationManager.isNotificationPolicyAccessGranted
    }

    private fun openDndSettings() {
        val intent = Intent(Settings.ACTION_NOTIFICATION_POLICY_ACCESS_SETTINGS)
        startActivity(intent)
    }

    private fun scheduleAlarms() {
        val alarmManager = getSystemService(ALARM_SERVICE) as AlarmManager

        // 1) Alarm at 10:00 - START silent
        val startCal = Calendar.getInstance().apply {
            timeInMillis = System.currentTimeMillis()
            set(Calendar.HOUR_OF_DAY, 10)
            set(Calendar.MINUTE, 0)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
            if (before(Calendar.getInstance())) {
                // If 10:00 already passed today, schedule for tomorrow
                add(Calendar.DAY_OF_MONTH, 1)
            }
        }

        val startIntent = Intent(this, SilenceReceiver::class.java).apply {
            putExtra("action", "START_SILENT")
        }

        val startPendingIntent = PendingIntent.getBroadcast(
            this,
            1001,
            startIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        alarmManager.setRepeating(
            AlarmManager.RTC_WAKEUP,
            startCal.timeInMillis,
            AlarmManager.INTERVAL_DAY,
            startPendingIntent
        )

        // 2) Alarm at 17:00 - END silent
        val endCal = Calendar.getInstance().apply {
            timeInMillis = System.currentTimeMillis()
            set(Calendar.HOUR_OF_DAY, 17)
            set(Calendar.MINUTE, 0)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
            if (before(Calendar.getInstance())) {
                // If 17:00 already passed today, schedule for tomorrow
                add(Calendar.DAY_OF_MONTH, 1)
            }
        }

        val endIntent = Intent(this, SilenceReceiver::class.java).apply {
            putExtra("action", "END_SILENT")
        }

        val endPendingIntent = PendingIntent.getBroadcast(
            this,
            1002,
            endIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        alarmManager.setRepeating(
            AlarmManager.RTC_WAKEUP,
            endCal.timeInMillis,
            AlarmManager.INTERVAL_DAY,
            endPendingIntent
        )
    }

    private fun enableSilentNowIfInWorkHours() {
        val cal = Calendar.getInstance()

        val day = cal.get(Calendar.DAY_OF_WEEK)
        val hour = cal.get(Calendar.HOUR_OF_DAY)
        val minute = cal.get(Calendar.MINUTE)

        // Only Monday–Friday
        val isWeekday = day != Calendar.SATURDAY && day != Calendar.SUNDAY

        // Convert current time to minutes from midnight
        val currentMinutes = hour * 60 + minute
        val startMinutes = 10 * 60        // 10:00
        val endMinutes = 17 * 60          // 17:00

        // We want: 10:00 <= time < 17:00
        val inWorkHours = currentMinutes in startMinutes until endMinutes

        if (isWeekday && inWorkHours) {
            val notificationManager = getSystemService(NotificationManager::class.java)
            if (notificationManager.isNotificationPolicyAccessGranted) {
                notificationManager.setInterruptionFilter(
                    NotificationManager.INTERRUPTION_FILTER_NONE
                )
            }
        }
    }

    private fun disableSilentNowIfInWorkHours() {
        val cal = Calendar.getInstance()

        val day = cal.get(Calendar.DAY_OF_WEEK)
        val hour = cal.get(Calendar.HOUR_OF_DAY)
        val minute = cal.get(Calendar.MINUTE)

        // Monday–Friday only
        val isWeekday = day != Calendar.SATURDAY && day != Calendar.SUNDAY

        val currentMinutes = hour * 60 + minute
        val startMinutes = 10 * 60       // 10:00
        val endMinutes = 17 * 60         // 17:00

        val inWorkHours = currentMinutes in startMinutes until endMinutes

        if (isWeekday && inWorkHours) {
            val notificationManager = getSystemService(NotificationManager::class.java)
            if (notificationManager.isNotificationPolicyAccessGranted) {
                notificationManager.setInterruptionFilter(
                    NotificationManager.INTERRUPTION_FILTER_ALL
                )
            }
        }
    }



    private fun cancelAlarms() {
        val alarmManager = getSystemService(ALARM_SERVICE) as AlarmManager

        val startIntent = Intent(this, SilenceReceiver::class.java).apply {
            putExtra("action", "START_SILENT")
        }
        val startPendingIntent = PendingIntent.getBroadcast(
            this,
            1001,
            startIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        alarmManager.cancel(startPendingIntent)

        val endIntent = Intent(this, SilenceReceiver::class.java).apply {
            putExtra("action", "END_SILENT")
        }
        val endPendingIntent = PendingIntent.getBroadcast(
            this,
            1002,
            endIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        alarmManager.cancel(endPendingIntent)
    }
}
