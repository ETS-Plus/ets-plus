package app.etsprivate.mail

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.ArrowDropDown
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import app.etsprivate.platform.PlatformContext
import app.etsprivate.res.R
import app.etsprivate.res.stringResource
import app.etsprivate.time.nowMillis
import app.etsprivate.ui.SearchPage
import app.etsprivate.ui.pageColor
import app.etsprivate.ui.platform.platformContext
import app.etsprivate.ui.theme.Spacing
import kotlinx.coroutines.flow.first

class MailSearch {
    var query by mutableStateOf<String?>(null)
        private set

    var from by mutableStateOf<Pair<String, String>?>(null)
    var attachment by mutableStateOf(false)
    var unread by mutableStateOf(false)
    var starred by mutableStateOf(false)

    var days by mutableIntStateOf(0)
    var relevant by mutableStateOf(false)

    var results by mutableStateOf<List<MailMessage>?>(null)
    var running by mutableStateOf(false)

    fun type(new: String?) {
        query = new
        if (new != null) return
        from = null
        attachment = false
        unread = false
        starred = false
        days = 0
        relevant = false
        results = null
    }

    private val needle get() = query?.trim().orEmpty().lowercase()

    fun shown(loaded: List<MailMessage>, now: Long = nowMillis()): List<MailMessage> {
        val needle = needle
        fun MailMessage.subjectHas() = subject.lowercase().contains(needle)
        fun MailMessage.senderHas() = from.lowercase().contains(needle)
        val found = if (needle.isEmpty()) loaded else (results.orEmpty() + loaded.filter { it.subjectHas() || it.senderHas() }).distinctBy { it.uid }
        val since = if (days == 0) 0L else now - days * 86_400_000L
        val filtered = found.filter {
            isFrom(it) && (!attachment || it.hasAttachment) && (!unread || !it.isRead) && (!starred || it.isStarred) && it.date >= since
        }
        val newest = compareByDescending<MailMessage> { it.date }
        return filtered.sortedWith(
            if (relevant && needle.isNotEmpty()) {
                compareByDescending<MailMessage> { (if (it.subjectHas()) 2 else 0) + (if (it.senderHas()) 1 else 0) }.then(newest)
            } else {
                newest
            },
        )
    }

    private fun isFrom(m: MailMessage): Boolean {
        val (name, address) = from ?: return true
        return if (address.isNotBlank()) m.fromAddress.equals(address, ignoreCase = true) else m.from == name
    }
}

private fun knownSenders(context: PlatformContext, messages: List<MailMessage>): List<Pair<String, String>> {
    fun key(name: String, address: String) = address.lowercase().ifBlank { name }
    val seen = messages.filter { it.from.isNotBlank() || it.fromAddress.isNotBlank() }.map { it.from to it.fromAddress }
    val counts = seen.groupingBy { (name, address) -> key(name, address) }.eachCount()
    return (seen + MailContacts.all(context).map { it.name to it.address })
        .distinctBy { (name, address) -> key(name, address) }
        .sortedWith(
            compareByDescending<Pair<String, String>> { (name, address) -> counts[key(name, address)] ?: 0 }
                .thenBy { (name, address) -> name.ifBlank { address }.lowercase() },
        )
}

