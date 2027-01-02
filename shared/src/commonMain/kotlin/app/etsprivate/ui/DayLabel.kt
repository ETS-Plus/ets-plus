package app.etsprivate.ui

import androidx.compose.runtime.Composable
import app.etsprivate.platform.isFrench
import app.etsprivate.res.R
import app.etsprivate.res.stringResource
import app.etsprivate.time.formatDate
import app.etsprivate.time.localToday
import kotlinx.datetime.LocalDate
import kotlinx.datetime.daysUntil

@Composable
fun dayLabel(day: LocalDate, pattern: String): String = when (localToday().daysUntil(day)) {
    0 -> stringResource(R.string.ets_today)
    1 -> stringResource(R.string.ets_tomorrow)
    else -> formatDate(day, pattern, isFrench())
}
