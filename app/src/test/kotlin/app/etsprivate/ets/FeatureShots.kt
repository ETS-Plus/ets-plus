package app.etsprivate.ets

import androidx.compose.foundation.verticalScroll
import app.etsprivate.shots.ShotTest
import org.junit.Test
import org.robolectric.annotation.Config

class FeatureShots : ShotTest() {
    @Config(qualifiers = "+fr")
    @Test fun gradeNeeded() {
        fun eval(title: String, mark: Double?, weight: Double) =
            SignetsEvaluation(title, mark, 100.0, weight, mark?.minus(6), null, null, null, mark != null, false, "", null)
        val course = SignetsCourse("LOG121", "Conception orientée objet", "01", "H2027", "4", null)
        val marks = listOf(eval("Examen intra", 78.0, 30.0), eval("Laboratoire 1", 85.0, 15.0), eval("Examen final", null, 35.0))
        val summary = SignetsCourseSummary(36.2, 80.3, 45.0, 33.5, null, null, null, marks)
        shot("grade_needed_fr") { CourseDetailScreen(course, summary, onBack = {}) }
    }

    private fun hours() = (0L..7L).joinToString(",", """{"locations":[{"weeks":[""", "]}]}") {
        """{"Monday":{"date":"${java.time.LocalDate.now().plusDays(it)}","times":{"hours":[{"from":"8:30am","to":"10pm"}]}}}"""
    }

    private fun kept(key: String, text: String) { app.etsprivate.cache.MemoryCache.put(key, text) }

    @Config(qualifiers = "+fr")
    @Test fun services() = shot("services_fr") { androidx.compose.foundation.layout.Column(androidx.compose.ui.Modifier.verticalScroll(androidx.compose.foundation.rememberScrollState())) { ExternalListContent {} } }

    @Config(qualifiers = "+fr")
    @Test fun clubs() { kept("ets/clubs", CLUBS); shot("clubs_fr") { ClubsScreen(true) {} } }

    @Config(qualifiers = "+fr")
    @Test fun library() {
        kept("ets/library/hours", hours()); shot("library_fr") { LibraryScreen(true) {} }
    }
}

private const val CLUBS = """{"results":[
    {"title":"ApplETS","description":"Des applications mobiles.","url":"https://www.etsmtl.ca/clubs/applets","champs":["Informatique"],"categories":["Science et ingénierie"]},
    {"title":"Capra","description":"Des robots de sauvetage.","url":"https://www.etsmtl.ca/clubs/capra","champs":["Robotique","Compétition"],"categories":["Science et ingénierie"]}]}"""
