package com.maat.legal.ui

import android.media.MediaPlayer
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import java.io.File
import javax.inject.Inject
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

/** الجملة اللي بتتقال بعد كل فعل. النص نفسه في الشاشة، والحالة دي بتقول أي جملة. */
/** The sentence said after each action. The words live in the screen; this says which sentence. */
enum class PlayerNoteKind { NONE, PLAYING, PAUSED, DONE, FAILED, POSITION, SPEED }

data class PlayerNote(val kind: PlayerNoteKind = PlayerNoteKind.NONE, val seconds: Int = 0)

/**
 * اللي مشغل المحاضرة بيعرضه قبل ما يتحوّل لنصوص: الاسم، والطول، والموضع، والتشغيل والسرعة،
 * والجملة اللي اتقالت آخر مرة. مفيش نصوص هنا.
 *
 * What the lecture player shows before it turns into text: the name, the length, the position,
 * playback and speed, and the last sentence said. No strings here.
 */
data class PlayerState(
    val title: String = "",
    val durationSeconds: Int = 0,
    val positionMs: Int = 0,
    val playing: Boolean = false,
    val speed: Float = 1f,
    val note: PlayerNote = PlayerNote()
)

/**
 * صاحب حالة المشغل: بيملك MediaPlayer، وبيحرّك الموجة، وبيبدّل السرعة، وبيقول اللي حصل. الشاشة
 * بترسم اللي بيوصله، ومابتلمسش الصوت بنفسها.
 *
 * The player's state owner: it owns the MediaPlayer, moves the wave, cycles the speed and says what
 * happened. The screen draws what it receives and never touches the sound itself.
 */
@HiltViewModel
class LecturePlayerViewModel @Inject constructor() : ViewModel() {

    private val _state = MutableStateFlow(PlayerState())
    val state: StateFlow<PlayerState> = _state.asStateFlow()

    private var player: MediaPlayer? = null
    private var file: File? = null
    private var ticker: Job? = null

    /** بيفتح تسجيل: المسار واسمه وطوله. / Opens a recording: its path, its name and its length. */
    fun start(path: String?, title: String, durationSeconds: Int) {
        file = path?.let { File(it) }
        _state.value = PlayerState(title = title, durationSeconds = durationSeconds)
    }

    /**
     * التشغيل أو الإيقاف. أول ضغطة بتفتح المشغل؛ ولو الملف مش مقروء على الجهاز الشاشة بتقول كده.
     * Play or pause. The first press opens the player; an unreadable file is said on screen.
     */
    fun togglePlay() {
        val p = ensurePlayer() ?: return
        if (p.isPlaying) {
            p.pause()
            stopTicker()
            _state.value = _state.value.copy(
                playing = false,
                note = PlayerNote(PlayerNoteKind.PAUSED, p.currentPosition / 1000)
            )
        } else {
            p.start()
            _state.value = _state.value.copy(playing = true, note = PlayerNote(PlayerNoteKind.PLAYING))
            startTicker()
        }
        updatePosition()
    }

    /** تقديم أو رجوع عشر ثوانٍ، والموضع بيتقفل بين أول التسجيل وآخره. */
    /** Forward or back ten seconds, with the position held between the start and the end. */
    fun seekBy(deltaMillis: Int) {
        val p = player ?: return
        val target = (p.currentPosition + deltaMillis).coerceIn(0, maxOf(0, p.duration))
        p.seekTo(target)
        updatePosition()
        _state.value = _state.value.copy(note = PlayerNote(PlayerNoteKind.POSITION, target / 1000))
    }

