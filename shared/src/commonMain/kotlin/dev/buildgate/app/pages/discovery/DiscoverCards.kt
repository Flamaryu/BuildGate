package dev.buildgate.app.pages.discovery

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.wrapContentHeight
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import dev.buildgate.app.entities.applisting.model.AppListing
import dev.buildgate.app.resources.*
import dev.buildgate.app.shared.designsystem.BgButton
import dev.buildgate.app.shared.designsystem.BgButtonStyle
import dev.buildgate.app.shared.designsystem.BgCard
import dev.buildgate.app.shared.designsystem.BgIcons
import dev.buildgate.app.shared.designsystem.BgTag
import dev.buildgate.app.shared.designsystem.LocalBgColors
import dev.buildgate.app.shared.ui.AppIconView
import dev.buildgate.app.widgets.daystrip.DayStripCompact
import dev.buildgate.app.widgets.daystrip.DayStripState
import org.jetbrains.compose.resources.stringResource

/** An app in testing. [strip] is set once you have joined it. */
@Composable
fun TestingAppCard(
    listing: AppListing,
    strip: DayStripState?,
    onOpen: () -> Unit,
    onOpenDeveloper: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    val canOpen = strip != null || !listing.isRosterFull
    BgCard(modifier.fillMaxWidth()) {
        AppHeading(listing, onOpenDeveloper) {
            if (listing.isRosterFull) {
                BgTag(stringResource(Res.string.card_app_slots_full))
            } else {
                BgTag(stringResource(Res.string.card_app_slots_open, listing.targetTesters - listing.activeTestersCount))
            }
        }
        Text(
            text = listing.shortSummary,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurface,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.padding(top = 12.dp)
        )
        if (strip != null) {
            Text(
                text = stringResource(Res.string.checkin_streak_day, strip.daysDone, strip.targetDays),
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.onSurface,
                modifier = Modifier.padding(top = 12.dp, bottom = 6.dp)
            )
            DayStripCompact(strip)
        } else {
            Text(
                text = if (listing.isCohortClockRunning) {
                    stringResource(
                        Res.string.card_app_clock_active,
                        listing.safeUninstallDateLabel ?: stringResource(Res.string.checkin_cohort_tbd)
                    )
                } else {
                    stringResource(Res.string.card_app_warmup, listing.totalCombinedTesters)
                },
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(top = 6.dp)
            )
        }
        Spacer(Modifier.weight(1f).heightIn(min = 14.dp))
        if (canOpen) {
            BgButton(
                text = stringResource(
                    when {
                        strip == null -> Res.string.card_app_btn_enroll_start
                        strip.isDoneToday || strip.daysDone >= strip.targetDays -> Res.string.card_app_btn_open
                        else -> Res.string.card_app_btn_daily_session
                    }
                ),
                onClick = onOpen,
                style = BgButtonStyle.SECONDARY,
                modifier = Modifier.fillMaxWidth()
            )
        }
    }
}

/** An app that finished its test here and is live. */
@Composable
fun ShippedAppCard(
    listing: AppListing,
    onOpenPlayStore: () -> Unit,
    onOpenDeveloper: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = LocalBgColors.current
    BgCard(modifier.fillMaxWidth()) {
        AppHeading(listing, onOpenDeveloper) {
            if (!listing.isLiveUnmarked) BgTag(
                text = stringResource(
                    if (listing.isPlayVerified) Res.string.discover_graduated_verified_badge else Res.string.discover_graduated_badge
                ),
                icon = BgIcons.Check,
                containerColor = colors.done,
                contentColor = colors.onDone
            )
        }
        // Below the heading, because it is too long to sit beside the app's name.
        if (listing.isLiveUnmarked) {
            BgTag(
                text = stringResource(Res.string.live_unmarked_badge),
                icon = BgIcons.GooglePlay,
                modifier = Modifier.padding(top = 12.dp)
            )
        }
        val blurb = listing.graduationNote?.takeIf { it.isNotBlank() } ?: listing.shortSummary
        if (blurb.isNotBlank()) {
            Text(
                text = blurb,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurface,
                modifier = Modifier.padding(top = 12.dp)
            )
        }
        val testedBy = stringResource(Res.string.discover_graduated_tested_by, listing.totalCombinedTesters)
        val liveSince = listing.graduatedDateLabel?.let { stringResource(Res.string.discover_graduated_live_date, it) }
        Text(
            text = listOfNotNull(testedBy, liveSince).joinToString(". "),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(top = 6.dp)
        )
        Spacer(Modifier.weight(1f).heightIn(min = 14.dp))
        BgButton(
            text = stringResource(Res.string.discover_btn_view_play),
            icon = BgIcons.GooglePlay,
            onClick = onOpenPlayStore,
            style = BgButtonStyle.SECONDARY,
            modifier = Modifier.fillMaxWidth()
        )
    }
}

@Composable
private fun AppHeading(listing: AppListing, onOpenDeveloper: (String) -> Unit, tag: @Composable () -> Unit) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        AppIconView(iconUrl = listing.iconUrl, title = listing.title, size = 56.dp, cornerRadius = 14.dp)
        Column(Modifier.weight(1f)) {
            Text(
                text = listing.title,
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
            if (listing.ownerUsername.isNotBlank()) {
                Text(
                    text = "@${listing.ownerUsername}",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier
                        .clickable(role = Role.Button) { onOpenDeveloper(listing.ownerUsername) }
                        .heightIn(min = 32.dp)
                        .wrapContentHeight(Alignment.CenterVertically)
                )
            } else {
                Text(listing.category, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
        tag()
    }
}
