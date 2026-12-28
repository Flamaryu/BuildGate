package dev.buildgate.app.entities.applisting.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import dev.buildgate.app.entities.applisting.model.AppListing
import dev.buildgate.app.resources.*
import dev.buildgate.app.shared.designsystem.BgButtonTone
import dev.buildgate.app.shared.designsystem.BgCard
import dev.buildgate.app.shared.designsystem.BgChunkyButton
import dev.buildgate.app.shared.designsystem.BgGradients
import dev.buildgate.app.shared.designsystem.BgPill
import dev.buildgate.app.shared.designsystem.BgRadius
import dev.buildgate.app.shared.designsystem.LocalBgColors
import dev.buildgate.app.shared.ui.AppIconView
import org.jetbrains.compose.resources.stringResource

@Composable
fun AppListingCard(
    listing: AppListing,
    isEnrolled: Boolean,
    verifiedDaysCount: Int,
    onOptInClick: () -> Unit,
    onOpenSessionClick: () -> Unit,
    onDeveloperClick: ((String) -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    val bgColors = LocalBgColors.current
    BgCard(
        modifier = modifier.fillMaxWidth(),
        accentBrush = BgGradients.categoryAccent(listing.category)
    ) {
        Column(
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                AppIconView(
                    iconUrl = listing.iconUrl,
                    title = listing.title,
                    size = 52.dp,
                    cornerRadius = 14.dp
                )

                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(3.dp)
                ) {
                    Text(
                        text = listing.title,
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.ExtraBold,
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        if (listing.ownerUsername.isNotBlank()) {
                            BgPill(
                                text = "@${listing.ownerUsername}",
                                containerColor = MaterialTheme.colorScheme.primaryContainer,
                                contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
                                onClick = if (onDeveloperClick != null) {
                                    { onDeveloperClick(listing.ownerUsername) }
                                } else null
                            )
                        }
                        Text(
                            text = "${listing.category} • ${listing.targetDays}d",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    Text(
                        text = if (listing.isCohortClockRunning) {
                            stringResource(Res.string.card_app_clock_active, listing.safeUninstallDateLabel ?: stringResource(Res.string.checkin_cohort_tbd))
                        } else {
                            stringResource(Res.string.card_app_warmup, listing.totalCombinedTesters)
                        },
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.SemiBold,
                        color = if (listing.isCohortClockRunning) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }

                BgPill(
                    text = if (listing.isRosterFull) {
                        stringResource(Res.string.card_app_slots_full, listing.activeTestersCount, listing.targetTesters)
                    } else {
                        stringResource(Res.string.card_app_slots_open, listing.activeTestersCount, listing.targetTesters)
                    },
                    emoji = if (listing.isRosterFull) "✅" else "🧪",
                    containerColor = if (listing.isRosterFull) bgColors.verifiedContainer else MaterialTheme.colorScheme.secondaryContainer,
                    contentColor = if (listing.isRosterFull) bgColors.verified else MaterialTheme.colorScheme.onSecondaryContainer
                )
            }

            if (isEnrolled) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(14.dp))
                        .background(bgColors.verifiedContainer)
                        .padding(horizontal = 12.dp, vertical = 9.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = stringResource(Res.string.card_app_progress_day, verifiedDaysCount, listing.targetDays),
                            style = MaterialTheme.typography.labelLarge,
                            color = bgColors.verified,
                            fontWeight = FontWeight.ExtraBold
                        )
                        Text(
                            text = stringResource(Res.string.card_app_active_badge),
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.Bold,
                            color = bgColors.verified
                        )
                    }
                }
            }

            val canEnrollOrOpen = isEnrolled || !listing.isRosterFull
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                OutlinedButton(
                    onClick = onOptInClick,
                    enabled = canEnrollOrOpen,
                    modifier = Modifier.weight(1f),
                    shape = BgRadius.buttonShape,
                    border = BorderStroke(1.5.dp, bgColors.cardBorder)
                ) {
                    Text(
                        text = stringResource(Res.string.card_app_btn_opt_in),
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        softWrap = false,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                BgChunkyButton(
                    text = when {
                        isEnrolled -> stringResource(Res.string.card_app_btn_daily_session)
                        listing.isRosterFull -> stringResource(Res.string.card_app_btn_roster_full)
                        else -> stringResource(Res.string.card_app_btn_enroll_start)
                    },
                    tone = if (isEnrolled) BgButtonTone.VERIFIED else BgButtonTone.PRIMARY,
                    enabled = canEnrollOrOpen,
                    onClick = onOpenSessionClick,
                    modifier = Modifier.weight(1f)
                )
            }
        }
    }
}
