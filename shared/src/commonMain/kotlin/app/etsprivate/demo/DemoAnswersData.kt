package app.etsprivate.demo

import app.etsprivate.compat.time.DayOfWeek
import app.etsprivate.compat.time.LocalDate
import app.etsprivate.ets.SharedSchedule
import app.etsprivate.ets.SignetsActivityOccurrence
import app.etsprivate.ets.SignetsCourse
import app.etsprivate.ets.SignetsCourseHoraire
import app.etsprivate.ets.SignetsCourseSummary
import app.etsprivate.ets.SignetsEvaluation
import app.etsprivate.ets.SignetsProfile
import app.etsprivate.ets.SignetsProgram
import app.etsprivate.ets.SignetsSession
import app.etsprivate.ets.SignetsTeacher
import app.etsprivate.ets.sharedClassesOf
import app.etsprivate.ets.toJson
import app.etsprivate.json.JSONArray
import app.etsprivate.json.JSONObject
import app.etsprivate.mail.MailAddress
import app.etsprivate.mail.MailAttachment
import app.etsprivate.mail.MailBody
import app.etsprivate.mail.MailFolderInfo
import app.etsprivate.mail.MailFolderRole
import app.etsprivate.mail.MailMessage
import app.etsprivate.time.nowMillis

object DemoAnswersData : DemoAnswers {
    override val email = "camille.tremblay.1@ens.etsmtl.ca"

    private val today = LocalDate.now()
    private val termCode: String
    private val termName: Pair<String, String>
    private val termStart: LocalDate
    private val termEnd: LocalDate
    init {
        val y = today.year
        when (today.monthValue) {
            in 1..4 -> { termCode = "H$y"; termName = "Hiver $y" to "Winter $y"; termStart = LocalDate.of(y, 1, 5); termEnd = LocalDate.of(y, 4, 24) }
            in 5..8 -> { termCode = "E$y"; termName = "Été $y" to "Summer $y"; termStart = LocalDate.of(y, 5, 4); termEnd = LocalDate.of(y, 8, 14) }
            else -> { termCode = "A$y"; termName = "Automne $y" to "Fall $y"; termStart = LocalDate.of(y, 8, 31); termEnd = LocalDate.of(y, 12, 18) }
        }
    }
    private fun day(offset: Long) = termStart.plusDays(offset).toString()

    private class Slot(val group: String, val title: String, val kind: String, val day: DayOfWeek, val start: String, val end: String, val room: String)

    private val mine = listOf(
        Slot("LOG121-01", "Conception orientée objet", "Activité de cours", DayOfWeek.MONDAY, "13:30", "17:00", "A-1302"),
        Slot("LOG121-01", "Conception orientée objet", "Laboratoire", DayOfWeek.WEDNESDAY, "08:30", "10:30", "A-3326"),
        Slot("MAT145-02", "Calcul pour l'ingénieur", "Activité de cours", DayOfWeek.TUESDAY, "08:30", "12:00", "B-0408"),
        Slot("MAT145-02", "Calcul pour l'ingénieur", "Travaux pratiques", DayOfWeek.THURSDAY, "13:30", "15:30", "B-1504"),
        Slot("LOG240-01", "Tests et maintenance", "Activité de cours", DayOfWeek.THURSDAY, "08:30", "12:00", "A-1600"),
        Slot("LOG240-01", "Tests et maintenance", "Laboratoire", DayOfWeek.FRIDAY, "13:30", "15:30", "A-3412"),
        Slot("COM110-04", "Méthodes de communication", "Activité de cours", DayOfWeek.WEDNESDAY, "13:30", "17:00", "E-1204"),
    )

    private val alexis = listOf(
        mine[0], mine[1], mine[2], mine[3],
        Slot("GTI100-01", "Réseaux de télécommunication", "Activité de cours", DayOfWeek.FRIDAY, "08:30", "12:00", "B-1302"),
    )
    private val sam = listOf(
        mine[0],
        Slot("LOG121-01", "Conception orientée objet", "Laboratoire", DayOfWeek.WEDNESDAY, "10:30", "12:30", "A-3326"),
        Slot("PHY332-01", "Électricité et magnétisme", "Activité de cours", DayOfWeek.TUESDAY, "13:30", "17:00", "B-0502"),
    )

