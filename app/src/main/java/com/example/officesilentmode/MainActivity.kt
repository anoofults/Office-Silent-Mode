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
import android.widget.CheckBox
import android.widget.Switch
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import androidx.appcompat.app.AppCompatDelegate
import com.example.officesilentmode.R
import java.util.Calendar

class MainActivity : AppCompatActivity() {

    private lateinit var switchEnable: Switch
    private lateinit var switchDarkMode: Switch
    private lateinit var textStartTime: TextView
    private lateinit var textEndTime: TextView
    private lateinit var buttonChangeStart: Button
    private lateinit var buttonChangeEnd: Button

    private lateinit var checkMon: CheckBox
    private lateinit var checkTue: CheckBox
    private lateinit var checkWed: CheckBox
    private lateinit var checkThu: CheckBox
    private lateinit var checkFri: CheckBox
    private lateinit var checkSat: CheckBox
    private lateinit var checkSun: CheckBox

    private lateinit var textSummary: TextView
    private lateinit var buttonAbout: Button

    // Default times: 10:00 – 17:00
    private var startHour = 10
    private var startMinute = 0
    private var endHour = 17
    private var endMinute = 0

    private val prefs by lazy {
        getSharedPreferences("settings", Context.MODE_PRIVATE)
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        // ✅ Apply dark / light theme BEFORE drawing UI
        val initialPrefs = getSharedPreferences("settings", Context.MODE_PRIVATE)
        val darkEnabled = initialPrefs.getBoolean("dark_mode", false)
        if (darkEnabled) {
            AppCompatDelegate.setDefaultNightMode(AppCompatDelegate.MODE_NIGHT_YES)
        } else {
            AppCompatDelegate.setDefaultNightMode(AppCompatDelegate.MODE_NIGHT_NO)
        }

        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_main)

        switchEnable = findViewById(R.id.switchEnable)
        switchDarkMode = findViewById(R.id.switchDarkMode)
        textStartTime = findViewById(R.id.textStartTime)
        textEndTime = findViewById(R.id.textEndTime)
        buttonChangeStart = findViewById(R.id.buttonChangeStart)
        buttonChangeEnd = findViewById(R.id.buttonChangeEnd)

        textSummary = findViewById(R.id.textSummary)
        buttonAbout = findViewById(R.id.buttonAbout)

        checkMon = findViewById(R.id.checkMon)
        checkTue = findViewById(R.id.checkTue)
        checkWed = findViewById(R.id.checkWed)
        checkThu = findViewById(R.id.checkThu)
        checkFri = findViewById(R.id.checkFri)
        checkSat = findViewById(R.id.checkSat)
        checkSun = findViewById(R.id.checkSun)

        // Load saved times and days
        loadSavedSettings()
        updateTimeLabels()
        updateDayCheckboxes()
        updateSummary()

        val enabled = prefs.getBoolean("enabled", false)
        switchEnable.isChecked = enabled
        if (enabled) {
            scheduleAlarms()
        }

        // Set dark mode switch state
        switchDarkMode.isChecked = darkEnabled

