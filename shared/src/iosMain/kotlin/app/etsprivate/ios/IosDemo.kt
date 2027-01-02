package app.etsprivate.ios

import app.etsprivate.auth.TokenStore
import app.etsprivate.cache.TextCache
import app.etsprivate.cache.MemoryCache
import app.etsprivate.demo.DemoAnswersData
import app.etsprivate.demo.DemoState
import app.etsprivate.platform.PlatformContext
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
        context.prefs(PREFS).putBoolean(KEY_ON, true)
        context.prefs(PREFS).putString(KEY_SHARES_BEFORE, shares.getString("people", null))
        shares.putString("people", DemoAnswersData.classmates())
        DemoState.answers = DemoAnswersData
        TokenStore.changed()
    }

    private fun stop(context: PlatformContext) {
        if (DemoState.answers == null) return
        DemoState.answers = null
        val before = context.prefs(PREFS).getString(KEY_SHARES_BEFORE, null)
        context.prefs("schedule_shares").putString("people", before ?: "[]")
        context.prefs(PREFS).clear()
        MemoryCache.clear()
        TextCache.clear()
    }
}