    private fun occurrences(slots: List<Slot>, from: LocalDate, to: LocalDate): List<SignetsActivityOccurrence> {
        val out = mutableListOf<SignetsActivityOccurrence>()
        var date = maxOf(from, termStart)
        val last = minOf(to, termEnd)
        while (!date.isAfter(last)) {
            slots.filter { it.day == date.dayOfWeek }.forEach {
                out += SignetsActivityOccurrence(it.group, it.title, it.kind, it.room, "${date}T${it.start}:00", "${date}T${it.end}:00")
            }
            date = date.plusDays(1)
        }
        return out
    }

    override fun sessions() = listOf(SignetsSession(termCode, termName.first, termStart.toString(), termEnd.toString()))

    override fun profile() = SignetsProfile("Camille", "Tremblay", "TREC12345608", "AN12345", "0,00$")

    override fun courses() = listOf(
        SignetsCourse("LOG100", "Programmation et réseautique en génie logiciel", "01", "PREV", "3", "A"),
        SignetsCourse("MAT165", "Algèbre linéaire et analyse vectorielle", "03", "PREV", "4", "B+"),
        SignetsCourse("INF111", "Programmation orientée objet", "02", "PREV", "4", "A-"),
        SignetsCourse("LOG121", "Conception orientée objet", "01", termCode, "4", null),
        SignetsCourse("MAT145", "Calcul pour l'ingénieur", "02", termCode, "4", null),
        SignetsCourse("LOG240", "Tests et maintenance", "01", termCode, "3", null),
        SignetsCourse("COM110", "Méthodes de communication", "04", termCode, "3", null),
    ).map { if (it.session == "PREV") it.copy(session = previousTerm()) else it }

    private fun previousTerm(): String = when (termCode[0]) {
        'H' -> "A${today.year - 1}"
        'E' -> "H${today.year}"
        else -> "E${today.year}"
    }

    override fun programs() = listOf(
        SignetsProgram("Baccalauréat en génie logiciel", "7084", "3,62", "39", "54", "13", "0", "2", "actif"),
    )

    override fun activities(startDate: String, endDate: String) =
        occurrences(mine, LocalDate.parse(startDate.take(10)), LocalDate.parse(endDate.take(10)))

    private fun eval(title: String, mark: Double, outOf: Double, weight: Double, average: Double, median: Double, offset: Long): SignetsEvaluation {
        val date = day(offset)
        val out = date > today.toString()
        return SignetsEvaluation(
            title, if (out) null else mark, outOf, weight, if (out) null else average, if (out) null else 2.4,
            if (out) null else median, if (out) null else 78, !out, false, "", date,
        )
    }

    private fun summary(evaluations: List<SignetsEvaluation>): SignetsCourseSummary? {
        val marked = evaluations.filter { it.mark != null }
        if (marked.isEmpty()) return SignetsCourseSummary(null, null, 0.0, null, null, null, null, evaluations)
        val got = marked.sumOf { it.weightedGrade ?: 0.0 }
        val outOf = marked.sumOf { it.weight }
        val average = marked.sumOf { (it.passMark ?: 0.0) / it.outOf * it.weight }
        return SignetsCourseSummary(got, got / outOf * 100, outOf, average, 6.2, average * 1.02, 81, evaluations)
    }

    override fun summary(acronym: String): SignetsCourseSummary? = when (acronym) {
        "LOG121" -> summary(listOf(
            eval("Travail pratique 1", 18.5, 20.0, 10.0, 15.8, 16.0, 25),
            eval("Travail pratique 2", 17.0, 20.0, 10.0, 15.1, 15.5, 39),
            eval("Examen intra", 41.0, 50.0, 30.0, 34.2, 35.0, 45),
            eval("Travail pratique 3", 16.5, 20.0, 15.0, 15.0, 15.0, 81),
            eval("Examen final", 78.0, 100.0, 35.0, 68.0, 70.0, 101),
        ))
        "MAT145" -> summary(listOf(
            eval("Devoir 1", 9.0, 10.0, 5.0, 7.6, 8.0, 18),
            eval("Devoir 2", 8.5, 10.0, 5.0, 7.2, 7.5, 32),
            eval("Examen intra", 72.0, 100.0, 35.0, 64.0, 66.0, 44),
            eval("Devoir 3", 8.0, 10.0, 5.0, 7.0, 7.0, 74),
            eval("Examen final", 70.0, 100.0, 50.0, 62.0, 63.0, 106),
        ))
        "LOG240" -> summary(listOf(
            eval("Laboratoire 1", 19.0, 20.0, 10.0, 16.2, 16.5, 26),
            eval("Laboratoire 2", 17.5, 20.0, 10.0, 15.9, 16.0, 54),
            eval("Projet", 85.0, 100.0, 40.0, 78.0, 80.0, 95),
            eval("Examen final", 74.0, 100.0, 40.0, 66.0, 67.0, 102),
        ))
        "COM110" -> summary(listOf(
            eval("Exposé oral", 16.0, 20.0, 20.0, 15.2, 15.0, 37),
            eval("Rapport écrit", 80.0, 100.0, 40.0, 74.0, 75.0, 86),
            eval("Examen final", 76.0, 100.0, 40.0, 70.0, 71.0, 100),
        ))
        else -> null
    }

