package com.example.officesilentmode

import android.content.Intent
import android.os.Bundle
import android.provider.Settings
import android.widget.Button
import android.widget.TextView   // <-- REQUIRED
import androidx.appcompat.app.AppCompatActivity

class AboutActivity : AppCompatActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_about)

        val buttonPermission = findViewById<Button>(R.id.buttonPermission)
        val footerText = findViewById<TextView>(R.id.footerText)

        // Auto detect version
        val versionName = packageManager.getPackageInfo(packageName, 0).versionName
        footerText.text = "© 2025 YourCompany Pvt Ltd\nVersion $versionName"

        buttonPermission.setOnClickListener {
            val intent = Intent(Settings.ACTION_NOTIFICATION_POLICY_ACCESS_SETTINGS)
            startActivity(intent)
        }
    }
}
