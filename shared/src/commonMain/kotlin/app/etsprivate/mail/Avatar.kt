package app.etsprivate.mail

fun avatarInitials(name: String): String {
    val base = name.trim().let { if ('@' in it && ' ' !in it) it.substringBefore('@') else it }
    val words = base.split(Regex("[\\s,._\\-\"'()<>]+")).filter { it.firstOrNull()?.isLetter() == true }
    return listOfNotNull(words.firstOrNull()?.first(), words.drop(1).lastOrNull()?.first())
        .joinToString("").uppercase().ifEmpty { "?" }
}
