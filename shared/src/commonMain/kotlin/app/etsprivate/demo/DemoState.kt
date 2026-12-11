package app.etsprivate.demo

import app.etsprivate.ets.SignetsActivityOccurrence
import app.etsprivate.ets.SignetsCourse
import app.etsprivate.ets.SignetsCourseHoraire
import app.etsprivate.ets.SignetsCourseSummary
import app.etsprivate.ets.SignetsProfile
import app.etsprivate.ets.SignetsProgram
import app.etsprivate.ets.SignetsScheduleActivity
import app.etsprivate.ets.SignetsSession
import app.etsprivate.mail.MailBody
import app.etsprivate.mail.MailFolderInfo
import app.etsprivate.mail.MailMessage

interface DemoAnswers {
    val email: String
    fun sessions(): List<SignetsSession>
    fun profile(): SignetsProfile
    fun courses(): List<SignetsCourse>
    fun programs(): List<SignetsProgram>
    fun schedule(): List<SignetsScheduleActivity>
    fun activities(startDate: String, endDate: String): List<SignetsActivityOccurrence>
    fun summary(acronym: String): SignetsCourseSummary?
    fun horaire(prefix: String): List<SignetsCourseHoraire>

    fun folders(): List<MailFolderInfo>
    fun messages(folder: String): List<MailMessage>
    fun body(uid: Long): MailBody
}

object DemoState {
    @kotlin.concurrent.Volatile
    var answers: DemoAnswers? = null

    var available: Boolean = false

    var start: ((app.etsprivate.platform.PlatformContext) -> Unit)? = null

    var stop: ((app.etsprivate.platform.PlatformContext) -> Unit)? = null
}
