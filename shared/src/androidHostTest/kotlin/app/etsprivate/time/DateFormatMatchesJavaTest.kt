package app.etsprivate.time

import kotlinx.datetime.LocalDateTime
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Locale
import kotlin.test.Test
import kotlin.test.assertEquals

class DateFormatMatchesJavaTest {
    @Test
    fun every_month_and_weekday() {
        val patterns = listOf("EEEE d MMMM", "EEE d MMM", "MMMM yyyy", "EEE", "d MMMM yyyy", "EEEE, d MMMM")
        for ((locale, french) in listOf(Locale.FRENCH to true, Locale.ENGLISH to false)) {
            for (month in 1..12) for (day in listOf(1, 6, 11, 16, 21, 25, 28)) {
                val t = LocalDateTime(2026, month, day, 9, 5, 0)
                val cal = Calendar.getInstance().apply { clear(); set(2026, month - 1, day, 9, 5, 0) }
                for (p in patterns) {
                    assertEquals(SimpleDateFormat(p, locale).format(cal.time), formatDate(t, p, french), "$p $locale $t")
                }
            }
        }
    }
}
