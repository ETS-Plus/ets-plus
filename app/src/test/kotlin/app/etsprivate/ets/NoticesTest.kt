package app.etsprivate.ets

import androidx.test.core.app.ApplicationProvider
import android.content.Context
import app.etsprivate.cache.MemoryCache
import app.etsprivate.cache.TextCache
import app.etsprivate.json.JSONArray
import app.etsprivate.json.JSONObject
import app.etsprivate.time.localDateTimeOf
import app.etsprivate.time.startOfDay
import java.time.LocalDate
import kotlinx.datetime.LocalDate as KDate
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36], qualifiers = "en")
class NoticesTest {
    private val context = ApplicationProvider.getApplicationContext<Context>()
    private val today = LocalDate.now()
    private val course = SignetsCourse("LOG121", "Conception orientée objet", "01", "H2027", "4", null)
    private val session = SignetsSession("H2027", "Hiver 2027", today.minusDays(60).toString(), today.plusDays(60).toString())
    private val exam = today.plusDays(20).toString()

    private fun evaluation(title: String, date: String?) =
        SignetsEvaluation(title, null, 100.0, 20.0, null, null, null, null, false, false, "", date)

    private fun lesson(day: String, start: String, end: String, room: String = "B-1200") =
        SignetsActivityOccurrence("LOG121-01", "Conception", "Cours", room, "$day $start:00", "$day $end:00")

    private fun keep(evaluations: List<SignetsEvaluation>, classes: List<SignetsActivityOccurrence>) {
        val data = EtsData(SignetsProfile("", "", "", "", ""), emptyList(), listOf(session), listOf(course), session, emptyList())
        TextCache.write("ets/home", data.encode())
        TextCache.write("ets/elementsEvaluation/${summaryKey(course)}", encodeSummary(SignetsCourseSummary(null, null, 100.0, null, null, null, null, evaluations)))
        TextCache.write(sessionActivitiesKey(session), JSONArray(classes.map { it.toJson() }).toString())
    }

    @Before fun start() {
        MemoryCache.clear("ets/")
        NoticeKind.entries.forEach { Notices.setOn(context, it, it.onAtFirst) }

        val one = JSONObject().put("acronym", "LOG121").put("date", exam).put("start", "13:30").put("end", "16:30")
        context.getSharedPreferences("final_exams", Context.MODE_PRIVATE).edit()
            .putString("json", JSONObject().put("url", "x").put("session", "H2027").put("final", true).put("exams", JSONArray().put(one)).toString()).commit()
    }

    private fun at(notice: Notice) = localDateTimeOf(notice.at).toString().take(16)

    @Test fun `a final the teacher never listed still comes up, with its hour`() {
        val coming = upcoming(context, listOf(course), emptyMap(), 30)
        assertEquals(listOf("Final" to "13:30"), coming.map { it.title to it.start })
        val listed = mapOf(summaryKey(course) to SignetsCourseSummary(null, null, 100.0, null, null, null, null, listOf(evaluation("Examen final", null))))
        assertEquals(listOf("Examen final" to exam), upcoming(context, listOf(course), listed, 30).map { it.title to it.iso })
    }

    @Test fun `an exam is told a week and a day before, an assignment only when asked`() {
        keep(listOf(evaluation("Devoir 1", today.plusDays(5).toString())), emptyList())
        assertEquals(
            listOf("${today.plusDays(13)}T17:00", "${today.plusDays(19)}T17:00"),
            Notices.plan(context).map(::at),
        )
        Notices.setOn(context, NoticeKind.DUE, true)
        assertEquals("${today.plusDays(4)}T17:00", at(Notices.plan(context).first()))
    }

    @Test fun `the next class is told half an hour before`() {
        keep(emptyList(), listOf(lesson(today.plusDays(1).toString(), "09:00", "12:00")))
        Notices.setOn(context, NoticeKind.NEXT_CLASS, true)
        assertEquals("${today.plusDays(1)}T08:30", at(Notices.plan(context).first()))
    }

    @Test fun `a class that moved, left or changed room is told, a dropped course is not`() {
        val monday = lesson("2027-02-01", "09:00", "12:00")
        val next = lesson("2027-02-08", "09:00", "12:00")
        val now = "2027-01-20 10:00"
        fun kinds(after: List<SignetsActivityOccurrence>) = ClassWatch.changes(listOf(monday, next), after, now).map { it.before?.start?.take(10) to it.after?.start?.take(10) }
        assertEquals(emptyList<Any>(), kinds(listOf(monday, next)))
        assertEquals(listOf("2027-02-08" to null), kinds(listOf(monday)))
        assertEquals(listOf("2027-02-08" to "2027-02-10"), kinds(listOf(monday, lesson("2027-02-10", "09:00", "12:00"))))
        assertEquals(listOf("2027-02-08" to "2027-02-08"), kinds(listOf(monday, next.copy(location = "A-1300"))))
        assertEquals(emptyList<Any>(), kinds(emptyList()))

        assertEquals(emptyList<Any>(), ClassWatch.changes(listOf(monday, next), listOf(next), "2027-02-02 10:00"))
    }

    @Test fun `the last day to cancel a fee is read from what the page says`() {
        val from = KDate(2027, 1, 20)
        assertEquals("2027-02-15", lastDayIn("Annulation permise du 4 janvier 2027 au 15 février 2027", from))
        assertEquals("2027-02-15", lastDayIn("Annulation permise jusqu'au 15 février", from))
        assertEquals("2027-02-15", lastDayIn("Annulation permise du 2027-01-04 au 2027-02-15", from))
        assertEquals(null, lastDayIn("Annulation permise", from))
    }

    @Test fun `a weekly date keeps the break week and goes one at a time or all at once`() {
        GradeDates.saveWeekly(context, GradeDates.Extra("x", "Étude", "2027-02-01"), "2027-03-01")
        fun days() = GradeDates.extras(context).map { it.date }.sorted()
        assertEquals(listOf("2027-02-01", "2027-02-08", "2027-02-15", "2027-02-22", "2027-03-01"), days())
        val one = GradeDates.extras(context).first { it.date == "2027-02-15" }
        GradeDates.removeExtra(context, one.id)
        assertEquals(4, days().size)
        GradeDates.removeSeries(context, one.series!!)
        assertEquals(emptyList<String>(), days())
    }
}
