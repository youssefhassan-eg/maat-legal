package com.maat.legal.ui

import android.content.ActivityNotFoundException
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.widget.Toast
import com.maat.legal.BuildConfig
import com.maat.legal.R
import com.maat.legal.ui.compose.AboutScreen

class AboutActivity : BaseActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        title = getString(R.string.about_screen_title)
        // Version text comes from the build, never typed by hand.
        val version = getString(R.string.about_version_b, BuildConfig.VERSION_NAME, BuildConfig.VERSION_CODE.toString())
        // The content is Compose; the top bar stays the shared ScreenBar so back, title
        // and menu behave exactly as on every other screen.
        // الشاشة على مضيف كومبوز واحد: الخلفية والشريط والمحتوى في تركيب واحد.
        // The screen is on one Compose host: backdrop, bar and content in a single composition.
        setScreenContent { AboutScreen(version, ::open) }
    }

    /** الرابط بيتفتح في المتصفح، ولو مفيش متصفح بيتقال للمستخدم بوضوح. */
    /** The link opens in the browser; when there is no browser the user is told plainly. */
    private fun open(url: String) {
        try {
            startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)))
        } catch (e: ActivityNotFoundException) {
            Toast.makeText(this, R.string.link_failed, Toast.LENGTH_SHORT).show()
        }
    }
}
