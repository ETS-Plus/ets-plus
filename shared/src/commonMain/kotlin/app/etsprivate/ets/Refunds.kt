package app.etsprivate.ets

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.OpenInNew
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.Eco
import androidx.compose.material.icons.outlined.HealthAndSafety
import androidx.compose.material.icons.outlined.Newspaper
import androidx.compose.material.icons.outlined.Savings
import androidx.compose.material.icons.outlined.Science
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.unit.dp
import app.etsprivate.cache.MemoryCache
import app.etsprivate.cache.TextCache
import app.etsprivate.json.JSONObject
import app.etsprivate.res.R
import app.etsprivate.res.StringKey
import app.etsprivate.res.stringResource
import app.etsprivate.ui.AppFeedback
import app.etsprivate.ui.ConfirmDialog
import app.etsprivate.ui.GroupFooter
import app.etsprivate.ui.GroupMargin
import app.etsprivate.ui.LoadingSpinner
import app.etsprivate.ui.RoundedGroup
import app.etsprivate.ui.TopLoadingBar
import app.etsprivate.ui.groupColor
import app.etsprivate.ui.platform.PlatformScreens
import app.etsprivate.ui.platform.platformContext
import app.etsprivate.ui.theme.Spacing
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withTimeoutOrNull

data class RefundItem(val label: StringKey, val url: String, val icon: ImageVector, val external: Boolean = false)

val REFUND_ITEMS = listOf(
    RefundItem(
        R.string.ets_refund_development_fund,
        "https://signets-ens.etsmtl.ca/Secure/ActionAnnulerFondsDeveloppement.aspx",
        Icons.Outlined.Savings,
    ),
    RefundItem(
        R.string.ets_refund_sustainable_fund,
        "https://signets-ens.etsmtl.ca/Secure/ActionAnnulerFondsDeveloppementDurable.aspx",
        Icons.Outlined.Eco,
    ),
    RefundItem(
        R.string.ets_refund_student_paper,
        "https://signets-ens.etsmtl.ca/Secure/ActionAnnulerContributionJournalEtudiant.aspx",
        Icons.Outlined.Newspaper,
    ),
    RefundItem(
        R.string.ets_refund_science_clubs,
        "https://signets-ens.etsmtl.ca/Secure/ActionAnnulerContributionClulbsScientifiques.aspx",
        Icons.Outlined.Science,
    ),

    RefundItem(
        R.string.ets_refund_aseq,
        "https://signets-ens.etsmtl.ca/Secure/ActionAnnulerASEQ.aspx",
        Icons.Outlined.HealthAndSafety,
        external = true,
    ),
)

data class RefundStatus(
    val canCancel: Boolean,
    val cancelled: Boolean,
    val amount: String?,
    val window: String?,
    val note: String?,
) {
    val settled: Boolean get() = !canCancel
}

private const val CHECKBOX_ID = "ctl00_ContentPlaceHolderMain_CheckAnn"
private const val CACHE_KEY = "ets/refunds"

private fun encodeStatuses(statuses: Map<String, RefundStatus?>): String =
    JSONObject().apply {
        statuses.forEach { (url, status) ->
            if (status != null) {
                put(
                    url,
                    JSONObject()
                        .put("canCancel", status.canCancel)
                        .put("cancelled", status.cancelled)
                        .putOpt("amount", status.amount)
                        .putOpt("window", status.window)
                        .putOpt("note", status.note),
                )
            }
        }
    }.toString()

private fun decodeStatuses(raw: String): Map<String, RefundStatus?> {
    val json = JSONObject(raw)
    return json.keys().asSequence().associateWith { url ->
        val o = json.getJSONObject(url)
        RefundStatus(
            canCancel = o.optBoolean("canCancel"),
            cancelled = o.optBoolean("cancelled"),
            amount = o.optString("amount").ifBlank { null },
            window = o.optString("window").ifBlank { null },
            note = o.optString("note").ifBlank { null },
        )
    }
}

private fun keptStatuses(): Map<String, RefundStatus?> =
    MemoryCache.get<Map<String, RefundStatus?>>(CACHE_KEY)
        ?: TextCache.read(CACHE_KEY)?.let { runCatching { decodeStatuses(it) }.getOrNull() }
        ?: emptyMap()

fun keptRefunds(): List<Pair<RefundItem, RefundStatus>> {
    val kept = keptStatuses()
    return REFUND_ITEMS.mapNotNull { item -> kept[item.url]?.let { item to it } }
}

