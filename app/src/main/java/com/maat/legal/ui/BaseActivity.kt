package com.maat.legal.ui

import android.content.Context
import android.os.Bundle
import androidx.appcompat.app.AppCompatActivity
import com.maat.legal.util.ThemeManager

/** Every screen applies the chosen theme and text size, and rebuilds itself when they change. */
open class BaseActivity : AppCompatActivity() {
    private var appliedSignature = ""

    override fun attachBaseContext(newBase: Context) {
        super.attachBaseContext(ThemeManager.wrap(newBase))
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        setTheme(ThemeManager.theme(this).style)
        appliedSignature = ThemeManager.signature(this)
        super.onCreate(savedInstanceState)
    }

    override fun onResume() {
        super.onResume()
        if (appliedSignature != ThemeManager.signature(this)) recreate()
    }
}