    private val teachers = mapOf(
        "LOG121" to SignetsTeacher("Gagnon", "Isabelle", "isabelle.gagnon@etsmtl.ca", "A-3480", "514 396-8800"),
        "MAT145" to SignetsTeacher("Roy", "Martin", "martin.roy@etsmtl.ca", "B-2512", "514 396-8800"),
        "LOG240" to SignetsTeacher("Côté", "Julie", "julie.cote@etsmtl.ca", "A-3602", "514 396-8800"),
        "COM110" to SignetsTeacher("Lavoie", "Nathalie", "nathalie.lavoie@etsmtl.ca", "E-2110", "514 396-8800"),
    )

    override fun horaire(prefix: String) = mine.filter { it.group.startsWith(prefix) }.map {
        val acronym = it.group.substringBefore('-')
        SignetsCourseHoraire(acronym, it.group.substringAfter('-'), it.kind, it.kind, it.start, listOfNotNull(teachers[acronym]))
    }

    private fun seconds(days: Long, hour: Int) = nowMillis() / 1000 / 86_400 * 86_400 + days * 86_400 + hour * 3600

    override fun moodle(function: String, arguments: Map<String, String>): String {
        val ids = courses().filter { it.session == termCode }.mapIndexed { i, course -> i + 1L to course }
        fun file(name: String, type: String, size: Int) =
            """{"type":"file","filename":"$name","fileurl":"https://ena.etsmtl.ca/webservice/pluginfile.php/$name","filesize":$size,"mimetype":"$type"}"""
        fun module(id: Int, name: String, kind: String, contents: String = "") =
            """{"id":$id,"name":"$name","modname":"$kind","url":"https://ena.etsmtl.ca/mod/$kind/view.php?id=$id","uservisible":true,"contents":[$contents]}"""
        fun due(id: Int, name: String, acronym: String, days: Long) =
            """{"id":$id,"name":"$name","activityname":"$name","timesort":${seconds(days, 28)},"url":"https://ena.etsmtl.ca/mod/assign/view.php?id=$id","course":{"id":1,"shortname":"$acronym-01"}}"""
        return when (function) {
            "core_webservice_get_site_info" -> """{"userid":1}"""
            "core_enrol_get_users_courses" -> ids.joinToString(",", "[", "]") { (id, course) ->
                """{"id":$id,"shortname":"${course.acronym}-${course.group}","fullname":"${course.title}","startdate":${seconds(-30, 0)},"enddate":${seconds(90, 0)}}"""
            }
            "core_calendar_get_action_events_by_timesort" ->
                """{"events":[${due(11, "Laboratoire 2 : rapport", "LOG121", 2)},${due(12, "Série d'exercices 4", "MAT145", 5)}]}"""
            "core_course_get_contents" -> """[
                {"id":1,"name":"Informations générales","summary":"","modules":[${module(21, "Plan de cours", "resource", file("plan.txt", "text/plain", 4_200))}]},
                {"id":2,"name":"Semaine 1","summary":"<p>Introduction et rappels</p>","modules":[${module(22, "Notes de cours 1", "resource", file("cours1.txt", "text/plain", 4_200))},
                    ${module(23, "Exemples", "folder", file("exemple1.txt", "text/plain", 2_100) + "," + file("exemple2.txt", "text/plain", 3_400))}]},
                {"id":3,"name":"Semaine 2","summary":"","modules":[${module(24, "Laboratoire 2 : rapport", "assign")},${module(25, "Mini-test 1", "quiz")}]}]"""
            "mod_forum_get_forums_by_courses" -> """[{"id":1,"type":"news"}]"""
            "mod_forum_get_forum_discussions" ->
                """{"discussions":[{"id":1,"discussion":31,"subject":"Local du laboratoire","message":"<p>Bonjour,</p><p>Le laboratoire de cette semaine a lieu au A-3326.</p>","userfullname":"Marie Gagnon","created":${seconds(-1, 15)},"timemodified":${seconds(-1, 15)}}]}"""
            else -> "{}"
        }
    }

