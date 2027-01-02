package app.etsprivate.ets

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.AccountBalanceWallet
import androidx.compose.material.icons.outlined.KeyboardArrowDown
import androidx.compose.material.icons.outlined.KeyboardArrowUp
import androidx.compose.material.icons.outlined.Restore
import androidx.compose.material.icons.outlined.School
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import app.etsprivate.res.R
import app.etsprivate.res.stringResource
import app.etsprivate.settings.StudentName
import app.etsprivate.ui.AppBottomSheet
import app.etsprivate.ui.CopyableValue
import app.etsprivate.ui.RoundedGroup
import app.etsprivate.ui.groupColor
import app.etsprivate.ui.inShape
import app.etsprivate.ui.platform.platformContext
import app.etsprivate.ui.theme.AppShapes
import app.etsprivate.ui.theme.Spacing
import app.etsprivate.ui.theme.semantic

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun ProfileSection(profile: SignetsProfile, programs: List<SignetsProgram>) {
    val context = platformContext()
    val currentProgram = remember(programs) { currentProgramOf(programs) }
    val otherPrograms = remember(programs, currentProgram) { programs.filter { it !== currentProgram } }
    val semantic = MaterialTheme.semantic

    Column(modifier = Modifier.fillMaxWidth()) {
        var editingName by remember { mutableStateOf(false) }
        if (editingName) DisplayNameSheet(profile, onClose = { editingName = false })

        Column(
            modifier = Modifier
                .padding(start = Spacing.oneHalf, end = Spacing.oneHalf, top = Spacing.half)
                .fillMaxWidth()
                .clip(AppShapes.dialog)
                .background(groupColor)
                .combinedClickable(onClick = {}, onLongClick = { editingName = true })
                .padding(vertical = Spacing.double, horizontal = Spacing.oneHalf),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            val name = rememberShownName(profile)
            InitialsBadge(name, size = 72.dp)
            Text(
                name,
                style = MaterialTheme.typography.headlineSmall,
                textAlign = TextAlign.Center,
                modifier = Modifier.padding(top = Spacing.default),
            )
            Text(
                currentProgram?.name.orEmpty(),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center,
            )
        }

        val amount = remember(profile.balance) { profile.balance.trimEnd('$').replace(",", ".").toDoubleOrNull() ?: 0.0 }
        val owesMoney = amount > 0
        Row(
            modifier = Modifier.padding(start = Spacing.oneHalf, end = Spacing.oneHalf, top = Spacing.half).fillMaxWidth().height(IntrinsicSize.Min),
            horizontalArrangement = Arrangement.spacedBy(Spacing.half),
        ) {
            MetricTile(
                label = stringResource(R.string.ets_balance),
                icon = Icons.Outlined.AccountBalanceWallet,
                tint = if (owesMoney) MaterialTheme.colorScheme.error else semantic.success,
                modifier = Modifier.weight(1f).fillMaxHeight(),
            ) {
                Text(profile.balance.ifBlank { "—" }, style = MaterialTheme.typography.headlineMedium)
            }
            currentProgram?.let { program ->
                val completion = remember(program) { completionPercent(program) }
                MetricTile(
                    label = stringResource(R.string.ets_program_completion),
                    icon = Icons.Outlined.School,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.weight(1f).fillMaxHeight(),
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(completion?.let { "$it %" } ?: "—", style = MaterialTheme.typography.headlineMedium, modifier = Modifier.weight(1f))
                        if (completion != null) {
                            CircularProgressIndicator(
                                progress = { completion / 100f },
                                modifier = Modifier.size(36.dp),
                                strokeWidth = 5.dp,
                                trackColor = MaterialTheme.colorScheme.primary.copy(alpha = 0.2f),
                            )
                        }
                    }
                }
            }
        }

        RoundedGroup(modifier = Modifier.padding(top = Spacing.oneHalf)) {
            CopyableRow(label = stringResource(R.string.ets_permanent_code), value = profile.permanentCode)
            CopyableRow(label = stringResource(R.string.ets_universal_code), value = profile.universalCode)
        }

        currentProgram?.let { program ->
            SectionLabel(stringResource(R.string.ets_programs))
            RoundedGroup {
                Text(
                    program.name,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.fillMaxWidth().background(groupColor).padding(Spacing.oneHalf),
                )
                ProgramDetail(program)
            }
        }

        if (otherPrograms.isNotEmpty()) {
            SectionLabel(stringResource(R.string.ets_other_programs))
            RoundedGroup { otherPrograms.forEach { program ->
                var expanded by remember(program) { mutableStateOf(false) }

                Row(
                    modifier = Modifier.fillMaxWidth().background(groupColor)
                        .clickable { expanded = !expanded }.heightIn(min = 56.dp).padding(horizontal = Spacing.oneHalf, vertical = Spacing.default),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(program.name, style = MaterialTheme.typography.bodyMedium)
                        Text(
                            "${program.code} · ${program.status}",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    Icon(
                        if (expanded) Icons.Outlined.KeyboardArrowUp else Icons.Outlined.KeyboardArrowDown,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                if (expanded) {
                    ProgramDetail(program)
                }
            } }
        }
        Spacer(modifier = Modifier.height(16.dp))
    }
}

@Composable
fun rememberShownName(profile: SignetsProfile): String {
    val context = platformContext()
    val real = "${profile.firstName.trim()} ${profile.lastName.trim()}".trim()
    return remember(real, StudentName.revision) { StudentName.shown(context, real) ?: real }
}

@Composable
private fun DisplayNameSheet(profile: SignetsProfile, onClose: () -> Unit) {
    val context = platformContext()
    val real = "${profile.firstName.trim()} ${profile.lastName.trim()}".trim()
    val chosen = remember { StudentName.chosen(context) }
    var typed by remember { mutableStateOf(chosen ?: real) }
    var outside by remember { mutableStateOf(StudentName.usedOutside(context)) }
    AppBottomSheet(
        title = stringResource(R.string.ets_display_name),
        onDismissRequest = onClose,
        confirmLabel = stringResource(R.string.action_save),
        onConfirm = {
            StudentName.setChosen(context, typed)
            StudentName.setUsedOutside(context, outside)
            onClose()
        },
        dismissLabel = stringResource(R.string.action_cancel),
    ) {
        OutlinedTextField(
            value = typed,
            onValueChange = { typed = it },
            singleLine = true,
            trailingIcon = if (typed.trim() == real) null else {
                {
                    IconButton(onClick = { typed = real }) {
                        Icon(Icons.Outlined.Restore, contentDescription = stringResource(R.string.ets_display_name_reset))
                    }
                }
            },
            modifier = Modifier.fillMaxWidth(),
        )
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clickable { outside = !outside }
                .padding(vertical = Spacing.default),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(modifier = Modifier.weight(1f).padding(end = Spacing.oneHalf)) {
                Text(stringResource(R.string.ets_display_name_outside), style = MaterialTheme.typography.bodyMedium)
                Text(
                    stringResource(if (outside) R.string.ets_display_name_outside_on else R.string.ets_display_name_outside_off),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            Switch(checked = outside, onCheckedChange = { outside = it })
        }
    }
}

@Composable
fun InitialsBadge(name: String, size: Dp = 40.dp) {
    val initials = StudentName.initials(name)

    Box(
        modifier = Modifier
            .size(size)
            .clip(CircleShape)
            .background(MaterialTheme.colorScheme.primary),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            initials,
            color = MaterialTheme.colorScheme.onPrimary,
            fontWeight = FontWeight.SemiBold,
            style = (if (size > 48.dp) MaterialTheme.typography.headlineSmall else MaterialTheme.typography.bodyMedium).inShape(),
            maxLines = 1,
        )
    }
}

@Composable
private fun CopyableRow(label: String, value: String) {
    Row(
        modifier = Modifier.fillMaxWidth().background(groupColor).padding(horizontal = Spacing.oneHalf, vertical = Spacing.oneHalf),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(label, style = MaterialTheme.typography.bodyMedium)
        CopyableValue(
            value = value,
            label = label,
            style = MaterialTheme.typography.bodyMedium.copy(fontFamily = FontFamily.Monospace),
            modifier = Modifier.offset(x = Spacing.half),
        )
    }
}

@Composable
private fun ProgramDetail(program: SignetsProgram) {
    listOf(
        stringResource(R.string.ets_code_program) to program.code,
        stringResource(R.string.ets_average) to program.average.ifBlank { "—" },
        stringResource(R.string.ets_accumulated_credits) to program.accumulatedCredits,
        stringResource(R.string.ets_registered_credits) to program.registeredCredits,
        stringResource(R.string.ets_completed) to program.completedCourses,
        stringResource(R.string.ets_failed) to program.failedCourses,
        stringResource(R.string.ets_equivalent) to program.equivalentCourses,
        stringResource(R.string.ets_status_program) to program.status,
    ).forEach { (title, value) ->
        Row(
            modifier = Modifier.fillMaxWidth().background(groupColor).padding(horizontal = Spacing.oneHalf, vertical = Spacing.oneHalf),
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Text(title, style = MaterialTheme.typography.bodyMedium)
            Text(value, fontFamily = FontFamily.Monospace, style = MaterialTheme.typography.bodyMedium)
        }
    }
}

fun currentProgramOf(programs: List<SignetsProgram>): SignetsProgram? {
    val internshipPrefix = "Microprogramme de"
    val nonInternship = programs.filter { !it.name.startsWith(internshipPrefix) }
    return nonInternship.lastOrNull { it.status.equals("actif", ignoreCase = true) }
        ?: nonInternship.lastOrNull { it.status.equals("diplômé", ignoreCase = true) }
        ?: programs.lastOrNull()
}

private val PROGRAM_TOTAL_CREDITS = mapOf(
    "7625" to 117, "7694" to 115, "7084" to 116, "7684" to 115, "6556" to 117,
    "6557" to 118, "7086" to 116, "6646" to 90, "5766" to 30, "4567" to 30,
    "4412" to 30, "4563" to 30, "4684" to 30, "4329" to 30, "4288" to 30,
    "Maîtrise" to 45, "Programme court" to 15, "Certificat" to 30, "DESS" to 30,
)

private fun completionPercent(program: SignetsProgram): Int? {
    val completed = program.accumulatedCredits.toIntOrNull() ?: return null
    val total = PROGRAM_TOTAL_CREDITS.entries.firstOrNull { (key, _) ->
        key == program.code || program.name.startsWith(key)
    }?.value ?: return null
    if (total <= 0) return null
    return ((completed.toFloat() / total) * 100).toInt()
}
