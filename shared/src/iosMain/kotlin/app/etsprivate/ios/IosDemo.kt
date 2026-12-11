package app.etsprivate.ios

import app.etsprivate.demo.DemoAnswersData
import app.etsprivate.demo.DemoState
import app.etsprivate.platform.PlatformContext
import app.etsprivate.platform.edit
import app.etsprivate.platform.prefs

object IosDemo {
    private const val PREFS = "demo"
    private const val KEY_ON = "on"
    private const val KEY_SHARES_BEFORE = "shares_before"

    fun install(context: PlatformContext) {
        DemoState.available = true
        DemoState.start = { start(it) }
        DemoState.stop = { stop(it) }
        if (context.prefs(PREFS).getBoolean(KEY_ON, false)) DemoState.answers = DemoAnswersData
    }

    private fun start(context: PlatformContext) {
        val shares = context.prefs("schedule_shares")
        context.prefs(PREFS).edit()
            .putBoolean(KEY_ON, true)
            .putString(KEY_SHARES_BEFORE, shares.getString("people", null))
            .apply()
        shares.edit().putString("people", DemoAnswersData.classmates()).apply()
        DemoState.answers = DemoAnswersData
        app.etsprivate.auth.TokenStore.changed()
    }

    private fun stop(context: PlatformContext) {
        if (DemoState.answers == null) return
        DemoState.answers = null
        val before = context.prefs(PREFS).getString(KEY_SHARES_BEFORE, null)
        context.prefs("schedule_shares").edit().putString("people", before ?: "[]").apply()
        context.prefs(PREFS).edit().clear().apply()
        app.etsprivate.cache.MemoryCache.clear()
        app.etsprivate.cache.DiskCache.clear(context)
    }
}