    override fun folders() = listOf(
        MailFolderInfo("INBOX", MailFolderRole.INBOX),
        MailFolderInfo("Éléments envoyés", MailFolderRole.SENT),
        MailFolderInfo("Brouillons", MailFolderRole.DRAFTS),
        MailFolderInfo("Archives", MailFolderRole.ARCHIVE),
        MailFolderInfo("Éléments supprimés", MailFolderRole.TRASH),
    )

    private class Mail(val uid: Long, val name: String, val address: String, val subject: String, val hoursAgo: Long, val read: Boolean, val attachment: String?, val body: String)

    private val inbox = listOf(
        Mail(110, "Isabelle Gagnon", "isabelle.gagnon@etsmtl.ca", "LOG121 : énoncé du travail pratique 3", 2, false, "LOG121-TP3-enonce.pdf",
            "Bonjour à tous,\n\nL'énoncé du travail pratique 3 est joint à ce courriel. Il se fait en équipe de deux.\n\nLe laboratoire de mercredi servira à le commencer. Venez avec vos questions.\n\nBonne semaine,\nIsabelle Gagnon"),
        Mail(109, "Alexis Nguyen", "alexis.nguyen.1@ens.etsmtl.ca", "On fait le TP3 ensemble ?", 5, false, null,
            "Salut Camille,\n\nOn a le même groupe de labo. Tu veux qu'on fasse le TP3 ensemble ? On pourrait commencer mercredi après le labo, à la bibliothèque.\n\nAlexis"),
        Mail(108, "Martin Roy", "martin.roy@etsmtl.ca", "[MAT145] Corrigé de l'examen intra", 20, true, "MAT145-intra-corrige.pdf",
            "Bonjour,\n\nLe corrigé de l'examen intra est joint. Les notes sont publiées dans Signets.\n\nMartin Roy"),
        Mail(107, "Service des stages", "stages@etsmtl.ca", "Séance d'information sur les stages", 28, true, null,
            "Une séance d'information sur les stages aura lieu jeudi à 12 h 30, au local A-1150. Inscription sur le portail des stages."),
        Mail(106, "Bibliothèque de l'ÉTS", "biblio@etsmtl.ca", "Votre réservation de salle est confirmée", 50, true, null,
            "Votre réservation de la salle de travail B-2401 est confirmée pour mercredi de 13 h à 15 h."),
        Mail(104, "Julie Côté", "julie.cote@etsmtl.ca", "LOG240 : laboratoire 2 reporté", 96, true, null,
            "Bonjour,\n\nLe laboratoire 2 est reporté d'une semaine.\n\nJulie Côté"),
        Mail(103, "AÉÉTS", "info@aeets.com", "Soirée jeux de société jeudi", 120, true, null,
            "Venez jouer avec nous jeudi à 18 h au café étudiant. Pizza offerte."),
    )

    override fun messages(folder: String): List<MailMessage> {
        if (folder != "INBOX") return emptyList()
        val now = nowMillis()
        return inbox.map { MailMessage(it.uid, it.subject, it.name, now - it.hoursAgo * 3_600_000, it.read, it.attachment != null, it.address) }
    }

    override fun body(uid: Long): MailBody {
        val mail = inbox.firstOrNull { it.uid == uid } ?: inbox.first()
        return MailBody(
            text = mail.body,
            html = null,
            from = MailAddress(mail.name, mail.address),
            to = listOf(MailAddress("Camille Tremblay", email)),
            cc = emptyList(),
            bcc = emptyList(),
            attachments = listOfNotNull(mail.attachment?.let { MailAttachment(it, "application/pdf", 248_000, "2") }),
            inlineImages = emptyMap(),
            messageId = null,
        )
    }

    fun classmates(): String {
        val now = nowMillis()
        fun person(name: String, address: String, slots: List<Slot>) = JSONObject()
            .put("email", address)
            .put("name", name)
            .put("schedule", SharedSchedule(name, address, termName.first, now, sharedClassesOf(occurrences(slots, termStart, termEnd))).toJson())
            .put("sharing", true)
            .put("sent", "")
        return JSONArray()
            .put(person("Alexis Nguyen", "alexis.nguyen.1@ens.etsmtl.ca", alexis))
            .put(person("Sam Bouchard", "sam.bouchard.3@ens.etsmtl.ca", sam))
            .toString()
    }
}
