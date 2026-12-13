package com.maat.legal.ui

import android.media.MediaPlayer
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.graphics.drawable.GradientDrawable
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.Button
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import com.maat.legal.R
import com.maat.legal.util.AccessibilityHelper
import com.maat.legal.util.dp
import com.maat.legal.util.toArabicDigits
import java.io.File

/**
 * The app's own lecture player: ten seconds back, ten seconds forward, play or
 * pause in the middle, and a speed control. Every control is a named button and
 * every change is a spoken sentence, so it works without looking at it.
 */
class LecturePlayerActivity : BaseActivity() {

    private var player: MediaPlayer? = null
    private var speed = 1f
    private var file: File? = null
    private lateinit var status: TextView
    private lateinit var positionText: TextView
    private lateinit var playButton: Button
    private lateinit var speedButton: Button
    private val main = Handler(Looper.getMainLooper())

    private val ticker = object : Runnable {
        override fun run() {
            updatePosition()
            // الموجة بتتحرك كل ٢٠٠ مللي بدل ثانية كاملة: سميرة شافتها بطيئة وطلبت تتحرك أسرع
            // وتلقط الصوت بسرعة (الجولة التالتة، البند ٦).
            // The wave moves every 200 ms instead of a whole second: Samira saw it as slow and asked
            // for it to move faster and pick the sound up quickly (round three, item 6).
            if (player?.isPlaying == true) main.postDelayed(this, WAVE_TICK_MS)
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val scroll = ScrollView(this)
        val content = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            val p = dp(20)
            setPadding(p, p, p, p)
        }
        // الطول match_parent مع fillViewport، عشان الوزن يوزّع الفراغ والكونترولز تقعد في نص الشاشة.
        // match_parent height with fillViewport, so weights split the empty space and the controls
        // sit in the middle of the screen.
        scroll.addView(content, ViewGroup.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT))
        setContentView(scroll)

        val lectureName = intent.getStringExtra(EXTRA_TITLE).orEmpty().ifBlank { getString(R.string.player_title) }
        // الشريط فوق بيسيب اسم الشاشة، واسم المحاضرة بيتكتب في النص تحته مع مدتها.
        // The bar above keeps the screen's name; the lecture's own name is centred below it with
        // its duration under it.
        this.title = getString(R.string.player_title)
        file = intent.getStringExtra(EXTRA_FILE)?.let { File(it) }
        durationSeconds = intent.getIntExtra(EXTRA_DURATION, 0)

        val heading = TextView(this)
        heading.setTextAppearance(R.style.Maat_Title)
        heading.textSize = 22f
        heading.setTypeface(heading.typeface, android.graphics.Typeface.BOLD)
        heading.setTextColor(Tiles.color(this, R.attr.maatText))
        heading.text = lectureName
        heading.gravity = Gravity.CENTER
        heading.isFocusable = true
        heading.tag = "player_heading"
        AccessibilityHelper.markHeading(heading)
        content.addView(heading, Tiles.lp(this, 4))

        val durationLine = TextView(this)
        durationLine.setTextAppearance(R.style.Maat_Secondary)
        durationLine.textSize = 15f
        durationLine.setTextColor(Tiles.color(this, R.attr.maatTextSecondary))
        durationLine.gravity = Gravity.CENTER
        durationLine.isFocusable = true
        durationLine.text = timeWords(durationSeconds)
        durationLine.contentDescription = durationLine.text
        durationLine.tag = "player_duration"
        content.addView(durationLine, Tiles.lp(this, 2))

