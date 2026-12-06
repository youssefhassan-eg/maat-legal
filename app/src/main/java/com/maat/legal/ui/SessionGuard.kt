package com.maat.legal.ui

/**
 * "A session" is one stretch of use. When the app has been out of sight for longer than [LIMIT_MS]
 * and the person comes back, the app opens on the home screen instead of the last screen they were
 * on. Inside a session, the back arrow retraces the screens they opened, one by one.
 */
object SessionGuard {
    /** How long the app may be away before the next return starts a new session. */
    const val LIMIT_MS = 60 * 1000L

    private const val PREFS = "maat_session"
    private const val KEY_HOME = "leave_goes_home"

    /** True when leaving the app for a minute or more sends the person home (the default). */
    fun goesHome(ctx: android.content.Context): Boolean =
        ctx.getSharedPreferences(PREFS, android.content.Context.MODE_PRIVATE).getBoolean(KEY_HOME, true)

    fun setGoesHome(ctx: android.content.Context, home: Boolean) {
        ctx.getSharedPreferences(PREFS, android.content.Context.MODE_PRIVATE).edit().putBoolean(KEY_HOME, home).apply()
        enabled = home
    }

    /** Loaded once at start and kept in step by [setGoesHome]. */
    @Volatile var enabled = true

    @Volatile private var backgroundedAt = 0L
    @Volatile private var pendingHome = false
    /** Test hook: the clock. */
    @Volatile var now: () -> Long = { System.currentTimeMillis() }

    fun appWentToBackground() { backgroundedAt = now() }

    fun appCameToForeground() {
        if (enabled && backgroundedAt != 0L && now() - backgroundedAt > LIMIT_MS) pendingHome = true
        backgroundedAt = 0L
    }

    /** True once per long absence. The screen that sees it sends the person home. */
    fun consumeHomeRequest(): Boolean {
        val p = pendingHome
        pendingHome = false
        return p
    }

    fun reset() { enabled = true; backgroundedAt = 0L; pendingHome = false; now = { System.currentTimeMillis() } }
}
