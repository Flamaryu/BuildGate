package dev.buildgate.app.widgets.karma

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.unit.dp
import dev.buildgate.app.resources.*
import dev.buildgate.app.shared.designsystem.BgButton
import dev.buildgate.app.shared.designsystem.BgHero
import dev.buildgate.app.shared.designsystem.BgIconTile
import dev.buildgate.app.shared.designsystem.BgIcons
import dev.buildgate.app.shared.designsystem.BgRow
import dev.buildgate.app.shared.designsystem.BgSectionHeader
import dev.buildgate.app.shared.designsystem.LocalBgColors
import org.jetbrains.compose.resources.stringResource

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun KarmaExplainerSheet(
    currentKarma: Int,
    onDismiss: () -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val colors = LocalBgColors.current
    val scheme = MaterialTheme.colorScheme

    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = sheetState, containerColor = scheme.surface) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp)
                .padding(bottom = 28.dp),
            verticalArrangement = Arrangement.spacedBy(20.dp)
        ) {
            BgSectionHeader(stringResource(Res.string.karma_sheet_title), supporting = stringResource(Res.string.karma_sheet_subtitle))

            BgHero(colors.today) {
                Text(stringResource(Res.string.karma_boost_header), style = MaterialTheme.typography.labelLarge)
                Text(
                    stringResource(Res.string.karma_boost_value, currentKarma, currentKarma * 2),
                    style = MaterialTheme.typography.displaySmall
                )
                Text(stringResource(Res.string.karma_boost_formula), style = MaterialTheme.typography.bodySmall)
            }

            Column {
                BgSectionHeader(stringResource(Res.string.karma_earn_section))
                val earn = colors.done
                KarmaRule(earn, BgIcons.Person, stringResource(Res.string.karma_earn_signup_title), stringResource(Res.string.karma_earn_signup_sub), "+50")
                KarmaRule(earn, BgIcons.Clock, stringResource(Res.string.karma_earn_daily_title), stringResource(Res.string.karma_earn_daily_sub), "+10")
                KarmaRule(earn, BgIcons.Link, stringResource(Res.string.karma_earn_deeplink_title), stringResource(Res.string.karma_earn_deeplink_sub), "+5")
                KarmaRule(earn, BgIcons.Bug, stringResource(Res.string.karma_earn_bounty_title), stringResource(Res.string.karma_earn_bounty_sub), "+25")
                KarmaRule(earn, BgIcons.Flag, stringResource(Res.string.karma_earn_day14_title), stringResource(Res.string.karma_earn_day14_sub), "+100", isLast = true)
            }

            Column {
                BgSectionHeader(stringResource(Res.string.karma_spend_section))
                val spend = scheme.primaryContainer
                KarmaRule(spend, BgIcons.Phone, stringResource(Res.string.karma_spend_retest_title), stringResource(Res.string.karma_spend_retest_sub), "-30")
                KarmaRule(spend, BgIcons.Shield, stringResource(Res.string.karma_spend_grace_title), stringResource(Res.string.karma_spend_grace_sub), "-40")
                KarmaRule(spend, BgIcons.Target, stringResource(Res.string.karma_spend_bounty_title), stringResource(Res.string.karma_spend_bounty_sub), "-50")
                KarmaRule(spend, BgIcons.Star, stringResource(Res.string.karma_spend_veteran_title), stringResource(Res.string.karma_spend_veteran_sub), "-75")
                KarmaRule(spend, BgIcons.Rocket, stringResource(Res.string.karma_spend_featured_title), stringResource(Res.string.karma_spend_featured_sub), "-100", isLast = true)
            }

            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                BgSectionHeader(stringResource(Res.string.karma_rules_section))
                listOf(
                    Res.string.karma_rule_grace,
                    Res.string.karma_rule_uninstall,
                    Res.string.karma_rule_spam,
                    Res.string.karma_rule_ghost,
                    Res.string.karma_rule_owner_triage
                ).forEach {
                    Text(stringResource(it), style = MaterialTheme.typography.bodyMedium, color = scheme.onSurfaceVariant)
                }
            }

            BgButton(stringResource(Res.string.common_got_it), onDismiss, Modifier.fillMaxWidth())
        }
    }
}

@Composable
private fun KarmaRule(
    color: Color,
    icon: ImageVector,
    title: String,
    supporting: String,
    amount: String,
    isLast: Boolean = false
) {
    BgRow(
        title = title,
        supporting = supporting,
        leading = { BgIconTile(color, icon, tint = if (color == LocalBgColors.current.done) LocalBgColors.current.onDone else MaterialTheme.colorScheme.onPrimaryContainer) },
        trailing = { Text(amount, style = MaterialTheme.typography.titleLarge, color = MaterialTheme.colorScheme.onSurface) },
        showDivider = !isLast
    )
}