        // 🔘 Dark mode toggle logic
        switchDarkMode.setOnCheckedChangeListener { _, isChecked ->
            prefs.edit().putBoolean("dark_mode", isChecked).apply()
            if (isChecked) {
                AppCompatDelegate.setDefaultNightMode(AppCompatDelegate.MODE_NIGHT_YES)
            } else {
                AppCompatDelegate.setDefaultNightMode(AppCompatDelegate.MODE_NIGHT_NO)
            }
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
                updateSummary()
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
                updateSummary()
                if (switchEnable.isChecked) {
                    scheduleAlarms()
                    Toast.makeText(this, "End time updated.", Toast.LENGTH_SHORT).show()
                }
            }
        }

        // Day checkbox listeners – save selection and update summary
        val dayChangeListener: (CheckBox) -> Unit = {
            saveDays()
            updateSummary()
            if (switchEnable.isChecked) {
                Toast.makeText(this, "Active days updated.", Toast.LENGTH_SHORT).show()
            }
        }

        checkMon.setOnCheckedChangeListener { _, _ -> dayChangeListener(checkMon) }
        checkTue.setOnCheckedChangeListener { _, _ -> dayChangeListener(checkTue) }
        checkWed.setOnCheckedChangeListener { _, _ -> dayChangeListener(checkWed) }
        checkThu.setOnCheckedChangeListener { _, _ -> dayChangeListener(checkThu) }
        checkFri.setOnCheckedChangeListener { _, _ -> dayChangeListener(checkFri) }
        checkSat.setOnCheckedChangeListener { _, _ -> dayChangeListener(checkSat) }
        checkSun.setOnCheckedChangeListener { _, _ -> dayChangeListener(checkSun) }

        // About / Help screen
        buttonAbout.setOnClickListener {
            val intent = Intent(this, AboutActivity::class.java)
            startActivity(intent)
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
                    // If currently selected day & inside time range → silent now
                    enableSilentNowIfInWorkHours()
                    prefs.edit().putBoolean("enabled", true).apply()
                    Toast.makeText(
                        this,
                        "Schedule enabled.",
                        Toast.LENGTH_LONG
                    ).show()
                }
            } else {
                cancelAlarms()
                prefs.edit().putBoolean("enabled", false).apply()
                // If currently selected day & in work hours → restore sound
                disableSilentNowIfInWorkHours()
                Toast.makeText(
                    this,
                    "Schedule disabled and sound restored.",
                    Toast.LENGTH_SHORT
                ).show()
            }
        }
    }

    // ----- Load / save settings -----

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

    private fun updateDayCheckboxes() {
        // Default: Mon–Fri true, Sat–Sun false
        checkMon.isChecked = prefs.getBoolean("day_mon", true)
        checkTue.isChecked = prefs.getBoolean("day_tue", true)
        checkWed.isChecked = prefs.getBoolean("day_wed", true)
        checkThu.isChecked = prefs.getBoolean("day_thu", true)
        checkFri.isChecked = prefs.getBoolean("day_fri", true)
        checkSat.isChecked = prefs.getBoolean("day_sat", false)
        checkSun.isChecked = prefs.getBoolean("day_sun", false)
    }

    private fun saveDays() {
        prefs.edit()
            .putBoolean("day_mon", checkMon.isChecked)
            .putBoolean("day_tue", checkTue.isChecked)
            .putBoolean("day_wed", checkWed.isChecked)
            .putBoolean("day_thu", checkThu.isChecked)
            .putBoolean("day_fri", checkFri.isChecked)
            .putBoolean("day_sat", checkSat.isChecked)
            .putBoolean("day_sun", checkSun.isChecked)
            .apply()
    }

    private fun formatTime(h: Int, m: Int): String {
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
            true
        ).show()
    }

    // ----- Summary text -----

    private fun updateSummary() {
        val dayNames = mutableListOf<String>()
        if (checkMon.isChecked) dayNames.add("Mon")
        if (checkTue.isChecked) dayNames.add("Tue")
        if (checkWed.isChecked) dayNames.add("Wed")
        if (checkThu.isChecked) dayNames.add("Thu")
        if (checkFri.isChecked) dayNames.add("Fri")
        if (checkSat.isChecked) dayNames.add("Sat")
        if (checkSun.isChecked) dayNames.add("Sun")

        val daysPart = if (dayNames.isEmpty()) {
            "No days selected"
        } else {
            dayNames.joinToString(", ")
        }

        val timePart = "${formatTime(startHour, startMinute)} – ${formatTime(endHour, endMinute)}"

        textSummary.text = "Active: $daysPart • $timePart"
    }

    // ----- Helpers to check current day/time -----

    private fun isSelectedDay(cal: Calendar = Calendar.getInstance()): Boolean {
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

    private fun isInWorkHours(cal: Calendar = Calendar.getInstance()): Boolean {
        val hour = cal.get(Calendar.HOUR_OF_DAY)
        val minute = cal.get(Calendar.MINUTE)
        val currentMinutes = hour * 60 + minute
        val startMinutes = startHour * 60 + startMinute
        val endMinutes = endHour * 60 + endMinute
        return currentMinutes in startMinutes until endMinutes
    }

    private fun enableSilentNowIfInWorkHours() {
        val cal = Calendar.getInstance()
        if (isSelectedDay(cal) && isInWorkHours(cal)) {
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
        if (isSelectedDay(cal) && isInWorkHours(cal)) {
            val notificationManager = getSystemService(NotificationManager::class.java)
            if (notificationManager.isNotificationPolicyAccessGranted) {
                notificationManager.setInterruptionFilter(
                    NotificationManager.INTERRUPTION_FILTER_ALL
                )
            }
        }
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
}
