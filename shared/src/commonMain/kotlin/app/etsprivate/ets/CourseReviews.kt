package app.etsprivate.ets

import app.etsprivate.cache.TextCache
import app.etsprivate.cache.mapObjects
import app.etsprivate.json.JSONArray
import app.etsprivate.json.JSONObject
import app.etsprivate.platform.PlatformContext

data class CourseReview(val acronym: String, val teacher: String, val start: String, val end: String, val done: Boolean)

object CourseReviews {
    private fun key(session: String) = "ets/reviews/$session"

    suspend fun check(context: PlatformContext) {
        if (!Notices.on(context, NoticeKind.COURSE_REVIEWS)) return
        val (token, session) = etsSession(context) ?: return
        val reviews = SignetsApi(token).getCourseReviews(session.shortName)
        TextCache.write(
            key(session.shortName),
            JSONArray(
                reviews.map {
                    JSONObject().put("acronym", it.acronym).put("teacher", it.teacher).put("start", it.start).put("end", it.end).put("done", it.done)
                },
            ).toString(),
        )
    }

    fun kept(session: String): List<CourseReview> = TextCache.read(key(session))?.let { raw ->
        runCatching {
            JSONArray(raw).mapObjects { CourseReview(it.optString("acronym"), it.optString("teacher"), it.optString("start"), it.optString("end"), it.optBoolean("done")) }
        }.getOrNull()
    }.orEmpty()
}
