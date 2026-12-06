package com.maat.legal.ui

import android.os.Bundle
import androidx.compose.ui.platform.ComposeView
import com.maat.legal.BuildConfig
import com.maat.legal.R
import com.maat.legal.ui.compose.AboutScreen
import com.maat.legal.ui.compose.MaatTheme

class AboutActivity : BaseActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        title = getString(R.string.about_screen_title)
        // Version text comes from the build, never typed by hand.
        val version = getString(R.string.about_version_b, BuildConfig.VERSION_NAME, BuildConfig.VERSION_CODE.toString())
        // The content is Compose; the top bar stays the shared ScreenBar so back, title
        // and menu behave exactly as on every other screen.
        setContentView(ComposeView(this).apply {
            setContent { MaatTheme { AboutScreen(version) } }
        })
    }
}
