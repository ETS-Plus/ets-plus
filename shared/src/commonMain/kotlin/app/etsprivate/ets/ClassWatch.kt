package app.etsprivate.ets

import app.etsprivate.cache.MemoryCache
import app.etsprivate.cache.TextCache
import app.etsprivate.cache.mapObjects
import app.etsprivate.json.JSONArray
import app.etsprivate.platform.PlatformContext
import app.etsprivate.platform.isFrench
import app.etsprivate.platform.prefs
import app.etsprivate.res.R
import app.etsprivate.res.getString
import app.etsprivate.time.formatDate
import app.etsprivate.time.parseIsoDate
import app.etsprivate.ui.Clock

object ClassWatch {
    private const val PREFS = "class_watch"

    class Change(val before: SignetsActivityOccurrence?, val after: SignetsActivityOccurrence?)

    suspend fun check(context: PlatformContext) {
        val store = context.prefs(PREFS)

        if (!Notices.on(context, NoticeKind.CLASS_CHANGES)) return store.clear()
        val (token, session) = etsSession(context) ?: return
        val now = SignetsApi(token).getActivitiesBetween(session.shortName, session.startDate.take(10), session.endDate.take(10))
        if (now.isEmpty()) return
        val raw = JSONArray(now.map { it.toJson() }).toString()
        TextCache.write(sessionActivitiesKey(session), raw)
        MemoryCache.put(sessionActivitiesKey(session), now)
        val before = store.getString(session.shortName, null)
            ?.let { runCatching { JSONArray(it).mapObjects { o -> activityFromJson(o) } }.getOrNull() }
        store.clear()
        store.putString(session.shortName, raw)
        if (before == null) return
        val changes = changes(before, now, nowMinute())

        if (changes.size > 3) {
            Notices.show(
                context,
                Notice(
                    NoticeKind.CLASS_CHANGES, "classes", context.getString(R.string.notice_schedule_changed),
                    changes.mapNotNull { (it.after ?: it.before)?.acronym }.distinct().joinToString(", "),
                ),
            )
        } else {
            changes.forEach { Notices.show(context, tell(context, it)) }
        }
    }

    private fun tell(context: PlatformContext, change: Change): Notice {
        val (before, after) = change.before to change.after
        val subject = checkNotNull(after ?: before)
        val title = when {
            after == null -> R.string.notice_class_cancelled
            before == null -> R.string.notice_class_added
            before.start == after.start && before.end == after.end -> R.string.notice_class_room
            else -> R.string.notice_class_moved
        }
        return Notice(
            NoticeKind.CLASS_CHANGES, "class-change|${subject.courseGroup}|${subject.start}",
            context.getString(title, subject.courseGroup),
            listOfNotNull(before?.let { place(context, it) }, after?.let { place(context, it) }).joinToString(" → "),
        )
    }

    private fun place(context: PlatformContext, c: SignetsActivityOccurrence): String {
        val day = parseIsoDate(c.start)?.let { formatDate(it, "EEE d MMM", isFrench()) } ?: c.start.take(10)
        return listOf("$day ${Clock.hhmm(context, c.start.signetsHour())}", c.location).filter { it.isNotBlank() }.joinToString(", ")
    }

    fun changes(before: List<SignetsActivityOccurrence>, after: List<SignetsActivityOccurrence>, now: String): List<Change> {
        fun coming(list: List<SignetsActivityOccurrence>) = list.filter { it.start.signetsMinute() > now }.groupBy { it.courseGroup }
        val old = coming(before)
        val new = coming(after)
        return old.keys.intersect(new.keys).flatMap { group ->
            val gone = old.getValue(group) - new.getValue(group).toSet()
            val come = (new.getValue(group) - old.getValue(group).toSet()).toMutableList()
            gone.sortedBy { it.start }.map { was ->
                val match = come.firstOrNull { it.start == was.start } ?: come.filter { it.activityName == was.activityName }.minByOrNull { it.start }
                match?.let { come.remove(it) }
                Change(was, match)
            } + come.map { Change(null, it) }
        }
    }
}