@Composable
fun SearchFilters(search: MailSearch, loaded: List<MailMessage>) {
    val context = platformContext()
    val senders = remember(loaded, search.results) { knownSenders(context, search.results.orEmpty() + loaded) }
    val dayLabels = listOf(
        0 to stringResource(R.string.mail_date_any),
        7 to stringResource(R.string.mail_date_week),
        30 to stringResource(R.string.mail_date_month),
        365 to stringResource(R.string.mail_date_year),
    )
    Column(modifier = Modifier.fillMaxWidth().background(pageColor)) {
        Row(
            modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(horizontal = Spacing.oneHalf),
            horizontalArrangement = Arrangement.spacedBy(Spacing.half),
        ) {
            var picking by remember { mutableStateOf(false) }
            SearchChip(search.from?.let { it.first.ifBlank { it.second } } ?: stringResource(R.string.mail_filter_from), search.from != null, dropdown = true) { picking = true }
            if (picking) {
                SenderPicker(senders = senders, onDismiss = { picking = false }, onPick = { picking = false; search.from = it })
            }
            SearchChip(stringResource(R.string.mail_filter_attachment), search.attachment) { search.attachment = !search.attachment }
            SearchChip(stringResource(R.string.mail_filter_unread), search.unread) { search.unread = !search.unread }
            SearchChip(stringResource(R.string.mail_filter_starred), search.starred) { search.starred = !search.starred }
            Box {
                var open by remember { mutableStateOf(false) }
                SearchChip(
                    if (search.days == 0) stringResource(R.string.mail_filter_date) else dayLabels.first { it.first == search.days }.second,
                    search.days != 0,
                    dropdown = true,
                ) { open = true }
                DropdownMenu(expanded = open, onDismissRequest = { open = false }) {
                    dayLabels.forEach { (d, label) ->
                        DropdownMenuItem(text = { Text(label) }, onClick = { open = false; search.days = d })
                    }
                }
            }
        }

        if (!search.query.isNullOrBlank()) Box(modifier = Modifier.padding(start = Spacing.half, top = Spacing.quarter)) {
            var open by remember { mutableStateOf(false) }
            TextButton(onClick = { open = true }) {
                Text(
                    stringResource(if (search.relevant) R.string.mail_sort_relevant else R.string.mail_sort_recent),
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Icon(Icons.Outlined.ArrowDropDown, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            DropdownMenu(expanded = open, onDismissRequest = { open = false }) {
                DropdownMenuItem(text = { Text(stringResource(R.string.mail_sort_recent)) }, onClick = { open = false; search.relevant = false })
                DropdownMenuItem(text = { Text(stringResource(R.string.mail_sort_relevant)) }, onClick = { open = false; search.relevant = true })
            }
        }
    }
}

@Composable
private fun SenderPicker(senders: List<Pair<String, String>>, onDismiss: () -> Unit, onPick: (Pair<String, String>?) -> Unit) {
    SearchPage(stringResource(R.string.mail_filter_search_senders), onDismiss) { typed ->
        val needle = typed.lowercase()
        val shown = remember(senders, needle) {
            if (needle.isEmpty()) senders else senders.filter { it.first.lowercase().contains(needle) || it.second.lowercase().contains(needle) }
        }
        LazyColumn(modifier = Modifier.fillMaxSize()) {
            if (needle.isEmpty()) {
                item {
                    Text(
                        stringResource(R.string.mail_filter_anyone),
                        style = MaterialTheme.typography.bodyLarge,
                        modifier = Modifier.fillMaxWidth().clickable { onPick(null) }.padding(horizontal = Spacing.oneHalf, vertical = Spacing.oneHalf),
                    )
                }
            }
            items(shown.size, key = { shown[it].second.lowercase().ifBlank { shown[it].first } }) { i ->
                val (name, address) = shown[i]
                Row(
                    modifier = Modifier.fillMaxWidth().clickable { onPick(name to address) }.padding(horizontal = Spacing.oneHalf, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    SenderAvatar(name.ifBlank { address }, size = 40.dp, endPadding = 16.dp)
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            searchHighlight(name.ifBlank { address }, typed),
                            style = MaterialTheme.typography.bodyLarge,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        if (name.isNotBlank() && address.isNotBlank()) {
                            Text(
                                searchHighlight(address, typed),
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun SearchChip(label: String, selected: Boolean, dropdown: Boolean = false, onClick: () -> Unit) {
    FilterChip(
        shape = CircleShape,
        selected = selected,
        onClick = onClick,
        label = { Text(label, maxLines = 1) },
        trailingIcon = if (dropdown) {
            { Icon(Icons.Outlined.ArrowDropDown, contentDescription = null, modifier = Modifier.size(18.dp)) }
        } else {
            null
        },
    )
}
