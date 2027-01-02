@file:OptIn(ExperimentalComposeUiApi::class)

package app.etsprivate.ets

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Mail
import androidx.compose.material.icons.outlined.Place
import androidx.compose.material3.AssistChip
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.Modifier
import androidx.compose.ui.backhandler.BackHandler
import androidx.compose.ui.draw.clip
import androidx.compose.ui.unit.dp
import app.etsprivate.cache.mapObjects
import app.etsprivate.cache.rememberCached
import app.etsprivate.compat.frenchCollator
import app.etsprivate.json.JSONArray
import app.etsprivate.json.JSONObject
import app.etsprivate.mail.proto.htmlToText
import app.etsprivate.platform.httpText
import app.etsprivate.platform.plainText
import app.etsprivate.res.R
import app.etsprivate.res.getString
import app.etsprivate.res.stringResource
import app.etsprivate.ui.AppBottomSheet
import app.etsprivate.ui.ChipRow
import app.etsprivate.ui.CopyableValue
import app.etsprivate.ui.GroupMargin
import app.etsprivate.ui.LoadedPage
import app.etsprivate.ui.PillChip
import app.etsprivate.ui.SearchPill
import app.etsprivate.ui.SettingsItem
import app.etsprivate.ui.groupShape
import app.etsprivate.ui.pageColor
import app.etsprivate.ui.platform.openUrl
import app.etsprivate.ui.platform.platformContext
import app.etsprivate.ui.theme.Spacing

data class Club(val title: String, val description: String, val url: String, val categories: List<String>, val fields: List<String>)

data class ClubContact(val room: String, val email: String, val links: List<String>)

internal fun clubsFromJson(json: String): List<Club> = JSONObject(json).getJSONArray("results").mapObjects { club ->
    fun words(key: String) = club.optJSONArray(key)?.let { list -> (0 until list.length()).map { list.getString(it) } }.orEmpty()
    Club(club.getString("title"), htmlToText(club.optString("description")).trim(), club.getString("url"), words("categories"), words("champs"))
}.also { check(it.isNotEmpty()) }

internal fun clubContact(html: String): ClubContact {
    val box = html.substringAfter("class=\"o-boxed-info\"", "").substringBefore("class=\"o-text\"")
    val facts = box.split("o-boxed-info__title").drop(1).associate {
        val (title, text) = it.substringAfter('>').split("o-boxed-info__text", limit = 2).let { parts -> parts[0] to parts.getOrElse(1) { "" } }
        plainText(htmlToText(title.substringBefore('<'))).trim() to text.substringAfter('>')
    }
    fun links(text: String) = Regex("href=\"(https?://[^\"]+)\"").findAll(text).map { it.groupValues[1].replace("&amp;", "&") }.toList()
    return ClubContact(
        room = facts["local"]?.substringBefore("</div>")?.let { htmlToText(it).trim() }.orEmpty(),
        email = Regex("mailto:([^\"?]+)").find(facts["courriel"].orEmpty())?.groupValues?.get(1).orEmpty(),
        links = links(facts["site web"].orEmpty()) + links(facts["reseaux sociaux"].orEmpty()),
    )
}

internal fun linkName(url: String): String {
    val host = url.substringAfter("://").substringBefore('/').removePrefix("www.")
    val known = mapOf(
        "facebook.com" to "Facebook", "instagram.com" to "Instagram", "linkedin.com" to "LinkedIn", "discord.gg" to "Discord",
        "discord.com" to "Discord", "youtube.com" to "YouTube", "linktr.ee" to "Linktree", "tiktok.com" to "TikTok",
        "x.com" to "X", "twitter.com" to "X", "twitch.tv" to "Twitch", "github.com" to "GitHub",
    )
    return known.entries.firstOrNull { host == it.key || host.endsWith(".${it.key}") }?.value ?: host
}