        status = Tiles.tile(this, "", Tiles.Tone.SOFT, 18f, tag = "player_status")
        status.accessibilityLiveRegion = View.ACCESSIBILITY_LIVE_REGION_POLITE
        status.visibility = View.GONE
        content.addView(status, Tiles.lp(this, 10))
        // الموجة: ٤٤ عمودًا بعرض ٣، ارتفاعهم من ٩ لـ٣٤، والمسموع ذهبي والباقي كريمي،
        // والحاوية ٤٠. التقدم بيتحرك على الموجة نفسها، مش خط بيتعبى.
        // The wave: 44 columns 3 wide, 9 to 34 tall, the listened part gold and the rest cream, in
        // a 40 tall holder. Progress moves over the wave itself, not a line that fills.
        wave = WaveView(this)
        val waveWrap = LinearLayout(this)
        waveWrap.addView(wave, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(40)))
        content.addView(waveWrap, Tiles.lp(this, 12))

        positionText = Tiles.tile(this, positionLine(0).first, Tiles.Tone.PLAIN, 18f, tag ="player_position")
        positionText.contentDescription = positionLine(0).second
        positionText.gravity = Gravity.CENTER
        content.addView(positionText, Tiles.lp(this, 6))

        // فراغ بمقاس ثابت فوق الكونترولز، عشان الزراير تقعد في نص الشاشة مش في أولها،
        // ولأن الوزن المرن مش بيتوزع جوه ScrollView.
        // A fixed gap above the controls, so they sit around the middle of the screen; a flexible
        // weight does not get distributed inside a ScrollView.
        content.addView(View(this), LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, (resources.displayMetrics.heightPixels * 0.16f).toInt()))
        // الزراير التلاتة في صف واحد: رجوع وتقديم على الجنبين، والتشغيل الكبير الدائري في النص.
        // الصف اتجاهه من الشمال لليمين مهما كانت لغة الواجهة، فالرجوع بيقعد على الشمال والتقديم
        // على اليمين زي أي مشغل — ده اللي سميرة طلبته (١١ ديسمبر، البند ١٠): الشمال بيرجّع واليمين
        // بيقدّم. قبل كده كانوا متعكسين، لأن أول عنصر في صف عربي بيقعد على اليمين.
        // The three controls in one row: back and forward at the sides, the big round play in the
        // middle. The row runs left to right whatever the interface language, so back sits on the
        // left and forward on the right like any player — Samira's item 10 (11 December): the left
        // goes back and the right goes forward. They used to be the other way round, because the
        // first child of an Arabic row sits on the right.
        val row = LinearLayout(this)
        row.orientation = LinearLayout.HORIZONTAL
        row.gravity = Gravity.CENTER
        row.layoutDirection = View.LAYOUT_DIRECTION_LTR
        val back = circleButton(getString(R.string.player_back10), getString(R.string.player_back10_short), R.drawable.ic_replay10, false) { seekBy(-10_000) }
        back.tag = "player_back10"
        playButton = circleButton(getString(R.string.player_play), getString(R.string.player_play), R.drawable.ic_play, true) { togglePlay() }
        playButton.tag = "player_play"
        val forward = circleButton(getString(R.string.player_forward10), getString(R.string.player_forward10_short), R.drawable.ic_forward10, false) { seekBy(10_000) }
        forward.tag = "player_forward10"
        // التشغيل 76 بلون D2B26A، والجنبين 58 بحد 1.4 ذهبي.
        // Play is 76 in D2B26A; the sides are 58 with a 1.4 gold edge.
        row.addView(back, LinearLayout.LayoutParams(dp(58), dp(58)).apply { marginEnd = dp(18) })
        row.addView(playButton, LinearLayout.LayoutParams(dp(76), dp(76)))
        row.addView(forward, LinearLayout.LayoutParams(dp(58), dp(58)).apply { marginStart = dp(18) })
        content.addView(row, Tiles.lp(this, 14))

        speedButton = speedPill(content) { cycleSpeed() }
        // سطر «التسجيل بيشتغل من غير نت» اتشال من الشاشة بقرار التصميم.
        // The "the recording plays offline" line left the screen by the design decision.
    }

    private var durationSeconds: Int = 0
    /** شريط التقدم والجزء الممتد منه. / The progress track and its filled part. */
    internal lateinit var wave: WaveView

    /**
     * الموجة: أعمدة حقيقية بدل خط بيتعبى. ٤٤ عمودًا بعرض ٣ بكسل، وارتفاع كل عمود من نمط ثابت
     * غير متساوي (قمم حادة ومتغيرة تعكس كلامًا سريعًا، مش تمويج ناعم متساوي)، والمسموع بلون
     * B08A2E والباقي EFE6CB في الفاتح، والحاوية ٤٠ بكسل.
     */
    internal class WaveView(ctx: android.content.Context) : View(ctx) {
        var progress = 0f
            set(v) { field = v; invalidate() }
        private val bars = 44
        private val barWidth = Tiles.dp(ctx, 3).toFloat()
        private val shortBar = Tiles.dp(ctx, 9).toFloat()
        private val tallBar = Tiles.dp(ctx, 34).toFloat()
        private val gold = Tiles.color(ctx, R.attr.maatAccent2)
        // الوضع الكحلي مالوش لون في الملف للموجة، فالباقي بيبقى ذهبي شفاف خفيف.
        // The navy mode has no wave colour in the file, so the rest is a faint gold there.
        private val dark = android.graphics.Color.luminance(Tiles.color(ctx, R.attr.maatBg)) < 0.5f
        private val on = android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG).apply { color = gold }
        private val off = android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG).apply {
            color = if (dark) 0x33D6B05C else 0xFFEFE6CB.toInt()
        }
        /** قمم حادة متغيرة: نمط ثابت غير متساوي، وبيتكرر على الأعمدة. / Sharp, changing peaks: a fixed uneven pattern, repeated over the columns. */
        private val peaks = floatArrayOf(
            0.95f, 0.22f, 0.68f, 0.12f, 0.86f, 0.44f, 1f, 0.30f, 0.58f, 0.18f,
            0.90f, 0.52f, 0.74f, 0.08f, 0.80f, 0.34f, 0.64f, 0.55f, 0.98f, 0.26f
        )

        override fun onDraw(c: android.graphics.Canvas) {
            val gap = ((width - bars * barWidth) / (bars - 1)).coerceAtLeast(1f)
            val mid = height / 2f
            // الصوت بيمشي من الشمال لليمين زي أي مشغل، مهما كانت لغة الواجهة (سميرة، الجولة
            // التالتة، البند ٦). قبل كده كان بيمشي من اليمين للشمال في العربي.
            // The sound runs left to right like any player, whatever the interface language (Samira,
            // round three, item 6). It used to run right to left in Arabic.
            for (i in 0 until bars) {
                // قمم حادة: أعمدة مستقيمة من غير زوايا مدورة، وارتفاعها متغير من عمود للتاني.
                // Sharp peaks: straight columns with no rounded corners, their heights changing from
                // one column to the next.
                val t = peaks[i % peaks.size]
                val h = shortBar + (tallBar - shortBar) * t
                val left = barLeft(i, width, gap)
                val paint = if ((i + 0.5f) / bars <= progress) on else off
                c.drawRect(left, mid - h / 2f, left + barWidth, mid + h / 2f, paint)
            }
        }

        /**
         * أول عمود على الشمال وآخر عمود على اليمين: الترتيب ثابت مهما كان اتجاه الواجهة.
         * The first column sits on the left and the last on the right, whatever the interface direction.
         */
        internal fun barLeft(index: Int, widthPx: Int = width, gapPx: Float = barGap(widthPx)): Float =
            index * (barWidth + gapPx)

        internal fun barGap(widthPx: Int): Float =
            ((widthPx - bars * barWidth) / (bars - 1)).coerceAtLeast(1f)
    }

    /**
     * الثيم الكحلي (كحلي وداكن): زرار التشغيل بيتقلب أزرق 7FA6DA برمز 152B4E. الفاتح والذهبي
     * بيفضلوا زي ما هما: D2B26A ورمز FFFDF8.
     */
    private val navyPlay: Boolean by lazy {
        com.maat.legal.util.ThemeManager.isDark(this) &&
            com.maat.legal.util.ThemeManager.colourKey(this) == com.maat.legal.util.ThemeManager.COLOUR_NAVY
    }

    /**
     * زرار دايرة: أيقونة في النص واسم قصير تحتها، والاسم المسموع في وصف الزرار.
     * A round button: an icon in the middle and a short label under it; the spoken name is the
     * button's description.
     */
    private fun circleButton(spoken: String, shown: String, icon: Int, gold: Boolean, click:() -> Unit): Button {
        val b = Button(this)
        b.text = shown
        b.contentDescription = spoken
        b.isAllCaps = false
        b.textSize = 12f
        b.gravity = Gravity.CENTER
        b.setPadding(0, dp(4), 0, dp(4))
        val navy = gold && navyPlay
        b.background = androidx.core.content.ContextCompat.getDrawable(this, when {
            navy -> R.drawable.bg_circle_play_navy
            gold -> R.drawable.bg_circle_play
            else -> R.drawable.bg_circle_side
        })
        // في الكحلي الرمز والنص بنفس اللون الغامق 152B4E عشان يبانوا على الأزرق الفاتح.
        // In the navy look the mark and the label share the dark 152B4E so both read on the light blue.
        b.setTextColor(if (navy) 0xFF152B4E.toInt() else Tiles.color(this, if (gold) R.attr.maatOnAccent else R.attr.maatText))
        val mark = androidx.core.content.ContextCompat.getDrawable(this, icon)?.mutate()
        mark?.setTint(
            when {
                navy -> 0xFF152B4E.toInt()
                gold -> 0xFFFFFDF8.toInt()
                else -> Tiles.color(this, R.attr.maatAccent2)
            }
        )
        mark?.setBounds(0, 0, dp(24), dp(24))
        b.setCompoundDrawables(null, mark, null, null)
        b.compoundDrawablePadding = dp(2)
        b.minWidth = 0
        b.minimumWidth = 0
        b.minHeight = 0
        b.minimumHeight = 0
        b.setOnClickListener { click() }
        return b
    }

    /**
     * زر السرعة: حباية صغيرة في نص الشاشة، مش مستطيل بعرضها. حشوة 7 رأسيًا و16 أفقيًا،
     * نصف قطر 16، خلفية FBF3DE، ونص 12 ذهبي. مساحة اللمس 48.
     */
    private fun speedPill(parent: LinearLayout, click: () -> Unit): Button {
        val b = Button(this)
        b.text = speedLabel()
        b.contentDescription = b.text
        b.isAllCaps = false
        b.textSize = 12f
        b.setPadding(dp(16), dp(7), dp(16), dp(7))
        b.background = androidx.core.content.ContextCompat.getDrawable(this, R.drawable.bg_pill_cream)
        b.setTextColor(Tiles.color(this, R.attr.maatAccent2))
        b.minWidth = 0
        b.minimumWidth = 0
        b.minHeight = dp(48)
        b.minimumHeight = dp(48)
        b.tag = "player_speed"
        b.setOnClickListener { click() }
        val lp = LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT)
        lp.gravity = Gravity.CENTER_HORIZONTAL
        lp.topMargin = dp(12)
        parent.addView(b, lp)
        return b
    }

    private fun addButton(parent: LinearLayout, label: String, tag: String, click: () -> Unit): Button {
        val b = Button(this)
        b.setTextAppearance(R.style.Maat_Body)
        b.textSize = 20f
        b.background = androidx.core.content.ContextCompat.getDrawable(this, if (tag =="player_play") R.drawable.bg_tile_strong_ripple else R.drawable.bg_tile_ripple)
        b.setTextColor(Tiles.color(this, if (tag == "player_play") R.attr.maatOnAccent else R.attr.maatText))
        b.text = label
        b.contentDescription = label
        b.isAllCaps = false
        b.minHeight = dp(64)
        b.tag = tag
        b.setOnClickListener { click() }
        parent.addView(b, Tiles.lp(this, 12))
        return b
    }

    /** السطر بالأرقام للعين: «٧٠:٠٠». الشكل المسموع في timeWords. / The digit form for the eye; the spoken form is timeWords. */
    private fun clock(totalSeconds: Int): String =com.maat.legal.util.TimeText.clock(totalSeconds)

    private fun timeWords(totalSeconds: Int): String =com.maat.legal.util.TimeText.words(this, totalSeconds)

    /**
     * سطر الموضع: «الموضع ٠٠:٠٠ من ٠٠:٥١» بالأرقام للعين، ونفس السطر بالكلام لقارئ الشاشة.
     * الرقم معزول في اتجاهه من TimeText، فما بيتقلبش جوه سطر عربي.
     */
    private fun positionLine(ms: Int): Pair<String, String> =
        getString(R.string.player_position, clock(ms / 1000), clock(durationSeconds)) to
            getString(R.string.player_position, timeWords(ms / 1000), timeWords(durationSeconds))

    private fun speedLabel(): String {
        val shown = when (speed) {
            1.5f -> (1).toArabicDigits() + "٫" + (5).toArabicDigits()
            2f -> (2).toArabicDigits()
            else -> (1).toArabicDigits()
        }
        return getString(R.string.player_speed, getString(R.string.player_speed_x, shown))
    }

    private fun ensurePlayer(): MediaPlayer? {
        player?.let { return it }
        val f = file ?: return null
        return try {
            val p = MediaPlayer()
            // Speech through the media path at full bandwidth. The voice-communication usage would
            // send playback through the call chain, which band-limits it and is what makes a
            // lecture sound muffled even when the recording is clean.
            p.setAudioAttributes(
                android.media.AudioAttributes.Builder()
                    .setUsage(android.media.AudioAttributes.USAGE_MEDIA)
                    .setContentType(android.media.AudioAttributes.CONTENT_TYPE_SPEECH)
                    .build()
            )
            p.setDataSource(f.absolutePath)
            p.prepare()
            p.playbackParams = android.media.PlaybackParams().setSpeed(speed).setPitch(1f)
            p.setOnCompletionListener {
                playButton.text = getString(R.string.player_play)
                playButton.contentDescription = playButton.text
                say(getString(R.string.player_done))
                main.removeCallbacks(ticker)
                updatePosition()
            }
            player = p
            p
        } catch (e: Throwable) {
            say(getString(R.string.player_failed))
            null
        }
    }

    private fun togglePlay() {
        val p = ensurePlayer() ?: return
        if (p.isPlaying) {
            p.pause()
            playButton.text = getString(R.string.player_play)
            say(getString(R.string.player_paused, timeWords(p.currentPosition / 1000)))
            main.removeCallbacks(ticker)
        } else {
            p.start()
            playButton.text = getString(R.string.player_pause)
            say(getString(R.string.player_playing))
            main.post(ticker)
        }
        playButton.contentDescription = playButton.text
        updatePosition()
    }

    private fun seekBy(deltaMillis: Int) {
        val p = player ?: return
        val target = (p.currentPosition + deltaMillis).coerceIn(0, maxOf(0, p.duration))
        p.seekTo(target)
        updatePosition()
        say(getString(R.string.player_position, timeWords(target / 1000), timeWords(durationSeconds)))
    }

    private fun cycleSpeed() {
        speed = when (speed) {
            1f -> 1.5f
            1.5f -> 2f
            else -> 1f
        }
        try { player?.playbackParams =android.media.PlaybackParams().setSpeed(speed).setPitch(1f) } catch (e: Throwable) { }
        speedButton.text = speedLabel()
        speedButton.contentDescription = speedButton.text
        say(speedButton.text.toString())
    }

    private fun updatePosition() {
        val ms = player?.currentPosition ?: 0
        positionLine(ms).let { positionText.text = it.first; positionText.contentDescription =it.second }
        val fraction = if (durationSeconds > 0) (ms / 1000f / durationSeconds).coerceIn(0f, 1f) else 0f
        if (::wave.isInitialized) wave.progress = fraction
    }

    private fun say(s: String) { status.text = s; status.visibility = if (s.isBlank()) View.GONE else View.VISIBLE }

    override fun onPause() {
        super.onPause()
        try { player?.pause() } catch (e: Throwable) { }
        main.removeCallbacks(ticker)
        if (::playButton.isInitialized) {
            playButton.text = getString(R.string.player_play)
            playButton.contentDescription = playButton.text
        }
    }

    override fun onDestroy() {
        main.removeCallbacks(ticker)
        try { player?.release() } catch (e: Throwable) { }
        player = null
        super.onDestroy()
    }

    companion object {
        /** كل قد إيه الموجة بتتحرك. / How often the wave moves. */
        internal const val WAVE_TICK_MS = 200L
        const val EXTRA_FILE = "lecture_file"
        const val EXTRA_TITLE = "lecture_title"
        const val EXTRA_DURATION = "lecture_duration"
    }
}
