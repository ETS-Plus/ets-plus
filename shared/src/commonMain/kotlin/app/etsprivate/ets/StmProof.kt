package app.etsprivate.ets

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.Modifier
import androidx.compose.ui.backhandler.BackHandler
import app.etsprivate.compat.time.LocalDate
import app.etsprivate.platform.Storage
import app.etsprivate.platform.joinPath
import app.etsprivate.res.R
import app.etsprivate.res.stringResource
import app.etsprivate.ui.AppTopBar
import app.etsprivate.ui.FullScreenLoading
import app.etsprivate.ui.platform.PlatformScreens
import app.etsprivate.ui.platform.platformContext
import app.etsprivate.ui.theme.Spacing
import kotlin.io.encoding.Base64
import kotlin.io.encoding.ExperimentalEncodingApi
import kotlinx.coroutines.withTimeoutOrNull

const val STM_PROOF_URL = "https://signets-ens.etsmtl.ca/Secure/DocPreuveSTM.aspx"

private const val GIVE_UP_MS = 25_000L

@OptIn(ExperimentalComposeUiApi::class)
@Composable
fun StmProofScreen(onBack: () -> Unit, onOpenInBrowser: () -> Unit) {
    BackHandler(onBack = onBack)
    val context = platformContext()

    val today = remember { LocalDate.now().toString() }

    var generation by remember { mutableIntStateOf(0) }
    var pdf by remember(generation) { mutableStateOf(StmProofCache.read(today)) }
    var failed by remember(generation) { mutableStateOf(false) }
    LaunchedEffect(generation) {
        if (pdf != null) return@LaunchedEffect
        val made = withTimeoutOrNull(GIVE_UP_MS) { PlatformScreens.stmDocument(context) }?.takeIf(::isPdf)
        if (made == null) failed = true else { pdf = made; StmProofCache.write(today, made) }
    }

    Column(modifier = Modifier.fillMaxSize().background(MaterialTheme.colorScheme.surface)) {
        AppTopBar(
            title = stringResource(R.string.ets_stm_proof),
            onBack = onBack,
            actions = {
                IconButton(onClick = {
                    StmProofCache.clear()
                    generation++
                }) {
                    Icon(Icons.Outlined.Refresh, contentDescription = stringResource(R.string.ets_stm_regenerate))
                }
            },
        )
        Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            val bytes = pdf
            when {
                bytes != null -> PlatformScreens.pdf(bytes)
                failed -> Column(
                    modifier = Modifier.padding(Spacing.oneHalf),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    Text(
                        stringResource(R.string.ets_stm_proof_failed),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Button(onClick = onOpenInBrowser, modifier = Modifier.padding(top = Spacing.oneHalf)) {
                        Text(stringResource(R.string.action_open_in_browser))
                    }
                }
                else -> FullScreenLoading()
            }
        }
    }
}

val STM_FORM_FIELDS = """
(function () {
  var out = {};
  document.querySelectorAll('input,select,textarea').forEach(function (field) {
    if (!field.name) return;
    if (field.type === 'submit' || field.type === 'button') return;
    if ((field.type === 'checkbox' || field.type === 'radio') && !field.checked) return;
    out[field.name] = field.value;
  });
  var go = document.getElementById('ctl00_ContentPlaceHolderMain_BtnGO');
  if (go && go.name) out[go.name] = go.value;
  return JSON.stringify(out);
})();
""".trimIndent()

fun isPdf(bytes: ByteArray) = bytes.size > 4 && bytes.decodeToString(0, 4) == "%PDF"

@OptIn(ExperimentalEncodingApi::class)
private object StmProofCache {
    private val file get() = joinPath(Storage.filesDir(), "stm-proof.pdf")
    private val dayFile get() = joinPath(Storage.filesDir(), "stm-proof.day")

    fun read(day: String): ByteArray? = runCatching {
        if (Storage.read(dayFile) != day) return null
        Storage.read(file)?.let { Base64.decode(it) }?.takeIf(::isPdf)
    }.getOrNull()

    fun clear() = listOf(dayFile, file).forEach { Storage.delete(it) }

    fun write(day: String, bytes: ByteArray) {
        runCatching {
            Storage.write(file, Base64.encode(bytes))
            Storage.write(dayFile, day)
        }
    }
}
