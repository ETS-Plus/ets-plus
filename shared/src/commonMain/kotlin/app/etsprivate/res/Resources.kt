package app.etsprivate.res

import androidx.compose.runtime.Composable
import app.etsprivate.platform.PlatformContext
import app.etsprivate.platform.formatString

class StringKey(val name: String, private val pick: (Boolean) -> String) {
    val text: String get() = pick(app.etsprivate.platform.isFrench())
    fun text(french: Boolean) = pick(french)
}

class PluralKey(val name: String, private val pick: (Int) -> String) {
    fun text(count: Int) = pick(count)
}

@Composable
fun stringResource(key: StringKey): String = key.text

@Composable
fun stringResource(key: StringKey, vararg args: Any?): String = formatString(key.text, *args)

@Composable
fun pluralStringResource(key: PluralKey, count: Int, vararg args: Any?): String = formatString(key.text(count), *args)

fun PlatformContext.getString(key: StringKey): String = key.text

fun PlatformContext.getString(key: StringKey, vararg args: Any?): String = formatString(key.text, *args)

fun PlatformContext.quantityString(key: PluralKey, count: Int, vararg args: Any?): String = formatString(key.text(count), *args)
