package com.example.jitter

import android.app.Activity
import android.content.Intent
import android.os.Bundle
import android.provider.Settings
import android.widget.TextView
import android.widget.Toast

class MainActivity : Activity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(TextView(this).apply {
            text = "Открываю настройки спец. возможностей.\nВключи «Joystick Jitter» и вернись в игру — панель появится поверх экрана."
            setPadding(48, 96, 48, 48)
        })
        Toast.makeText(this, "Включи Joystick Jitter", Toast.LENGTH_LONG).show()
        startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS))
    }
}
