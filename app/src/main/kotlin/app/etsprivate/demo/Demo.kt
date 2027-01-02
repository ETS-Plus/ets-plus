package app.etsprivate.demo

import android.content.Context
import app.etsprivate.BuildConfig
import app.etsprivate.auth.TokenStore
import app.etsprivate.cache.TextCache
import app.etsprivate.cache.MemoryCache

interface DemoSource : DemoAnswers {
    fun seed(context: Context)
}

object Demo {
    private const val PREFS = "demo"
    private const val KEY_ON = "on"
    private const val KEY_SHARES_BEFORE = "shares_before"

    @Volatile private var on = false
        set(value) {
            field = value
            DemoState.answers = if (value) data else null
        }

    private val data: DemoSource? by lazy {
        if (!BuildConfig.STORE_BUILD) return@lazy null
        runCatching { Class.forName("app.etsprivate.demo.DemoData").getDeclaredField("INSTANCE").get(null) as DemoSource }.getOrNull()
    }

    val source: DemoSource? get() = if (on) data else null

    val available: Boolean get() = data != null

    init {
        DemoState.stop = { stop(it) }
        DemoState.start = { start(it) }
        DemoState.available = available
    }

    fun restore(context: Context) {
        on = available && prefs(context).getBoolean(KEY_ON, false)
    }

    fun start(context: Context) {
        val demo = data ?: return

        val shares = context.getSharedPreferences("schedule_shares", Context.MODE_PRIVATE)
        prefs(context).edit()
            .putBoolean(KEY_ON, true)
            .putString(KEY_SHARES_BEFORE, shares.getString("people", null))
            .apply()
        on = true
        demo.seed(context)
        TokenStore.changed()
    }

    fun stop(context: Context) {
        if (!on) return
        on = false
        val before = prefs(context).getString(KEY_SHARES_BEFORE, null)
        context.getSharedPreferences("schedule_shares", Context.MODE_PRIVATE).edit().putString("people", before ?: "[]").apply()
        prefs(context).edit().clear().apply()
        MemoryCache.clear()
        TextCache.clear()
    }

    private fun prefs(context: Context) = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
}