private val PROBE = """
(function () {
  var box = document.getElementById('$CHECKBOX_ID');
  var texts = [];
  var nodes = document.querySelectorAll('td, span, div, p, li');
  for (var i = 0; i < nodes.length; i++) {
    var t = (nodes[i].textContent || '').replace(/\s+/g, ' ').trim();
    if (t && t.length < 160) texts.push(t);
  }
  function first(re) {
    for (var i = 0; i < texts.length; i++) if (re.test(texts[i])) return texts[i];
    return null;
  }
  return JSON.stringify({
    url: location.href,
    hasBox: !!box,
    checked: !!(box && box.checked),
    disabled: !!(box && box.disabled),
    amount: first(/\d[\d ,.]*\s*\${'$'}/),
    window: first(/^annulation permise/i),
    note: first(/^vous avez d|^utilisation interdite/i)
  });
})();
""".trimIndent()

private const val CANCEL_SCRIPT =
    "(function(){var b=document.getElementById('$CHECKBOX_ID');" +
        "if(!b||b.disabled||b.checked)return 'no';b.click();return 'clicked';})();"

interface HiddenPage {
    var onLoaded: (String?) -> Unit
    fun open(url: String)

    fun script(js: String, answer: (String?) -> Unit)
    fun close()
}

@Composable
private fun RefundStatusProbe(reloadKey: Int, onStatus: (String, RefundStatus?) -> Unit, cancelUrl: String?, onCancelled: (String, RefundStatus?) -> Unit) {
    var pageDone by remember { mutableStateOf<CompletableDeferred<Unit>?>(null) }
    var target by remember { mutableStateOf<String?>(null) }
    val context = platformContext()
    val page = remember { PlatformScreens.hiddenPage?.invoke(context) }
    DisposableEffect(page) {
        page?.onLoaded = { url -> if (target?.let { url?.startsWith(it) } == true) pageDone?.complete(Unit) }
        onDispose { page?.close() }
    }

    suspend fun load(url: String): Boolean {
        target = url
        val done = CompletableDeferred<Unit>()
        pageDone = done
        page?.open(url) ?: return false
        return withTimeoutOrNull(45_000) { done.await() } != null
    }

    suspend fun script(js: String): String? {
        val result = CompletableDeferred<String?>()
        page?.script(js) { result.complete(it) } ?: return null
        return withTimeoutOrNull(5_000) { result.await() }
    }

    suspend fun read(url: String): RefundStatus? {
        if (!load(url)) return null
        return script(PROBE)?.let { runCatching { parseStatus(it) }.getOrNull() }
    }

    val browser = remember { Mutex() }

    LaunchedEffect(reloadKey) {
        REFUND_ITEMS.filterNot { it.external }.forEach { item ->
            onStatus(item.url, browser.withLock { read(item.url) })
        }
    }

    LaunchedEffect(cancelUrl) {
        val url = cancelUrl ?: return@LaunchedEffect
        val now = browser.withLock {
            if (!load(url)) return@withLock null

            val done = CompletableDeferred<Unit>()
            pageDone = done

            if (script(CANCEL_SCRIPT) == "clicked") withTimeoutOrNull(20_000) { done.await() }

            read(url)
        }
        onCancelled(url, now)
    }
}

private fun parseStatus(json: String): RefundStatus {
    val o = JSONObject(json)
    val hasBox = o.optBoolean("hasBox")
    val checked = o.optBoolean("checked")
    val note = o.optString("note").takeIf { it.isNotBlank() && it != "null" }

    val saysCancelled = note?.let {
        it.contains("déjà annul", ignoreCase = true) || it.contains("already cancel", ignoreCase = true)
    } == true
    return RefundStatus(
        canCancel = hasBox && !checked && !o.optBoolean("disabled") && !saysCancelled,
        cancelled = (hasBox && checked) || saysCancelled,
        amount = o.optString("amount").takeIf { it.isNotBlank() && it != "null" },
        window = o.optString("window").takeIf { it.isNotBlank() && it != "null" },
        note = note,
    )
}

