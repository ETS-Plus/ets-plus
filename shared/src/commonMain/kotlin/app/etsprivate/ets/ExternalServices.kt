@file:OptIn(ExperimentalComposeUiApi::class)

package app.etsprivate.ets

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Badge
import androidx.compose.material.icons.outlined.Build
import androidx.compose.material.icons.outlined.CalendarMonth
import androidx.compose.material.icons.outlined.Contacts
import androidx.compose.material.icons.outlined.CreditCard
import androidx.compose.material.icons.outlined.Diversity3
import androidx.compose.material.icons.outlined.Event
import androidx.compose.material.icons.outlined.FitnessCenter
import androidx.compose.material.icons.outlined.Groups
import androidx.compose.material.icons.outlined.Handshake
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material.icons.outlined.LocalCafe
import androidx.compose.material.icons.outlined.MenuBook
import androidx.compose.material.icons.outlined.Newspaper
import androidx.compose.material.icons.outlined.PrecisionManufacturing
import androidx.compose.material.icons.outlined.Print
import androidx.compose.material.icons.outlined.Savings
import androidx.compose.material.icons.outlined.School
import androidx.compose.material.icons.outlined.Shield
import androidx.compose.material.icons.outlined.SportsBar
import androidx.compose.material.icons.outlined.SupportAgent
import androidx.compose.material.icons.outlined.Work
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.Modifier
import androidx.compose.ui.backhandler.BackHandler
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.unit.dp
import app.etsprivate.compat.frenchCollator
import app.etsprivate.res.R
import app.etsprivate.res.stringResource
import app.etsprivate.settings.Settings
import app.etsprivate.ui.ConfirmDialog
import app.etsprivate.ui.ExpressivePage
import app.etsprivate.ui.GroupMargin
import app.etsprivate.ui.InAppBrowser
import app.etsprivate.ui.RoundedGroup
import app.etsprivate.ui.groupColor
import app.etsprivate.ui.platform.PlatformScreens
import app.etsprivate.ui.platform.platformContext
import app.etsprivate.ui.theme.Spacing

sealed class ExternalDestination {
    data class Browser(val url: String) : ExternalDestination()
    data object StmProof : ExternalDestination()
    data object Security : ExternalDestination()
}

@Composable
fun ExternalPage(destination: ExternalDestination, visible: Boolean, onBack: () -> Unit, onOpen: (ExternalDestination) -> Unit) = when (destination) {
    is ExternalDestination.Browser -> InAppBrowser(url = destination.url, onBack = onBack, visible = visible)
    ExternalDestination.Security -> SecurityScreen(onBack = onBack)
    ExternalDestination.StmProof -> StmProofScreen(onBack = onBack, onOpenInBrowser = { onOpen(ExternalDestination.Browser(STM_PROOF_URL)) })
}

