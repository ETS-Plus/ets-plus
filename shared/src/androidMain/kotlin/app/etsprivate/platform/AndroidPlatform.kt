package app.etsprivate.platform

import android.annotation.SuppressLint
import android.content.Context

@SuppressLint("StaticFieldLeak")
object AndroidPlatform {
    @Volatile
    private var app: Context? = null

    fun init(context: Context) {
        if (app == null) app = context.applicationContext
    }

    val context: Context
        get() = app ?: error("AndroidPlatform.init was not called")
}
