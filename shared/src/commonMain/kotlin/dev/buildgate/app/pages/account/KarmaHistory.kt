package dev.buildgate.app.pages.account

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.unit.dp
import dev.buildgate.app.entities.testerprofile.model.KarmaEntry
import dev.buildgate.app.entities.testerprofile.model.KarmaReason
import dev.buildgate.app.resources.*
import dev.buildgate.app.shared.designsystem.BgButton
import dev.buildgate.app.shared.designsystem.BgButtonStyle
import dev.buildgate.app.shared.designsystem.BgCard
import dev.buildgate.app.shared.designsystem.BgIconTile
import dev.buildgate.app.shared.designsystem.BgIcons
import dev.buildgate.app.shared.designsystem.BgRow
import dev.buildgate.app.shared.designsystem.BgSectionHeader
import dev.buildgate.app.shared.designsystem.BgTab
import dev.buildgate.app.shared.designsystem.LocalBgColors
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.stringResource

private enum class KarmaSource(val icon: ImageVector, val title: StringResource) {
    CHECK_INS(BgIcons.Clock, Res.string.ledger_source_daily),
    DEEP_LINKS(BgIcons.Link, Res.string.ledger_source_deeplink),
    BUGS(BgIcons.Bug, Res.string.ledger_source_bounties),
    FINISHES(BgIcons.Flag, Res.string.ledger_source_finishes),
    BOOSTS(BgIcons.Rocket, Res.string.ledger_source_boosts),
    WELCOME(BgIcons.Person, Res.string.ledger_source_welcome),
    PENALTIES(BgIcons.Warning, Res.string.ledger_source_penalties)
}

private val KarmaReason.source: KarmaSource
    get() = when (this) {
        KarmaReason.DAILY_VERIFICATION -> KarmaSource.CHECK_INS
        KarmaReason.DEEPLINK_VERIFIED_BONUS -> KarmaSource.DEEP_LINKS
        KarmaReason.TRIAGED_BUG_BOUNTY,
        KarmaReason.EARLY_UPGRADER_BONUS -> KarmaSource.BUGS
        KarmaReason.DAY_14_COMPLETION_BONUS,
        KarmaReason.GRADUATION_COMPLETION_BONUS -> KarmaSource.FINISHES
        KarmaReason.FEATURED_SPOTLIGHT_SPEND,
        KarmaReason.PRIORITY_BOUNTY_POOL_SPEND,
        KarmaReason.BUILD_RETEST_PING_SPEND,
        KarmaReason.VETERAN_WAVE_SPEND,
        KarmaReason.EXTRA_GRACE_SHIELD_SPEND -> KarmaSource.BOOSTS
        KarmaReason.SIGNUP_WELCOME -> KarmaSource.WELCOME
        KarmaReason.EARLY_UNINSTALL_PENALTY,
        KarmaReason.SPAM_REPORT_PENALTY,
        KarmaReason.GHOST_ENROLLMENT_TIMEOUT,
        KarmaReason.EARLY_UNENROLL_PENALTY,
        KarmaReason.INACTIVE_DROPOUT_PENALTY -> KarmaSource.PENALTIES
    }

private const val PAGE_SIZE = 10

/** Where your Karma came from and went, as totals by source or newest first. */
@Composable
internal fun KarmaHistory(entries: List<KarmaEntry>, modifier: Modifier = Modifier) {
    val colors = LocalBgColors.current
    var isBySource by remember { mutableStateOf(true) }
    var openSource by remember { mutableStateOf<KarmaSource?>(null) }
    var visibleCount by remember { mutableStateOf(PAGE_SIZE) }
    val earned = remember(entries) { entries.filter { it.delta > 0 }.sumOf { it.delta } }
    val spent = remember(entries) { entries.filter { it.delta < 0 }.sumOf { -it.delta } }
    val bySource = remember(entries) {
        entries.groupBy { it.reason.source }.toList().sortedBy { (source, _) -> source.ordinal }
    }

    Column(modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        BgSectionHeader(
            title = stringResource(Res.string.ledger_title),
            supporting = if (entries.isEmpty()) {
                stringResource(Res.string.ledger_empty_body)
            } else {
                stringResource(Res.string.ledger_summary_earned, earned, spent)
            }
        )
        if (entries.isEmpty()) return@Column

        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            BgTab(stringResource(Res.string.ledger_tab_by_source), isBySource, { isBySource = true })
            BgTab(stringResource(Res.string.ledger_tab_recent), !isBySource, { isBySource = false; visibleCount = PAGE_SIZE })
        }

        BgCard(Modifier.fillMaxWidth()) {
            if (isBySource) {
                bySource.forEachIndexed { index, (source, items) ->
                    val isOpen = openSource == source
                    val net = items.sumOf { it.delta }
                    val hint = stringResource(if (isOpen) Res.string.ledger_tap_collapse else Res.string.ledger_tap_view)
                    BgRow(
                        title = stringResource(source.title),
                        leading = {
                            BgIconTile(if (net < 0) colors.problem else colors.done, source.icon)
                        },
                        trailing = {
                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                Text(signed(net), style = MaterialTheme.typography.titleLarge, color = MaterialTheme.colorScheme.onSurface)
                                Icon(
                                    if (isOpen) BgIcons.ChevronUp else BgIcons.ChevronDown,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.size(20.dp)
                                )
                            }
                        },
                        onClick = {
                            openSource = if (isOpen) null else source
                            visibleCount = PAGE_SIZE
                        },
                        showDivider = isOpen || index < bySource.lastIndex,
                        modifier = Modifier.semantics { stateDescription = hint }
                    )
                    if (isOpen) Entries(items, visibleCount, { visibleCount += PAGE_SIZE })
                }
            } else {
                Entries(entries, visibleCount, { visibleCount += PAGE_SIZE })
            }
        }
    }
}

@Composable
private fun Entries(entries: List<KarmaEntry>, visibleCount: Int, onShowMore: () -> Unit) {
    entries.take(visibleCount).forEachIndexed { index, entry ->
        BgRow(
            title = entry.note.ifBlank { stringResource(entry.reason.source.title) },
            supporting = entry.createdAtIso.take(10).takeIf { it.length == 10 },
            trailing = {
                Text(signed(entry.delta), style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onSurface)
            },
            showDivider = index < minOf(visibleCount, entries.size) - 1
        )
    }
    if (entries.size > visibleCount) {
        BgButton(
            text = stringResource(Res.string.ledger_show_more, entries.size - visibleCount),
            onClick = onShowMore,
            style = BgButtonStyle.SECONDARY,
            modifier = Modifier.fillMaxWidth().padding(vertical = 8.dp)
        )
    }
}

private fun signed(delta: Int): String = if (delta > 0) "+$delta" else delta.toString()