@Composable
fun RefundsList(onOpen: (String) -> Unit) {
    var statuses by remember {
        mutableStateOf(keptStatuses())
    }
    var reloadKey by remember { mutableStateOf(0) }
    var confirming by remember { mutableStateOf<RefundItem?>(null) }

    var cancelling by remember { mutableStateOf(emptyList<String>()) }

    var unconfirmed by remember { mutableStateOf(emptyList<String>()) }

    var unread by remember { mutableStateOf(emptySet<String>()) }
    var confirmingAll by remember { mutableStateOf(false) }
    val cancelledMessage = stringResource(R.string.ets_refund_done)
    val notConfirmedMessage = stringResource(R.string.ets_refund_not_confirmed)
    val openLabel = stringResource(R.string.action_open)
    fun keep(url: String, status: RefundStatus) {
        statuses = statuses + (url to status)
        MemoryCache.put(CACHE_KEY, statuses)
        TextCache.write(CACHE_KEY, encodeStatuses(statuses))
    }

    RefundStatusProbe(
        reloadKey = reloadKey,
        onStatus = { url, status ->
            if (status != null) keep(url, status)
            unread = if (status == null) unread + url else unread - url
        },
        cancelUrl = cancelling.firstOrNull(),
        onCancelled = { url, status ->
            cancelling = cancelling - url
            if (status != null) keep(url, status)
            if (status?.cancelled != true) unconfirmed = unconfirmed + url
            if (cancelling.isEmpty()) {
                val first = unconfirmed.firstOrNull()
                if (first == null) {
                    AppFeedback.show(cancelledMessage)
                } else {
                    AppFeedback.show(notConfirmedMessage, actionLabel = openLabel) { onOpen(first) }
                }
                unconfirmed = emptyList()
                reloadKey++
            }
        },
    )

    Column(modifier = Modifier.fillMaxWidth()) {
        if (statuses.isEmpty()) TopLoadingBar()
        RoundedGroup(modifier = Modifier.padding(top = Spacing.half)) { REFUND_ITEMS.forEach { item ->
            val status = statuses[item.url]
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(groupColor)

                    .then(
                        when {
                            item.url in cancelling -> Modifier
                            status?.canCancel == true -> Modifier.clickable { confirming = item }
                            item.external || status == null && item.url in unread -> Modifier.clickable { onOpen(item.url) }
                            else -> Modifier
                        },
                    )
                    .padding(horizontal = Spacing.oneHalf, vertical = Spacing.oneHalf),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(item.icon, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                Column(modifier = Modifier.weight(1f).padding(start = Spacing.oneHalf)) {
                    Text(stringResource(item.label), style = MaterialTheme.typography.bodyLarge)
                    val detail = when {
                        item.external -> stringResource(R.string.ets_refund_opens_page)
                        status == null -> if (item.url in unread) stringResource(R.string.ets_refund_unread) else null
                        status.cancelled -> stringResource(R.string.ets_refund_already_cancelled)
                        status.canCancel -> listOfNotNull(status.amount, status.window).joinToString(" · ")
                            .ifBlank { stringResource(R.string.ets_refund_can_cancel) }
                        else -> status.note ?: stringResource(R.string.ets_refund_nothing)
                    }
                    detail?.let {
                        Text(
                            it,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(top = Spacing.quarter),
                        )
                    }
                }
                when {
                    item.url in cancelling -> LoadingSpinner()
                    status?.settled == true -> Icon(
                        Icons.Outlined.CheckCircle,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                    )
                    item.external -> Icon(
                        Icons.AutoMirrored.Outlined.OpenInNew,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        } }
        val left = REFUND_ITEMS.filter { statuses[it.url]?.canCancel == true && it.url !in cancelling }
        if (left.size > 1) {
            Button(
                onClick = { confirmingAll = true },
                modifier = Modifier.fillMaxWidth().padding(horizontal = GroupMargin, vertical = Spacing.default),
            ) { Text(stringResource(R.string.ets_refund_cancel_all)) }
        }
        if (confirmingAll) {
            ConfirmDialog(
                title = stringResource(R.string.ets_refund_cancel_all_title),
                onDismissRequest = { confirmingAll = false },
                confirmLabel = stringResource(R.string.ets_refund_cancel_all),
                onConfirm = {
                    cancelling = cancelling + left.map { it.url }
                    confirmingAll = false
                },
                dismissLabel = stringResource(R.string.ets_refund_keep_all),
            ) {
                left.forEach { item ->
                    Text(listOfNotNull(stringResource(item.label), statuses[item.url]?.amount).joinToString(" · "))
                }
                Text(stringResource(R.string.ets_refund_confirm_all_message), modifier = Modifier.padding(top = Spacing.default))
            }
        }
        GroupFooter(stringResource(R.string.ets_refunds_explainer))

        RoundedGroup(modifier = Modifier.padding(top = Spacing.default)) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(groupColor)
                    .padding(horizontal = Spacing.oneHalf, vertical = Spacing.oneHalf),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(Icons.Outlined.Savings, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                Column(modifier = Modifier.weight(1f).padding(start = Spacing.oneHalf)) {
                    Text(stringResource(R.string.ets_refund_coop_pass_title), style = MaterialTheme.typography.bodyLarge)
                    Text(
                        stringResource(R.string.ets_refund_coop_pass),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(top = Spacing.quarter),
                    )
                }
            }
        }
    }

    confirming?.let { item ->
        ConfirmDialog(
            title = stringResource(item.label),
            onDismissRequest = { confirming = null },
            confirmLabel = stringResource(R.string.ets_refund_cancel_action),
            onConfirm = {
                if (item.url !in cancelling) cancelling = cancelling + item.url
                confirming = null
            },
            dismissLabel = stringResource(R.string.ets_refund_keep),
        ) {
            Text(stringResource(R.string.ets_refund_confirm_message))
            statuses[item.url]?.amount?.let {
                Text(
                    it,
                    style = MaterialTheme.typography.bodyMedium,
                    modifier = Modifier.padding(top = Spacing.half),
                )
            }
        }
    }
}