    /** السرعة بتلف ١ ← ١٫٥ ← ٢ ← ١، والجملة اللي بتتقال هي اسم السرعة الجديدة. */
    /** The speed cycles 1 → 1.5 → 2 → 1, and the sentence said is the new speed's name. */
    fun cycleSpeed() {
        val next = when (_state.value.speed) {
            1f -> 1.5f
            1.5f -> 2f
            else -> 1f
        }
        try {
            player?.playbackParams = android.media.PlaybackParams().setSpeed(next).setPitch(1f)
        } catch (e: Exception) {
            // مشغل مش جاهز: السرعة بتتسجل والشاشة بتقولها، والصوت بياخدها أول ما يشتغل.
            // The player is not ready: the speed is kept and said, and the sound takes it once it plays.
        }
        _state.value = _state.value.copy(speed = next, note = PlayerNote(PlayerNoteKind.SPEED))
    }

    /** الشاشة وهي بتسيب المقدمة: الصوت بيقف والموجة بتقف معاه، زي ما كانت. */
    /** When the screen leaves the front: the sound stops and the wave stops with it, as before. */
    fun pause() {
        try {
            player?.pause()
        } catch (e: Exception) {
            // مشغل مقفول خلاص: مفيش حاجة تتوقف.
            // The player is already gone: nothing to stop.
        }
        stopTicker()
        if (_state.value.playing) _state.value = _state.value.copy(playing = false)
    }

    private fun ensurePlayer(): MediaPlayer? {
        player?.let { return it }
        val f = file ?: return null
        return try {
            val p = MediaPlayer()
            // الكلام بيمشي على مسار الميديا بالعرض الكامل. مسار المكالمات بيضيّق الصوت، وهو اللي
            // بيخلي المحاضرة تبان مكتومة حتى لو التسجيل نضيف.
            // Speech goes through the media path at full bandwidth. The call path band-limits it and
            // is what makes a lecture sound muffled even when the recording is clean.
            p.setAudioAttributes(
                android.media.AudioAttributes.Builder()
                    .setUsage(android.media.AudioAttributes.USAGE_MEDIA)
                    .setContentType(android.media.AudioAttributes.CONTENT_TYPE_SPEECH)
                    .build()
            )
            p.setDataSource(f.absolutePath)
            p.prepare()
            p.playbackParams = android.media.PlaybackParams().setSpeed(_state.value.speed).setPitch(1f)
            p.setOnCompletionListener {
                stopTicker()
                updatePosition()
                _state.value = _state.value.copy(playing = false, note = PlayerNote(PlayerNoteKind.DONE))
            }
            player = p
            p
        } catch (e: Exception) {
            _state.value = _state.value.copy(playing = false, note = PlayerNote(PlayerNoteKind.FAILED))
            null
        }
    }

    /**
     * الموجة بتتحرك كل ٢٠٠ مللي بدل ثانية كاملة: سميرة شافتها بطيئة وطلبت تتحرك أسرع وتلقط الصوت
     * بسرعة (الجولة التالتة، البند ٦).
     *
     * The wave moves every 200 ms instead of a whole second: Samira saw it as slow and asked for it
     * to move faster and pick the sound up quickly (round three, item 6).
     */
    private fun startTicker() {
        stopTicker()
        ticker = viewModelScope.launch {
            while (isActive) {
                updatePosition()
                delay(WAVE_TICK_MS)
            }
        }
    }

    private fun stopTicker() {
        ticker?.cancel()
        ticker = null
    }

    private fun updatePosition() {
        val ms = player?.currentPosition ?: 0
        _state.value = _state.value.copy(positionMs = ms)
    }

    override fun onCleared() {
        stopTicker()
        try {
            player?.release()
        } catch (e: Throwable) {
            // مشغل متحرر خلاص: مفيش حاجة تتحرر تاني. بنمسك Throwable زي باقي الباك إند في التطبيق،
            // عشان لو release() رمت Error برضه ما تطلعش من onCleared.
            // The player is already released: nothing left to release. Throwable is caught like the
            // rest of the app's backends, so an Error out of release() does not escape onCleared either.
        }
        player = null
        super.onCleared()
    }

    companion object {
        /** كل قد إيه الموجة بتتحرك. / How often the wave moves. */
        const val WAVE_TICK_MS = 200L
    }
}
