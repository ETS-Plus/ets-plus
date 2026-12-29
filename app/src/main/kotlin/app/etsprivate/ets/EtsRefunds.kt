package app.etsprivate.ets

import android.annotation.SuppressLint
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.OpenInNew
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.Savings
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import app.etsprivate.cache.TextCache
import app.etsprivate.cache.MemoryCache
import app.etsprivate.json.JSONObject
import app.etsprivate.json.JSONTokener
import app.etsprivate.res.R
import app.etsprivate.res.stringResource
import app.etsprivate.ui.AppFeedback
import app.etsprivate.ui.ConfirmDialog
import app.etsprivate.ui.GroupFooter
import app.etsprivate.ui.RoundedGroup
import app.etsprivate.ui.TopLoadingBar
import app.etsprivate.ui.groupColor
import app.etsprivate.ui.theme.Spacing
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withTimeoutOrNull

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

@SuppressLint("SetJavaScriptEnabled")
@Composable
fun RefundStatusProbe(reloadKey: Int, onStatus: (String, RefundStatus?) -> Unit, cancelUrl: String?, onCancelled: (String, RefundStatus?) -> Unit) {
    var pageDone by remember { mutableStateOf<CompletableDeferred<Unit>?>(null) }
    var target by remember { mutableStateOf<String?>(null) }

    val context = LocalContext.current
    val view = remember {
        WebView(context).apply {
            settings.javaScriptEnabled = true
            settings.domStorageEnabled = true
        }
    }
    DisposableEffect(view) {
        view.webViewClient = object : WebViewClient() {
            override fun onPageFinished(v: WebView?, url: String?) {
                val wanted = target ?: return
                if (url?.startsWith(wanted) == true) pageDone?.complete(Unit)
            }
        }
        onDispose { view.destroy() }
    }

    suspend fun load(view: WebView, url: String): Boolean {
        target = url
        val done = CompletableDeferred<Unit>()
        pageDone = done
        view.loadUrl(url)
        return withTimeoutOrNull(45_000) { done.await() } != null
    }

    suspend fun script(view: WebView, js: String): String? {
        val result = CompletableDeferred<String?>()
        view.evaluateJavascript(js) { result.complete(it) }
        return withTimeoutOrNull(5_000) { result.await() }
    }

    suspend fun read(url: String): RefundStatus? {
        if (!load(view, url)) return null
        val raw = script(view, PROBE)?.let {
            runCatching { JSONTokener(it).nextValue() as? String }.getOrNull()
        }
        return raw?.let { runCatching { parseStatus(it) }.getOrNull() }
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
            if (!load(view, url)) return@withLock null

            val done = CompletableDeferred<Unit>()
            pageDone = done

            if (script(view, CANCEL_SCRIPT)?.contains("clicked") == true) withTimeoutOrNull(20_000) { done.await() }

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
fun AndroidRefundsList(onOpen: (RefundItem) -> Unit) {
    val context = LocalContext.current

    var statuses by remember {
        mutableStateOf(
            MemoryCache.get<Map<String, RefundStatus?>>(CACHE_KEY)
                ?: TextCache.read(CACHE_KEY)?.let { runCatching { decodeStatuses(it) }.getOrNull() }
                ?: emptyMap(),
        )
    }
    var reloadKey by remember { mutableStateOf(0) }
    var confirming by remember { mutableStateOf<RefundItem?>(null) }

    var cancelling by remember { mutableStateOf(emptyList<String>()) }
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
        },
        cancelUrl = cancelling.firstOrNull(),
        onCancelled = { url, status ->
            cancelling = cancelling - url
            if (status != null) keep(url, status)
            if (status?.cancelled == true) {
                AppFeedback.show(cancelledMessage)
            } else {
                AppFeedback.show(notConfirmedMessage, actionLabel = openLabel) { REFUND_ITEMS.first { it.url == url }.let(onOpen) }
            }
            reloadKey++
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
                    .clickable {
                        if (item.external || status?.canCancel != true) onOpen(item) else confirming = item
                    }
                    .padding(horizontal = Spacing.oneHalf, vertical = Spacing.oneHalf),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(item.icon, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                Column(modifier = Modifier.weight(1f).padding(start = Spacing.oneHalf)) {
                    Text(stringResource(item.label), style = MaterialTheme.typography.bodyLarge)
                    val detail = when {
                        item.external -> stringResource(R.string.ets_refund_opens_page)
                        status == null -> null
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
