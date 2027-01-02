package app.etsprivate.demo

import app.etsprivate.ets.SignetsActivityOccurrence
import app.etsprivate.ets.SignetsCourse
import app.etsprivate.ets.SignetsCourseHoraire
import app.etsprivate.ets.SignetsCourseSummary
import app.etsprivate.ets.SignetsProfile
import app.etsprivate.ets.SignetsProgram
import app.etsprivate.ets.SignetsSession
import app.etsprivate.mail.MailBody
import app.etsprivate.mail.MailFolderInfo
import app.etsprivate.mail.MailMessage
import app.etsprivate.platform.PlatformContext
import kotlin.concurrent.Volatile

interface DemoAnswers {
    val email: String
    fun sessions(): List<SignetsSession>
    fun profile(): SignetsProfile
    fun courses(): List<SignetsCourse>
    fun programs(): List<SignetsProgram>
    fun activities(startDate: String, endDate: String): List<SignetsActivityOccurrence>
    fun summary(acronym: String): SignetsCourseSummary?
    fun horaire(prefix: String): List<SignetsCourseHoraire>

    fun moodle(function: String, arguments: Map<String, String>): String

    fun folders(): List<MailFolderInfo>
    fun messages(folder: String): List<MailMessage>
    fun body(uid: Long): MailBody
}

object DemoState {
    @Volatile
    var answers: DemoAnswers? = null

    var available: Boolean = false

    var start: ((PlatformContext) -> Unit)? = null

    var stop: ((PlatformContext) -> Unit)? = null
}
