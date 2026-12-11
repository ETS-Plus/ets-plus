package app.etsprivate.ios

import androidx.compose.foundation.layout.Column
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Eco
import androidx.compose.material.icons.outlined.HealthAndSafety
import androidx.compose.material.icons.outlined.Newspaper
import androidx.compose.material.icons.outlined.Savings
import androidx.compose.material.icons.outlined.Science
import androidx.compose.runtime.Composable
import app.etsprivate.res.R
import app.etsprivate.res.StringKey
import app.etsprivate.res.stringResource
import app.etsprivate.ui.SettingsGroup
import app.etsprivate.ui.SettingsItem
import app.etsprivate.ui.Trailing

private class Refund(val label: StringKey, val url: String, val icon: androidx.compose.ui.graphics.vector.ImageVector)

private val REFUNDS = listOf(
    Refund(R.string.ets_refund_development_fund, "https://signets-ens.etsmtl.ca/Secure/ActionAnnulerFondsDeveloppement.aspx", Icons.Outlined.Savings),
    Refund(R.string.ets_refund_sustainable_fund, "https://signets-ens.etsmtl.ca/Secure/ActionAnnulerFondsDeveloppementDurable.aspx", Icons.Outlined.Eco),
    Refund(R.string.ets_refund_student_paper, "https://signets-ens.etsmtl.ca/Secure/ActionAnnulerContributionJournalEtudiant.aspx", Icons.Outlined.Newspaper),
    Refund(R.string.ets_refund_science_clubs, "https://signets-ens.etsmtl.ca/Secure/ActionAnnulerContributionClulbsScientifiques.aspx", Icons.Outlined.Science),
    Refund(R.string.ets_refund_aseq, "https://signets-ens.etsmtl.ca/Secure/ActionAnnulerASEQ.aspx", Icons.Outlined.HealthAndSafety),
)

@Composable
fun IosRefundsList(onOpen: (String) -> Unit) {
    Column {
        SettingsGroup {
            REFUNDS.forEach { refund ->
                row {
                    SettingsItem(it, title = stringResource(refund.label), icon = refund.icon, trailing = Trailing.Chevron, onClick = { onOpen(refund.url) })
                }
            }
        }
    }
}
