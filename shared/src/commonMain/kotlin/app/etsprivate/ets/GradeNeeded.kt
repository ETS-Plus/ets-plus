package app.etsprivate.ets

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import app.etsprivate.platform.prefs
import app.etsprivate.res.R
import app.etsprivate.res.stringResource
import app.etsprivate.ui.groupColor
import app.etsprivate.ui.platform.platformContext
import app.etsprivate.ui.theme.AppShapes
import app.etsprivate.ui.theme.Spacing
import kotlin.math.ceil
import kotlin.math.floor
import kotlin.math.roundToInt

class GradeStanding(val earned: Double, val left: Double) {
    fun needed(target: Int): Double = (target - earned) / left * 100

    val best: Double get() = earned + left
}

fun gradeStanding(summary: SignetsCourseSummary): GradeStanding? {
    val marked = summary.evaluations.filter { !it.ignored && it.weightedGrade != null }

    val left = 100 - marked.sumOf { it.weight }
    return if (marked.isEmpty() || left < 0.5) null else GradeStanding(marked.sumOf { it.weightedGrade!! }, left)
}

@Composable
fun GradeNeededCard(course: SignetsCourse, summary: SignetsCourseSummary, modifier: Modifier = Modifier) {
    val standing = remember(summary) { gradeStanding(summary) } ?: return
    val prefs = platformContext().prefs("ets_ui")
    val key = "grade_target_${summaryKey(course)}"
    var target by remember(key) {
        val now = (standing.earned / (100 - standing.left) * 100).roundToInt()
        mutableIntStateOf(prefs.getString(key, null)?.toIntOrNull() ?: now.coerceIn(TARGETS))
    }
    val needed = standing.needed(target)
    Column(
        modifier = modifier.fillMaxWidth().clip(AppShapes.card).background(groupColor).padding(horizontal = 20.dp, vertical = Spacing.oneHalf),
    ) {
        Text(stringResource(R.string.grades_for_final, target), style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
        Text(
            when {
                needed <= 0 -> stringResource(R.string.grades_target_reached)

                needed > 100 -> stringResource(R.string.grades_target_too_high, floor(standing.best).toInt())
                else -> stringResource(R.string.grades_target_needed, ceil(needed - 1e-6).toInt(), standing.left.roundToInt())
            },
            style = MaterialTheme.typography.titleMedium,
            modifier = Modifier.padding(top = Spacing.quarter),
        )
        val label = stringResource(R.string.grades_target)
        Slider(
            value = target.toFloat(),
            onValueChange = { target = it.roundToInt() },
            onValueChangeFinished = { prefs.putString(key, target.toString()) },
            valueRange = TARGETS.first.toFloat()..TARGETS.last.toFloat(),
            modifier = Modifier.semantics { contentDescription = label },
        )
    }
}

private val TARGETS = 50..100
