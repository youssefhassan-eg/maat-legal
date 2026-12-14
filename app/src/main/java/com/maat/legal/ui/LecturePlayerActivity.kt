package com.maat.legal.ui

import android.os.Bundle
import androidx.activity.viewModels
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import com.maat.legal.R
import com.maat.legal.ui.compose.LecturePlayerScreen
import com.maat.legal.ui.compose.PlayerActions
import com.maat.legal.ui.compose.PlayerUiState
import com.maat.legal.util.TimeText
import com.maat.legal.util.toArabicDigits
import dagger.hilt.android.AndroidEntryPoint
import kotlinx.coroutines.launch

/**
 * مشغل المحاضرة: مضيف واحد على كومبوز، والحالة كلها عند الـ[LecturePlayerViewModel]. الشاشة بتحوّل
 * الحالة لنصوص (اللغة والأرقام والجُمَل اللي قارئ الشاشة بيقولها) وبترسم، ومابتلمسش الصوت بنفسها.
 *
 * The lecture player: one Compose host, and the whole state lives in [LecturePlayerViewModel]. The
 * screen turns the state into text (the language, the digits and the sentences the screen reader
 * says) and draws it, and never touches the sound itself.
 */
@AndroidEntryPoint
class LecturePlayerActivity : BaseActivity() {

    /** اللي الشاشة بترسمه دلوقتي. / What the screen draws right now. */
    internal var ui by mutableStateOf(PlayerUiState())

    /** اللي الشاشة بتطلبه من صاحبها، زي باقي الشاشات اللي اتحولت. / What the screen asks of its owner, like the other converted screens. */
    internal lateinit var actions: PlayerActions

    private val viewModel: LecturePlayerViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        title = getString(R.string.player_title)
        actions = Actions()
        setScreenContent { LecturePlayerScreen(ui, actions) }
        viewModel.start(
            intent.getStringExtra(EXTRA_FILE),
            intent.getStringExtra(EXTRA_TITLE).orEmpty(),
            intent.getIntExtra(EXTRA_DURATION, 0)
        )
        render(viewModel.state.value)
        lifecycleScope.launch {
            repeatOnLifecycle(Lifecycle.State.STARTED) {
                viewModel.state.collect { render(it) }
            }
        }
    }

    override fun onPause() {
        // الصوت بيقف لما الشاشة تسيب المقدمة، زي ما كان.
        // The sound stops when the screen leaves the front, as it was.
        viewModel.pause()
        super.onPause()
    }

    // ------------------------------------------------------------- the state as text

    private fun render(state: PlayerState) {
        val duration = TimeText.words(this, state.durationSeconds)
        val seconds = state.positionMs / 1000
        ui = ui.copy(
            title = state.title.ifBlank { getString(R.string.player_title) },
            durationLine = duration,
            status = statusLine(state, duration),
            positionShown = getString(R.string.player_position, TimeText.clock(seconds), TimeText.clock(state.durationSeconds)),
            positionSpoken = getString(R.string.player_position, TimeText.words(this, seconds), duration),
            playLabel = getString(if (state.playing) R.string.player_pause else R.string.player_play),
            playSpoken = getString(if (state.playing) R.string.player_pause else R.string.player_play),
            backLabel = getString(R.string.player_back10_short),
            backSpoken = getString(R.string.player_back10),
            forwardLabel = getString(R.string.player_forward10_short),
            forwardSpoken = getString(R.string.player_forward10),
            speedLabel = speedLabel(state.speed),
            progress = if (state.durationSeconds > 0) {
                (seconds.toFloat() / state.durationSeconds).coerceIn(0f, 1f)
            } else {
                0f
            }
        )
    }

    /** الجملة اللي اتقالت آخر مرة، بالكلام. / The last sentence said, in words. */
    private fun statusLine(state: PlayerState, duration: String): String {
        val note = state.note
        return when (note.kind) {
            PlayerNoteKind.NONE -> ""
            PlayerNoteKind.PLAYING -> getString(R.string.player_playing)
            PlayerNoteKind.PAUSED -> getString(R.string.player_paused, TimeText.words(this, note.seconds))
            PlayerNoteKind.DONE -> getString(R.string.player_done)
            PlayerNoteKind.FAILED -> getString(R.string.player_failed)
            PlayerNoteKind.POSITION ->
                getString(R.string.player_position, TimeText.words(this, note.seconds), duration)
            PlayerNoteKind.SPEED -> speedLabel(state.speed)
        }
    }

    /** «السرعة: ١٫٥ مرة» بالأرقام العربية، زي ما كانت. / "Speed: 1.5 times" in Arabic digits, as it was. */
    private fun speedLabel(speed: Float): String {
        val shown = when (speed) {
            1.5f -> (1).toArabicDigits() + "٫" + (5).toArabicDigits()
            2f -> (2).toArabicDigits()
            else -> (1).toArabicDigits()
        }
        return getString(R.string.player_speed, getString(R.string.player_speed_x, shown))
    }

    // ------------------------------------------------------------- what the screen asks for

    private inner class Actions : PlayerActions {
        override fun onBack10() {
            viewModel.seekBy(-10_000)
        }

        override fun onPlay() {
            viewModel.togglePlay()
        }

        override fun onForward10() {
            viewModel.seekBy(10_000)
        }

        override fun onSpeed() {
            viewModel.cycleSpeed()
        }
    }

    companion object {
        const val EXTRA_FILE = "lecture_file"
        const val EXTRA_TITLE = "lecture_title"
        const val EXTRA_DURATION = "lecture_duration"
    }
}
