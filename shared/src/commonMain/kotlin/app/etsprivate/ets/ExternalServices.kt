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
import androidx.compose.material.icons.outlined.Celebration
import androidx.compose.material.icons.outlined.Contacts
import androidx.compose.material.icons.outlined.CreditCard
import androidx.compose.material.icons.outlined.Diversity3
import androidx.compose.material.icons.outlined.EditCalendar
import androidx.compose.material.icons.outlined.Event
import androidx.compose.material.icons.outlined.FitnessCenter
import androidx.compose.material.icons.outlined.Groups
import androidx.compose.material.icons.outlined.Handshake
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material.icons.outlined.LocalCafe
import androidx.compose.material.icons.outlined.LocalLibrary
import androidx.compose.material.icons.outlined.MenuBook
import androidx.compose.material.icons.outlined.Newspaper
import androidx.compose.material.icons.outlined.Person
import androidx.compose.material.icons.outlined.PrecisionManufacturing
import androidx.compose.material.icons.outlined.Print
import androidx.compose.material.icons.outlined.Savings
import androidx.compose.material.icons.outlined.Shield
import androidx.compose.material.icons.outlined.SportsBar
import androidx.compose.material.icons.outlined.SupportAgent
import androidx.compose.material.icons.outlined.Topic
import androidx.compose.material.icons.outlined.VolunteerActivism
import androidx.compose.material.icons.outlined.Work
import androidx.compose.material.icons.outlined.WorkspacePremium
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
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
import app.etsprivate.cache.MemoryCache
import app.etsprivate.compat.frenchCollator
import app.etsprivate.platform.PlatformContext
import app.etsprivate.platform.isFrench
import app.etsprivate.res.R
import app.etsprivate.res.StringKey
import app.etsprivate.res.getString
import app.etsprivate.res.stringResource
import app.etsprivate.settings.Settings
import app.etsprivate.ui.ConfirmDialog
import app.etsprivate.ui.ExpressivePage
import app.etsprivate.ui.GroupMargin
import app.etsprivate.ui.InAppBrowser
import app.etsprivate.ui.RoundedGroup
import app.etsprivate.ui.groupColor
import app.etsprivate.ui.platform.platformContext
import app.etsprivate.ui.theme.Spacing

sealed class ExternalDestination {
    data class Browser(val url: String) : ExternalDestination()
    data object StmProof : ExternalDestination()
    data object Security : ExternalDestination()
    data object Clubs : ExternalDestination()
    data object Library : ExternalDestination()
    data object Events : ExternalDestination()

    data object Refunds : ExternalDestination()
    data object Moodle : ExternalDestination()
}

@Composable
fun ExternalPage(destination: ExternalDestination, visible: Boolean, onBack: () -> Unit, onOpen: (ExternalDestination) -> Unit) = when (destination) {
    is ExternalDestination.Browser -> InAppBrowser(url = destination.url, onBack = onBack, visible = visible)
    ExternalDestination.Security -> SecurityScreen(visible, onBack = onBack)
    ExternalDestination.StmProof -> StmProofScreen(onBack = onBack, onOpenInBrowser = { onOpen(ExternalDestination.Browser(STM_PROOF_URL)) })
    ExternalDestination.Clubs -> ClubsScreen(visible, onBack = onBack)
    ExternalDestination.Library -> LibraryScreen(visible, onBack = onBack)
    ExternalDestination.Events -> EventsScreen(visible, onBack = onBack)
    ExternalDestination.Refunds, ExternalDestination.Moodle -> Unit
}

internal fun sortedServices(context: PlatformContext): List<ExternalLink> {
    val collator = frenchCollator()
    return EXTERNAL_LINKS.map { it to context.nameOf(it) }.sortedWith { a, b -> collator.compare(a.second, b.second) }.map { it.first }
}

private const val ON_WEBSITES = "ets/services/websites"

