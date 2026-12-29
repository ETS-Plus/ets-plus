package app.etsprivate.ets

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Eco
import androidx.compose.material.icons.outlined.HealthAndSafety
import androidx.compose.material.icons.outlined.Newspaper
import androidx.compose.material.icons.outlined.Savings
import androidx.compose.material.icons.outlined.Science
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.vector.ImageVector
import app.etsprivate.res.R
import app.etsprivate.res.StringKey
import app.etsprivate.res.stringResource
import app.etsprivate.ui.SettingsGroup
import app.etsprivate.ui.SettingsItem
import app.etsprivate.ui.Trailing
import app.etsprivate.ui.platform.PlatformScreens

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

@Composable
fun RefundsList(onOpen: (String) -> Unit) {
    PlatformScreens.refundsList?.let { it(onOpen); return }
    SettingsGroup {
        REFUND_ITEMS.forEach { item ->
            row {
                SettingsItem(it, title = stringResource(item.label), icon = item.icon, trailing = Trailing.Chevron, onClick = { onOpen(item.url) })
            }
        }
    }
}
