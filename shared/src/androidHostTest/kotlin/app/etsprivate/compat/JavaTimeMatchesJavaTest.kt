package app.etsprivate.compat

import kotlin.random.Random
import kotlin.test.Test
import kotlin.test.assertEquals

class JavaTimeMatchesJavaTest {
    private val fields = listOf(
        Calendar.YEAR to java.util.Calendar.YEAR, Calendar.MONTH to java.util.Calendar.MONTH,
        Calendar.DAY_OF_MONTH to java.util.Calendar.DAY_OF_MONTH, Calendar.DAY_OF_YEAR to java.util.Calendar.DAY_OF_YEAR,
        Calendar.DAY_OF_WEEK to java.util.Calendar.DAY_OF_WEEK, Calendar.HOUR_OF_DAY to java.util.Calendar.HOUR_OF_DAY,
        Calendar.MINUTE to java.util.Calendar.MINUTE, Calendar.SECOND to java.util.Calendar.SECOND,
        Calendar.WEEK_OF_YEAR to java.util.Calendar.WEEK_OF_YEAR,
    )

    @Test
    fun random_moves_match() {
        val zone = java.util.TimeZone.getTimeZone("America/Montreal")
        java.util.TimeZone.setDefault(zone)
        val r = Random(42)
        repeat(20000) { round ->
            val start = 1_600_000_000_000L + r.nextLong(400_000_000_000L)
            val ours = Calendar.getInstance().apply { timeInMillis = start; firstDayOfWeek = Calendar.SUNDAY; minimalDaysInFirstWeek = 1 }
            val real = java.util.Calendar.getInstance(zone).apply { timeInMillis = start; firstDayOfWeek = java.util.Calendar.SUNDAY; minimalDaysInFirstWeek = 1 }
            val log = StringBuilder("start=$start ")
            repeat(4) {
                val (f, jf) = listOf(
                    Calendar.YEAR to java.util.Calendar.YEAR, Calendar.MONTH to java.util.Calendar.MONTH,
                    Calendar.DAY_OF_MONTH to java.util.Calendar.DAY_OF_MONTH, Calendar.DAY_OF_YEAR to java.util.Calendar.DAY_OF_YEAR,
                    Calendar.WEEK_OF_YEAR to java.util.Calendar.WEEK_OF_YEAR, Calendar.HOUR_OF_DAY to java.util.Calendar.HOUR_OF_DAY,
                    Calendar.MINUTE to java.util.Calendar.MINUTE,
                ).random(r)
                if (r.nextBoolean()) {
                    val amount = r.nextInt(-40, 40)
                    ours.add(f, amount); real.add(jf, amount); log.append("add($f,$amount) ")
                } else if (f != Calendar.WEEK_OF_YEAR && f != Calendar.YEAR) {
                    val value = when (f) {
                        Calendar.MONTH -> r.nextInt(-2, 14)
                        Calendar.DAY_OF_MONTH -> r.nextInt(0, 32)
                        Calendar.DAY_OF_YEAR -> r.nextInt(1, 366)
                        else -> r.nextInt(0, 24)
                    }
                    ours.set(f, value); real.set(jf, value); log.append("set($f,$value) ")
                }
            }
            assertEquals(real.timeInMillis, ours.timeInMillis, "round $round $log")
            fields.forEach { (f, jf) -> assertEquals(real.get(jf), ours.get(f), "round $round field $f") }
        }
    }

    @Test
    fun formats_and_parses_like_java() {
        java.util.TimeZone.setDefault(java.util.TimeZone.getTimeZone("America/Montreal"))
        val millis = 1_791_221_407_000L
        for (p in listOf("yyyy-MM-dd", "yyyy-MM-dd HH:mm", "yyyy-MM-dd'T'HH:mm:ss", "HH:mm", "d MMMM yyyy", "MMMM yyyy", "EEEE d MMMM", "LLLL", "LLLL yyyy")) {
            assertEquals(
                java.text.SimpleDateFormat(p, java.util.Locale.FRENCH).format(java.util.Date(millis)),
                SimpleDateFormat(p, Locale.FRENCH).format(Date(millis)), p,
            )
            assertEquals(
                java.text.SimpleDateFormat(p, java.util.Locale.ENGLISH).format(java.util.Date(millis)),
                SimpleDateFormat(p, Locale.ENGLISH).format(Date(millis)), p,
            )
        }
        for ((p, text) in listOf("yyyy-MM-dd" to "2026-09-02 00:00:00", "yyyy-MM-dd HH:mm:ss" to "2026-09-02 13:05:09", "yyyy-MM-dd'T'HH:mm:ss" to "2026-10-05T13:30:07")) {
            assertEquals(java.text.SimpleDateFormat(p, java.util.Locale.US).parse(text)!!.time, SimpleDateFormat(p, Locale.US).parse(text)!!.time, text)
        }
    }
}
