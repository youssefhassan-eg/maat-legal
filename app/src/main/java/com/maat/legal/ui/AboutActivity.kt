package com.maat.legal.ui

import android.os.Bundle
import com.maat.legal.ui.BaseActivity
import com.maat.legal.BuildConfig
import com.maat.legal.R
import com.maat.legal.databinding.ActivityAboutBinding

class AboutActivity : BaseActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val binding = ActivityAboutBinding.inflate(layoutInflater)
        setContentView(binding.root)
        title = getString(R.string.about_screen_title)
        // Version text comes from the build, never typed by hand.
        val text = getString(R.string.about_version_b, BuildConfig.VERSION_NAME, BuildConfig.VERSION_CODE.toString())
        binding.bVersion.text = text
        binding.bVersion.contentDescription = text
    }
}