@Composable
fun ClubsScreen(visible: Boolean, onBack: () -> Unit) {
    BackHandler(enabled = visible, onBack = onBack)
    val clubs = rememberCached("ets/clubs", ::clubsFromJson) { httpText("https://www.etsmtl.ca/api/search/club-index?siteId=1") }
    var typed by remember { mutableStateOf("") }
    var category by remember { mutableStateOf<String?>(null) }
    var field by remember { mutableStateOf<String?>(null) }
    var open by remember { mutableStateOf<Club?>(null) }
    Column(modifier = Modifier.fillMaxSize().background(pageColor)) {
        SearchPill(typed, { typed = it }, stringResource(R.string.clubs_search), onBack)
        LoadedPage(clubs) { all ->
            val needle = plainText(typed.trim())
            val found = remember(all, needle, category, field) {
                all.filter { club ->
                    (category == null || category in club.categories) && (field == null || field in club.fields) &&
                        (listOf(club.title, club.description) + club.fields + club.categories).any { needle in plainText(it) }
                }
            }
            ChipRow {
                Box {
                    var picking by remember { mutableStateOf(false) }
                    PillChip(field ?: stringResource(R.string.clubs_field), field != null, dropdown = true) { picking = true }
                    DropdownMenu(expanded = picking, onDismissRequest = { picking = false }) {
                        val fields = remember(all) { all.flatMap { it.fields }.distinct().sortedWith(frenchCollator()) }
                        DropdownMenuItem(text = { Text(stringResource(R.string.clubs_all_fields)) }, onClick = { picking = false; field = null })
                        fields.forEach { name -> DropdownMenuItem(text = { Text(name) }, onClick = { picking = false; field = name }) }
                    }
                }

                val categories = remember(all) { all.flatMap { it.categories }.groupingBy { it }.eachCount().entries.sortedByDescending { it.value }.map { it.key } }
                categories.forEach { name -> PillChip(name, name == category) { category = name.takeIf { it != category } } }
            }
            if (found.isEmpty()) {
                Text(
                    stringResource(R.string.clubs_none), style = MaterialTheme.typography.bodyLarge,
                    modifier = Modifier.padding(GroupMargin + Spacing.oneHalf),
                )
            }
            LazyColumn(contentPadding = PaddingValues(start = GroupMargin, end = GroupMargin, top = Spacing.half, bottom = Spacing.double), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                itemsIndexed(found, key = { _, club -> club.url }) { index, club ->
                    SettingsItem(
                        groupShape(index, found.size),
                        title = club.title,
                        summary = (club.fields + club.categories).take(2).joinToString(", ").ifBlank { null },
                        onClick = { open = club },
                    )
                }
            }
        }
    }
    open?.let { ClubSheet(it) { open = null } }
}

@Composable
private fun ClubSheet(club: Club, onDismiss: () -> Unit) {
    val context = platformContext()
    val contact = rememberCached(
        "ets/club/${club.url}",
        parse = { json ->
            JSONObject(json).let { kept ->
                val links = kept.getJSONArray("links")
                ClubContact(kept.getString("room"), kept.getString("email"), (0 until links.length()).map { links.getString(it) })
            }
        },
        keep = { it.room.isNotBlank() || it.email.isNotBlank() || it.links.isNotEmpty() },
    ) {
        clubContact(httpText(club.url)).let { JSONObject().put("room", it.room).put("email", it.email).put("links", JSONArray(it.links)).toString() }
    }
    AppBottomSheet(title = club.title, onDismissRequest = onDismiss) {
        Text(club.description, style = MaterialTheme.typography.bodyLarge, modifier = Modifier.padding(bottom = Spacing.default))

        if (contact.value == null && contact.loading) {
            listOf(Icons.Outlined.Place, Icons.Outlined.Mail).forEach { icon ->
                DetailRow(icon) { Box(Modifier.padding(vertical = 4.dp).fillMaxWidth(0.5f).height(16.dp).clip(CircleShape).background(MaterialTheme.colorScheme.surfaceContainerHighest)) }
            }
        }
        contact.value?.let { found ->
            if (found.room.isNotBlank()) DetailRow(Icons.Outlined.Place) { Text(found.room, style = MaterialTheme.typography.bodyLarge) }
            if (found.email.isNotBlank()) DetailRow(Icons.Outlined.Mail) { CopyableValue(found.email, style = MaterialTheme.typography.bodyLarge) }
        }
        FlowRow(horizontalArrangement = Arrangement.spacedBy(Spacing.half)) {
            contact.value?.links.orEmpty().forEach { url -> AssistChip(onClick = { openUrl(context, url) }, label = { Text(linkName(url)) }) }

            AssistChip(onClick = { openUrl(context, club.url) }, label = { Text("etsmtl.ca") })
        }

        if (contact.value == null && contact.loading) Spacer(Modifier.height(48.dp))
    }
}