@Composable
fun ExternalListContent(onSelect: (ExternalLink) -> Unit) {
    val context = platformContext()
    val links = remember { sortedServices(context) }
    var favorites by remember { mutableStateOf(Settings.getFavoriteLinks(context)) }
    var asking by remember { mutableStateOf<ExternalLink?>(null) }

    var onWebsites by remember { mutableStateOf(MemoryCache.get<Boolean>(ON_WEBSITES) == true) }

    val kept = links.filter { it.label in favorites }

    val (ours, websites) = links.filterNot { it.label in favorites }.partition { it.destination !is ExternalDestination.Browser }

    Column(modifier = Modifier.fillMaxWidth()) {
        Text(
            stringResource(R.string.services_hold_hint),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(horizontal = GroupMargin + Spacing.oneHalf),
        )
        @Composable
        fun group(links: List<ExternalLink>) = RoundedGroup { links.forEach { link -> ExternalLinkRow(link, onSelect = onSelect, onHold = { asking = link }) } }
        if (kept.isNotEmpty()) {
            SectionLabel(stringResource(R.string.ets_favorites))
            group(kept)
        }
        SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth().padding(horizontal = GroupMargin, vertical = Spacing.default)) {
            listOf(R.string.services_in_app, R.string.services_external).forEachIndexed { index, name ->
                SegmentedButton(
                    selected = onWebsites == (index == 1),
                    onClick = { onWebsites = index == 1; MemoryCache.put(ON_WEBSITES, onWebsites) },
                    shape = SegmentedButtonDefaults.itemShape(index = index, count = 2),
                ) { Text(stringResource(name)) }
            }
        }
        group(if (onWebsites) websites else ours)
    }

    asking?.let { link ->
        val isFavorite = link.label in favorites
        ConfirmDialog(
            title = context.nameOf(link),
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
            Text(platformContext().nameOf(link), style = MaterialTheme.typography.bodyLarge)

            val note = when {
                link.destination == ExternalDestination.Security -> stringResource(R.string.ets_security_subtitle)
                else -> null
            }
            note?.let {
                Text(it, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    }
}

@Composable
private fun SecurityScreen(visible: Boolean, onBack: () -> Unit) {
    BackHandler(enabled = visible, onBack = onBack)
    ExpressivePage(title = stringResource(R.string.ets_security), onBack = onBack) {
        Column(modifier = Modifier.fillMaxWidth().padding(horizontal = GroupMargin + Spacing.oneHalf)) {
            Text(
                stringResource(R.string.ets_security_call),
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.error,
            )
            Text(if (isFrench()) SECURITY_TEXT else SECURITY_TEXT_EN, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.padding(top = Spacing.default))
        }
    }
}

data class ExternalLink(
    val label: String,
    val url: String,
    val icon: ImageVector,

    val destination: ExternalDestination = ExternalDestination.Browser(url),

    val name: StringKey? = null,
)

internal fun PlatformContext.nameOf(link: ExternalLink): String = link.name?.let { getString(it) } ?: link.label

private val EXTERNAL_LINKS = listOf(
    ExternalLink("Sécurité", "", Icons.Outlined.Shield, ExternalDestination.Security, R.string.ets_security),
    ExternalLink("MonÉTS", "https://portail.etsmtl.ca/home", icon = Icons.Outlined.Home),

    ExternalLink(
        "Preuve étudiante STM",
        STM_PROOF_URL,
        icon = Icons.Outlined.CreditCard,
        destination = ExternalDestination.StmProof,
        name = R.string.ets_stm_proof,
    ),
    ExternalLink("Clubs", "", Icons.Outlined.Diversity3, ExternalDestination.Clubs, R.string.service_clubs),
    ExternalLink("Bibliothèque", "", Icons.Outlined.LocalLibrary, ExternalDestination.Library, R.string.library_title),
    ExternalLink("Événements", "", Icons.Outlined.Celebration, ExternalDestination.Events, R.string.service_events),
    ExternalLink("Bibliotech", "https://www.etsmtl.ca/Bibliotheque/Accueil", icon = Icons.Outlined.MenuBook),
    ExternalLink("Nouvelles", "https://www.etsmtl.ca/nouvelles", icon = Icons.Outlined.Newspaper, name = R.string.service_news),
    ExternalLink("Bottin", "https://www.etsmtl.ca/bottin", icon = Icons.Outlined.Contacts, name = R.string.service_directory),
    ExternalLink("Remboursements", "", Icons.Outlined.Savings, ExternalDestination.Refunds, R.string.ets_refunds),
    ExternalLink(
        "Calendrier universitaire",
        "https://www.etsmtl.ca/etudier-a-lets/dates-importantes",
        icon = Icons.Outlined.Event,
        name = R.string.service_calendar,
    ),
    ExternalLink(
        "Horaire des cours et planification",
        "https://www.etsmtl.ca/etudier-a-lets/inscription-aux-cours/horaire-cours",
        icon = Icons.Outlined.CalendarMonth,
        name = R.string.service_timetables,
    ),
    ExternalLink("Moodle", "", Icons.Outlined.Topic, ExternalDestination.Moodle),
    ExternalLink("HorairÉTS", "https://horairets.emmanuelcoulombe.dev/", icon = Icons.Outlined.EditCalendar),
    ExternalLink("GUS", "https://gus.etsmtl.ca/c2atom/mobile/login", icon = Icons.Outlined.Build),
    ExternalLink("PaperCut", "https://cls.etsmtl.ca/user", icon = Icons.Outlined.Print),
    ExternalLink("AÉÉTS", "https://www.aeets.com/", icon = Icons.Outlined.Groups),
    ExternalLink("Pub 100 Génies", "https://www.pub100genies.ca/", icon = Icons.Outlined.SportsBar),
    ExternalLink("Stages et Emplois", "https://see.etsmtl.ca/Accueil", icon = Icons.Outlined.Work, name = R.string.service_jobs),
    ExternalLink("ePortfolio", "https://eportfolio.etsmtl.ca/Etudiant", icon = Icons.Outlined.Badge),
    ExternalLink("eBourses", "https://ebourses.etsmtl.ca/", icon = Icons.Outlined.WorkspacePremium),
    ExternalLink("Appui à la réussite", "https://www.etsmtl.ca/experience-etudiante/appui-a-la-reussite", icon = Icons.Outlined.Handshake, name = R.string.service_support),
    ExternalLink("Nimbus (tutorat par les pairs)", "https://www.etsmtl.ca/experience-etudiante/appui-a-la-reussite/tutorat-par-les-pairs-nimbus", icon = Icons.Outlined.SupportAgent, name = R.string.service_tutoring),
    ExternalLink("Centre sportif", "https://www.etsmtl.ca/satellite/centre-sportif", icon = Icons.Outlined.FitnessCenter, name = R.string.service_sports),
    ExternalLink("Étudiants actuels", "https://www.etsmtl.ca/etudiants-actuels", icon = Icons.Outlined.Person, name = R.string.service_students),
    ExternalLink("Café sans filtre", "https://cafesansfiltre.com/", icon = Icons.Outlined.LocalCafe),
    ExternalLink("FabLab", "https://fablab.etsmtl.ca/", icon = Icons.Outlined.PrecisionManufacturing),
    ExternalLink("Bureau du respect de la personne", "https://www.etsmtl.ca/a-propos/bureau-du-respect-de-la-personne", icon = Icons.Outlined.VolunteerActivism),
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

private const val SECURITY_TEXT_EN = """If the person is conscious, ask them for:
1. Their name
2. What happened
3. Where they are hurt
4. Their allergies and health problems

- Call Security at extension 55 (the school's internal phones).
- Don't hang up until the dispatcher tells you to.
- If you have first aid training, give first aid.
- Ask the people around you to find a first aider on site.
- Stay there to help the first aiders and tell them about the victim.
- Keep people away from the victim so the area stays clear.
- Don't move the victim unless they are in danger where they are.
- Don't give the victim anything to eat or drink, even if they ask.
- If you can, stay in touch with Security."""
