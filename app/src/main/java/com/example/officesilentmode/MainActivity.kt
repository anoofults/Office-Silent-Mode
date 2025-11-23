package com.example.officesilentmode

import android.app.AlarmManager
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.TimePickerDialog
import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.provider.Settings
import android.widget.Button
import android.widget.Switch
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import com.example.officesilentmode.R
import java.util.Calendar

class MainActivity : AppCompatActivity() {

    private lateinit var switchEnable: Switch
    private lateinit var textStartTime: TextView
    private lateinit var textEndTime: TextView
    private lateinit var buttonChangeStart: Button
    private lateinit var buttonChangeEnd: Button

    // Default: 10:00 – 17:00
    private var startHour = 10
    private var startMinute = 0
    private var endHour = 17
    private var endMinute = 0

    private val prefs by lazy {
        getSharedPreferences("settings", Context.MODE_PRIVATE)
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_main)

        switchEnable = findViewById(R.id.switchEnable)
        textStartTime = findViewById(R.id.textStartTime)
        textEndTime = findViewById(R.id.textEndTime)
        buttonChangeStart = findViewById(R.id.buttonChangeStart)
        buttonChangeEnd = findViewById(R.id.buttonChangeEnd)

        // Load saved times & enabled state
        loadSavedSettings()
        updateTimeLabels()

        val enabled = prefs.getBoolean("enabled", false)
        switchEnable.isChecked = enabled
        if (enabled) {
            scheduleAlarms()
        }

        // Change start time
        buttonChangeStart.setOnClickListener {
            showTimePicker(
                initialHour = startHour,
                initialMinute = startMinute
            ) { h, m ->
                startHour = h
                startMinute = m
                saveTimes()
                updateTimeLabels()
                if (switchEnable.isChecked) {
                    scheduleAlarms()
                    Toast.makeText(this, "Start time updated.", Toast.LENGTH_SHORT).show()
                }
            }
        }

        // Change end time
        buttonChangeEnd.setOnClickListener {
            showTimePicker(
                initialHour = endHour,
                initialMinute = endMinute
            ) { h, m ->
                endHour = h
                endMinute = m
                saveTimes()
                updateTimeLabels()
                if (switchEnable.isChecked) {
                    scheduleAlarms()
                    Toast.makeText(this, "End time updated.", Toast.LENGTH_SHORT).show()
                }
            }
        }

        // Enable / disable schedule
        switchEnable.setOnCheckedChangeListener { _, isChecked ->
            if (isChecked) {
                if (!hasDndPermission()) {
                    Toast.makeText(
                        this,
                        "Please allow Do Not Disturb access.",
                        Toast.LENGTH_LONG
                    ).show()
                    openDndSettings()
                    switchEnable.isChecked = false
                } else {
                    scheduleAlarms()
                    // If currently Mon–Fri and inside the time range, go silent now
                    enableSilentNowIfInWorkHours()
                    prefs.edit().putBoolean("enabled", true).apply()
                    Toast.makeText(
                        this,
                        "Schedule enabled (Mon–Fri, ${formatTime(startHour, startMinute)} – ${formatTime(endHour, endMinute)}).",
                        Toast.LENGTH_LONG
                    ).show()
                }
            } else {
                cancelAlarms()
                prefs.edit().putBoolean("enabled", false).apply()
                // If currently in work hours, restore sound
                disableSilentNowIfInWorkHours()
                Toast.makeText(
                    this,
                    "Schedule disabled and sound restored.",
                    Toast.LENGTH_SHORT
                ).show()
            }
        }
    }

    // ----- Settings helpers -----

    private fun loadSavedSettings() {
        startHour = prefs.getInt("startHour", 10)
        startMinute = prefs.getInt("startMinute", 0)
        endHour = prefs.getInt("endHour", 17)
        endMinute = prefs.getInt("endMinute", 0)
    }

    private fun saveTimes() {
        prefs.edit()
            .putInt("startHour", startHour)
            .putInt("startMinute", startMinute)
            .putInt("endHour", endHour)
            .putInt("endMinute", endMinute)
            .apply()
    }

    private fun updateTimeLabels() {
        textStartTime.text = "Start: ${formatTime(startHour, startMinute)}"
        textEndTime.text = "End: ${formatTime(endHour, endMinute)}"
    }

    private fun formatTime(h: Int, m: Int): String {
        // Simple 24-hour format HH:MM
        val hh = h.toString().padStart(2, '0')
        val mm = m.toString().padStart(2, '0')
        return "$hh:$mm"
    }

    private fun showTimePicker(
        initialHour: Int,
        initialMinute: Int,
        onTimeChosen: (Int, Int) -> Unit
    ) {
        TimePickerDialog(
            this,
            { _, hourOfDay, minute ->
                onTimeChosen(hourOfDay, minute)
            },
            initialHour,
            initialMinute,
            true // 24-hour view
        ).show()
    }

    // ----- DND permission -----

    private fun hasDndPermission(): Boolean {
        val notificationManager = getSystemService(NotificationManager::class.java)
        return notificationManager.isNotificationPolicyAccessGranted
    }

    private fun openDndSettings() {
        val intent = Intent(Settings.ACTION_NOTIFICATION_POLICY_ACCESS_SETTINGS)
        startActivity(intent)
    }

    // ----- Alarms -----

    private fun scheduleAlarms() {
        val alarmManager = getSystemService(ALARM_SERVICE) as AlarmManager

        // Start alarm
        val startCal = Calendar.getInstance().apply {
            timeInMillis = System.currentTimeMillis()
            set(Calendar.HOUR_OF_DAY, startHour)
            set(Calendar.MINUTE, startMinute)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
            if (before(Calendar.getInstance())) {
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

        // End alarm
        val endCal = Calendar.getInstance().apply {
            timeInMillis = System.currentTimeMillis()
            set(Calendar.HOUR_OF_DAY, endHour)
            set(Calendar.MINUTE, endMinute)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
            if (before(Calendar.getInstance())) {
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

    // ----- “Run now” helpers -----

    private fun enableSilentNowIfInWorkHours() {
        val cal = Calendar.getInstance()

        val day = cal.get(Calendar.DAY_OF_WEEK)
        val hour = cal.get(Calendar.HOUR_OF_DAY)
        val minute = cal.get(Calendar.MINUTE)

        val isWeekday = day != Calendar.SATURDAY && day != Calendar.SUNDAY

        val currentMinutes = hour * 60 + minute
        val startMinutes = startHour * 60 + startMinute
        val endMinutes = endHour * 60 + endMinute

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

        val isWeekday = day != Calendar.SATURDAY && day != Calendar.SUNDAY

        val currentMinutes = hour * 60 + minute
        val startMinutes = startHour * 60 + startMinute
        val endMinutes = endHour * 60 + endMinute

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
}