@Composable
fun ExternalListContent(onSelect: (ExternalLink) -> Unit) {
    val context = platformContext()

    val links = remember {
        val collator = frenchCollator()
        EXTERNAL_LINKS.sortedWith { a, b -> collator.compare(a.label, b.label) }
    }
    var favorites by remember { mutableStateOf(Settings.getFavoriteLinks(context)) }
    var asking by remember { mutableStateOf<ExternalLink?>(null) }

    val kept = links.filter { it.label in favorites }
    val rest = links.filterNot { it.label in favorites }

    Column(modifier = Modifier.fillMaxWidth()) {
        if (kept.isNotEmpty()) {
            SectionLabel(stringResource(R.string.ets_favorites))
            RoundedGroup {
                kept.forEach { link -> ExternalLinkRow(link, onSelect = onSelect, onHold = { asking = link }) }
            }
            SectionLabel(stringResource(R.string.ets_all_services))
        }
        RoundedGroup(modifier = Modifier.padding(top = if (kept.isEmpty()) Spacing.default else 0.dp, bottom = Spacing.oneHalf)) {
            rest.forEach { link -> ExternalLinkRow(link, onSelect = onSelect, onHold = { asking = link }) }
        }
    }

    asking?.let { link ->
        val isFavorite = link.label in favorites
        ConfirmDialog(
            title = link.label,
            onDismissRequest = { asking = null },
            confirmLabel = stringResource(if (isFavorite) R.string.ets_favorite_remove else R.string.ets_favorite_add),
            onConfirm = {
                favorites = if (isFavorite) favorites - link.label else favorites + link.label
                Settings.setFavoriteLinks(context, favorites)
                asking = null
            },
            dismissLabel = stringResource(R.string.action_cancel),
        ) {}
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun ExternalLinkRow(link: ExternalLink, onSelect: (ExternalLink) -> Unit, onHold: () -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .background(groupColor)
            .combinedClickable(onClick = { onSelect(link) }, onLongClick = onHold)
            .heightIn(min = 56.dp)
            .padding(horizontal = Spacing.oneHalf, vertical = Spacing.oneHalf),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(link.icon, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
        Column(modifier = Modifier.weight(1f).padding(start = Spacing.oneHalf)) {
            Text(link.label, style = MaterialTheme.typography.bodyLarge)

            val note = when {
                link.isSecurity -> stringResource(R.string.ets_security_subtitle)
                else -> null
            }
            note?.let {
                Text(it, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    }
}

@Composable
private fun SecurityScreen(onBack: () -> Unit) {
    BackHandler(onBack = onBack)
    ExpressivePage(title = stringResource(R.string.ets_security), onBack = onBack) {
        Column(modifier = Modifier.fillMaxWidth().padding(horizontal = GroupMargin + Spacing.oneHalf)) {
            Text(
                stringResource(R.string.ets_security_call),
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.error,
            )
            Text(SECURITY_TEXT, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.padding(top = Spacing.default))
        }
    }
}

data class ExternalLink(
    val label: String,
    val url: String,
    val icon: ImageVector,
    val isSecurity: Boolean = false,

    val isStmProof: Boolean = false,

    val isRefunds: Boolean = false,
) {
    val destination
        get() = when {
            isSecurity -> ExternalDestination.Security
            isStmProof -> ExternalDestination.StmProof
            else -> ExternalDestination.Browser(url)
        }
}

private val EXTERNAL_LINKS get() = ALL_EXTERNAL_LINKS.map { link ->
    if (link.isStmProof && PlatformScreens.stmProof == null) link.copy(isStmProof = false) else link
}

private val ALL_EXTERNAL_LINKS = listOf(
    ExternalLink("Sécurité", "", isSecurity = true, icon = Icons.Outlined.Shield),
    ExternalLink("MonÉTS", "https://portail.etsmtl.ca/home", icon = Icons.Outlined.Home),

    ExternalLink(
        "Preuve étudiante STM",
        STM_PROOF_URL,
        icon = Icons.Outlined.CreditCard,
        isStmProof = true,
    ),
    ExternalLink("Bibliotech", "https://www.etsmtl.ca/Bibliotheque/Accueil", icon = Icons.Outlined.MenuBook),
    ExternalLink("Nouvelles", "https://www.etsmtl.ca/nouvelles", icon = Icons.Outlined.Newspaper),
    ExternalLink("Bottin", "https://www.etsmtl.ca/bottin", icon = Icons.Outlined.Contacts),
    ExternalLink("Remboursements", "", icon = Icons.Outlined.Savings, isRefunds = true),
    ExternalLink(
        "Calendrier universitaire",
        "https://www.etsmtl.ca/etudier-a-lets/dates-importantes",
        icon = Icons.Outlined.Event,
    ),
    ExternalLink(
        "Horaire des cours et planification",
        "https://www.etsmtl.ca/etudier-a-lets/inscription-aux-cours/horaire-cours",
        icon = Icons.Outlined.CalendarMonth,
    ),
    ExternalLink("Moodle", "https://ena.etsmtl.ca/", icon = Icons.Outlined.School),
    ExternalLink("HorairÉTS", "https://horairets.emmanuelcoulombe.dev/", icon = Icons.Outlined.CalendarMonth),
    ExternalLink("GUS", "https://gus.etsmtl.ca/c2atom/mobile/login", icon = Icons.Outlined.Build),
    ExternalLink("PaperCut", "https://cls.etsmtl.ca/user", icon = Icons.Outlined.Print),
    ExternalLink("AÉÉTS", "https://www.aeets.com/", icon = Icons.Outlined.Groups),
    ExternalLink("Pub 100 Génies", "https://www.pub100genies.ca/", icon = Icons.Outlined.SportsBar),
    ExternalLink("Stages et Emplois", "https://see.etsmtl.ca/Accueil", icon = Icons.Outlined.Work),
    ExternalLink("ePortfolio", "https://eportfolio.etsmtl.ca/Etudiant", icon = Icons.Outlined.Badge),
    ExternalLink("eBourses", "https://ebourses.etsmtl.ca/", icon = Icons.Outlined.Savings),
    ExternalLink("Appui à la réussite", "https://www.etsmtl.ca/experience-etudiante/appui-a-la-reussite", icon = Icons.Outlined.Handshake),
    ExternalLink("Nimbus (tutorat par les pairs)", "https://www.etsmtl.ca/experience-etudiante/appui-a-la-reussite/tutorat-par-les-pairs-nimbus", icon = Icons.Outlined.SupportAgent),
    ExternalLink("Centre sportif", "https://www.etsmtl.ca/satellite/centre-sportif", icon = Icons.Outlined.FitnessCenter),
    ExternalLink("Étudiants actuels", "https://www.etsmtl.ca/etudiants-actuels", icon = Icons.Outlined.School),
    ExternalLink("Café sans filtre", "https://cafesansfiltre.com/", icon = Icons.Outlined.LocalCafe),
    ExternalLink("FabLab", "https://fablab.etsmtl.ca/", icon = Icons.Outlined.PrecisionManufacturing),
    ExternalLink("Bureau du respect de la personne", "https://www.etsmtl.ca/a-propos/bureau-du-respect-de-la-personne", icon = Icons.Outlined.Diversity3),
)

private const val SECURITY_TEXT = """Si la personne est consciente, demandez-lui :
1. Son nom
2. Les détails de l'incident
3. Les détails sur ses blessures
4. Ses allergies et problèmes de santé

- Contactez la Sécurité au poste 55 (système téléphonique interne).
- Ne raccrochez pas avant que le répartiteur vous le demande.
- Si vous avez une formation en premiers secours, administrez les premiers secours.
- Demandez aux personnes présentes de trouver un secouriste sur le site.
- Restez sur place pour assister les secouristes et leur fournir des informations sur la victime.
- Gardez les personnes éloignées de la victime pour maintenir la zone dégagée.
- Ne déplacez pas la victime à moins que la situation ne présente un danger pour elle.
- Ne donnez rien à manger ou à boire à la victime, même si elle en fait la demande.
- Si possible, restez en contact avec la Sécurité."""
