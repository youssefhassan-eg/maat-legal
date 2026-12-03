package com.maat.legal

import android.os.Bundle
import android.view.View
import com.maat.legal.ui.BaseActivity
import androidx.fragment.app.Fragment
import com.maat.legal.data.AssetJsonLoader
import com.maat.legal.databinding.ActivityMainBinding
import com.maat.legal.ui.CasesFragment
import com.maat.legal.ui.FavoritesFragment
import com.maat.legal.ui.MemoFragment
import com.maat.legal.ui.SearchFragment

class MainActivity : BaseActivity() {

    private lateinit var binding: ActivityMainBinding
    private val tags = listOf("search", "memo", "cases", "lessons", "favorites")
    private var current = 0

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        binding = ActivityMainBinding.inflate(layoutInflater)
        setContentView(binding.root)
        title = getString(R.string.app_name)
        // With big text three side-by-side buttons would break words, so they stack.
        if (resources.configuration.fontScale >= 1.4f) {
            binding.buttonRow.orientation = android.widget.LinearLayout.VERTICAL
            listOf(binding.smartButton, binding.settingsButton, binding.aboutButton).forEach {
                val lp = it.layoutParams as android.widget.LinearLayout.LayoutParams
                lp.width = android.view.ViewGroup.LayoutParams.MATCH_PARENT; lp.weight = 0f
                it.layoutParams = lp
            }
        }
        current = savedInstanceState?.getInt(KEY_CURRENT, 0) ?: 0

        binding.smartButton.setOnClickListener {
            startActivity(android.content.Intent(this, com.maat.legal.ui.SmartSearchActivity::class.java))
        }
        binding.settingsButton.setOnClickListener {
            startActivity(android.content.Intent(this, com.maat.legal.ui.SettingsActivity::class.java))
        }
        binding.aboutButton.setOnClickListener {
            startActivity(android.content.Intent(this, com.maat.legal.ui.AboutActivity::class.java))
        }
        binding.bottomNav.setOnItemSelectedListener { item ->
            val index = when (item.itemId) {
                R.id.nav_encyclopedia -> 0
                R.id.nav_memo -> 1
                R.id.nav_cases -> 2
                R.id.nav_lessons -> 3
                else -> 4
            }
            select(index)
            true
        }

        if (supportFragmentManager.findFragmentByTag(tags[0]) != null) {
            showShell()
        } else {
            seedThenShowShell()
        }
    }

    private fun seedThenShowShell() {
        val appContext = applicationContext
        Thread {
            var ok = true
            try {
                AssetJsonLoader(appContext).seedIfNeeded()
            } catch (e: Exception) {
                ok = false
            }
            runOnUiThread {
                if (isFinishing || isDestroyed) return@runOnUiThread
                val fm = supportFragmentManager
                val tx = fm.beginTransaction()
                val fragments = listOf<Fragment>(SearchFragment(), MemoFragment(), CasesFragment(), com.maat.legal.ui.LegalLanguageFragment(), FavoritesFragment())
                fragments.forEachIndexed { i, f ->
                    tx.add(R.id.fragmentContainer, f, tags[i])
                    if (i != 0) tx.hide(f)
                }
                tx.commitNow()
                showShell()
                if (!ok) {
                    // Seeding is one transaction, so on failure the previous content is
                    // still there. Keep the app usable and say what happened.
                    binding.statusText.visibility = View.VISIBLE
                    binding.statusText.setText(R.string.load_failed)
                }
            }
        }.start()
    }

    private fun showShell() {
        binding.statusText.visibility = View.GONE
        binding.bottomNav.visibility = View.VISIBLE
        binding.aboutButton.visibility = View.VISIBLE
        binding.settingsButton.visibility = View.VISIBLE
        binding.smartButton.visibility = View.VISIBLE
        select(current, announce = false)
    }

    private fun select(index: Int, announce: Boolean = true) {
        current = index
        val fm = supportFragmentManager
        val tx = fm.beginTransaction()
        tags.forEachIndexed { i, tag ->
            val f = fm.findFragmentByTag(tag) ?: return@forEachIndexed
            if (i == index) tx.show(f) else tx.hide(f)
        }
        tx.commitNow()
    }

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        outState.putInt(KEY_CURRENT, current)
    }

    private companion object {
        const val KEY_CURRENT = "current_tab"
    }
}
