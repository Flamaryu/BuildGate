package dev.buildgate.app.entities.applisting.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import dev.buildgate.app.entities.applisting.model.AppListing
import dev.buildgate.app.resources.*
import dev.buildgate.app.shared.ui.AppIconView
import org.jetbrains.compose.resources.stringResource

@Composable
fun AppListingCard(
    listing: AppListing,
    isEnrolled: Boolean,
    verifiedDaysCount: Int,
    onOptInClick: () -> Unit,
    onOpenSessionClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Card(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(20.dp),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surface
        ),
        elevation = CardDefaults.cardElevation(defaultElevation = 2.dp)
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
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
                    size = 48.dp,
                    cornerRadius = 12.dp
                )

                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = listing.title,
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Text(
                        text = "${listing.category} • ${listing.targetDays}d • ${listing.packageName}",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Text(
                        text = if (listing.isCohortClockRunning) {
                            stringResource(Res.string.card_app_clock_active, listing.safeUninstallDateLabel ?: stringResource(Res.string.checkin_cohort_tbd))
                        } else {
                            stringResource(Res.string.card_app_warmup, listing.totalCombinedTesters)
                        },
                        style = MaterialTheme.typography.labelSmall,
                        color = if (listing.isCohortClockRunning) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }

                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(12.dp))
                        .background(
                            if (listing.isRosterFull) MaterialTheme.colorScheme.tertiaryContainer
                            else MaterialTheme.colorScheme.secondaryContainer
                        )
                        .padding(horizontal = 8.dp, vertical = 4.dp)
                ) {
                    Text(
                        text = if (listing.isRosterFull) {
                            stringResource(Res.string.card_app_slots_full, listing.activeTestersCount, listing.targetTesters)
                        } else {
                            stringResource(Res.string.card_app_slots_open, listing.activeTestersCount, listing.targetTesters)
                        },
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = if (listing.isRosterFull) FontWeight.Bold else FontWeight.Medium,
                        color = if (listing.isRosterFull) MaterialTheme.colorScheme.onTertiaryContainer
                        else MaterialTheme.colorScheme.onSecondaryContainer
                    )
                }
            }

            // Progress Banner if enrolled
            if (isEnrolled) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(12.dp))
                        .background(MaterialTheme.colorScheme.tertiaryContainer)
                        .padding(horizontal = 12.dp, vertical = 8.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = stringResource(Res.string.card_app_progress_day, verifiedDaysCount, listing.targetDays),
                            style = MaterialTheme.typography.labelLarge,
                            color = MaterialTheme.colorScheme.onTertiaryContainer,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = stringResource(Res.string.card_app_active_badge),
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onTertiaryContainer
                        )
                    }
                }
            }

            val canEnrollOrOpen = isEnrolled || !listing.isRosterFull
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                OutlinedButton(
                    onClick = onOptInClick,
                    enabled = canEnrollOrOpen,
                    modifier = Modifier.weight(1f),
                    shape = RoundedCornerShape(12.dp)
                ) {
                    Text(stringResource(Res.string.card_app_btn_opt_in))
                }

                Button(
                    onClick = onOpenSessionClick,
                    enabled = canEnrollOrOpen,
                    modifier = Modifier.weight(1f),
                    shape = RoundedCornerShape(12.dp)
                ) {
                    Text(
                        when {
                            isEnrolled -> stringResource(Res.string.card_app_btn_daily_session)
                            listing.isRosterFull -> stringResource(Res.string.card_app_btn_roster_full)
                            else -> stringResource(Res.string.card_app_btn_enroll_start)
                        }
                    )
                }
            }
        }
    }
}
